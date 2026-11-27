package com.fiyatajani.app.ui

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fiyatajani.app.data.AppSettings
import com.fiyatajani.app.model.SourceProfile
import com.fiyatajani.app.work.Notifier
import com.fiyatajani.app.work.Scheduler

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val settings = remember { AppSettings(ctx) }
    var interval by remember { mutableIntStateOf(settings.intervalMinutes) }
    var wifiOnly by remember { mutableStateOf(settings.wifiOnly) }
    var sources by remember { mutableStateOf(settings.sources()) }
    var showAddSource by remember { mutableStateOf(false) }

    val intervals = listOf(15 to "15 dk", 30 to "30 dk", 60 to "1 sa", 180 to "3 sa", 360 to "6 sa", 720 to "12 sa")

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Text("Kontrol sıklığı", style = MaterialTheme.typography.titleMedium) }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(intervals) { (min, label) ->
                    FilterChip(
                        selected = interval == min,
                        onClick = {
                            interval = min
                            settings.intervalMinutes = min
                            Scheduler.schedule(ctx, replace = true)
                        },
                        label = { Text(label) },
                    )
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sadece Wi-Fi'de kontrol et", modifier = Modifier.weight(1f))
                Switch(checked = wifiOnly, onCheckedChange = {
                    wifiOnly = it
                    settings.wifiOnly = it
                    Scheduler.schedule(ctx, replace = true)
                })
            }
        }
        item {
            Text(
                "Android arka plan işlerini en az 15 dakikada bir çalıştırır. Bazı telefonlar (Xiaomi, Huawei, Samsung) " +
                    "pil tasarrufu için uygulamayı durdurabilir; aşağıdan bu uygulamayı \"kısıtlanmamış\" yap.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    try {
                        ctx.startActivity(
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (_: Exception) {
                    }
                }) { Text("Pil ayarları") }
                OutlinedButton(onClick = {
                    if (!Notifier.hasPermission(ctx)) {
                        Toast.makeText(ctx, "Bildirim izni kapalı — sistem ayarlarından aç", Toast.LENGTH_LONG).show()
                    }
                    Notifier.notify(ctx, 1, "Fiyat Ajanı", "Bildirimler çalışıyor ✅", null)
                }) { Text("Test bildirimi") }
            }
        }
        item { HorizontalDivider() }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Arama kaynakları", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { showAddSource = !showAddSource }) {
                    Text(if (showAddSource) "Kapat" else "+ Site ekle")
                }
            }
        }
        if (showAddSource) {
            item {
                AddSourceForm(onAdd = {
                    settings.addCustom(it)
                    sources = settings.sources()
                    showAddSource = false
                })
            }
        }
        items(sources, key = { it.id }) { s ->
            SourceRow(
                s = s,
                onToggle = { on ->
                    settings.setEnabled(s.id, on)
                    sources = settings.sources()
                },
                onDelete = if (s.builtin) null else ({
                    settings.removeCustom(s.id)
                    sources = settings.sources()
                }),
            )
        }
        item {
            Text(
                "Bir site hata veriyorsa (ör. 403) o site bot korumasıyla erişimi engelliyor demektir; kapatabilirsin. " +
                    "Akakçe ve Cimri zaten yüzlerce mağazayı karşılaştırdığı için en geniş kapsamı onlar sağlar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SourceRow(s: SourceProfile, onToggle: (Boolean) -> Unit, onDelete: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(s.name)
            Text(
                s.searchUrl.substringAfter("://").substringBefore("/"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Sil") }
        }
        Switch(checked = s.enabled, onCheckedChange = onToggle)
    }
}

@Composable
private fun AddSourceForm(onAdd: (SourceProfile) -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://www.") }
    var itemSel by remember { mutableStateOf("") }
    var titleSel by remember { mutableStateOf("") }
    var priceSel by remember { mutableStateOf("") }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Sitede bir arama yap, adres çubuğundaki linki kopyala ve aranan kelimenin yerine {q} yaz. " +
                    "Seçiciler boş kalırsa otomatik ayrıştırma kullanılır.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedTextField(name, { name = it }, label = { Text("Site adı") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(url, { url = it }, label = { Text("Arama linki ({q} içermeli)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(itemSel, { itemSel = it }, label = { Text("Ürün kartı CSS (isteğe bağlı)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row {
                OutlinedTextField(titleSel, { titleSel = it }, label = { Text("Başlık CSS") }, singleLine = true, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(6.dp))
                OutlinedTextField(priceSel, { priceSel = it }, label = { Text("Fiyat CSS") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Button(
                enabled = name.isNotBlank() && url.startsWith("http") && url.contains("{q}"),
                onClick = {
                    onAdd(
                        SourceProfile(
                            id = "custom_" + System.currentTimeMillis(),
                            name = name.trim(),
                            searchUrl = url.trim(),
                            itemSelector = itemSel.trim(),
                            titleSelector = titleSel.trim(),
                            priceSelector = priceSel.trim(),
                        )
                    )
                },
            ) { Text("Ekle") }
        }
    }
}
