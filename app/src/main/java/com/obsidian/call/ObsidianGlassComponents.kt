package com.obsidian.call

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal val LocalObsidianDark = staticCompositionLocalOf { false }
@Composable internal fun obsidianPrimary(): Color = if (LocalObsidianDark.current) Color(0xFFF1ECE4) else Color(0xFF1F1D1A)
@Composable internal fun obsidianSecondary(): Color = if (LocalObsidianDark.current) Color(0xFFB8B0A5) else Color(0xFF6B655D)

@Composable
internal fun ObsidianBackdrop(hazeState: HazeState, isDark: Boolean = LocalObsidianDark.current) {
    val base = if (isDark) Color(0xFF141312) else Color(0xFFF6F2EA)
    Box(Modifier.fillMaxSize().hazeSource(state = hazeState).background(base)) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = maxOf(size.width, size.height) * 1.65f
            val warm = if (isDark) Color(0x183B3028) else Color(0x35E6B89C)
            val sand = if (isDark) Color(0x142E2A22) else Color(0x35E9D3B4)
            val cool = if (isDark) Color(0x10233130) else Color(0x28BFD8D5)
            drawRect(brush = Brush.radialGradient(listOf(warm, Color.Transparent), Offset(size.width * .82f, size.height * .34f), radius))
            drawRect(brush = Brush.radialGradient(listOf(sand, Color.Transparent), Offset(size.width * .12f, size.height * .64f), radius * .92f))
            drawRect(brush = Brush.radialGradient(listOf(cool, Color.Transparent), Offset(size.width * .76f, size.height * .88f), radius * .84f))
        }
    }
}

@Composable
internal fun Avatar(name: String) {
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (LocalObsidianDark.current) Color(0xFF39332D) else Color(0xFFF3DDD2).copy(alpha = .85f))
            ,
        contentAlignment = Alignment.Center
    ) {
        Text(initial, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = obsidianPrimary())
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SwipeActionGlassCard(
    hazeState: HazeState,
    onSwipeLeftToRight: () -> Unit,
    onSwipeRightToLeft: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val threshold = 160f

    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
        Row(
            Modifier
                .matchParentSize()
                .background(
                    when {
                        offsetX.value > 0f -> Color(0xFF28B478).copy(alpha = .24f)
                        offsetX.value < 0f -> Color(0xFF3E8ED0).copy(alpha = .24f)
                        else -> Color.Transparent
                    }
                )
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (offsetX.value > 12f) {
                    Icon(Icons.Default.Call, null, tint = Color(0xFF1F9E68))
                    Spacer(Modifier.width(4.dp))
                    Text("Call", color = Color(0xFF1F9E68), fontSize = 12.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (offsetX.value < -12f) {
                    Text("Message", color = Color(0xFF2C72B0), fontSize = 12.sp)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Outlined.ChatBubbleOutline, null, tint = Color(0xFF2C72B0))
                }
            }
        }

        Box(
            Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .hazeEffect(
                    state = hazeState,
                    style = HazeStyle(
                        backgroundColor = if (LocalObsidianDark.current) Color(0xFF242220).copy(alpha = .55f) else Color.White.copy(alpha = .20f),
                        tint = HazeTint(Color.White.copy(alpha = if (LocalObsidianDark.current) .12f else .35f)),
                        blurRadius = 24.dp
                    )
                )
                .background(
                    Brush.verticalGradient(if (LocalObsidianDark.current) listOf(Color(0xFF38332D).copy(alpha = .82f), Color(0xFF242220).copy(alpha = .88f)) else listOf(Color.White.copy(alpha = .48f), Color.White.copy(alpha = .18f)))
                )
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                when {
                                    offsetX.value > threshold -> onSwipeLeftToRight()
                                    offsetX.value < -threshold -> onSwipeRightToLeft()
                                }
                                offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                            }
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            scope.launch {
                                offsetX.snapTo((offsetX.value + dragAmount).coerceIn(-240f, 240f))
                            }
                        }
                    )
                }
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            content = content
        )
    }
}

@Composable
internal fun LiquidDock(
    active: Screen,
    onSelect: (Screen) -> Unit,
    modifier: Modifier,
    hazeState: HazeState,
    onSearch: () -> Unit,
    showSearch: Boolean = true
) {
    val tabs = listOf(
        Screen.Dialpad to Icons.Default.Dialpad,
        Screen.Recents to Icons.Default.History,
        Screen.Contacts to Icons.Default.Contacts
    )

    BoxWithConstraints(
        modifier.fillMaxWidth()
            .padding(horizontal = if (showSearch) 18.dp else 0.dp, vertical = 8.dp)
            .height(68.dp)
    ) {
        val tabWidth = maxWidth / if (showSearch) 4 else 3
        val selectedIndex = tabs.indexOfFirst { it.first == active }.coerceAtLeast(0)
        val density = LocalDensity.current
        val tabWidthPx = with(density) { tabWidth.toPx() }
        val horizontalInsetPx = with(density) { 5.dp.toPx() }
        val targetOffsetPx = with(density) { (tabWidth * selectedIndex + 5.dp).toPx() }
        val lensOffset = remember(tabWidthPx) { Animatable(targetOffsetPx) }
        val scope = rememberCoroutineScope()

        Box(
            Modifier.fillMaxSize().clip(CircleShape)
                .hazeEffect(
                    state = hazeState,
                    style = HazeStyle(
                        backgroundColor = if (LocalObsidianDark.current) Color(0xFF242220) else Color(0xFFECE7DE),
                        tint = HazeTint(Color.White.copy(alpha = .08f)),
                        blurRadius = 20.dp
                    )
                )
                .background(if (LocalObsidianDark.current) Color(0xFF252321) else Color(0xFFECE7DE))
                .pointerInput(tabWidthPx, tabs) {
                    detectHorizontalDragGestures(
                        onDragStart = { scope.launch { lensOffset.stop() } },
                        onDragCancel = {
                            scope.launch {
                                lensOffset.animateTo(targetOffsetPx, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium))
                            }
                        },
                        onDragEnd = {
                            val index = ((lensOffset.value - horizontalInsetPx + tabWidthPx / 2f) / tabWidthPx)
                                .toInt().coerceIn(0, tabs.lastIndex)
                            onSelect(tabs[index].first)
                            val destination = horizontalInsetPx + tabWidthPx * index
                            scope.launch {
                                lensOffset.animateTo(
                                    destination,
                                    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
                                )
                            }
                        },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            val maxOffset = (size.width - tabWidthPx + horizontalInsetPx).coerceAtLeast(horizontalInsetPx)
                            lensOffset.snapTo((lensOffset.value + amount).coerceIn(horizontalInsetPx, maxOffset))
                        }
                    )
                }
        )

        LaunchedEffect(targetOffsetPx) {
            if (!lensOffset.isRunning) {
                lensOffset.animateTo(
                    targetOffsetPx,
                    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
                )
            }
        }

        Box(
            Modifier.fillMaxSize().clip(CircleShape)
                .hazeEffect(
                    state = hazeState,
                    style = HazeStyle(
                        backgroundColor = if (LocalObsidianDark.current) Color(0xFF242220) else Color(0xFFECE7DE),
                        tint = HazeTint(Color.White.copy(alpha = .08f)),
                        blurRadius = 20.dp
                    )
                )
                .background(if (LocalObsidianDark.current) Color(0xFF252321) else Color(0xFFECE7DE))
                .pointerInput(tabWidthPx, tabs) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragOffsetPx = animatedLensOffset
                            dragging = true
                        },
                        onDragCancel = {
                            dragging = false
                        },
                        onDragEnd = {
                            val index = ((dragOffsetPx - horizontalInsetPx + tabWidthPx / 2f) / tabWidthPx)
                                .toInt().coerceIn(0, tabs.lastIndex)
                            onSelect(tabs[index].first)
                            dragging = false
                        },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            val maxOffset = size.width - tabWidthPx + horizontalInsetPx
                            dragOffsetPx = (dragOffsetPx + amount).coerceIn(horizontalInsetPx, maxOffset)
                        }
                    )
                }
        )

        Box(
            Modifier.offset { IntOffset(lensOffset.value.roundToInt(), 0) }
                .width(tabWidth - 10.dp).fillMaxHeight().padding(vertical = 5.dp)
                .clip(CircleShape)
                .background(if (LocalObsidianDark.current) Color(0xFF514A41) else Color(0xFFD4C9B8))
        )

        Row(Modifier.fillMaxSize()) {
            tabs.forEach { (screen, icon) ->
                val isActive = screen == active
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape).clickable { onSelect(screen) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = screen.name, tint = if (isActive) obsidianPrimary() else obsidianSecondary())
                }
            }
            if (showSearch) {
                Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).clickable { onSearch() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Search, contentDescription = "Search", tint = obsidianSecondary())
                }
            }
        }
    }
}
