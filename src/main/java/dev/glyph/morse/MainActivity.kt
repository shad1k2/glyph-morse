package dev.glyph.morse

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.*
import java.io.DataOutputStream
import java.util.concurrent.Executors

private val codes = buildMap<Char, String> {
    fun row(chars: String, marks: String) { putAll(chars.toList().zip(marks.split(' '))) }
    row("ABCDEFGHIJKLMNOPQRSTUVWXYZ", ".- -... -.-. -.. . ..-. --. .... .. .--- -.- .-.. -- -. --- .--. --.- .-. ... - ..- ...- .-- -..- -.-- --..")
    row("АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ", ".- -... .-- --. -.. . . ...- --.. .. .--- -.- .-.. -- -. --- .--. .-. ... - ..- ..-. .... -.-. ---. ---- --.- --.-- -.-- -..- ..-.. ..-- .-.-")
    row("0123456789", "----- .---- ..--- ...-- ....- ..... -.... --... ---.. ----.")
}

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    @Volatile private var generation = 0
    private lateinit var lamp: TextView
    private lateinit var send: Button

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 120, 48, 120)
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(box) })
        fun label(s: String) = TextView(this).apply { text = s; textSize = 18f; box.addView(this) }
        label("M O R S E .").textSize = 32f
        lamp = label("◜  ◝\n  ◡ ").apply { gravity = 17; textSize = 54f; setTextColor(Color.DKGRAY) }
        val input = EditText(this).apply { setText("Привет"); box.addView(this) }
        val preview = label("")
        val speed = label("")
        val slider = SeekBar(this).apply {
            max = 340
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, user: Boolean) { speed.text = "Точка: ${value + 60} мс" }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
            progress = 120
            box.addView(this)
        }
        label("Пустое поле — только экран. Для root укажи имя Glyph из /sys/class/leds/")
        val led = EditText(this).apply { hint = "Имя LED"; box.addView(this) }
        send = Button(this).apply { text = "Передать"; box.addView(this) }
        box.addView(Button(this).apply { text = "Стоп"; setOnClickListener { stop() } })
        send.setOnClickListener {
            val name = led.text.toString().trim()
            if (name.isNotEmpty() && !name.matches(Regex("[a-zA-Z0-9_:-]+"))) {
                led.error = "Нужно имя без пути"; return@setOnClickListener
            }
            val message = input.text.toString().uppercase().trim()
            if (message.isEmpty() || message.any { !it.isWhitespace() && it !in codes }) {
                input.error = "Введите буквы или цифры"; return@setOnClickListener
            }
            val words = message.split(Regex("\\s+")).map { word -> word.map { codes.getValue(it) } }
            preview.text = words.joinToString(" / ") { it.joinToString(" ") }
            val unit = slider.progress + 60L
            val id = ++generation
            send.isEnabled = false
            lamp.keepScreenOn = true
            worker.execute {
                var shell: Process? = null
                try {
                    val out = if (name.isEmpty()) null else {
                        val process = ProcessBuilder("su").start()
                        shell = process
                        val stream = DataOutputStream(process.outputStream)
                        stream.writeBytes("cd /sys/class/leds/$name || exit 1\nold=\$(cat brightness) || exit 1\nmax=\$(cat max_brightness) || exit 1\ntrap 'echo \$old > brightness' EXIT\necho READY\n")
                        stream.flush()
                        check(process.inputStream.bufferedReader().readLine() == "READY")
                        stream
                    }
                    fun pulse(on: Boolean, units: Int) {
                        if (generation != id) throw InterruptedException()
                        val level = if (on) "\$(((max+3)/4))" else "0"
                        out?.writeBytes("echo $level > brightness || exit 1\n")
                        out?.flush()
                        runOnUiThread { if (id == generation) lamp.setTextColor(if (on) Color.WHITE else Color.DKGRAY) }
                        repeat(units) { Thread.sleep(unit); if (generation != id) throw InterruptedException() }
                    }
                    words.forEachIndexed { w, word ->
                        if (w > 0) pulse(false, 7)
                        word.forEachIndexed { c, code ->
                            if (c > 0) pulse(false, 3)
                            code.forEachIndexed { i, mark ->
                                if (i > 0) pulse(false, 1)
                                pulse(true, if (mark == '.') 1 else 3)
                            }
                        }
                    }
                    out?.close()
                    check((shell?.waitFor() ?: 0) == 0)
                } catch (_: InterruptedException) {
                } catch (_: Exception) {
                    runOnUiThread { if (id == generation) led.error = "Проверь root и доступ к brightness" }
                } finally {
                    runCatching { shell?.outputStream?.close(); shell?.waitFor() }
                    runOnUiThread { if (id == generation) stop() }
                }
            }
        }
    }

    private fun stop() {
        generation++
        lamp.keepScreenOn = false
        lamp.setTextColor(Color.DKGRAY)
        send.isEnabled = true
    }

    override fun onStop() { stop(); super.onStop() }
    override fun onDestroy() { worker.shutdown(); super.onDestroy() }
}
