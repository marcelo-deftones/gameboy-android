package com.retro.gbclassic

import android.content.Context
import java.io.File

object EmulatorEngine {
    init {
        System.loadLibrary("gbclassic")
    }

    // Máscara de botones Peanut-GB (activo a nivel bajo: 1 = suelto, 0 = pulsado)
    const val BTN_A = 0x01
    const val BTN_B = 0x02
    const val BTN_SELECT = 0x04
    const val BTN_START = 0x08
    const val BTN_RIGHT = 0x10
    const val BTN_LEFT = 0x20
    const val BTN_UP = 0x40
    const val BTN_DOWN = 0x80

    private var currentGameId: String = ""

    external fun nativeLoadRom(romBytes: ByteArray, saveBytes: ByteArray?, forceColor: Boolean): Boolean
    external fun nativeSetJoypad(mask: Int)
    external fun nativeStepFrame(): IntArray?
    external fun nativeGetSaveData(): ByteArray?
    external fun nativeIsColorMode(): Boolean

    fun loadGame(context: Context, name: String, romBytes: ByteArray, isGbcExtension: Boolean): Boolean {
        currentGameId = name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val saveFile = getSaveFile(context)
        val existingSave = if (saveFile.exists()) saveFile.readBytes() else null
        return nativeLoadRom(romBytes, existingSave, isGbcExtension)
    }

    fun persistSave(context: Context) {
        if (currentGameId.isEmpty()) return
        val data = nativeGetSaveData() ?: return
        getSaveFile(context).writeBytes(data)
    }

    private fun getSaveFile(context: Context): File {
        val dir = File(context.filesDir, "saves").apply { mkdirs() }
        return File(dir, "$currentGameId.sav")
    }
}
