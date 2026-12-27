package dev.valorous.bolognawifimap.android.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.valorous.bolognawifimap.android.R
import dev.valorous.bolognawifimap.android.ui.theme.BolognaColors
import dev.valorous.bolognawifimap.shared.state.BolognaUiState

/**
 * Exact port of Web's `BrandMark.vue`: Bologna Two Towers + Wi-Fi arcs inside a 9dp rounded
 * view-tinted gradient square with a soft 3.5dp outer halo.
 */
@Composable
fun BrandMark(
    accent: Color,
    isDark: Boolean,
    size: Dp = 26.dp,
    modifier: Modifier = Modifier,
) {
    val gradient = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                lerp(accent, Color(0xFF0B0E14), 0.20f),
                lerp(accent, Color(0xFF0B0E14), 0.36f),
                lerp(accent, Color(0xFF0B0E14), 0.58f),
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                lerp(accent, Color.White, 0.08f),
                accent,
                lerp(accent, Color.Black, 0.32f),
            )
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size + 7.dp)
            .background(accent.copy(alpha = if (isDark) 0.26f else 0.24f), RoundedCornerShape(12.dp)),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(9.dp))
                .background(gradient),
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_brand_towers),
                contentDescription = null,
                modifier = Modifier.size(size),
            )
        }
    }
}

/**
 * Exact port of Web's `TopBar.vue` + `topbar.scss`:
 * - Fixed full width (`fillMaxWidth`, 12dp horizontal margin, 560dp max on tablets)
 * - Fixed 56dp height, 28dp dock corner radius
 * - BrandMark + view title on left; circular 36dp Settings + real Open Data Bologna logo on right
 * - Subtle 2.5dp loading bar clipped to the bottom inner edge
 */
@Composable
fun TopBar(
    state: BolognaUiState,
    isDark: Boolean,
    isDesktopLayout: Boolean = false,
    onOpenGuide: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onShare: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenOpenData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent by animateColorAsState(BolognaColors.accentFor(state.view, isDark), label = "topbar_accent")
    val barShape = RoundedCornerShape(28.dp)

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 10.dp, start = 12.dp, end = 12.dp),
    ) {
        Surface(
            shape = barShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .height(56.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, barShape),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(start = 10.dp, end = 10.dp),
                ) {
                    // Left: BrandMark + view title (opens Guide / About)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenGuide)
                            .padding(start = 4.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
                    ) {
                        BrandMark(accent = accent, isDark = isDark, size = 26.dp)
                        Spacer(Modifier.width(9.dp))
                        Text(
                            text = state.strings.topBarTitle(state.view),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.25).sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // Right: Search + desktop Share + circular 36dp Settings button + real Open Data Bologna logo
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                .clickable(onClick = onOpenSearch),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = state.strings.searchOpenTooltip,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp),
                            )
                        }

                        if (isDesktopLayout) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                    .clickable(onClick = onShare),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = state.strings.shareMapTooltip,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                .clickable(onClick = onOpenSettings),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = state.strings.settingsTitle,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp),
                            )
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onOpenOpenData)
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        ) {
                            Image(
                                painter = painterResource(
                                    id = if (isDark) R.drawable.opendata_bw else R.drawable.opendata
                                ),
                                contentDescription = state.strings.openDataAlt,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .height(26.dp)
                                    .aspectRatio(239f / 62f),
                            )
                        }
                    }
                }

                // Subtle loading bar clipped along the bottom edge inside the top bar
                androidx.compose.animation.AnimatedVisibility(
                    visible = state.isLoadingData,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                ) {
                    LinearProgressIndicator(
                        color = accent,
                        trackColor = accent.copy(alpha = 0.16f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(999.dp)),
                    )
                }
            }
        }
    }
}
