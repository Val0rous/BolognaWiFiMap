package dev.valorous.bolognawifimap.android.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.valorous.bolognawifimap.android.R
import dev.valorous.bolognawifimap.android.ui.theme.BolognaColors
import dev.valorous.bolognawifimap.shared.i18n.AppStrings
import dev.valorous.bolognawifimap.shared.model.ViewType

private val NAV_VIEWS = listOf(
    ViewType.Areas,
    ViewType.Crowding,
    ViewType.Attendance,
    ViewType.Movements,
    ViewType.Medians,
)

/**
 * Exact port of Web's `Navbar.vue`:
 * - Icons ONLY on mobile (< 600dp), inside a 40dp full pill (maxWidth = 88dp)
 * - Icon + label side-by-side on tablets/wide screens (>= 600dp)
 */
@Composable
fun Navbar(
    activeView: ViewType,
    strings: AppStrings,
    isDark: Boolean,
    onSelectView: (ViewType) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val showLabels = maxWidth >= 580.dp
        val footprintsIcon = ImageVector.vectorResource(R.drawable.ic_footprints)

        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
        ) {
            NAV_VIEWS.forEach { view ->
                val icon = when (view) {
                    ViewType.Areas -> Icons.Rounded.Map
                    ViewType.Crowding -> Icons.Rounded.Groups
                    ViewType.Attendance -> footprintsIcon
                    ViewType.Movements -> Icons.AutoMirrored.Rounded.DirectionsWalk
                    ViewType.Medians -> Icons.Rounded.Timer
                }
                val selected = view == activeView
                val container = BolognaColors.containerFor(view, isDark)
                val onContainer = BolognaColors.onContainerFor(view, isDark)

                val bg by animateColorAsState(
                    targetValue = if (selected) container else Color.Transparent,
                    label = "nav_bg_$view",
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) onContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "nav_fg_$view",
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .padding(horizontal = 2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .then(if (showLabels) Modifier.fillMaxWidth() else Modifier.widthIn(max = 88.dp).fillMaxWidth())
                            .height(40.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(bg)
                            .clickable { onSelectView(view) }
                            .padding(horizontal = 10.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = strings.viewName(view),
                            tint = contentColor,
                            modifier = Modifier.size(22.dp),
                        )
                        if (showLabels) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = strings.viewName(view),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
