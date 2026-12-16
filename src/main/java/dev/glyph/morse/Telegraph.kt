package dev.glyph.morse

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt

private val Red = Color(0xFFFF5047)
private val Ink = Color(0xFF09090A)
private val Card = Color(0xFF1B1B1E)
private val White = Color(0xFFF5F5F3)
private val Muted = Color(0xFFAEAFB5)
private val Mono = FontFamily.Monospace
private val Panel = RoundedCornerShape(26.dp)

@Composable
fun Telegraph(output: Output, glyphReady: Boolean, playing: Boolean, pulse: Pulse?, progress: Float,
              onSelect: (Output) -> Unit, onPlay: (Signal, Int, Boolean) -> Unit, onStop: () -> Unit,
              error: String?, dismiss: () -> Unit) {
    var message by rememberSaveable { mutableStateOf("Привет") }
    var dot by rememberSaveable { mutableIntStateOf(180) }
    var loop by rememberSaveable { mutableStateOf(false) }
    var help by rememberSaveable { mutableStateOf(false) }
    val signal = remember(message) { encode(message) }
    val focus = LocalFocusManager.current
    val scroll = rememberScrollState()
    LaunchedEffect(playing) { if (playing) scroll.animateScrollTo(0) }

    MaterialTheme(colorScheme = darkColorScheme(primary = Red, surface = Card, onSurface = White)) {
        Box(Modifier.fillMaxSize().background(Ink).safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 540.dp).fillMaxSize().padding(horizontal = 18.dp)) {
                Column(Modifier.weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Logo()
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { help = true }, modifier = Modifier.background(Card, CircleShape)
                            .semantics { contentDescription = "Как передать сообщение" }) {
                            Text("?", fontFamily = Mono, fontSize = 19.sp, color = White)
                        }
                    }
                    Dial(signal, dot, playing, pulse, progress)
                    Row(Modifier.fillMaxWidth().background(Card, CircleShape).padding(4.dp)) {
                        Output.entries.forEach { mode ->
                            val selected = output == mode
                            val available = mode != Output.GLYPH || glyphReady
                            val fill by animateColorAsState(if (selected) White else Color.Transparent)
                            Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(fill)
                                .clickable(enabled = !playing, role = Role.RadioButton) { onSelect(mode) }
                                .semantics {
                                    this.selected = selected
                                    if (!available) stateDescription = "Недоступно. Нажми, чтобы узнать причину"
                                }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                if (mode == Output.GLYPH) {
                                    Box(Modifier.size(6.dp).background(if (available) Red else Color.Gray, CircleShape))
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text(mode.title, fontWeight = FontWeight.Medium, fontSize = 14.sp,
                                    color = if (selected) Ink else if (available) White else Muted)
                            }
                        }
                    }
                    Column(Modifier.fillMaxWidth().background(Card, Panel).padding(horizontal = 20.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Caption("СООБЩЕНИЕ")
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { message = "SOS" }, enabled = !playing, contentPadding = PaddingValues(6.dp)) {
                                Text("SOS", fontFamily = Mono, fontWeight = FontWeight.Bold)
                            }
                            IconButton(enabled = !playing && message.isNotEmpty(), onClick = { message = "" },
                                modifier = Modifier.semantics { contentDescription = "Очистить текст" }) {
                                Text("×", fontSize = 26.sp, color = Muted)
                            }
                        }
                        BasicTextField(message, { if (it.length <= 160) message = it },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).semantics { contentDescription = "Сообщение" },
                            readOnly = playing, maxLines = 3, cursorBrush = SolidColor(Red),
                            textStyle = TextStyle(color = White, fontSize = 27.sp, fontWeight = FontWeight.Medium),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                            decorationBox = { field ->
                                Box {
                                    if (message.isEmpty()) Text("Введи текст", color = Muted, fontSize = 26.sp)
                                    field()
                                }
                            })
                        HorizontalDivider(color = White.copy(alpha = .1f))
                        Spacer(Modifier.height(10.dp))
                        if (signal.invalid != null) {
                            Text("Нет кода для символа «${signal.invalid}»", color = Red)
                        } else {
                            val start = ((pulse?.offset ?: 0) - 8).coerceAtLeast(0)
                            val marks = buildAnnotatedString {
                                append(signal.preview.drop(start).ifEmpty { "· · ·" })
                                if (pulse?.on == true) {
                                    val index = pulse.offset - start
                                    addStyle(SpanStyle(color = Red), index, index + 1)
                                }
                            }
                            Text(marks, maxLines = 2, overflow = TextOverflow.Ellipsis, fontFamily = Mono,
                                fontSize = 17.sp, lineHeight = 22.sp, color = Muted, letterSpacing = 1.sp)
                        }
                    }
                    Column(Modifier.fillMaxWidth().background(Card, Panel).padding(horizontal = 20.dp, vertical = 12.dp)) {
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Caption("ДЛИТЕЛЬНОСТЬ ТОЧКИ")
                            Text("$dot мс", fontFamily = Mono, color = White, fontSize = 14.sp)
                        }
                        Slider(value = dot.toFloat(), onValueChange = { dot = (it / 10).roundToInt() * 10 },
                            valueRange = 80f..400f, enabled = !playing,
                            modifier = Modifier.semantics { contentDescription = "Длительность точки в миллисекундах" },
                            colors = SliderDefaults.colors(thumbColor = White, activeTrackColor = Red,
                                inactiveTrackColor = Color(0xFF39393E)))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconToggleButton(checked = loop, onCheckedChange = { loop = it }, enabled = !playing,
                        modifier = Modifier.size(62.dp).background(if (loop) White else Card, CircleShape)
                            .semantics { contentDescription = "Повторять сообщение" }) {
                        Text("↻", fontSize = 30.sp, color = if (loop) Ink else White)
                    }
                    Button(modifier = Modifier.weight(1f).heightIn(min = 62.dp), enabled = signal.pulses.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = if (playing) White else Red, contentColor = Ink),
                        onClick = {
                            focus.clearFocus()
                            if (playing) onStop() else onPlay(signal, dot, loop)
                        }) {
                        Canvas(Modifier.size(15.dp)) {
                            if (playing) drawRoundRect(Ink, cornerRadius = CornerRadius(3f))
                            else drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, center.y); lineTo(0f, size.height); close() }, Ink)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(if (playing) "Остановить" else "Передать", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (help || error != null) {
            val close = { help = false; dismiss() }
            AlertDialog(onDismissRequest = close, title = { Text(if (error == null) "Как передать сигнал" else "Нет доступа") },
                text = { Text(error ?: "Введи текст на русском или английском. Тире длится три точки. Чем короче точка, тем быстрее передача.\n\nЭкран — светится кольцо. Фонарик — вспышка камеры. Glyph — задние полосы Phone (3a) и (3a) Pro, если прошивка поддерживает Nothing SDK.\n\n↻ повторяет сообщение. При сворачивании передача остановится.") },
                confirmButton = { TextButton(onClick = close) { Text("Понятно") } })
        }
    }
}

@Composable
private fun Caption(text: String, color: Color = Muted) {
    Text(text, color = color, fontFamily = Mono, fontSize = 11.sp, letterSpacing = 1.sp)
}

@Composable
private fun Logo() {
    val rows = listOf("10001 01110 11110 01111 11111", "11011 10001 10001 10000 10000",
        "10101 10001 10001 10000 10000", "10001 10001 11110 01110 11110",
        "10001 10001 10100 00001 10000", "10001 10001 10010 00001 10000", "10001 01110 10001 11110 11111")
    Canvas(Modifier.size(136.dp, 28.dp).semantics { contentDescription = "Morse" }) {
        val d = size.height / 7
        rows.forEachIndexed { y, row -> row.forEachIndexed { x, c ->
            if (c == '1') drawCircle(White, d * .41f, Offset((x + .5f) * d, (y + .5f) * d))
        } }
        drawCircle(Red, d, Offset(d * 31.5f, d * 6f))
    }
}

@Composable
private fun Dial(signal: Signal, dot: Int, playing: Boolean, pulse: Pulse?, progress: Float) {
    val current = pulse ?: signal.pulses.firstOrNull()
    val lit = pulse?.on == true
    val level by animateFloatAsState(if (lit) 1f else 0f, animationSpec = androidx.compose.animation.core.tween(38))
    val seconds = (signal.duration * dot + 999) / 1000
    Box(Modifier.fillMaxWidth().height(224.dp).clip(Panel).background(Color(0xFF141416)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val gap = 12.dp.toPx()
            for (i in 0..(size.width / gap).toInt()) for (j in 0..(size.height / gap).toInt()) {
                val at = Offset(gap * (i + .5f), gap * (j + .5f))
                if ((at - center).getDistance() > size.minDimension * .46f) drawCircle(Color(0xFF323236), .85.dp.toPx(), at)
            }
            val r = size.minDimension * .35f
            val pos = center - Offset(r, r)
            val bounds = Size(2*r, 2*r)
            if (level > 0) drawCircle(White.copy(.12f * level), r * .91f)
            repeat(72) { i ->
                rotate(i * 5f) {
                    drawLine(if (playing && i < progress * 72) Red else Color(0xFF505054),
                        center - Offset(0f, r * 1.19f), center - Offset(0f, r * (if (i % 6 == 0) 1.10f else 1.15f)), 1.dp.toPx())
                }
            }
            fun arc(start: Float, length: Float) {
                for (w in 3 downTo 1) drawArc(White.copy(alpha = .065f * (level + .15f)), start, length, false,
                    pos, bounds, style = Stroke((10 + w*6).dp.toPx(), cap = StrokeCap.Round))
                val base = if (playing) .20f else .78f
                drawArc(White.copy(base + (1f - base) * level), start, length, false, pos, bounds,
                    style = Stroke(9.dp.toPx(), cap = StrokeCap.Round))
            }
            arc(199f, 40f); arc(-14f, 46f); arc(135f, 17f)
        }
        Row(Modifier.align(Alignment.TopStart).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).background(if (playing) Red else Muted, CircleShape))
            Spacer(Modifier.width(6.dp))
            Caption(if (playing) "TX" else "IDLE", if (playing) Red else Muted)
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(14.dp)) { Caption("%02d:%02d".format(seconds / 60, seconds % 60)) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(current?.letter?.toString() ?: "·", fontSize = 52.sp, fontWeight = FontWeight.Light, color = White)
            Row(Modifier.padding(top = 6.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                current?.code?.forEachIndexed { i, c ->
                    Box(Modifier.size(if (c == '.') 6.dp else 15.dp, 6.dp)
                        .background(if (playing && current.mark == i) Red else White, CircleShape))
                }
            }
        }
    }
}
