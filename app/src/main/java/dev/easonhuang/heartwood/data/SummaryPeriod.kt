package dev.easonhuang.heartwood.data

import java.time.LocalDate
import java.time.YearMonth

enum class PeriodKind { WEEK, MONTH }

/**
 * A window the Summary shows: the current [kind] of period, stepped back [offset] times.
 *
 * A week is 7 rolling days, so the current one is the last 7 days ending today (not a calendar
 * week) and each step back moves 7 days. A month is a calendar month; the current one runs to today.
 */
data class SummaryPeriod(val kind: PeriodKind = PeriodKind.WEEK, val offset: Int = 0) {
    init { require(offset >= 0) { "offset must not be negative: $offset" } }

    val isCurrent: Boolean get() = offset == 0

    /** The period just before this one, which the change chip compares against. */
    fun older(): SummaryPeriod = copy(offset = offset + 1)

    /** The period just after this one; the current period has nothing newer. */
    fun newer(): SummaryPeriod = copy(offset = (offset - 1).coerceAtLeast(0))

    /** The days this period covers, given [today]. */
    fun range(today: LocalDate): ClosedRange<LocalDate> = when (kind) {
        PeriodKind.WEEK -> {
            val end = today.minusWeeks(offset.toLong())
            end.minusDays(6)..end
        }
        PeriodKind.MONTH -> {
            val month = YearMonth.from(today).minusMonths(offset.toLong())
            month.atDay(1)..(if (isCurrent) today else month.atEndOfMonth())
        }
    }
}
