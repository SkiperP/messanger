package ru.pishi.app

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ru = Locale("ru")
private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", ru)
private val dayFmt = DateTimeFormatter.ofPattern("d MMMM", ru)
private val weekdayFmt = DateTimeFormatter.ofPattern("EEEE", ru)

fun initialsOf(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase(ru)
        parts.isNotEmpty() -> parts[0].take(2).uppercase(ru)
        else -> "·"
    }
}

fun formatPhoneDisplay(phone: String): String {
    val digits = phone.filter { it.isDigit() }
    val local = when {
        digits.startsWith("7") && digits.length == 11 -> digits.drop(1)
        digits.length == 10 -> digits
        else -> return phone
    }
    return "+7 ${local.substring(0, 3)} ${local.substring(3, 6)}-${local.substring(6, 8)}-${local.substring(8, 10)}"
}

fun parseInstant(iso: String?): Instant? {
    if (iso.isNullOrBlank()) return null
    return runCatching { Instant.parse(iso) }.getOrNull()
        ?: runCatching { Instant.parse(iso.replace(" ", "T") + "Z") }.getOrNull()
}

fun formatClock(iso: String?): String {
    val instant = parseInstant(iso) ?: return ""
    return timeFmt.format(instant.atZone(ZoneId.systemDefault()))
}

fun formatChatStamp(iso: String?): String {
    val instant = parseInstant(iso) ?: return ""
    val zone = ZoneId.systemDefault()
    val date = instant.atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (date) {
        today -> timeFmt.format(instant.atZone(zone))
        today.minusDays(1) -> "Вчера"
        else -> if (date.isAfter(today.minusDays(6))) weekdayFmt.format(date).replaceFirstChar { it.titlecase(ru) }
        else dayFmt.format(date)
    }
}

fun formatDayChip(iso: String?): String {
    val instant = parseInstant(iso) ?: return ""
    val zone = ZoneId.systemDefault()
    val date = instant.atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    val day = when (date) {
        today -> "СЕГОДНЯ"
        today.minusDays(1) -> "ВЧЕРА"
        else -> weekdayFmt.format(date).uppercase(ru)
    }
    return "$day, ${dayFmt.format(date).uppercase(ru)}"
}

fun chatsCountLabel(count: Int): String {
    val n = count % 100
    val word = when {
        n in 11..14 -> "разговоров"
        count % 10 == 1 -> "разговор"
        count % 10 in 2..4 -> "разговора"
        else -> "разговоров"
    }
    return "$count $word"
}
