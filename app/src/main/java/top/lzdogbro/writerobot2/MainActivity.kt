package top.lzdogbro.writerobot2

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import top.lzdogbro.writerobot2.ui.theme.WriterRobot2Theme
import top.lzdogbro.writerobot2.ui.navigation.BottomNavBar
import top.lzdogbro.writerobot2.ui.screen.HistoryScreen
import top.lzdogbro.writerobot2.ui.screen.ProfileScreen
import top.lzdogbro.writerobot2.ui.screen.ReviewScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WriterRobot2Theme {
                val navController = rememberNavController()
                Surface(
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen(navController)
                }
            }
        }
    }
}

@Composable
fun MainScreen(navController: NavHostController) {
    NavHost(
        navController = navController,
        startDestination = Screen.Review.route,
        modifier = Modifier.padding()
    ) {
        composable(Screen.Review.route) { ReviewScreen() }
        composable(Screen.History.route) { HistoryScreen() }
        composable(Screen.Profile.route) { ProfileScreen() }
    }
}

// 路由定义
sealed class Screen(val route: String, val label: String) {
    object Review : Screen("review", "批阅")
    object History : Screen("history", "历史")
    object Profile : Screen("profile", "我")
}