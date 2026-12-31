package com.looi.app.alarm

import com.looi.app.model.Reminder
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class ParsedReminder(val title: String, val triggerAtMillis: Long, val repeatDaily: Boolean = false)

object ReminderParser {

    private fun norm(s: String): String = Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").replace(Regex("\\s+"), " ").trim()

    private fun hourMinute(h: Int, m: Int): Pair<Int, Int>? =
        if (h in 0..23 && m in 0..59) h to m else null

    private fun extractTime(text: String): Triple<Int, Int, Boolean>? {
        val t = norm(text)
        Regex("""(?:as\s+|a\s+|,|\b)(\d{1,2})(?::(\d{2})|h(\d{2})?|\s*horas?(?:\s+e\s+(\d{1,2})\s*min)?)\b""")
            .find(t)?.let { m ->
                val h = m.groupValues[1].toIntOrNull() ?: return null
                val min = m.groupValues[2].ifBlank { m.groupValues[3].ifBlank { m.groupValues[4] } }.toIntOrNull() ?: 0
                val couldBeMinutes = h in 0..23 && min in 0..59
                if (couldBeMinutes) return Triple(h, min, true)
            }
        Regex("""\b(\d{1,2}):(\d{2})\b""").find(t)?.let { m ->
            val h = m.groupValues[1].toIntOrNull() ?: return null
            val min = m.groupValues[2].toIntOrNull() ?: return null
            if (hourMinute(h, min) != null) return Triple(h, min, true)
        }
        return null
    }

    fun parseWhen(input: String, nowMillis: Long = System.currentTimeMillis(), zone: TimeZone = TimeZone.getDefault()): Long? {
        val t = norm(input)
        if (t.isBlank()) return null
        val now = Calendar.getInstance(zone).apply { timeInMillis = nowMillis }

        Regex("""daqui a (\d{1,3})\s*(minuto|min|hora|h)\b""").find(t)?.let { m ->
            val n = m.groupValues[1].toLongOrNull() ?: return null
            val ms = if (m.groupValues[2].startsWith("h")) n * 3_600_000L else n * 60_000L
            return nowMillis + ms
        }

        val dm = Regex("""\b(\d{1,2})[/-](\d{1,2})(?:[/-](\d{2,4}))?\b""").find(t)
        val time = extractTime(t)
        if (dm != null) {
            val day = dm.groupValues[1].toIntOrNull() ?: return null
            val month = dm.groupValues[2].toIntOrNull()?.minus(1) ?: return null
            if (day !in 1..31 || month !in 0..11) return null
            var year = dm.groupValues[3].toIntOrNull() ?: now.get(Calendar.YEAR)
            if (year in 0..99) year += 2000
            val c = Calendar.getInstance(zone).apply {
                timeInMillis = nowMillis
                set(Calendar.YEAR, year); set(Calendar.MONTH, month); set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, time?.first ?: 9); set(Calendar.MINUTE, time?.second ?: 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            if (c.get(Calendar.YEAR) != year || c.get(Calendar.MONTH) != month || c.get(Calendar.DAY_OF_MONTH) != day) return null
            if (dm.groupValues[3].isBlank() && c.timeInMillis < nowMillis - 60_000L) {
                c.add(Calendar.YEAR, 1)
                if (c.get(Calendar.MONTH) != month || c.get(Calendar.DAY_OF_MONTH) != day) return null
            }
            return c.timeInMillis
        }

        val (h, min) = time?.let { it.first to it.second } ?: return null
        val c = Calendar.getInstance(zone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, min); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        return when {
            t.contains("amanha") -> { c.add(Calendar.DAY_OF_YEAR, 1); c.timeInMillis }
            t.contains("hoje") -> { if (c.timeInMillis <= nowMillis) c.add(Calendar.DAY_OF_YEAR, 1); c.timeInMillis }
            c.timeInMillis <= nowMillis -> { c.add(Calendar.DAY_OF_YEAR, 1); c.timeInMillis }
            else -> c.timeInMillis
        }
    }

    fun parseNatural(input: String, nowMillis: Long = System.currentTimeMillis()): ParsedReminder? {
        val original = input.trim()
        val t = norm(original)
        val hasReminderWord = Regex("""\b(lembra|lembre|lembrar|avisa|avise|despertador|alarme|me acorda|me acorde)\b""").containsMatchIn(t)
        val whenAt = parseWhen(t, nowMillis) ?: return null
        if (!hasReminderWord && !Regex("""\b(amanha|hoje|daqui a|as \d|\d{1,2}:\d{2}|\d{1,2}h)\b""").containsMatchIn(t)) return null
        if (!hasReminderWord) return null
        var title = original
            .replace(Regex("(?i)^(ei\\s+)?(looi[,!\\s]+)?(me\\s+)?(lembra\\s+(de\\s+)?|lembre\\s+(de\\s+)?|lembrar\\s+(de\\s+)?|avisa\\s+(me\\s+)?(de\\s+)?|avise\\s+(me\\s+)?(de\\s+)?)"), "")
            .replace(Regex("(?i)\\b(amanh[aã]|hoje|daqui\\s+a\\s+\\d{1,3}\\s*(minutos?|min|horas?|h))\\b"), "")
            .replace(Regex("(?i)\\b(às|as|a)\\s+\\d{1,2}(:\\d{2}|h\\d{0,2}|\\s*horas?(\\s+e\\s+\\d{1,2}\\s*min)?)?"), "")
            .replace(Regex("(?i)\\b\\d{1,2}[:/]\\d{1,2}([:/]\\d{2,4})?\\b"), "")
            .replace(Regex("(?i)\\b(horas?|minutos?)\\b"), "")
            .replace(Regex("\\s+"), " ").trim(' ', ',', '.', '-', ':')
        if (title.length < 2) title = original.take(120)
        return ParsedReminder(title.take(140), whenAt)
    }

    fun nextDailyOccurrence(
        triggerAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault()
    ): Long {
        if (triggerAtMillis > nowMillis) return triggerAtMillis
        val c = Calendar.getInstance(zone).apply { timeInMillis = triggerAtMillis }
        val estimatedDays = ((nowMillis - triggerAtMillis) / 86_400_000L)
            .coerceIn(0L, 1_000_000L)
            .toInt()
        if (estimatedDays > 0) c.add(Calendar.DAY_OF_YEAR, estimatedDays)
        var guard = 0
        while (c.timeInMillis <= nowMillis && guard++ < 400) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    fun formatDate(millis: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        return String.format(Locale("pt", "BR"), "%02d/%02d %02d:%02d", c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
    }

    fun nextTrigger(reminder: Reminder, now: Long = System.currentTimeMillis(), zone: TimeZone = TimeZone.getDefault()): Long? =
        if (reminder.completed) null else if (reminder.repeatDaily) nextDailyOccurrence(reminder.triggerAtMillis, now, zone) else reminder.triggerAtMillis.takeIf { it > now }
}
