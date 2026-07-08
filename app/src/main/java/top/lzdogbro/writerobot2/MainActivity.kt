package top.lzdogbro.writerobot2

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import top.lzdogbro.writerobot2.ui.navigation.BottomNavBar
import top.lzdogbro.writerobot2.ui.screen.CropScreen
import top.lzdogbro.writerobot2.ui.screen.HistoryScreen
import top.lzdogbro.writerobot2.ui.screen.MarkPreviewScreen
import top.lzdogbro.writerobot2.ui.screen.ProfileScreen
import top.lzdogbro.writerobot2.ui.screen.ReviewScreen
import top.lzdogbro.writerobot2.ui.theme.WriterRobot2Theme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        top.lzdogbro.writerobot2.writebot.WriteRobotController.setupLogFile(this)
        setContent {
            WriterRobot2Theme {
                val navController = rememberNavController()
                Surface(color = MaterialTheme.colorScheme.background) {
                    MainScreen(navController)
                }
            }
        }
    }
}

@Composable
fun MainScreen(navController: NavHostController) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isFullScreen = currentRoute in listOf(Screen.Crop.route, Screen.MarkPreview.route)

    Scaffold(
        bottomBar = {
            if (!isFullScreen) {
                BottomNavBar(navController)
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Review.route,
            modifier = if (isFullScreen) Modifier else Modifier.padding(innerPadding),
        ) {
            composable(Screen.Review.route) {
                ReviewScreen(navController = navController)
            }
            composable(Screen.History.route) { HistoryScreen(navController = navController) }
            composable(Screen.Profile.route) { ProfileScreen() }
            composable(Screen.Crop.route) {
                CropScreen(navController = navController)
            }
            composable(Screen.MarkPreview.route) {
                MarkPreviewScreen(navController = navController)
            }
        }
    }
}

// 路由定义
sealed class Screen(val route: String, val label: String) {
    object Review : Screen("review", "批阅")
    object History : Screen("history", "历史")
    object Profile : Screen("profile", "配置")
    object Crop : Screen("crop", "裁剪")
    object MarkPreview : Screen("mark_preview", "批阅预览")
}
