package com.sahlisoft.sqlconsole

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel

val LocalDark = staticCompositionLocalOf { false }

val Green = Color(0xFF1F9D63)

val Bg: Color
    @Composable get() = MaterialTheme.colorScheme.background
val Panel: Color
    @Composable get() = MaterialTheme.colorScheme.surface
val TextC: Color
    @Composable get() = MaterialTheme.colorScheme.onSurface
val Muted: Color
    @Composable get() = if (LocalDark.current) Color(0xFF9DB0A5) else Color(0xFF62756A)
val ErrorRed: Color
    @Composable get() = if (LocalDark.current) Color(0xFFFF8A80) else Color(0xFFC62828)
val ErrorBg: Color
    @Composable get() = if (LocalDark.current) Color(0xFF3A1B1B) else Color(0xFFFBEAEA)
val OkBg: Color
    @Composable get() = if (LocalDark.current) Color(0xFF14301F) else Color(0xFFE6F4EC)
val OkText: Color
    @Composable get() = if (LocalDark.current) Color(0xFF8FE0B4) else Color(0xFF1B5E3C)
val RowAlt: Color
    @Composable get() = if (LocalDark.current) Color(0xFF202A25) else Color(0xFFF4F7F5)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: ConsoleVM = viewModel()
            AppTheme(mode = vm.themeMode) { Root(vm) }
        }
    }
}

@Composable
fun AppTheme(mode: String, content: @Composable () -> Unit) {
    val dark = when (mode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val scheme = if (dark) {
        darkColorScheme(
            primary = Color(0xFF34C58A),
            onPrimary = Color(0xFF06231A),
            background = Color(0xFF101613),
            onBackground = Color(0xFFE4ECE7),
            surface = Color(0xFF1A221E),
            onSurface = Color(0xFFE4ECE7),
            secondaryContainer = Color(0xFF34C58A).copy(alpha = 0.25f),
            onSecondaryContainer = Color(0xFFE4ECE7),
        )
    } else {
        lightColorScheme(
            primary = Green,
            onPrimary = Color.White,
            background = Color(0xFFEEF2EF),
            onBackground = Color(0xFF17231D),
            surface = Color.White,
            onSurface = Color(0xFF17231D),
            secondaryContainer = Green.copy(alpha = 0.18f),
            onSecondaryContainer = Color(0xFF17231D),
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = scheme.background.toArgb()
            window.navigationBarColor = scheme.background.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = scheme) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                content()
            }
        }
    }
}

@Composable
fun Root(vm: ConsoleVM) {
    var showSettings by rememberSaveable { mutableStateOf(!vm.config.isComplete) }
    if (showSettings) {
        BackHandler(enabled = vm.config.isComplete) { showSettings = false }
        SettingsScreen(vm = vm, onDone = { showSettings = false })
    } else {
        ConsoleScreen(vm = vm, onSettings = { showSettings = true })
    }
}
