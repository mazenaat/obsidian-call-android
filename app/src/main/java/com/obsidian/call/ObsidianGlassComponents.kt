package com.obsidian.call

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.runtime.getValue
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

@Composable
internal fun ObsidianBackdrop(hazeState: HazeState) {
    Box(
        Modifier
            .fillMaxSize()
            .hazeSource(state = hazeState)
            .background(Color(0xFFF6F2EA))
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x66E6B89C), Color.Transparent),
                    center = Offset(size.width * 0.82f, size.height * 0.43f),
                    radius = size.width * 0.78f
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x66E9D3B4), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.62f),
                    radius = size.width * 0.72f
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x55BFD8D5), Color.Transparent),
                    center = Offset(size.width * 0.76f, size.height * 0.82f),
                    radius = size.width * 0.58f
                )
            )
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
            .background(Color(0xFFF3DDD2).copy(alpha = .85f))
            .border(0.8.dp, Color.White.copy(alpha = .85f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(initial, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color(0xFF4A403A))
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
                        backgroundColor = Color.White.copy(alpha = .20f),
                        tint = HazeTint(Color.White.copy(alpha = .35f)),
                        blurRadius = 24.dp
                    )
                )
                .background(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = .48f), Color.White.copy(alpha = .18f)))
                )
                .border(
                    1.dp,
                    Brush.linearGradient(
                        listOf(Color.White.copy(alpha = .92f), Color.White.copy(alpha = .20f), Color.White.copy(alpha = .48f))
                    ),
                    RoundedCornerShape(20.dp)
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
    onSearch: () -> Unit
) {
    val tabs = listOf(
        Screen.Dialpad to Icons.Default.Dialpad,
        Screen.Recents to Icons.Default.History,
        Screen.Contacts to Icons.Default.Contacts
    )

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp)
            .height(68.dp)
            .pointerInput(active) {
                var totalDrag = 0f
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (kotlin.math.abs(totalDrag) > 42f) {
                            val index = tabs.indexOfFirst { it.first == active }.coerceAtLeast(0)
                            val next = if (totalDrag < 0f) (index + 1).coerceAtMost(tabs.lastIndex) else (index - 1).coerceAtLeast(0)
                            onSelect(tabs[next].first)
                        }
                        totalDrag = 0f
                    },
                    onHorizontalDrag = { _, amount -> totalDrag += amount }
                )
            }
    ) {
        val tabWidth = maxWidth / 4
        val selectedIndex = tabs.indexOfFirst { it.first == active }.coerceAtLeast(0)
        val lensOffset by animateDpAsState(targetValue = tabWidth * selectedIndex + 5.dp, label = "dock-lens")

        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .hazeEffect(
                    state = hazeState,
                    style = HazeStyle(
                        backgroundColor = Color.White.copy(alpha = .18f),
                        tint = HazeTint(Color.White.copy(alpha = .34f)),
                        blurRadius = 26.dp
                    )
                )
                .background(Color.White.copy(alpha = .48f))
                .border(1.dp, Color.White.copy(alpha = .86f), CircleShape)
        )

        Box(
            Modifier
                .offset(x = lensOffset)
                .width(tabWidth - 10.dp)
                .fillMaxHeight()
                .padding(vertical = 5.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = .68f))
                .border(1.dp, Color.White.copy(alpha = .95f), CircleShape)
        )

        Row(Modifier.fillMaxSize()) {
            tabs.forEach { (screen, icon) ->
                val isActive = screen == active
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable { onSelect(screen) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        icon,
                        contentDescription = screen.name,
                        tint = if (isActive) Color(0xFF1F1D1A) else Color(0xFF6B655D)
                    )
                }
            }
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(CircleShape).clickable { onSearch() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Search, contentDescription = "Search", tint = Color(0xFF6B655D))
            }
        }
    }
}
