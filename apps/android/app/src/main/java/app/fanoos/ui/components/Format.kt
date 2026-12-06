package app.fanoos.ui.components

import androidx.compose.ui.graphics.Color
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** Formatting shared with the web app (apps/web/src/lib/format.ts). */
object Format {
    private val exact = NumberFormat.getIntegerInstance(Locale.getDefault())

    fun compact(value: Double): String {
        val v = abs(value)
        fun f(n: Double, suffix: String) = (if (n >= 100 || n % 1.0 < 0.05) n.roundToLong().toString() else String.format(Locale.getDefault(), "%.1f", n)) + suffix
        return when {
            v >= 1e9 -> f(value / 1e9, "B")
            v >= 1e6 -> f(value / 1e6, "M")
            v >= 1e3 -> f(value / 1e3, "K")
            else -> value.roundToLong().toString()
        }
    }

    fun views(views: Double, approx: Boolean): String {
        if (views <= 0) return ""
        val n = if (approx) compact(views) else exact.format(views.roundToLong())
        return "$n ${if (views == 1.0) "view" else "views"}"
    }

    fun duration(totalSeconds: Double): String {
        val s = totalSeconds.coerceAtLeast(0.0).toLong()
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }

    fun parse(iso: String): Instant? = runCatching { Instant.parse(iso) }.getOrNull()

    /** "3 days ago"; empty when the date is unknown. */
    fun ago(iso: String, now: Instant = Instant.now()): String {
        val then = parse(iso) ?: return ""
        val diff = Duration.between(then, now).seconds
        val future = diff < 0
        val s = abs(diff)
        val (n, unit) = when {
            s >= 31_536_000 -> s / 31_536_000 to "year"
            s >= 2_592_000 -> s / 2_592_000 to "month"
            s >= 604_800 -> s / 604_800 to "week"
            s >= 86_400 -> s / 86_400 to "day"
            s >= 3600 -> s / 3600 to "hour"
            s >= 60 -> s / 60 to "minute"
            else -> return "just now"
        }
        if (unit == "day" && n == 1L) return if (future) "tomorrow" else "yesterday"
        val label = "$n $unit${if (n == 1L) "" else "s"}"
        return if (future) "in $label" else "$label ago"
    }

    fun initials(name: String) = name.split(Regex("\\s+")).filter { w -> w.firstOrNull()?.isLetterOrDigit() == true }.take(2).joinToString("") { it.first().uppercase() }

    /** A stable tint for a name (avatars without artwork). */
    fun hue(value: String): Color {
        var hash = 0L
        for (c in value) hash = (hash * 31 + c.code) and 0xFFFFFFFFL
        return Color.hsl((hash % 360).toFloat(), 0.45f, 0.42f)
    }

    /** A CSS colour from a backend ("#ff0033", "rgb(…)"), or null. */
    fun cssColor(css: String?): Color? {
        val v = css?.trim() ?: return null
        if (v.startsWith("#")) {
            val hex = v.drop(1)
            val full = when (hex.length) {
                3 -> hex.map { "$it$it" }.joinToString("")
                6 -> hex
                8 -> hex.take(6)
                else -> return null
            }
            return full.toLongOrNull(16)?.let { Color(0xFF000000 or it) }
        }
        Regex("""rgba?\((\d+)[ ,]+(\d+)[ ,]+(\d+)""").find(v)?.let { m ->
            val (r, g, b) = m.destructured
            return Color(r.toInt(), g.toInt(), b.toInt())
        }
        return null
    }

    fun language(locale: String): String {
        if (locale.isBlank()) return "Unknown"
        val l = Locale.forLanguageTag(locale)
        val name = l.getDisplayLanguage(Locale.getDefault()).replaceFirstChar { it.uppercase() }
        val regional = mapOf("es-419" to "Latin America", "es-ES" to "Spain", "pt-BR" to "Brazil", "pt-PT" to "Portugal", "fr-CA" to "Canada", "zh-TW" to "Taiwan", "zh-HK" to "Hong Kong")
        return regional[locale]?.let { "$name ($it)" } ?: name.ifBlank { locale }
    }

    /** Description without links and hashtags, cut to a teaser. */
    fun teaser(description: String, max: Int = 160): String {
        val text = description.replace(Regex("https?://\\S+"), "").replace(Regex("(^|\\s)#\\w+"), "$1").replace(Regex("\\s+"), " ").trim()
        if (text.length <= max) return text
        val cut = text.take(max)
        return cut.take(maxOf(cut.lastIndexOf(' '), max - 20)) + "…"
    }
}
