package com.percin.ultimategym.ui.screens

import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.percin.ultimategym.data.ExerciseWeightSeries
import com.percin.ultimategym.data.StatsData
import com.percin.ultimategym.data.StatsRepository
import com.percin.ultimategym.data.WeeklyWorkoutPoint
import androidx.compose.ui.graphics.Color
import com.percin.ultimategym.i18n.LocalStrings
import com.percin.ultimategym.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.datetime.*
import kotlin.math.roundToInt
import com.percin.ultimategym.util.todayDate

@Composable
fun StatsScreen(statsRepository: StatsRepository?) {
    val colors  = appColors()
    var stats   by remember { mutableStateOf<StatsData?>(null) }
    var loading by remember { mutableStateOf(true) }
    val s = LocalStrings.current

    LaunchedEffect(Unit) {
        loading = true
        stats   = withContext(Dispatchers.IO) {
            statsRepository?.loadStats()
        }
        loading = false
    }

    var selectedExerciseId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(stats) {
        if (selectedExerciseId == null && stats?.exerciseOptions?.isNotEmpty() == true) {
            selectedExerciseId = stats!!.exerciseOptions.first().first
        }
    }

    Scaffold(
        topBar = {
            @OptIn(ExperimentalMaterial3Api::class)
            TopAppBar(
                title = {
                    Text(
                        s.statsTitle,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight    = FontWeight.Bold,
                            letterSpacing = 0.3.sp
                        )
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->

        if (loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.emerald)
            }
            return@Scaffold
        }

        val st = stats
        if (st == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(s.dataLoadError, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }

        LazyColumn(
            modifier            = Modifier.fillMaxSize().padding(padding),
            contentPadding      = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier              = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatCard(modifier = Modifier.weight(1f), value = "${st.totalWorkouts}",                                label = s.totalWorkouts,  color = colors.emerald)
                    StatCard(modifier = Modifier.weight(1f), value = "${st.avgDurationMinutes.roundToInt()} ${s.minutes}", label = s.avgDuration,    color = colors.sapphire)
                    StatCard(modifier = Modifier.weight(1f), value = "${st.currentStreak}🔥",                              label = s.currentStreak,  color = colors.amber)
                    StatCard(modifier = Modifier.weight(1f), value = "${st.longestStreak}",                                label = s.longestStreak,  color = colors.rose)
                }
            }

            item {
                TotalMinutesBanner(st.totalMinutes, colors.emerald)
            }

            item {
                ChartCard(title = s.weeklyWorkouts, accentColor = colors.sapphire) {
                    WeeklyBarChart(
                        data     = st.weeklyWorkouts,
                        barColor = colors.sapphire,
                        modifier = Modifier.fillMaxWidth().height(160.dp)
                    )
                }
            }

            item {
                val calColors = calendarColors()
                ChartCard(title = s.last30Days, accentColor = colors.emerald) {
                    StreakCalendar(
                        completedDates = st.completedDates,
                        streak         = st.currentStreak,
                        longestStreak  = st.longestStreak,
                        emerald        = calColors.completed,
                        amber          = calColors.today,
                        modifier       = Modifier.fillMaxWidth()
                    )
                }
            }

            if (st.exerciseOptions.isNotEmpty()) {
                item {
                    ChartCard(title = s.weightProgress, accentColor = colors.violet) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ExercisePicker(
                                options       = st.exerciseOptions,
                                selectedId    = selectedExerciseId,
                                onSelected    = { selectedExerciseId = it },
                                accentColor   = colors.violet
                            )
                            val series = selectedExerciseId?.let { st.weightSeriesMap[it] }
                            if (series != null && series.points.size >= 2) {
                                WeightLineChart(
                                    series    = series,
                                    lineColor = colors.violet,
                                    modifier  = Modifier.fillMaxWidth().height(180.dp)
                                )
                            } else {
                                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        s.notEnoughData,
                                        style     = MaterialTheme.typography.bodySmall,
                                        color     = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(80.dp)) }
        }
    }
}

@Composable
fun StatCard(modifier: Modifier = Modifier, value: String, label: String, color: Color) {
    val anim by animateFloatAsState(targetValue = 1f, animationSpec = tween(600, easing = EaseOutBack), label = "stat card")
    Card(
        modifier  = modifier.scale(anim),
        shape     = RoundedCornerShape(14.dp),
        colors    = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.1f)),
        elevation = CardDefaults.cardElevation(0.dp),
        border    = BorderStroke(1.dp, color.copy(alpha = 0.25f))
    ) {
        Column(
            modifier            = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                value,
                style     = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    color      = color,
                    fontSize   = 20.sp
                ),
                textAlign = TextAlign.Center
            )
            Text(
                label,
                style      = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                textAlign  = TextAlign.Center,
                lineHeight = 14.sp
            )
        }
    }
}

@Composable
fun TotalMinutesBanner(totalMinutes: Long, emerald: Color) {
    val s = LocalStrings.current
    val hours = totalMinutes / 60
    val mins  = totalMinutes % 60
    Card(
        modifier  = Modifier.fillMaxWidth(),
        shape     = RoundedCornerShape(16.dp),
        colors    = CardDefaults.cardColors(containerColor = emerald.copy(alpha = 0.10f)),
        elevation = CardDefaults.cardElevation(0.dp),
        border    = BorderStroke(1.dp, emerald.copy(alpha = 0.25f))
    ) {
        Row(
            modifier              = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    s.totalGymTime,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (hours > 0) "$hours ${s.hours} $mins ${s.minutes}" else "$mins ${s.minutes}",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color      = emerald
                    )
                )
            }
            Text("💪", fontSize = 36.sp)
        }
    }
}

@Composable
fun ChartCard(title: String, accentColor: Color, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier  = Modifier.fillMaxWidth(),
        shape     = RoundedCornerShape(16.dp),
        colors    = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(4.dp, 18.dp).background(accentColor, RoundedCornerShape(2.dp)))
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            }
            content()
        }
    }
}

@Composable
fun WeeklyBarChart(data: List<WeeklyWorkoutPoint>, barColor: Color, modifier: Modifier = Modifier) {
    val maxVal       = (data.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1).toFloat()
    val textMeasurer = rememberTextMeasurer()
    val s            = LocalStrings.current

    val countLabels = remember(data, barColor) {
        data.map { point ->
            if (point.count > 0)
                textMeasurer.measure(point.count.toString(), TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = barColor))
            else null
        }
    }
    val weekLabels = remember(data, s) {
        data.map { point ->
            textMeasurer.measure(s.weekLabel(point.weeksAgo), TextStyle(fontSize = 9.sp, color = Color.Gray))
        }
    }

    val animProgress by animateFloatAsState(targetValue = 1f, animationSpec = tween(900, easing = EaseOutCubic), label = "bars")

    Canvas(modifier = modifier) {
        val labelHeight = 20.dp.toPx()
        val chartHeight = size.height - labelHeight
        val barCount    = data.size
        val totalGap    = size.width * 0.35f
        val barWidth    = (size.width - totalGap) / barCount
        val gap         = totalGap / (barCount + 1)

        data.forEachIndexed { idx, point ->
            val x     = gap + idx * (barWidth + gap)
            val barH  = (point.count / maxVal) * chartHeight * animProgress
            val top   = chartHeight - barH
            val alpha = if (idx == data.lastIndex) 1f else 0.55f + (idx.toFloat() / barCount) * 0.45f

            drawRoundRect(
                color        = barColor.copy(alpha = alpha),
                topLeft      = Offset(x, top),
                size         = Size(barWidth, barH),
                cornerRadius = CornerRadius(6.dp.toPx())
            )

            countLabels[idx]?.let { measured ->
                drawText(measured, topLeft = Offset(x + barWidth / 2 - measured.size.width / 2, top - measured.size.height - 2.dp.toPx()))
            }

            weekLabels[idx].let { lm ->
                drawText(lm, topLeft = Offset(x + barWidth / 2 - lm.size.width / 2, chartHeight + 4.dp.toPx()))
            }
        }

        drawLine(Color.Gray.copy(alpha = 0.2f), Offset(0f, chartHeight), Offset(size.width, chartHeight), 1.dp.toPx())
    }
}

@Composable
fun StreakCalendar(
    completedDates: Set<LocalDate>,
    streak: Int,
    longestStreak: Int,
    emerald: Color,
    amber: Color,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    val today = remember { todayDate() }
    val emptyCell = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StreakBadge(s.currentStreakBadge, streak,       amber)
            StreakBadge(s.recordStreakBadge,  longestStreak, MaterialTheme.colorScheme.error)
        }

        Row(
            modifier              = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            (5 downTo 0).forEach { col ->
                Column(
                    modifier            = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    (4 downTo 0).forEach { row ->
                        val daysAgo   = col * 5 + row
                        val date      = today.minus(daysAgo, DateTimeUnit.DAY)
                        val completed = date in completedDates
                        val isToday   = daysAgo == 0

                        val cellColor = when {
                            isToday && completed -> emerald
                            completed            -> {
                                val fade = 0.5f + (1f - daysAgo.toFloat() / 30f) * 0.5f
                                emerald.copy(alpha = fade)
                            }
                            isToday              -> amber.copy(alpha = 0.5f)
                            else                 -> emptyCell
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .background(cellColor, RoundedCornerShape(4.dp))
                                .then(
                                    if (isToday) Modifier.border(2.dp, amber, RoundedCornerShape(4.dp))
                                    else Modifier
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.StreakBadge(label: String, value: Int, color: Color) {
    val s = LocalStrings.current
    Row(
        modifier              = Modifier
            .weight(1f)
            .background(color.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            "$value ${s.days}",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold, color = color)
        )
    }
}

@Composable
fun ExercisePicker(
    options: List<Pair<Long, String>>,
    selectedId: Long?,
    onSelected: (Long) -> Unit,
    accentColor: Color
) {
    val s = LocalStrings.current
    var expanded by remember { mutableStateOf(false) }
    val selectedName = options.find { it.first == selectedId }?.second ?: s.selectExercise

    Column {
        Surface(
            onClick  = { expanded = !expanded },
            shape    = RoundedCornerShape(12.dp),
            color    = accentColor.copy(alpha = 0.08f),
            border   = BorderStroke(1.dp, if (expanded) accentColor.copy(alpha = 0.6f) else accentColor.copy(alpha = 0.2f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier              = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    selectedName,
                    style    = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, color = accentColor),
                    modifier = Modifier.weight(1f)
                )
                val rotation by animateFloatAsState(targetValue = if (expanded) 180f else 0f, animationSpec = tween(200), label = "chevron")
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint               = accentColor,
                    modifier           = Modifier.size(20.dp).graphicsLayer { rotationZ = rotation }
                )
            }
        }

        if (expanded) {
            Spacer(Modifier.height(4.dp))
            Surface(
                shape           = RoundedCornerShape(12.dp),
                color           = MaterialTheme.colorScheme.surface,
                border          = BorderStroke(1.dp, accentColor.copy(alpha = 0.15f)),
                shadowElevation = 4.dp,
                modifier        = Modifier.fillMaxWidth().heightIn(max = 220.dp)
            ) {
                LazyColumn(contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(options.size) { idx ->
                        val (id, name) = options[idx]
                        val isSelected = id == selectedId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelected(id); expanded = false }
                                .background(if (isSelected) accentColor.copy(alpha = 0.1f) else Color.Transparent)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment     = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                name,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color      = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface
                                )
                            )
                            if (isSelected) {
                                Box(modifier = Modifier.size(6.dp).background(accentColor, RoundedCornerShape(3.dp)))
                            }
                        }
                        if (idx < options.lastIndex) {
                            HorizontalDivider(
                                modifier  = Modifier.padding(horizontal = 12.dp),
                                thickness = 0.5.dp,
                                color     = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WeightLineChart(series: ExerciseWeightSeries, lineColor: Color, modifier: Modifier = Modifier) {
    val points = series.points
    if (points.size < 2) return

    val textMeasurer = rememberTextMeasurer()
    val minW   = remember(series) { points.minOf { it.maxWeight } }
    val maxW   = remember(series) { points.maxOf { it.maxWeight } }
    val rangeW = remember(minW, maxW) { (maxW - minW).coerceAtLeast(1.0) }

    val gridLines  = 4
    val gridLabels = remember(series) {
        (0..gridLines).map { i ->
            textMeasurer.measure(
                (maxW - i * rangeW / gridLines).roundToInt().toString() + " kg",
                TextStyle(fontSize = 9.sp, color = Color.Gray)
            )
        }
    }
    val xAxisLabels = remember(series) {
        val n = points.size
        listOf(0, n / 2, n - 1).map { i ->
            i to textMeasurer.measure(
                points[i].date.let { "${it.day}/${it.month.number}" },
                TextStyle(fontSize = 9.sp, color = Color.Gray)
            )
        }
    }

    val animProgress by animateFloatAsState(targetValue = 1f, animationSpec = tween(1000, easing = EaseOutCubic), label = "line")

    Canvas(modifier = modifier) {
        val padLeft   = 44.dp.toPx()
        val padRight  = 12.dp.toPx()
        val padTop    = 12.dp.toPx()
        val padBottom = 28.dp.toPx()
        val w = size.width  - padLeft - padRight
        val h = size.height - padTop  - padBottom
        val n = points.size

        fun xOf(idx: Int)       = padLeft + idx.toFloat() / (n - 1) * w
        fun yOf(weight: Double) = padTop + h - ((weight - minW) / rangeW * h).toFloat()

        gridLabels.forEachIndexed { i, lm ->
            val y = padTop + i * h / gridLines
            drawLine(Color.Gray.copy(alpha = 0.12f), Offset(padLeft, y), Offset(padLeft + w, y), 1.dp.toPx())
            drawText(lm, topLeft = Offset(0f, y - lm.size.height / 2))
        }

        val visibleCount = (n * animProgress).toInt().coerceAtLeast(2)

        val fillPath = Path().apply {
            moveTo(xOf(0), yOf(points[0].maxWeight))
            (1 until visibleCount).forEach { i -> lineTo(xOf(i), yOf(points[i].maxWeight)) }
            lineTo(xOf(visibleCount - 1), padTop + h)
            lineTo(xOf(0), padTop + h)
            close()
        }
        drawPath(
            fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.30f), lineColor.copy(alpha = 0f)),
                startY = padTop,
                endY   = padTop + h
            )
        )

        val linePath = Path().apply {
            moveTo(xOf(0), yOf(points[0].maxWeight))
            (1 until visibleCount).forEach { i ->
                val x0 = xOf(i - 1); val y0 = yOf(points[i - 1].maxWeight)
                val x1 = xOf(i);     val y1 = yOf(points[i].maxWeight)
                cubicTo((x0 + x1) / 2, y0, (x0 + x1) / 2, y1, x1, y1)
            }
        }
        drawPath(linePath, color = lineColor, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        (0 until visibleCount).forEach { i ->
            drawCircle(Color.Black.copy(alpha = 0.5f), 5.dp.toPx(), Offset(xOf(i), yOf(points[i].maxWeight)))
            drawCircle(lineColor, 3.5.dp.toPx(), Offset(xOf(i), yOf(points[i].maxWeight)))
        }

        xAxisLabels.forEach { (i, lm) ->
            if (i < visibleCount)
                drawText(lm, topLeft = Offset((xOf(i) - lm.size.width / 2).coerceIn(0f, size.width - lm.size.width), padTop + h + 6.dp.toPx()))
        }
    }
}