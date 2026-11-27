package com.fiyatajani.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fiyatajani.app.data.Store
import com.fiyatajani.app.model.TrackType
import com.fiyatajani.app.model.TrackedItem
import com.fiyatajani.app.net.PriceParser
import com.fiyatajani.app.work.Checker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.UUID

private val timeFmt = SimpleDateFormat("dd.MM HH:mm", PriceParser.TR)

@Composable
fun TrackScreen(sharedUrl: MutableState<String?>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val list by Store.items.collectAsState()
    val checking = remember { mutableStateMapOf<String, Boolean>() }
    var showAdd by remember { mutableStateOf(false) }
    var addUrl by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<TrackedItem?>(null) }
    var deleting by remember { mutableStateOf<TrackedItem?>(null) }

    LaunchedEffect(sharedUrl.value) {
        sharedUrl.value?.let {
            addUrl = it
            showAdd = true
            sharedUrl.value = null
        }
    }

    fun checkNow(item: TrackedItem) {
        if (checking[item.id] == true) return
        checking[item.id] = true
        scope.launch {
            Checker.check(ctx, item)
            checking.remove(item.id)
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Takip listesi (${list.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (list.isNotEmpty()) {
                        FilledTonalButton(onClick = {
                            scope.launch {
                                for (t in Store.items.value) {
                                    checkNow(t)
                                    delay(700)
                                }
                            }
                        }) { Text("Hepsini kontrol et") }
                    }
                }
            }
            if (list.isEmpty()) {
                item {
                    Text(
                        "Henüz takip yok.\n\n• Ara sekmesinden bir ürünü veya aramanın tamamını takibe al\n" +
                            "• + ile ürün linki yapıştır\n" +
                            "• Trendyol, Hepsiburada vb. uygulamada Paylaş → Fiyat Ajanı",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(list, key = { it.id }) { item ->
                TrackCard(
                    item = item,
                    busy = checking[item.id] == true,
                    onRefresh = { checkNow(item) },
                    onEdit = { editing = item },
                    onOpen = { openUrl(ctx, item.lastUrl.ifBlank { item.url }) },
                    onDelete = { deleting = item },
                )
            }
        }
        FloatingActionButton(
            onClick = { addUrl = ""; showAdd = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) { Icon(Icons.Default.Add, "Link ekle") }
    }

    if (showAdd) {
        TargetDialog(
            title = "Link ile takip",
            askUrl = true,
            initialUrl = addUrl,
            info = "Yurt içindeki herhangi bir mağazanın ürün sayfası linkini yapıştır.",
            onDismiss = { showAdd = false },
            onConfirm = { url, target, drop ->
                val item = TrackedItem(
                    id = UUID.randomUUID().toString(),
                    type = TrackType.URL,
                    title = "",
                    url = url,
                    targetPrice = target,
                    notifyOnDrop = drop,
                )
                Store.add(item)
                showAdd = false
                checkNow(item)
            },
        )
    }

    editing?.let { e ->
        TargetDialog(
            title = "Hedefi düzenle",
            askUrl = false,
            initialTarget = e.targetPrice,
            initialDrop = e.notifyOnDrop,
            info = e.title.ifBlank { e.url },
            onDismiss = { editing = null },
            onConfirm = { _, target, drop ->
                Store.get(e.id)?.let { Store.update(it.copy(targetPrice = target, notifyOnDrop = drop)) }
                editing = null
            },
        )
    }

    deleting?.let { d ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Silinsin mi?") },
            text = { Text(d.title.ifBlank { d.url }, maxLines = 3) },
            confirmButton = { TextButton(onClick = { Store.remove(d.id); deleting = null }) { Text("Sil") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("İptal") } },
        )
    }
}

@Composable
private fun TrackCard(
    item: TrackedItem,
    busy: Boolean,
    onRefresh: () -> Unit,
    onEdit: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val reached = item.targetPrice != null && item.lastPrice != null && item.lastPrice <= item.targetPrice
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(
                (if (item.type == TrackType.QUERY) "🔎 Arama • " else "🔗 Link • ") + item.lastStore,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                item.title.ifBlank { item.url },
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        PriceParser.format(item.lastPrice),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (reached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "En düşük: ${PriceParser.format(item.lowestPrice)}" +
                            (item.targetPrice?.let { "  •  Hedef: ${PriceParser.format(it)}" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                if (item.history.size >= 2) {
                    Sparkline(item.history.takeLast(40), Modifier.width(90.dp).height(36.dp))
                }
            }
            if (item.lastError.isNotBlank()) {
                Text("⚠ ${item.lastError}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (item.lastChecked > 0) "Son kontrol: ${timeFmt.format(Date(item.lastChecked))}" else "Henüz kontrol edilmedi",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (busy) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(14.dp))
                } else {
                    IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, "Şimdi kontrol et") }
                }
                IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Hedef") }
                IconButton(onClick = onOpen) { Icon(Icons.Default.Share, "Aç") }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Sil") }
            }
        }
    }
}
