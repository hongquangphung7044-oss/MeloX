package com.maloxx.android.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.maloxx.android.data.settings.MusicQuality

@Composable
fun SettingsScreen() {
    val container = androidx.compose.ui.platform.LocalContext.current.applicationContext
        as com.maloxx.android.MeloXApplication
    val settings = container.container.settings
    val library = container.container.library
    val libraryState by library.state.collectAsState()

    var showCookieDialog by remember { mutableStateOf(false) }
    var cookieDraft by remember { mutableStateOf("") }
    var qualityDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 16.dp)
    ) {
        item {
            SettingsHeader("账号")
            SettingsRow(
                title = "网易云账号",
                subtitle = libraryState.profile?.nickname ?: "未登录",
                onClick = {
                    cookieDraft = settings.cookie
                    showCookieDialog = true
                }
            )
        }

        item {
            Spacer(Modifier.height(16.dp))
            SettingsHeader("播放")
            SettingsRow(
                title = "音质",
                subtitle = settings.quality.title,
                onClick = { qualityDialog = true }
            )
            SettingsRow(
                title = "上一首重新开始当前歌曲",
                subtitle = if (settings.previousRestartsCurrentSong) "已开启" else "已关闭",
                onClick = {
                    settings.previousRestartsCurrentSong = !settings.previousRestartsCurrentSong
                }
            )
        }

        item {
            Spacer(Modifier.height(16.dp))
            SettingsHeader("歌词")
            SwitchRow(
                title = "显示翻译",
                checked = settings.lyricsTranslationEnabled,
                onCheckedChange = { settings.lyricsTranslationEnabled = it }
            )
            SwitchRow(
                title = "逐字歌词",
                checked = settings.lyricsWordByWord,
                onCheckedChange = { settings.lyricsWordByWord = it }
            )
        }

        item {
            Spacer(Modifier.height(16.dp))
            SettingsHeader("关于")
            SettingsRow(
                title = "MeloX for Android",
                subtitle = "基于 GitHub Actions 构建"
            )
            SettingsRow(
                title = "源项目",
                subtitle = "github.com/youshen2/MaloX"
            )
        }
    }

    if (showCookieDialog) {
        AlertDialog(
            onDismissRequest = { showCookieDialog = false },
            title = { Text("登录网易云") },
            text = {
                Column {
                    Text(
                        "请粘贴 cookie 字符串（包含 MUSIC_U=...）。登录后重启应用以触发音乐库刷新。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = cookieDraft,
                        onValueChange = { cookieDraft = it },
                        placeholder = { Text("MUSIC_U=...") },
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = {
                            settings.cookie = cookieDraft.trim()
                            library.refresh(force = true)
                            showCookieDialog = false
                        })
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        settings.cookie = cookieDraft.trim()
                        library.refresh(force = true)
                        showCookieDialog = false
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showCookieDialog = false }) { Text("取消") }
            }
        )
    }

    if (qualityDialog) {
        AlertDialog(
            onDismissRequest = { qualityDialog = false },
            title = { Text("音质") },
            text = {
                Column {
                    MusicQuality.entries.forEach { quality ->
                        TextButton(
                            onClick = {
                                settings.quality = quality
                                qualityDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                quality.title +
                                    if (quality == settings.quality) " ✓" else "",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { qualityDialog = false }) { Text("关闭") }
            }
        )
    }
}

@Composable
private fun SettingsHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun SettingsRow(title: String, subtitle: String, onClick: (() -> Unit)? = null) {
    val modifier = if (onClick != null) {
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp)
    } else {
        Modifier.fillMaxWidth().padding(16.dp)
    }
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
