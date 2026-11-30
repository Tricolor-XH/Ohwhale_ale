package com.xuanhong.whale

import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xuanhong.whale.data.ThemeStyle
import com.xuanhong.whale.ui.ChatScreen
import com.xuanhong.whale.ui.CircleIconButton
import com.xuanhong.whale.ui.LocalSkin
import com.xuanhong.whale.ui.PersonalizeScreen
import com.xuanhong.whale.ui.SettingsScreen
import com.xuanhong.whale.ui.Skin
import com.xuanhong.whale.ui.SparkleIcon
import com.xuanhong.whale.ui.WhaleArt
import com.xuanhong.whale.ui.WhaleTheme
import com.xuanhong.whale.vm.ChatViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        setContent {
            val vm: ChatViewModel = viewModel()
            val settings by vm.store.state.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val dark = when (settings.darkMode) {
                "dark" -> true
                "light" -> false
                else -> systemDark
            }
            WhaleTheme(style = settings.theme, dark = dark, background = settings.background) {
                WhaleRoot(vm)
            }
        }
    }
}

@Composable
private fun WhaleRoot(vm: ChatViewModel) {
    val settings by vm.store.state.collectAsStateWithLifecycle()
    val skin = LocalSkin.current
    val ctx = LocalContext.current
    var showSettings by remember { mutableStateOf(false) }
    var showPersonalize by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(vm.toast) {
        vm.toast?.let {
            Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show()
            vm.toast = null
        }
    }

    // 返回键逐层退：个性化 → 设置 → 抽屉，都没有才交给系统退出
    androidx.activity.compose.BackHandler(
        enabled = showPersonalize || showSettings || drawerState.isOpen
    ) {
        when {
            showPersonalize -> showPersonalize = false
            showSettings -> showSettings = false
            drawerState.isOpen -> scope.launch { drawerState.close() }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        scrimColor = Color.Black.copy(alpha = 0.22f),
        drawerContent = {
            DrawerPanel(
                vm = vm,
                skin = skin,
                onClose = { scope.launch { drawerState.close() } },
                onSettings = {
                    scope.launch { drawerState.close() }
                    showSettings = true
                },
            )
        },
    ) {
        when {
            showPersonalize -> PersonalizeScreen(
                settings = settings,
                store = vm.store,
                skin = skin,
                onBack = { showPersonalize = false },
            )

            showSettings -> SettingsScreen(
                settings = settings,
                store = vm.store,
                vm = vm,
                onBack = { showSettings = false },
                onClearHistory = { vm.clearAll() },
                onPersonalize = { showPersonalize = true },
            )

            else -> ChatScreen(
                vm = vm,
                settings = settings,
                onOpenDrawer = { scope.launch { drawerState.open() } },
                onOpenSettings = { showSettings = true },
            )
        }
    }
}

@Composable
private fun DrawerPanel(
    vm: ChatViewModel,
    skin: Skin,
    onClose: () -> Unit,
    onSettings: () -> Unit,
) {
    ModalDrawerSheet(
        modifier = Modifier
            .width(294.dp)
            .fillMaxHeight(),
        drawerContainerColor = skin.sheetBg,
        drawerShape = RoundedCornerShape(topEnd = 22.dp, bottomEnd = 22.dp),
    ) {
        Column(
            Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (skin.style == ThemeStyle.GEMINI) {
                    SparkleIcon(skin.accent, 22.dp)
                } else {
                    WhaleArt(width = 46.dp)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        "哦鲸鲸",
                        color = skin.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        vm.store.state.value.model.ifBlank { "未选模型" },
                        color = skin.faint,
                        fontSize = 10.5.sp,
                    )
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(skin.accentSoft)
                    .clickable {
                        vm.newChat()
                        onClose()
                    }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Add, null, tint = skin.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("新对话", color = skin.accent, fontSize = 13.5.sp)
            }

            Spacer(Modifier.height(14.dp))
            Text(
                "历史会话",
                color = skin.faint,
                fontSize = 11.sp,
                modifier = Modifier.padding(start = 20.dp, bottom = 6.dp),
            )

            LazyColumn(Modifier.weight(1f)) {
                items(vm.conversations, key = { it.id }) { c ->
                    val active = c.id == vm.currentId
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 1.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) skin.accentSoft else Color.Transparent)
                            .clickable {
                                vm.open(c.id)
                                onClose()
                            }
                            .padding(start = 10.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            c.title,
                            color = if (active) skin.accent else skin.chipText,
                            fontSize = 13.sp,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { vm.delete(c.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Delete, null,
                                tint = skin.faint, modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(skin.chipBg)
                    .clickable { onSettings() }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Settings, null, tint = skin.sub, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("设置", color = skin.chipText, fontSize = 13.5.sp)
            }
        }
    }
}
