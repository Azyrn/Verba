package com.skeler.verba.ui.theme

import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import com.skeler.verba.model.ThemeMode

/** Single source of truth for whether a [ThemeMode] renders dark right now. */
@Composable
fun ThemeMode.resolvesToDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK, ThemeMode.TRUE_BLACK -> true
}

internal const val TRANSITION_MS = 150

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private object VerbaMotion : MotionScheme {
    override fun <T> fastSpatialSpec() = tween<T>(100)
    override fun <T> defaultSpatialSpec() = tween<T>(120)
    override fun <T> slowSpatialSpec() = tween<T>(TRANSITION_MS)
    override fun <T> fastEffectsSpec() = tween<T>(80)
    override fun <T> defaultEffectsSpec() = tween<T>(100)
    override fun <T> slowEffectsSpec() = tween<T>(TRANSITION_MS)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun VerbaTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = themeMode.resolvesToDark()
    val colorScheme = when {
        !darkTheme -> LightScheme
        themeMode == ThemeMode.TRUE_BLACK -> BlackScheme
        else -> DarkScheme
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = VerbaMotion,
        typography = VerbaTypography,
        content = content,
    )
}
