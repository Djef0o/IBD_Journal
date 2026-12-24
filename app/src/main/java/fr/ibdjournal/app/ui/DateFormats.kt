package fr.ibdjournal.app.ui

import android.text.format.DateFormat
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.onDay
import kotlinx.datetime.toJavaDayOfWeek
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaMonth
import kotlinx.datetime.yearMonth

/**
 * Date formatting in the app's language (default Locale, which the language
 * chosen in the settings updates). The order of elements follows the conventions
 * of each language: "samedi 14 novembre" / "Saturday, November 14".
 * Notifications pass their own locale: without an open screen, the default one can
 * still be the phone's.
 *
 * The app's dates are kotlinx-datetime (shared module); only rendering goes through
 * java.time, which carries Android's localized formats.
 */
object DateFormats {

    private class Formatters(val locale: Locale) {
        val monthYear = skeleton("MMMMyyyy", FormatStyle.LONG)
        val dayMonth = skeleton("dMMMM", FormatStyle.LONG)
        val dayMonthYear = skeleton("dMMMMyyyy", FormatStyle.LONG)
        val dayMonthYearShort = skeleton("dMMMyyyy", FormatStyle.MEDIUM)
        val fullDate = skeleton("EEEEdMMMMyyyy", FormatStyle.FULL)
        val weekdayDayMonth = skeleton("EEEEdMMMM", FormatStyle.FULL)
        // Short localized time: 24 h in French, "8:00 PM" in US English…
        val time: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
        val weekdaysNarrow: List<String> =
            DayOfWeek.entries.map { it.toJavaDayOfWeek().getDisplayName(TextStyle.NARROW, locale) }

        /** ICU pattern adapted to the language; falls back to the standard localized format. */
        private fun skeleton(skeleton: String, fallback: FormatStyle): DateTimeFormatter =
            runCatching {
                DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
            }.getOrElse { DateTimeFormatter.ofLocalizedDate(fallback).withLocale(locale) }
    }

    @Volatile
    private var cached: Formatters? = null

    private val formatters: Formatters get() = formatters(Locale.getDefault())

    private fun formatters(locale: Locale): Formatters =
        cached?.takeIf { it.locale == locale } ?: Formatters(locale).also { cached = it }

    private fun LocalDate.format(formatter: DateTimeFormatter): String = toJavaLocalDate().format(formatter)

    /** Day initials, Monday first: "L M M J V S D". */
    val weekdaysNarrow: List<String> get() = formatters.weekdaysNarrow

    fun weekdayNarrow(day: DayOfWeek): String = formatters.weekdaysNarrow[day.ordinal]

    fun monthYear(month: YearMonth): String = capitalize(month(month))

    fun dayMonth(date: LocalDate): String = capitalize(dayMonthInline(date))

    /** Same date within a sentence, without added capital. */
    fun dayMonthInline(date: LocalDate): String = date.format(formatters.dayMonth)

    fun fullDate(date: LocalDate): String = capitalize(date.format(formatters.fullDate))

    fun weekdayDayMonth(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        capitalize(weekdayDayMonthInline(date, locale), locale)

    /** Same date within a sentence, without added capital: "lundi 30 novembre". */
    fun weekdayDayMonthInline(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        date.format(formatters(locale).weekdayDayMonth)

    /** "12 mars 1985" / "March 12, 1985". */
    fun dayMonthYear(date: LocalDate, locale: Locale = Locale.getDefault()): String =
        date.format(formatters(locale).dayMonthYear)

    /** Same date with an abbreviated month, for narrow columns: "12 nov. 2026" / "Nov 12, 2026". */
    fun dayMonthYearShort(date: LocalDate): String = date.format(formatters.dayMonthYearShort)

    /** Abbreviated month: "nov." / "Nov". */
    fun monthShort(date: LocalDate): String =
        date.month.toJavaMonth().getDisplayName(TextStyle.SHORT, formatters.locale)

    /** "Novembre 2026", "Octobre – novembre 2026" or "Décembre 2025 – janvier 2026". */
    fun monthRange(from: LocalDate, to: LocalDate): String {
        val start = from.yearMonth
        val end = to.yearMonth
        return when {
            start == end -> monthYear(end)
            start.year == end.year -> capitalize(
                from.month.toJavaMonth().getDisplayName(TextStyle.FULL_STANDALONE, formatters.locale)
            ) + " – " + month(end)
            else -> monthYear(start) + " – " + month(end)
        }
    }

    /** Month and year without initial capital, for the end of a range. */
    private fun month(month: YearMonth): String = month.onDay(1).format(formatters.monthYear)

    fun time(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(formatters.time)

    fun time(hour: Int, minute: Int, locale: Locale = Locale.getDefault()): String =
        LocalTime.of(hour, minute).format(formatters(locale).time)

    fun capitalize(text: String, locale: Locale = Locale.getDefault()): String =
        text.replaceFirstChar { it.titlecase(locale) }
}
