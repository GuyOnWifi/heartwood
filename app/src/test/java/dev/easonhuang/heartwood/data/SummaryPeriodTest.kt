package dev.easonhuang.heartwood.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SummaryPeriodTest {

    private val today = LocalDate.of(2026, 3, 18)

    @Test
    fun currentWeekIsTheLastSevenDays() {
        assertEquals(LocalDate.of(2026, 3, 12)..today, SummaryPeriod(PeriodKind.WEEK).range(today))
    }

    @Test
    fun earlierWeeksStepBackSevenDaysAtATime() {
        assertEquals(
            LocalDate.of(2026, 3, 5)..LocalDate.of(2026, 3, 11),
            SummaryPeriod(PeriodKind.WEEK, 1).range(today),
        )
        assertEquals(
            LocalDate.of(2026, 2, 26)..LocalDate.of(2026, 3, 4),
            SummaryPeriod(PeriodKind.WEEK, 2).range(today),
        )
    }

    @Test
    fun currentMonthRunsFromTheFirstToToday() {
        assertEquals(LocalDate.of(2026, 3, 1)..today, SummaryPeriod(PeriodKind.MONTH).range(today))
    }

    @Test
    fun earlierMonthsAreWholeCalendarMonths() {
        assertEquals(
            LocalDate.of(2026, 2, 1)..LocalDate.of(2026, 2, 28),
            SummaryPeriod(PeriodKind.MONTH, 1).range(today),
        )
        assertEquals(
            LocalDate.of(2025, 12, 1)..LocalDate.of(2025, 12, 31),
            SummaryPeriod(PeriodKind.MONTH, 3).range(today),
        )
    }

    @Test
    fun eachPeriodEndsTheDayBeforeTheNextOneStarts() {
        for (kind in PeriodKind.entries) {
            val current = SummaryPeriod(kind)
            assertEquals(
                current.range(today).start.minusDays(1),
                current.older().range(today).endInclusive,
            )
        }
    }

    @Test
    fun cannotStepPastTheCurrentPeriod() {
        val current = SummaryPeriod(PeriodKind.MONTH)
        assertTrue(current.isCurrent)
        assertEquals(current, current.newer())
        assertEquals(current, current.older().newer())
    }
}
