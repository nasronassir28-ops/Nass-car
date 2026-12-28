package com.mahmoud.cardoctor.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.mahmoud.cardoctor.AppViewModel
import com.mahmoud.cardoctor.Screen

@Composable
fun App(vm: AppViewModel) {
    MaterialTheme(colorScheme = Scheme) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            BackHandler(enabled = vm.screen != Screen.Home) {
                vm.screen = when (vm.screen) {
                    Screen.Result -> Screen.Symptoms
                    Screen.Symptoms -> if (vm.scanned) Screen.Scan else Screen.Home
                    else -> Screen.Home
                }
            }
            Scaffold(
                containerColor = Bg,
                bottomBar = {
                    NavigationBar(containerColor = CardBg) {
                        val tabs = listOf(
                            Triple(Screen.Home, "الفحص", Icons.Filled.Home),
                            Triple(Screen.Live, "حيّ", Icons.Filled.Speed),
                            Triple(Screen.Library, "المكتبة", Icons.Filled.Info),
                            Triple(Screen.Settings, "سيارتي", Icons.Filled.Settings),
                        )
                        val diag = listOf(Screen.Home, Screen.Connect, Screen.Scan, Screen.Symptoms, Screen.Result)
                        tabs.forEach { (s, label, icon) ->
                            NavigationBarItem(
                                selected = vm.screen == s || (s == Screen.Home && vm.screen in diag),
                                onClick = { vm.screen = s },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) },
                            )
                        }
                    }
                },
            ) { pad ->
                Box(Modifier.padding(pad)) {
                    when (vm.screen) {
                        Screen.Home -> HomeScreen(vm)
                        Screen.Connect -> ConnectScreen(vm)
                        Screen.Scan -> ScanScreen(vm)
                        Screen.Symptoms -> SymptomsScreen(vm)
                        Screen.Result -> ResultScreen(vm)
                        Screen.Live -> LiveScreen(vm)
                        Screen.Library -> LibraryScreen(vm)
                        Screen.Settings -> SettingsScreen(vm)
                    }
                }
            }
        }
    }
}
