package top.lzdogbro.writerobot2.ui.screen

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import top.lzdogbro.writerobot2.AppConfig
import top.lzdogbro.writerobot2.Screen
import top.lzdogbro.writerobot2.model.AnalyzeResult
import java.io.File

/**
 * 历史记录条目：分析结果 + 照片 URI。
 */
data class HistoryEntry(
    val result: AnalyzeResult,
    val photoUri: Uri?,
)

/**
 * 全局批阅历史（内存中，重启丢失）。
 */
object HistoryStore {
    val records = mutableStateListOf<HistoryEntry>()

    fun add(result: AnalyzeResult, photoUri: Uri?, context: Context) {
        // 复制照片到持久存储
        val persistedUri: Uri? = if (photoUri != null) {
            try {
                val dir = File(context.filesDir, "history")
                dir.mkdirs()
                val dest = File(dir, "${result.id}.jpg")
                context.contentResolver.openInputStream(photoUri)?.use { input ->
                    dest.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                Uri.fromFile(dest)
            } catch (_: Exception) {
                photoUri  // fallback to original URI
            }
        } else null

        records.add(0, HistoryEntry(result, persistedUri))
        if (records.size > 50) {
            // 清理旧照片
            val removed = records.removeAt(records.lastIndex)
            removed.photoUri?.let { uri ->
                try { File(uri.path!!).delete() } catch (_: Exception) {}
            }
        }
    }
}

@Composable
fun HistoryScreen(navController: NavHostController) {
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("📋 批阅历史", style = MaterialTheme.typography.headlineMedium)

        Spacer(modifier = Modifier.height(12.dp))

        if (HistoryStore.records.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "暂无记录\n在「批阅」页上传图片判题后这里会显示结果",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(HistoryStore.records) { _, entry ->
                    val record = entry.result
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                // 重新进入批阅预览
                                AppConfig.pendingPreviewUri.value = entry.photoUri
                                AppConfig.pendingAnalyzeResult.value = record
                                navController.navigate(Screen.MarkPreview.route)
                            },
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = record.id,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = "重新批阅",
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text(
                                        text = "重新批阅",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${record.elapsedMs}ms",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Text("✅ ${record.correct}")
                                Text("❌ ${record.wrong}")
                                Text("📝 ${record.total} 题")
                            }

                            if (record.items.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                for (item in record.items.take(3)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (item.isCorrect) Icons.Default.Check else Icons.Default.Close,
                                            contentDescription = null,
                                            tint = if (item.isCorrect)
                                                MaterialTheme.colorScheme.primary
                                            else
                                                MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = item.text.take(40),
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                                if (record.items.size > 3) {
                                    Text(
                                        "… 还有 ${record.items.size - 3} 题",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
