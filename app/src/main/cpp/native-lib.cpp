#include <jni.h>
#include <vector>
#include <cstring>
#include <cstdint>

#define ENABLE_LCD 1
#define ENABLE_SOUND 0
#include "peanut_gb.h"

static struct gb_s gb;
static std::vector<uint8_t> rom_data;
static std::vector<uint8_t> cart_ram;
static uint32_t framebuffer[LCD_WIDTH * LCD_HEIGHT];
static bool rom_loaded = false;
static bool is_gbc_mode = false;

uint8_t gb_rom_read(struct gb_s *gb, const uint_fast32_t addr) {
    if (addr < rom_data.size()) return rom_data[addr];
    return 0xFF;
}

uint8_t gb_cart_ram_read(struct gb_s *gb, const uint_fast32_t addr) {
    if (addr < cart_ram.size()) return cart_ram[addr];
    return 0xFF;
}

void gb_cart_ram_write(struct gb_s *gb, const uint_fast32_t addr, const uint8_t val) {
    if (addr < cart_ram.size()) cart_ram[addr] = val;
}

void gb_error(struct gb_s *gb, const enum gb_error_e gb_err, const uint16_t addr) {}

void lcd_draw_line(struct gb_s *gb, const uint8_t pixels[160], const uint_fast8_t line) {
    // Paleta clásica DMG (verde retro) frente a tonos claros para GBC
    static const uint32_t dmg_palette[4] = {
        0xFF9BBC0F, // Blanco/verde claro
        0xFF8BAC0F, // Gris claro
        0xFF306230, // Gris oscuro
        0xFF0F380F  // Negro/verde oscuro
    };
    static const uint32_t gbc_palette[4] = {
        0xFFF8F8F8,
        0xFFA8C8E8,
        0xFF4878B8,
        0xFF182848
    };

    const uint32_t* active_palette = is_gbc_mode ? gbc_palette : dmg_palette;
    for (int x = 0; x < LCD_WIDTH; x++) {
        framebuffer[line * LCD_WIDTH + x] = active_palette[pixels[x] & 3];
    }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_retro_gbclassic_EmulatorEngine_nativeLoadRom(
        JNIEnv *env, jobject, jbyteArray romBytes, jbyteArray saveBytes, jboolean forceColor) {
    jsize len = env->GetArrayLength(romBytes);
    if (len < 0x150) return JNI_FALSE;

    rom_data.resize(len);
    env->GetByteArrayRegion(romBytes, 0, len, reinterpret_cast<jbyte*>(rom_data.data()));

    // Byte 0x0143 de la cabecera indica soporte Game Boy Color (0x80 o 0xC0)
    uint8_t cgb_flag = rom_data[0x0143];
    is_gbc_mode = forceColor || (cgb_flag == 0x80 || cgb_flag == 0xC0);

    enum gb_init_error_e ret = gb_init(&gb, &gb_rom_read, &gb_cart_ram_read,
                                       &gb_cart_ram_write, &gb_error, nullptr);
    if (ret != GB_INIT_NO_ERROR) {
        rom_loaded = false;
        return JNI_FALSE;
    }

    size_t ram_size = gb_get_save_size(&gb);
    cart_ram.assign(ram_size, 0);
    if (saveBytes != nullptr && ram_size > 0) {
        jsize save_len = env->GetArrayLength(saveBytes);
        size_t copy_len = (size_t)save_len < ram_size ? (size_t)save_len : ram_size;
        env->GetByteArrayRegion(saveBytes, 0, copy_len, reinterpret_cast<jbyte*>(cart_ram.data()));
    }

    gb_init_lcd(&gb, &lcd_draw_line);
    rom_loaded = true;
    return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_retro_gbclassic_EmulatorEngine_nativeSetJoypad(JNIEnv *, jobject, jint mask) {
    if (!rom_loaded) return;
    gb.direct.joypad = static_cast<uint8_t>(mask);
}

extern "C" JNIEXPORT jintArray JNICALL
Java_com_retro_gbclassic_EmulatorEngine_nativeStepFrame(JNIEnv *env, jobject) {
    if (!rom_loaded) return nullptr;
    gb_run_frame(&gb);
    jintArray out = env->NewIntArray(LCD_WIDTH * LCD_HEIGHT);
    env->SetIntArrayRegion(out, 0, LCD_WIDTH * LCD_HEIGHT, reinterpret_cast<jint*>(framebuffer));
    return out;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_retro_gbclassic_EmulatorEngine_nativeGetSaveData(JNIEnv *env, jobject) {
    if (!rom_loaded || cart_ram.empty()) return nullptr;
    jbyteArray out = env->NewByteArray(cart_ram.size());
    env->SetByteArrayRegion(out, 0, cart_ram.size(), reinterpret_cast<jbyte*>(cart_ram.data()));
    return out;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_retro_gbclassic_EmulatorEngine_nativeIsColorMode(JNIEnv *, jobject) {
    return is_gbc_mode ? JNI_TRUE : JNI_FALSE;
}
