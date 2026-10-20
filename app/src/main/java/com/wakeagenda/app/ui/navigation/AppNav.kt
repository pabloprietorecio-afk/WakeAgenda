package com.wakeagenda.app.ui.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.wakeagenda.app.ui.agenda.AgendaScreen
import com.wakeagenda.app.ui.agenda.EventEditScreen
import com.wakeagenda.app.ui.alarms.AlarmEditScreen
import com.wakeagenda.app.ui.alarms.AlarmListScreen
import com.wakeagenda.app.ui.components.AppBackground

object Routes {
    const val ALARMS = "alarms"
    const val AGENDA = "agenda"
    const val ALARM_EDIT = "alarm_edit/{id}"
    const val EVENT_EDIT = "event_edit/{id}"
    fun alarmEdit(id: Long) = "alarm_edit/$id"
    fun eventEdit(id: Long) = "event_edit/$id"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.ALARMS, "Alarmas", Icons.Rounded.Alarm),
    Tab(Routes.AGENDA, "Agenda", Icons.Rounded.CalendarMonth),
)

@Composable
fun AppNav() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = route == Routes.ALARMS || route == Routes.AGENDA
    val idArg = listOf(navArgument("id") { type = NavType.LongType })

    AppBackground(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                if (showBar) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)) {
                        tabs.forEach { tab ->
                            NavigationBarItem(
                                selected = route == tab.route,
                                onClick = {
                                    nav.navigate(tab.route) {
                                        popUpTo(Routes.ALARMS) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(30.dp)) },
                                label = { Text(tab.label, style = MaterialTheme.typography.titleMedium) },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                            )
                        }
                    }
                }
            },
        ) { padding ->
            NavHost(
                navController = nav,
                startDestination = Routes.ALARMS,
                modifier = Modifier.padding(padding),
                enterTransition = { slideInHorizontally { it / 10 } + fadeIn() },
                exitTransition = { fadeOut() },
                popEnterTransition = { fadeIn() },
                popExitTransition = { slideOutHorizontally { it / 10 } + fadeOut() },
            ) {
                composable(Routes.ALARMS) {
                    AlarmListScreen(onEdit = { nav.navigate(Routes.alarmEdit(it)) })
                }
                composable(Routes.AGENDA) {
                    AgendaScreen(onEdit = { nav.navigate(Routes.eventEdit(it)) })
                }
                composable(Routes.ALARM_EDIT, arguments = idArg) {
                    AlarmEditScreen(onClose = { nav.popBackStack() })
                }
                composable(Routes.EVENT_EDIT, arguments = idArg) {
                    EventEditScreen(onClose = { nav.popBackStack() })
                }
            }
        }
    }
}
