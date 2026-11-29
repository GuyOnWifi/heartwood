package dev.easonhuang.heartwood.ui.summary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.easonhuang.heartwood.data.GoalCatalog
import dev.easonhuang.heartwood.data.GoalsRepository
import dev.easonhuang.heartwood.data.HealthConnectManager
import dev.easonhuang.heartwood.data.Metric
import dev.easonhuang.heartwood.data.PeriodKind
import dev.easonhuang.heartwood.data.PeriodStat
import dev.easonhuang.heartwood.data.SeriesPoint
import dev.easonhuang.heartwood.data.SummaryPeriod
import dev.easonhuang.heartwood.data.UnitPreferences
import dev.easonhuang.heartwood.data.UnitSystem
import dev.easonhuang.heartwood.data.fromBase
import dev.easonhuang.heartwood.data.toBase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

data class SummaryState(
    val period: SummaryPeriod = SummaryPeriod(),
    val range: ClosedRange<LocalDate> = SummaryPeriod().range(LocalDate.now()),
    val loading: Boolean = true,
    val anyGranted: Boolean = true,
    val stats: List<PeriodStat> = emptyList(),
)

/** What one load read: per metric, the days of [period] and of the period before it, in [system]. */
private data class LoadedPeriod(
    val period: SummaryPeriod,
    val range: ClosedRange<LocalDate>,
    val system: UnitSystem,
    val anyGranted: Boolean,
    val current: Map<Metric, List<SeriesPoint>>,
    val previous: Map<Metric, List<SeriesPoint>>,
)

class SummaryViewModel(
    private val manager: HealthConnectManager,
    private val goalsRepo: GoalsRepository,
    private val units: UnitPreferences,
) : ViewModel() {

    private val period = MutableStateFlow(SummaryPeriod())

    // Null until the selected period's first load completes.
    private val loaded = MutableStateFlow<LoadedPeriod?>(null)

    val state = combine(period, loaded, goalsRepo.goals) { selected, data, goals ->
        // Until the selected period has loaded, keep showing the last one so the cards don't blink.
        val stale = data == null || data.period != selected
        if (data == null) {
            return@combine SummaryState(period = selected, range = selected.range(LocalDate.now()))
        }
        val stats = GoalCatalog.metrics.mapNotNull { metric ->
            val days = data.current[metric]
            if (days.isNullOrEmpty()) return@mapNotNull null
            val before = data.previous[metric].orEmpty()
            // Goals are stored metric; show them in the same units as the series.
            val goal = goals[metric] ?: GoalCatalog.defaults.getValue(metric)
            PeriodStat(
                metric = metric,
                period = data.period,
                perDay = days,
                average = days.map { it.value }.average().toFloat(),
                previousAverage = if (before.isEmpty()) 0f else before.map { it.value }.average().toFloat(),
                goal = metric.fromBase(goal, data.system),
                system = data.system,
            )
        }
        SummaryState(
            period = selected,
            range = if (stale) selected.range(LocalDate.now()) else data.range,
            loading = stale,
            anyGranted = data.anyGranted,
            stats = stats,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SummaryState())

    // Reloads whenever the unit system or the selected period changes, dropping stale reads.
    init {
        viewModelScope.launch {
            combine(units.system, period) { system, p -> system to p }
                .collectLatest { (system, p) -> load(system, p) }
        }
    }

    /** Switches between weeks and months, back at the current one. */
    fun selectKind(kind: PeriodKind) {
        if (kind != period.value.kind) period.value = SummaryPeriod(kind)
    }

    fun older() { period.value = period.value.older() }

    fun newer() { period.value = period.value.newer() }

    private suspend fun load(system: UnitSystem, selected: SummaryPeriod) {
        val today = LocalDate.now()
        val range = selected.range(today)
        val before = selected.older().range(today)
        val granted = runCatching { manager.grantedPermissions() }.getOrDefault(emptySet())
        val metrics = GoalCatalog.metrics.filter { manager.permissionFor(it) in granted }
        // One read per metric spans both periods; they're back to back, so split it by date.
        val zone = ZoneId.systemDefault()
        val current = mutableMapOf<Metric, List<SeriesPoint>>()
        val previous = mutableMapOf<Metric, List<SeriesPoint>>()
        for (metric in metrics) {
            val points = runCatching { manager.readDailySeries(metric, before.start, range.endInclusive, system) }
                .getOrDefault(emptyList())
            val (now, then) = points.partition { it.time.atZone(zone).toLocalDate() >= range.start }
            current[metric] = if (selected.kind == PeriodKind.MONTH) now.map(::monthLabel) else now
            previous[metric] = then
        }
        // Belt and braces next to collectLatest: never publish a read for a period no longer selected.
        if (selected == period.value) {
            loaded.value = LoadedPeriod(selected, range, system, metrics.isNotEmpty(), current, previous)
        }
    }

    /** A month's bars are too narrow for weekday names, so only every 7th day gets its date. */
    private fun monthLabel(point: SeriesPoint): SeriesPoint {
        val day = point.time.atZone(ZoneId.systemDefault()).dayOfMonth
        return point.copy(label = if ((day - 1) % 7 == 0) "%d".format(day) else "")
    }

    /** [value] is in [system]'s unit, as typed into the goal dialog. */
    fun setGoal(metric: Metric, value: Float, system: UnitSystem) {
        viewModelScope.launch { goalsRepo.setGoal(metric, metric.toBase(value, system)) }
    }

    companion object {
        fun factory(manager: HealthConnectManager, goalsRepo: GoalsRepository, units: UnitPreferences) =
            viewModelFactory { initializer { SummaryViewModel(manager, goalsRepo, units) } }
    }
}
