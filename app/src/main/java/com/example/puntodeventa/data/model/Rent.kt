package com.example.puntodeventa.data.model

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the price of a rented product covers. (spec 34, Req 3.1) */
enum class RentPer(val one: String, val many: String) {
    HOUR("hora", "horas"),
    DAY("día", "días"),
    WEEK("semana", "semanas"),
    MONTH("mes", "meses");

    /** "3 días" */
    fun text(times: Int): String = "$times ${if (times == 1) one else many}"

    /** When something taken at [from] has to be back; a day ends at the same time of the next one. */
    fun until(from: Long, times: Int, zone: ZoneId = ZoneId.systemDefault()): Long {
        val start: ZonedDateTime = Instant.ofEpochMilli(from).atZone(zone)
        return when (this) {
            HOUR -> start.plusHours(times.toLong())
            DAY -> start.plusDays(times.toLong())
            WEEK -> start.plusWeeks(times.toLong())
            MONTH -> start.plusMonths(times.toLong())
        }.toInstant().toEpochMilli()
    }

    companion object {
        fun of(name: String?): RentPer? = entries.firstOrNull { it.name == name }
    }
}

const val MAX_RENT_TIMES = 999

private val SHORT_DATE = DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.US)

/** "26/12 17:39" */
fun shortDate(time: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(time).atZone(zone).format(SHORT_DATE)

/** "2 días", "5 horas": how long until, or since, a rental was due. */
fun timeBetween(a: Long, b: Long): String {
    val minutes = kotlin.math.abs(a - b) / 60_000
    fun said(count: Long, one: String, many: String) = "$count ${if (count == 1L) one else many}"
    return when {
        minutes < 60 -> said(minutes, "minuto", "minutos")
        minutes < 24 * 60 -> said(minutes / 60, "hora", "horas")
        else -> said(minutes / (24 * 60), "día", "días")
    }
}
