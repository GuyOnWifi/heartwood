package dev.easonhuang.heartwood.data

/** One Summary card: a goal-capable metric over [period], compared with the period before it. */
data class PeriodStat(
    val metric: Metric,
    val period: SummaryPeriod,
    val perDay: List<SeriesPoint>,   // every day of the period, oldest → newest
    val average: Float,
    val previousAverage: Float,
    val goal: Float,
    val system: UnitSystem = UnitSystem.METRIC,  // perDay, averages and goal are all in this
) {
    /** 0f..1f progress of the period's daily average toward the goal. */
    val progress: Float get() = if (goal > 0f) (average / goal).coerceIn(0f, 1f) else 0f

    /** Change from the previous period as a percentage, or null when that period has no data. */
    val deltaPercent: Float? get() =
        if (previousAverage > 0f) (average - previousAverage) / previousAverage * 100f else null
}
