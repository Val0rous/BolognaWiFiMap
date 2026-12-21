package dev.valorous.bolognawifimap.android.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.valorous.bolognawifimap.android.ui.theme.BolognaColors
import dev.valorous.bolognawifimap.shared.model.ChartRange
import dev.valorous.bolognawifimap.shared.model.PickerTab
import dev.valorous.bolognawifimap.shared.model.SnackbarAction
import dev.valorous.bolognawifimap.shared.model.ViewType
import dev.valorous.bolognawifimap.shared.state.BolognaUiState

/**
 * Exact port of Web's `BottomDock.vue`:
 * - Floating pill snackbar with 8dp colored leading dot + surfaceContainerHigh pill action
 * - Seamless 28dp dock combining TimeMachine and Navbar directly with zero horizontal divider
 */
@Composable
fun BottomDock(
    state: BolognaUiState,
    isDark: Boolean,
    onSelectView: (ViewType) -> Unit,
    onOpenDateTimePicker: (PickerTab) -> Unit,
    onCommitDateTime: (String, Int, Int) -> Unit,
    onResetLatest: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleChartRange: (ChartRange) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = BolognaColors.accentFor(state.view, isDark)
    val dockShape = RoundedCornerShape(28.dp)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        // Floating pill snackbar matching Web `.dock-snackbar`
        AnimatedVisibility(
            visible = state.snackbar != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            state.snackbar?.let { snack ->
                val pillShape = RoundedCornerShape(999.dp)
                val dotColor = if (snack.actionType == SnackbarAction.Retry) Color(0xFFE53935) else accent
                Surface(
                    shape = pillShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.96f),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .widthIn(max = 620.dp)
                        .padding(bottom = 8.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, pillShape),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        modifier = Modifier.padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(dotColor, CircleShape),
                        )
                        Text(
                            text = snack.message,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        snack.actionLabel?.let { label ->
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                                modifier = Modifier
                                    .clip(pillShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable {
                                        when (snack.actionType) {
                                            SnackbarAction.JumpToLatest -> onResetLatest()
                                            SnackbarAction.Retry -> onRetry()
                                            SnackbarAction.None -> Unit
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        // Main M3E floating dock (seamless TimeMachine + Navbar, no horizontal divider)
        Surface(
            shape = dockShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, dockShape),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                TimeMachine(
                    state = state,
                    isDark = isDark,
                    onOpenDateTimePicker = onOpenDateTimePicker,
                    onCommitDateTime = onCommitDateTime,
                    onResetLatest = onResetLatest,
                    onTogglePlay = onTogglePlay,
                    onToggleChartRange = onToggleChartRange,
                )
                Navbar(
                    activeView = state.view,
                    strings = state.strings,
                    isDark = isDark,
                    onSelectView = onSelectView,
                )
            }
        }
    }
}
