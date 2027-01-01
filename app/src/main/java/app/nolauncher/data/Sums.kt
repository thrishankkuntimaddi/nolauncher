package app.nolauncher.data

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.abs
import kotlin.math.pow

/** Works out sums typed into search, like "12*8" or "15% * 240". Null when it isn't one. */
fun sum(text: String): String? {
    val s = text.filterNot { it.isWhitespace() || it == ',' }.removeSuffix("=")
        .replace('×', '*').replace('x', '*').replace('X', '*').replace('÷', '/').replace('−', '-')
    // A lone number, or a name with a digit in it, is not a question.
    if (s.length > 100 || s.none { it.isDigit() } || s.drop(1).none { it in "+-*/^%" }) return null
    val value = runCatching { SumParser(s).parse() }.getOrNull()?.takeIf { it.isFinite() } ?: return null
    if (abs(value) >= 1e15) return null
    val rounded = BigDecimal(value).round(MathContext(12))
    return if (rounded.signum() == 0) "0" else rounded.stripTrailingZeros().toPlainString()
}

private class SumParser(private val s: String) {
    private var i = 0

    fun parse(): Double = plus().also { require(i == s.length) }

    private fun eat(c: Char): Boolean = (i < s.length && s[i] == c).also { if (it) i++ }

    private fun plus(): Double {
        var v = times()
        while (true) v = if (eat('+')) v + times() else if (eat('-')) v - times() else return v
    }

    private fun times(): Double {
        var v = sign()
        while (true) v = if (eat('*')) v * sign() else if (eat('/')) v / sign() else return v
    }

    private fun sign(): Double = if (eat('-')) -sign() else power()

    private fun power(): Double {
        var v = number()
        while (eat('%')) v /= 100
        return if (eat('^')) v.pow(sign()) else v
    }

    private fun number(): Double {
        if (eat('(')) return plus().also { require(eat(')')) }
        val from = i
        while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
        return s.substring(from, i).toDouble()
    }
}
