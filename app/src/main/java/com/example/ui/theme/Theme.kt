package com.example.ui.theme

import android.app.Activity
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private val DarkColorScheme = darkColorScheme(
    primary = CinemaRubyDark,
    onPrimary = Color.White,
    primaryContainer = CinemaRubyContainerDark,
    onPrimaryContainer = OnCinemaRubyContainerDark,
    secondary = StudioCyanDark,
    onSecondary = Color(0xFF001E2E),
    secondaryContainer = StudioCyanContainerDark,
    onSecondaryContainer = OnStudioCyanContainerDark,
    tertiary = PulseAmberDark,
    onTertiary = Color(0xFF281800),
    tertiaryContainer = PulseAmberContainerDark,
    onTertiaryContainer = OnPulseAmberContainerDark,
    background = ObsidianBackground,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = TextSecondaryDark,
    outline = ObsidianOutline
)

private val LightColorScheme = lightColorScheme(
    primary = CinemaRubyLight,
    onPrimary = Color.White,
    primaryContainer = CinemaRubyContainerLight,
    onPrimaryContainer = OnCinemaRubyContainerLight,
    secondary = StudioIndigoLight,
    onSecondary = Color.White,
    secondaryContainer = StudioIndigoContainerLight,
    onSecondaryContainer = OnStudioIndigoContainerLight,
    tertiary = PulseAmberLight,
    onTertiary = Color.White,
    tertiaryContainer = PulseAmberContainerLight,
    onTertiaryContainer = OnPulseAmberContainerLight,
    background = AlabasterBackground,
    onBackground = TextPrimaryLight,
    surface = AlabasterSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = AlabasterSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    outline = AlabasterOutline
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

/**
 * Pure-Compose Indication that renders press, hover, and focus feedback directly on the Compose
 * Canvas without creating Android's platform `RippleDrawable` (`STYLE_PATTERNED`), preventing
 * `E/RippleDrawable: The RippleDrawable.STYLE_PATTERNED animation is not supported for a non-hardware accelerated Canvas`.
 */
object SoftwareSafeIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode {
        return SoftwareSafeIndicationNode(interactionSource)
    }

    override fun hashCode(): Int = -1049283741
    override fun equals(other: Any?): Boolean = other === this

    private class SoftwareSafeIndicationNode(
        private val interactionSource: InteractionSource
    ) : Modifier.Node(), DrawModifierNode {
        private var isPressed = false
        private var isHovered = false
        private var isFocused = false

        override fun onAttach() {
            coroutineScope.launch {
                val pressInteractions = mutableSetOf<PressInteraction.Press>()
                val hoverInteractions = mutableSetOf<HoverInteraction.Enter>()
                val focusInteractions = mutableSetOf<FocusInteraction.Focus>()

                interactionSource.interactions.collectLatest { interaction ->
                    when (interaction) {
                        is PressInteraction.Press -> pressInteractions.add(interaction)
                        is PressInteraction.Release -> pressInteractions.remove(interaction.press)
                        is PressInteraction.Cancel -> pressInteractions.remove(interaction.press)
                        is HoverInteraction.Enter -> hoverInteractions.add(interaction)
                        is HoverInteraction.Exit -> hoverInteractions.remove(interaction.enter)
                        is FocusInteraction.Focus -> focusInteractions.add(interaction)
                        is FocusInteraction.Unfocus -> focusInteractions.remove(interaction.focus)
                    }
                    val nextPressed = pressInteractions.isNotEmpty()
                    val nextHovered = hoverInteractions.isNotEmpty()
                    val nextFocused = focusInteractions.isNotEmpty()
                    if (isPressed != nextPressed || isHovered != nextHovered || isFocused != nextFocused) {
                        isPressed = nextPressed
                        isHovered = nextHovered
                        isFocused = nextFocused
                        invalidateDraw()
                    }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            when {
                isPressed -> drawRect(color = Color.White.copy(alpha = 0.16f))
                isFocused || isHovered -> drawRect(color = Color.White.copy(alpha = 0.08f))
            }
        }
    }
}

@Composable
fun SafeClickableSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(12.dp),
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    border: BorderStroke? = null,
    role: Role = Role.Button,
    content: @Composable () -> Unit
) {
    Surface(
        shape = shape,
        color = if (enabled) color else color.copy(alpha = 0.45f),
        contentColor = if (enabled) contentColor else contentColor.copy(alpha = 0.55f),
        tonalElevation = tonalElevation,
        shadowElevation = if (enabled) shadowElevation else 0.dp,
        border = border,
        modifier = modifier
            .clip(shape)
            .clickable(enabled = enabled, role = role, onClick = onClick),
        content = content
    )
}

@Composable
fun SafePrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(14.dp),
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = Color.White,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    val resolvedContentColor = if (enabled) contentColor else contentColor.copy(alpha = 0.6f)
    SafeClickableSurface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = containerColor,
        contentColor = resolvedContentColor,
        modifier = modifier.defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
    ) {
        CompositionLocalProvider(LocalContentColor provides resolvedContentColor) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(contentPadding),
                content = content
            )
        }
    }
}

@Composable
fun SafeOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(14.dp),
    border: BorderStroke = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
    contentColor: Color = MaterialTheme.colorScheme.primary,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    val resolvedContentColor = if (enabled) contentColor else contentColor.copy(alpha = 0.5f)
    SafeClickableSurface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = Color.Transparent,
        contentColor = resolvedContentColor,
        border = border,
        modifier = modifier.defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
    ) {
        CompositionLocalProvider(LocalContentColor provides resolvedContentColor) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(contentPadding),
                content = content
            )
        }
    }
}

@Composable
fun SafeSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 4.dp,
        animationSpec = tween(durationMillis = 160),
        label = "SafeSwitchThumbOffset"
    )
    val trackColor = if (checked) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val thumbColor = if (checked) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minWidth = 52.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(50))
            .clickable(
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            )
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .size(width = 50.dp, height = 30.dp)
                .clip(RoundedCornerShape(50))
                .background(trackColor)
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(thumbColor)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        LaunchedEffect(darkTheme) {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes
    ) {
        CompositionLocalProvider(
            LocalIndication provides SoftwareSafeIndication,
            LocalOverscrollConfiguration provides null,
            content = content
        )
    }
}
