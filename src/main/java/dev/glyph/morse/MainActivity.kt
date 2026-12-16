package dev.glyph.morse

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import com.nothing.ketchum.Glyph
import com.nothing.ketchum.GlyphManager
import kotlinx.coroutines.*

enum class Output(val title: String) { SCREEN("Экран"), GLYPH("Glyph"), FLASH("Фонарик") }

class MainActivity : ComponentActivity(), GlyphManager.Callback {
    private val camera by lazy { getSystemService(CameraManager::class.java)!! }
    private val glyph by lazy { GlyphManager.getInstance(applicationContext) }
    private var glyphBound = false
    private var glyphIssue by mutableStateOf<String?>("В этой прошивке нет совместимого сервиса Nothing Glyph. Выбери экран или фонарик.")
    private var issue by mutableStateOf<String?>(null)
    private var output by mutableStateOf(Output.SCREEN)
    private var pulse by mutableStateOf<Pulse?>(null)
    private var progress by mutableFloatStateOf(0f)
    private var playback by mutableStateOf<Job?>(null)
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) output = Output.FLASH
        else issue = "Android требует разрешение на камеру для включения фонарика. Можно продолжить с экраном."
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        setContent {
            Telegraph(output, glyphIssue == null, playback != null, pulse, progress,
                onSelect = ::select, onPlay = ::play, onStop = { playback?.cancel() },
                error = issue, dismiss = { issue = null })
        }
        val service = ComponentName("com.nothing.thirdparty", "com.nothing.thirdparty.GlyphService")
        if (runCatching { packageManager.getServiceInfo(service, 0).enabled }.getOrDefault(false)) {
            glyphIssue = "Сервис Glyph не ответил. Проверь, включён ли Glyph в настройках телефона."
            glyphBound = runCatching { glyph.init(this) }.isSuccess
        }
    }

    override fun onServiceConnected(name: ComponentName) {
        val allowed = runCatching { glyph.register(Glyph.DEVICE_24111) }.getOrDefault(false)
        glyphIssue = if (allowed) null else "Сервис Nothing не разрешил доступ к Glyph. Проверь поддержку Glyph SDK в этой версии прошивки."
    }

    override fun onServiceDisconnected(name: ComponentName) {
        glyphIssue = "Связь с сервисом Glyph потеряна."
        if (output == Output.GLYPH) {
            playback?.cancel()
            output = Output.SCREEN
            issue = glyphIssue
        }
    }

    private fun select(mode: Output) {
        if (playback != null) return
        when {
            mode == Output.GLYPH && glyphIssue != null -> issue = glyphIssue
            mode == Output.FLASH && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED ->
                permission.launch(Manifest.permission.CAMERA)
            else -> output = mode
        }
    }

    private fun rearFlash() = camera.cameraIdList.first { id ->
        val info = camera.getCameraCharacteristics(id)
        info[CameraCharacteristics.LENS_FACING] == CameraCharacteristics.LENS_FACING_BACK &&
            info[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true
    }

    private fun play(signal: Signal, dotMs: Int, repeat: Boolean) {
        if (playback != null || signal.pulses.isEmpty()) return
        val mode = output
        playback = lifecycleScope.launch(start = CoroutineStart.LAZY) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            try {
                withContext(Dispatchers.IO) {
                    val flash = if (mode == Output.FLASH) rearFlash() else null
                    val lit = IntArray(36) { 2048 }
                    val dark = IntArray(36)
                    if (mode == Output.GLYPH) glyph.openSession()
                    fun light(on: Boolean) {
                        when (mode) {
                            Output.SCREEN -> Unit
                            Output.GLYPH -> glyph.setFrameColors(if (on) lit else dark)
                            Output.FLASH -> camera.setTorchMode(checkNotNull(flash), on)
                        }
                    }
                    try {
                        do {
                            var deadline = SystemClock.elapsedRealtime()
                            var elapsed = 0
                            for (step in signal.pulses) {
                                ensureActive()
                                light(step.on)
                                withContext(Dispatchers.Main) {
                                    pulse = step
                                    progress = elapsed.toFloat() / signal.duration
                                }
                                elapsed += step.units
                                deadline += step.units * dotMs
                                delay(deadline - SystemClock.elapsedRealtime())
                            }
                            if (repeat) {
                                light(false)
                                withContext(Dispatchers.Main) { pulse = null; progress = 1f }
                                delay(7L * dotMs)
                            }
                        } while (repeat)
                    } finally {
                        try { light(false) } finally { if (mode == Output.GLYPH) glyph.closeSession() }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                issue = "${mode.title}: передача недоступна. Проверь доступ к устройству или выбери другой режим."
            } finally {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                pulse = null
                progress = 0f
                playback = null
            }
        }
        playback?.start()
    }

    override fun onStop() {
        playback?.cancel()
        super.onStop()
    }

    override fun onDestroy() {
        if (glyphBound) runCatching { glyph.unInit() }
        super.onDestroy()
    }
}
