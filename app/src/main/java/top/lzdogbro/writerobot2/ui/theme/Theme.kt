package top.lzdogbro.writerobot2.ui.theme

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@RequiresApi(Build.VERSION_CODES.S)
@Composable
fun WriterRobot2Theme(content: @Composable () -> Unit) {
    val colorScheme = dynamicLightColorScheme(LocalContext.current)
    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}