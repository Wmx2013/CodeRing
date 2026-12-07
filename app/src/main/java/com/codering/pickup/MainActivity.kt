package com.codering.pickup

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codering.pickup.capture.CodeParser
import com.codering.pickup.data.CodeStore
import com.codering.pickup.model.CodeItem
import com.codering.pickup.sync.SyncCore
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Brand = Color(0xFF1F6FEB)
private val BrandLight = Color(0xFF3D8BFF)
private val PageBg = Color(0xFFF3F5F9)
private val TextMain = Color(0xFF14181F)
private val TextSub = Color(0xFF7A828E)
private val AccentPickup = Color(0xFF1F6FEB)
private val AccentMeal = Color(0xFFF2994A)
private val AccentEvent = Color(0xFF9B51E0)
private val AccentOther = Color(0xFF5F6B7A)

class MainActivity : ComponentActivity() {

    private val requestSms = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private val requestNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SyncCore.init(this)
        requestNotify.launch(Manifest.permission.POST_NOTIFICATIONS)

        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Brand,
                    background = PageBg,
                    surface = Color.White,
                )
            ) {
                CodeRingScreen(onRequestSms = { requestSms.launch(Manifest.permission.RECEIVE_SMS) })
            }
        }
    }
}

private data class Category(val key: String, val label: String)

private val CATEGORIES = listOf(
    Category("all", "全部"),
    Category("pickup", "快递"),
    Category("meal", "取餐"),
    Category("event", "演出"),
    Category("other", "其他"),
)

@Composable
private fun CodeRingScreen(onRequestSms: () -> Unit) {
    val context = LocalContext.current
    val store = remember { CodeStore(context) }

    var tick by remember { mutableIntStateOf(0) }
    var version by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf("all") }
    var showAdd by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1500)
            tick += 1
        }
    }

    val codes = remember(tick, version) { store.items() }
    val enabled = remember(tick, version) { store.enabled }
    val notificationGranted = remember(tick) { hasNotificationAccess(context, context.packageName) }
    val visible = remember(codes, filter) {
        if (filter == "all") codes else codes.filter { it.kind == filter }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(PageBg)
    ) {
        Column(Modifier.fillMaxSize()) {
            Header(status = SyncCore.status, total = codes.size)

            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                ActionCard(
                    enabled = enabled,
                    notificationGranted = notificationGranted,
                    onToggleEnabled = { store.enabled = it; version += 1; if (it) SyncCore.push() },
                    onNotification = {
                        runCatching {
                            context.startActivity(
                                Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    onSync = { SyncCore.push() },
                    onBandPermission = { SyncCore.requestPermission() },
                    onLaunchBand = { SyncCore.launchBand() },
                    onSms = onRequestSms,
                )

                Spacer(Modifier.height(14.dp))

                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CATEGORIES.forEach { category ->
                        val count = if (category.key == "all") codes.size else codes.count { it.kind == category.key }
                        FilterChip(
                            selected = filter == category.key,
                            onClick = { filter = category.key },
                            label = {
                                Text(
                                    if (count > 0) "${category.label} $count" else category.label,
                                    fontSize = 13.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Brand,
                                selectedLabelColor = Color.White,
                                containerColor = Color.White,
                            ),
                            shape = RoundedCornerShape(20.dp),
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                if (visible.isEmpty()) {
                    EmptyState(filter)
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 96.dp)
                    ) {
                        items(visible, key = { it.key + it.atMs }) { item ->
                            CodeCard(
                                item = item,
                                onToggleUsed = {
                                    if (item.used) store.markUnused(item.key) else store.markUsed(item.key)
                                    version += 1
                                    SyncCore.push()
                                },
                                onDelete = {
                                    store.remove(item.key)
                                    version += 1
                                    SyncCore.push()
                                }
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAdd = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
            containerColor = Brand,
            contentColor = Color.White,
            shape = CircleShape,
        ) {
            Text("+", fontSize = 26.sp, fontWeight = FontWeight.Light)
        }
    }

    if (showAdd) {
        AddDialog(
            onDismiss = { showAdd = false },
            onSave = { code, source, kind ->
                store.add(
                    CodeItem(
                        code = code,
                        source = source.ifBlank { "手动" },
                        kind = kind,
                        atMs = System.currentTimeMillis(),
                    )
                )
                version += 1
                showAdd = false
                SyncCore.push()
            }
        )
    }
}

@Composable
private fun Header(status: String, total: Int) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Brand, BrandLight)))
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("码环", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.width(8.dp))
                Text(
                    "CodeRing",
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 8.dp)
                )
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.18f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(status, fontSize = 11.sp, color = Color.White)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (total > 0) "共 $total 条待取 · 抬腕即看" else "取件码 · 取餐码 · 演出票，抬腕即看",
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun ActionCard(
    enabled: Boolean,
    notificationGranted: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onNotification: () -> Unit,
    onSync: () -> Unit,
    onBandPermission: () -> Unit,
    onLaunchBand: () -> Unit,
    onSms: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (notificationGranted) Color(0xFF29B36B) else Color(0xFFE5533D))
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (notificationGranted) "通知读取已授权" else "未授权通知读取，收不到码",
                    fontSize = 13.sp,
                    color = if (notificationGranted) TextMain else Color(0xFFD3452F),
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.weight(1f))
                Text("自动同步", fontSize = 12.sp, color = TextSub)
                Spacer(Modifier.width(6.dp))
                Switch(checked = enabled, onCheckedChange = onToggleEnabled)
            }

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallAction("通知权限", onNotification)
                SmallAction("立即同步", onSync)
                SmallAction("手环授权", onBandPermission)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallAction("打开手环", onLaunchBand)
                SmallAction("允许读短信", onSms)
            }
        }
    }
}

@Composable
private fun SmallAction(text: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Brand),
    ) {
        Text(text, fontSize = 12.sp)
    }
}

@Composable
private fun EmptyState(filter: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("暂无", fontSize = 34.sp, color = Color(0xFFD5DAE2), fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text(
            if (filter == "all") "收到取件短信或驿站、外卖通知后会自动出现在这里"
            else "这一类还没有码，换个分类看看",
            fontSize = 13.sp,
            color = TextSub
        )
    }
}

@Composable
private fun CodeCard(item: CodeItem, onToggleUsed: () -> Unit, onDelete: () -> Unit) {
    val accent = when (item.kind) {
        "pickup" -> AccentPickup
        "meal" -> AccentMeal
        "event" -> AccentEvent
        else -> AccentOther
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(
                Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accent)
            )
            Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.code,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = if (item.used) Color(0xFFA8AEB8) else TextMain,
                        textDecoration = if (item.used) TextDecoration.LineThrough else TextDecoration.None,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(accent.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            CodeParser.kindLabel(item.kind),
                            fontSize = 10.sp,
                            color = accent,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "${item.source} · ${formatTime(item.atMs)}" + if (item.used) " · 已取" else "",
                    fontSize = 12.sp,
                    color = TextSub
                )
                Row {
                    TextButton(
                        onClick = onToggleUsed,
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            if (item.used) "标记未取" else "标记已取",
                            fontSize = 12.sp,
                            color = accent
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    TextButton(
                        onClick = onDelete,
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("删除", fontSize = 12.sp, color = TextSub)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddDialog(onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var code by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("pickup") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text("手动添加一条", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("取件码 / 取餐码 / 票码") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "pickup" to "快递",
                        "meal" to "取餐",
                        "event" to "演出",
                        "other" to "其他",
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = kind == key,
                            onClick = { kind = key },
                            label = { Text(label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Brand,
                                selectedLabelColor = Color.White,
                            ),
                            shape = RoundedCornerShape(16.dp),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = source,
                    onValueChange = { source = it },
                    label = { Text("来源（可选，如菜鸟驿站）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = code.trim()
                    if (trimmed.isNotEmpty()) onSave(trimmed, source.trim(), kind)
                },
                enabled = code.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
            ) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = TextSub) }
        }
    )
}

private fun formatTime(ms: Long): String =
    if (ms <= 0L) "" else SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ms))

private fun hasNotificationAccess(context: Context, packageName: String): Boolean {
    return try {
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        enabled?.contains(packageName) == true
    } catch (t: Throwable) {
        false
    }
}
