package top.lzdogbro.writerobot2.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import top.lzdogbro.writerobot2.Screen

@Composable
fun BottomNavBar(navController: NavHostController) {
    val items = listOf(
        Triple(Screen.Review, Icons.Default.Edit, Screen.Review.label),
        Triple(Screen.History, Icons.Default.List, Screen.History.label),
        Triple(Screen.Profile, Icons.Default.Person, Screen.Profile.label),
    )

    NavigationBar {
        val navBackStackEntry = navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry.value?.destination?.route

        items.forEach { (screen, icon, label) ->
            NavigationBarItem(
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label) },
                selected = currentRoute == screen.route,
                onClick = {
                    navController.navigate(screen.route) {
                        popUpTo(navController.graph.startDestinationId)
                        launchSingleTop = true
                    }
                },
            )
        }
    }
}
