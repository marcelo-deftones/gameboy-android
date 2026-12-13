package com.retro.gbclassic

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Arranca en vertical inicialmente y permite girar libremente al rotar el dispositivo
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        window.decorView.postDelayed({
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        }, 600)

        setContent {
            GameBoyShellScreen()
        }
    }

    override fun onPause() {
        super.onPause()
        EmulatorEngine.persistSave(this)
    }
}

@Composable
fun GameBoyShellScreen() {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    var isRomLoaded by remember { mutableStateOf(false) }
    var isPaused by remember { mutableStateOf(false) }
    var isColorGame by remember { mutableStateOf(false) }
    var gameTitle by remember { mutableStateOf("SIN CARTUCHO") }
    var joypadMask by remember { mutableIntStateOf(0xFF) }
    var frameBitmap by remember {
        mutableStateOf(Bitmap.createBitmap(160, 144, Bitmap.Config.ARGB_8888))
    }

    val romPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            val fileName = it.lastPathSegment ?: "juego.gb"
            val bytes = context.contentResolver.openInputStream(it)?.use { s -> s.readBytes() }
            if (bytes != null) {
                val isGbc = fileName.lowercase().endsWith(".gbc")
                val ok = EmulatorEngine.loadGame(context, fileName, bytes, isGbc)
                if (ok) {
                    isRomLoaded = true
                    isPaused = false
                    isColorGame = EmulatorEngine.nativeIsColorMode()
                    gameTitle = fileName.substringAfterLast('/').take(20)
                } else {
                    Toast.makeText(context, "Archivo ROM no válido", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Bucle principal de emulación (~60 FPS)
    LaunchedEffect(isRomLoaded, isPaused) {
        while (isRomLoaded && !isPaused) {
            EmulatorEngine.nativeSetJoypad(joypadMask)
            val pixels = EmulatorEngine.nativeStepFrame()
            if (pixels != null) {
                val bmp = Bitmap.createBitmap(160, 144, Bitmap.Config.ARGB_8888)
                bmp.setPixels(pixels, 0, 160, 0, 0, 160, 144)
                frameBitmap = bmp
            }
            delay(16L)
        }
    }

    val shellGray = Color(0xFFD5D2CA)
    val bezelGray = Color(0xFF6A6B78)
    val accentMagenta = Color(0xFF9B1D54)
    val darkButton = Color(0xFF2B2B2E)

    fun setButtonState(bit: Int, pressed: Boolean) {
        joypadMask = if (pressed) {
            joypadMask and bit.inv()
        } else {
            joypadMask or bit
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(shellGray)
            .systemBarsPadding()
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Barra superior de funciones (ROM, Pausa, Guardar)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SmallActionButton("CARTUCHO") {
                romPicker.launch(arrayOf("*/*"))
            }
            SmallActionButton(if (isPaused) "REANUDAR" else "PAUSA") {
                if (isRomLoaded) {
                    isPaused = !isPaused
                    if (isPaused) EmulatorEngine.persistSave(context)
                }
            }
            SmallActionButton("GUARDAR") {
                if (isRomLoaded) {
                    EmulatorEngine.persistSave(context)
                    Toast.makeText(context, "Partida guardada", Toast.LENGTH_SHORT).show()
                }
            }
        }

        if (!isLandscape) {
            // MODO VERTICAL: Carcasa clásica DMG-01
            ScreenBezel(
                bezelGray = bezelGray,
                isRomLoaded = isRomLoaded,
                isColorGame = isColorGame,
                gameTitle = gameTitle,
                bitmap = frameBitmap,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .padding(vertical = 8.dp)
            )

            Text(
                text = "Nintendo GAME BOY",
                color = Color(0xFF283578),
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif,
                fontSize = 16.sp,
                modifier = Modifier.align(Alignment.Start).padding(start = 8.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DPadControl(darkButton) { bit, down -> setButtonState(bit, down) }
                ABButtonsControl(accentMagenta) { bit, down -> setButtonState(bit, down) }
            }

            StartSelectRow(bezelGray) { bit, down -> setButtonState(bit, down) }
        } else {
            // MODO HORIZONTAL: Cruceta a la izquierda, pantalla al centro, A/B a la derecha
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    DPadControl(darkButton) { bit, down -> setButtonState(bit, down) }
                    Spacer(Modifier.height(10.dp))
                    StartSelectRow(bezelGray) { bit, down -> setButtonState(bit, down) }
                }

                ScreenBezel(
                    bezelGray = bezelGray,
                    isRomLoaded = isRomLoaded,
                    isColorGame = isColorGame,
                    gameTitle = gameTitle,
                    bitmap = frameBitmap,
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal = 8.dp)
                )

                ABButtonsControl(accentMagenta) { bit, down -> setButtonState(bit, down) }
            }
        }
    }
}

@Composable
private fun ScreenBezel(
    bezelGray: Color,
    isRomLoaded: Boolean,
    isColorGame: Boolean,
    gameTitle: String,
    bitmap: Bitmap,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = 36.dp))
            .background(bezelGray)
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (isColorGame) "DOT MATRIX WITH STEREO SOUND • COLOR" else "DOT MATRIX WITH STEREO SOUND",
            color = Color(0xFFD0D0D8),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // LED indicador de batería
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (isRomLoaded) Color(0xFFFF2E2E) else Color(0xFF4A1818))
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .aspectRatio(160f / 144f)
                    .background(Color(0xFF8BAC0F))
                    .border(2.dp, Color(0xFF222222)),
                contentAlignment = Alignment.Center
            ) {
                if (isRomLoaded) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawImage(
                            image = bitmap.asImageBitmap(),
                            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                            dstOffset = IntOffset.Zero,
                            filterQuality = FilterQuality.None
                        )
                    }
                } else {
                    Text(
                        text = "PULSA CARTUCHO\nPARA CARGAR ROM",
                        color = Color(0xFF0F380F),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(text = gameTitle, color = Color.White, fontSize = 10.sp)
    }
}

@Composable
private fun DPadControl(color: Color, onButton: (Int, Boolean) -> Unit) {
    Box(modifier = Modifier.size(132.dp), contentAlignment = Alignment.Center) {
        TactilePad("▲", EmulatorEngine.BTN_UP, color, Modifier.align(Alignment.TopCenter).size(44.dp), onButton)
        TactilePad("▼", EmulatorEngine.BTN_DOWN, color, Modifier.align(Alignment.BottomCenter).size(44.dp), onButton)
        TactilePad("◀", EmulatorEngine.BTN_LEFT, color, Modifier.align(Alignment.CenterStart).size(44.dp), onButton)
        TactilePad("▶", EmulatorEngine.BTN_RIGHT, color, Modifier.align(Alignment.CenterEnd).size(44.dp), onButton)
        Box(modifier = Modifier.size(44.dp).background(color))
    }
}

@Composable
private fun ABButtonsControl(color: Color, onButton: (Int, Boolean) -> Unit) {
    Row(
        modifier = Modifier.rotate(-25f),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        TactileRoundButton("B", EmulatorEngine.BTN_B, color, onButton)
        TactileRoundButton("A", EmulatorEngine.BTN_A, color, onButton)
    }
}

@Composable
private fun StartSelectRow(color: Color, onButton: (Int, Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        TactilePill("SELECT", EmulatorEngine.BTN_SELECT, color, onButton)
        TactilePill("START", EmulatorEngine.BTN_START, color, onButton)
    }
}

@Composable
private fun TactilePad(label: String, bit: Int, color: Color, modifier: Modifier, onButton: (Int, Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color)
            .pointerInput(bit) {
                detectTapGestures(
                    onPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onButton(bit, true)
                        tryAwaitRelease()
                        onButton(bit, false)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.LightGray, fontSize = 14.sp)
    }
}

@Composable
private fun TactileRoundButton(label: String, bit: Int, color: Color, onButton: (Int, Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .size(58.dp)
            .clip(CircleShape)
            .background(color)
            .pointerInput(bit) {
                detectTapGestures(
                    onPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onButton(bit, true)
                        tryAwaitRelease()
                        onButton(bit, false)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}

@Composable
private fun TactilePill(label: String, bit: Int, color: Color, onButton: (Int, Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .rotate(-25f)
            .width(56.dp)
            .height(20.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(color)
            .pointerInput(bit) {
                detectTapGestures(
                    onPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onButton(bit, true)
                        tryAwaitRelease()
                        onButton(bit, false)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SmallActionButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4A4B52)),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text, fontSize = 11.sp, color = Color.White)
    }
}
