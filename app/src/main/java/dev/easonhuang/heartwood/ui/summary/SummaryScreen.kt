package dev.easonhuang.heartwood.ui.summary

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.background
import dev.easonhuang.heartwood.R
import dev.easonhuang.heartwood.data.GoalsRepository
import dev.easonhuang.heartwood.data.HealthConnectManager
import dev.easonhuang.heartwood.data.PeriodKind
import dev.easonhuang.heartwood.data.PeriodStat
import dev.easonhuang.heartwood.data.SummaryPeriod
import dev.easonhuang.heartwood.data.UnitPreferences
import dev.easonhuang.heartwood.data.formatValue
import dev.easonhuang.heartwood.data.title
import dev.easonhuang.heartwood.data.unit
import dev.easonhuang.heartwood.ui.components.BarChart
import dev.easonhuang.heartwood.ui.components.GoalRing
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(
    manager: HealthConnectManager,
    goalsRepo: GoalsRepository,
    units: UnitPreferences,
    bottomInset: androidx.compose.ui.unit.Dp,
) {
    val vm: SummaryViewModel = viewModel(factory = SummaryViewModel.factory(manager, goalsRepo, units))
    val state by vm.state.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    var editing by remember { mutableStateOf<PeriodStat?>(null) }

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.nav_summary)) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = inner.calculateTopPadding(),
                bottom = bottomInset + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                PeriodPicker(
                    state,
                    onKind = vm::selectKind,
                    onOlder = vm::older,
                    onNewer = vm::newer,
                )
            }
            item {
                Text(
                    stringResource(R.string.summary_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
            if (!state.loading && state.stats.isEmpty()) {
                item { EmptyState(state.anyGranted) }
            }
            items(state.stats, key = { it.metric.key }) { stat ->
                PeriodCard(stat, onEdit = { editing = stat })
            }
        }
    }

    editing?.let { stat ->
        GoalEditDialog(
            stat = stat,
            onDismiss = { editing = null },
            onSave = { value -> vm.setGoal(stat.metric, value, stat.system); editing = null },
        )
    }
}

@Composable
private fun PeriodCard(stat: PeriodStat, onEdit: () -> Unit) {
    val accent = stat.metric.accent
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val percent: @Composable () -> Unit = {
                    Text(
                        "${(stat.progress * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                // A ring per day fits a week; a month's 28-31 would be too thin, so it gets one ring.
                if (stat.period.kind == PeriodKind.WEEK) {
                    DayRings(stat, percent)
                } else {
                    GoalRing(stat.progress, accent, diameter = 112.dp, stroke = 10.dp, content = percent)
                }
                Spacer(Modifier.size(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(stat.metric.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(
                            R.string.summary_progress,
                            stat.metric.formatValue(stat.average, stat.system),
                            stat.metric.formatValue(stat.goal, stat.system),
                            stat.metric.unit(stat.system),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    DeltaChip(stat)
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.summary_edit_goal), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(16.dp))
            val days = stat.perDay.size
            val daysMet = stat.perDay.count { it.value >= stat.goal }
            val periodName = periodName(stat.period, stat.range())
            val chartDescription = if (stat.goal > 0f) {
                pluralStringResource(R.plurals.summary_period_chart_goal_met, days, stat.metric.title, periodName, daysMet, days)
            } else {
                pluralStringResource(R.plurals.summary_period_chart_description, days, stat.metric.title, periodName, days)
            }
            // Tapping a bar shows that day's exact value and how it compares with the goal.
            var selected by rememberSaveable(stat.metric, stat.period) { mutableStateOf<Int?>(null) }
            val dayFormat = remember { dayFormatter() }
            val dayTexts = stat.perDay.map { p ->
                stringResource(R.string.summary_bar_value, dayFormat.format(p.time.atZone(ZoneId.systemDefault())),
                    stringResource(R.string.value_with_unit, stat.metric.formatValue(p.value, stat.system), stat.metric.unit(stat.system))) to
                    goalText(stat, p.value)
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .semantics { contentDescription = chartDescription },
            ) {
                BarChart(
                    stat.perDay, accent, Modifier.fillMaxSize(), goal = stat.goal,
                    selected = selected,
                    onSelect = { selected = it },
                    barDescription = { i -> dayTexts[i].toList().filterNotNull().joinToString(", ") },
                )
            }
            selected?.takeIf { it in dayTexts.indices }?.let { i ->
                val (value, goal) = dayTexts[i]
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        value,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    if (goal != null) {
                        val met = stat.perDay[i].value >= stat.goal
                        Text(
                            goal,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (met) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Each of the last 7 days as a goal ring, nested oldest outermost so today is the innermost ring.
 * [content] sits in the middle.
 */
@Composable
private fun DayRings(stat: PeriodStat, content: @Composable () -> Unit) {
    Box(contentAlignment = Alignment.Center) {
        stat.perDay.forEachIndexed { i, day ->
            GoalRing(
                progress = if (stat.goal > 0f) day.value / stat.goal else 0f,
                color = stat.metric.accent,
                diameter = (112 - 12 * i).dp,
                stroke = 5.dp,
            )
        }
        content()
    }
}

/** "Goal met" or how far a day fell short, or null when no goal is set. */
@Composable
private fun goalText(stat: PeriodStat, value: Float): String? = when {
    stat.goal <= 0f -> null
    value >= stat.goal -> stringResource(R.string.summary_bar_goal_met)
    else -> stringResource(
        R.string.summary_bar_below_goal,
        stringResource(R.string.value_with_unit, stat.metric.formatValue(stat.goal - value, stat.system), stat.metric.unit(stat.system)),
    )
}

/** Weekday + date in the locale's own order, e.g. "Wed, Oct 14". */
private fun dayFormatter(): DateTimeFormatter {
    val locale = Locale.getDefault()
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), locale)
}

@Composable
private fun DeltaChip(stat: PeriodStat) {
    val delta = stat.deltaPercent
    val week = stat.period.kind == PeriodKind.WEEK
    val (icon, tint, label) = when {
        delta == null -> Triple(Icons.AutoMirrored.Rounded.TrendingFlat, MaterialTheme.colorScheme.onSurfaceVariant, stringResource(if (week) R.string.trend_new_week else R.string.trend_new_month))
        delta >= 1f -> Triple(Icons.AutoMirrored.Rounded.TrendingUp, stat.metric.accent, stringResource(if (week) R.string.trend_up_week else R.string.trend_up_month, delta.roundToInt()))
        delta <= -1f -> Triple(Icons.AutoMirrored.Rounded.TrendingDown, MaterialTheme.colorScheme.error, stringResource(if (week) R.string.trend_down_week else R.string.trend_down_month, delta.roundToInt()))
        else -> Triple(Icons.AutoMirrored.Rounded.TrendingFlat, MaterialTheme.colorScheme.onSurfaceVariant, stringResource(if (week) R.string.trend_steady_week else R.string.trend_steady_month))
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.size(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@Composable
private fun EmptyState(anyGranted: Boolean) {
    Column(
        Modifier.fillMaxWidth().padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(if (anyGranted) R.string.summary_empty_period_title else R.string.summary_empty_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(if (anyGranted) R.string.summary_empty_period_body else R.string.summary_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/** Week / Month toggle, then arrows either side of the period being shown. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodPicker(
    state: SummaryState,
    onKind: (PeriodKind) -> Unit,
    onOlder: () -> Unit,
    onNewer: () -> Unit,
) {
    val period = state.period
    val week = period.kind == PeriodKind.WEEK
    val absolute = periodName(period, state.range)
    // "This week" / "Last week" read better than dates for the two most recent periods.
    val relative = when {
        period.offset == 0 -> stringResource(if (week) R.string.summary_this_week else R.string.summary_this_month)
        period.offset == 1 -> stringResource(if (week) R.string.summary_last_week else R.string.summary_last_month)
        else -> null
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            PeriodKind.entries.forEachIndexed { i, kind ->
                SegmentedButton(
                    selected = period.kind == kind,
                    onClick = { onKind(kind) },
                    shape = SegmentedButtonDefaults.itemShape(i, PeriodKind.entries.size),
                ) {
                    Text(stringResource(if (kind == PeriodKind.WEEK) R.string.summary_period_week else R.string.summary_period_month))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onOlder) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = stringResource(if (week) R.string.summary_previous_week else R.string.summary_previous_month),
                )
            }
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(relative ?: absolute, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (relative != null) {
                    Text(absolute, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = onNewer, enabled = !period.isCurrent) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = stringResource(if (week) R.string.summary_next_week else R.string.summary_next_month),
                )
            }
        }
        // Keeps its height either way so the cards don't jump when a load starts or ends.
        Box(Modifier.fillMaxWidth().height(4.dp)) {
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxSize())
        }
    }
}

/** A week as its dates ("Nov 22 – 28"), a month as its name ("November 2026"). */
@Composable
private fun periodName(period: SummaryPeriod, range: ClosedRange<LocalDate>): String {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val start = range.start.atStartOfDay(zone).toInstant().toEpochMilli()
    return if (period.kind == PeriodKind.MONTH) {
        DateUtils.formatDateTime(
            context, start,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_MONTH_DAY or DateUtils.FORMAT_SHOW_YEAR,
        )
    } else {
        // Midday, not midnight: formatDateRange treats an end at midnight as the day before.
        val end = range.endInclusive.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val thisYear = range.start.year == LocalDate.now().year && range.endInclusive.year == range.start.year
        val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or
            (if (thisYear) 0 else DateUtils.FORMAT_SHOW_YEAR)
        DateUtils.formatDateRange(context, start, end, flags)
    }
}

/** The days a stat's bars cover, for describing its chart. */
private fun PeriodStat.range(): ClosedRange<LocalDate> {
    val zone = ZoneId.systemDefault()
    return perDay.first().time.atZone(zone).toLocalDate()..perDay.last().time.atZone(zone).toLocalDate()
}
