package com.percin.ultimategym.ui.components


import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.percin.ultimategym.i18n.LocalStrings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.foundation.layout.RowScope

/** Dinlenme suresi icin yan yana dakika (0-30) ve saniye (5'er 5'er) tekerlekleri. */
@Composable
fun RowScope.RestDurationWheels(
    minutes: Int,
    seconds: Int,
    onMinutesChange: (Int) -> Unit,
    onSecondsChange: (Int) -> Unit
) {
    val s           = LocalStrings.current
    val background  = MaterialTheme.colorScheme.surfaceVariant
    val minuteItems = remember(s.minuteUnit) { (0..30).map { "$it ${s.minuteUnit}" } }
    val secondItems = remember(s.secondUnit) { (0..59 step 5).map { "$it ${s.secondUnit}" } }
    WheelPicker(
        items           = minuteItems,
        initialIndex    = minutes,
        onItemSelected  = onMinutesChange,
        modifier        = Modifier.weight(1f),
        backgroundColor = background
    )
    WheelPicker(
        items           = secondItems,
        initialIndex    = seconds / 5,
        onItemSelected  = { onSecondsChange(it * 5) },
        modifier        = Modifier.weight(1f),
        backgroundColor = background
    )
}

@Composable
fun WheelPicker(
    items: List<String>,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemHeight: Dp = 44.dp,
    visibleItems: Int = 3,
    initialIndex: Int = 0,
    backgroundColor: Color = Color.Transparent,
    textStyle: TextStyle = MaterialTheme.typography.titleMedium
) {
    if (items.isEmpty()) return

    val density      = LocalDensity.current
    val haptic       = LocalHapticFeedback.current
    val keyboard     = LocalSoftwareKeyboardController.current
    val itemHeightPx = with(density) { itemHeight.toPx() }

    val actualVisible = if (visibleItems % 2 == 0) visibleItems + 1 else visibleItems
    val padding       = actualVisible / 2

    val extended = remember(items) {
        List(padding) { "" } + items + List(padding) { "" }
    }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)

    val snap = rememberSnapFlingBehavior(lazyListState = listState)

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling -> if (scrolling) keyboard?.hide() }
    }

    LaunchedEffect(initialIndex) {
        listState.scrollToItem(initialIndex)
        delay(100.milliseconds)
        onItemSelected(initialIndex)
    }

    LaunchedEffect(listState) {
        var lastReportedIndex = -1
        snapshotFlow { listState.layoutInfo }
            .mapNotNull { layoutInfo ->
                val center = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset) / 2
                layoutInfo.visibleItemsInfo
                    .minByOrNull { abs((it.offset + it.size / 2) - center) }
                    ?.let { (it.index - padding).coerceIn(0, items.lastIndex) }
            }
            .distinctUntilChanged()
            .collect { realIndex ->
                if (realIndex != lastReportedIndex) {
                    lastReportedIndex = realIndex
                    onItemSelected(realIndex)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
    }

    Box(
        modifier         = modifier.height(itemHeight * actualVisible).background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(itemHeight)
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
        )

        LazyColumn(
            state               = listState,
            flingBehavior       = snap,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier            = Modifier.fillMaxSize()
        ) {
            items(extended.size) { index ->
                val distanceRatio by remember {
                    derivedStateOf {
                        val layoutInfo = listState.layoutInfo
                        val center     = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset) / 2
                        val itemInfo   = layoutInfo.visibleItemsInfo.find { it.index == index }
                        val distance   = itemInfo?.let { abs((it.offset + it.size / 2) - center).toFloat() } ?: Float.MAX_VALUE
                        (distance / itemHeightPx).coerceIn(0f, 1f)
                    }
                }

                Box(
                    modifier         = Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .graphicsLayer {
                            val s = 1f - (0.2f * distanceRatio)
                            scaleX = s
                            scaleY = s
                            this.alpha = 1f - (0.7f * distanceRatio)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (extended[index].isNotEmpty()) {
                        val isSelected = distanceRatio < 0.1f
                        Text(
                            text      = extended[index],
                            style     = textStyle.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color      = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                            ),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f   to backgroundColor,
                        0.3f to Color.Transparent,
                        0.7f to Color.Transparent,
                        1f   to backgroundColor
                    )
                )
        )
    }
}