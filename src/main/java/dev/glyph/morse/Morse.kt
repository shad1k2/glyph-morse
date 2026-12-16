package dev.glyph.morse

private val codes = buildMap<Char, String> {
    fun row(chars: String, marks: String) {
        val values = marks.split(' ')
        require(chars.length == values.size)
        putAll(chars.toList().zip(values))
    }
    row("ABCDEFGHIJKLMNOPQRSTUVWXYZ", ".- -... -.-. -.. . ..-. --. .... .. .--- -.- .-.. -- -. --- .--. --.- .-. ... - ..- ...- .-- -..- -.-- --..")
    row("АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ", ".- -... .-- --. -.. . . ...- --.. .. .--- -.- .-.. -- -. --- .--. .-. ... - ..- ..-. .... -.-. ---. ---- --.- --.-- -.-- -..- ..-.. ..-- .-.-")
    row("0123456789", "----- .---- ..--- ...-- ....- ..... -.... --... ---.. ----.")
    row(".,?!-/@:()", ".-.-.- --..-- ..--.. -.-.-- -....- -..-. .--.-. ---... -.--. -.--.-")
}

data class Pulse(val units: Int, val letter: Char, val mark: Int, val offset: Int) {
    val on get() = mark >= 0
    val code get() = codes.getValue(letter)
}

data class Signal(val preview: String, val pulses: List<Pulse>, val invalid: Char? = null) {
    val duration = pulses.sumOf { it.units }
}

fun encode(message: String): Signal {
    val preview = StringBuilder()
    val pulses = mutableListOf<Pulse>()
    var wordBreak = false
    for (char in message.trim()) {
        if (char.isWhitespace()) {
            wordBreak = true
            continue
        }
        val letter = char.uppercaseChar()
        val code = codes[letter] ?: return Signal("", emptyList(), char)
        if (pulses.isNotEmpty()) {
            val previous = pulses.last()
            pulses.add(previous.copy(units = if (wordBreak) 7 else 3, mark = -1))
            preview.append(if (wordBreak) " / " else "  ")
        }
        wordBreak = false
        code.forEachIndexed { i, symbol ->
            if (i != 0) pulses.add(Pulse(1, letter, -1, preview.lastIndex))
            pulses.add(Pulse(if (symbol == '.') 1 else 3, letter, i, preview.length))
            preview.append(if (symbol == '.') '•' else '━')
        }
    }
    return Signal(preview.toString(), pulses)
}
