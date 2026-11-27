package com.fiyatajani.app.ui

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fiyatajani.app.data.AppSettings
import com.fiyatajani.app.data.Store
import com.fiyatajani.app.model.PricePoint
import com.fiyatajani.app.model.SearchFilter
import com.fiyatajani.app.model.SearchResult
import com.fiyatajani.app.model.TrackType
import com.fiyatajani.app.model.TrackedItem
import com.fiyatajani.app.net.Filters
import com.fiyatajani.app.net.PriceParser
import com.fiyatajani.app.net.SearchEngine
import com.fiyatajani.app.work.Checker
import kotlinx.coroutines.launch
import java.util.UUID

/** Arama ekranı durumu — sekme değişince kaybolmasın diye dışarıda tutulur. */
class SearchVm {
    var query by mutableStateOf("")
    var minText by mutableStateOf("")
    var maxText by mutableStateOf("")
    var strict by mutableStateOf(true)
    var exclude by mutableStateOf("")
    var showFilters by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var searched by mutableStateOf(false)
    var results by mutableStateOf<List<SearchResult>>(emptyList())
    var status by mutableStateOf("")

    fun filter() = SearchFilter(
        minPrice = PriceParser.parseNumber(minText),
        maxPrice = PriceParser.parseNumber(maxText),
        strict = strict,
        exclude = exclude,
    )
}

@Composable
fun SearchScreen(vm: SearchVm) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var trackResult by remember { mutableStateOf<SearchResult?>(null) }
    var trackQuery by remember { mutableStateOf(false) }

    fun doSearch() {
        val q = vm.query.trim()
        if (q.length < 2 || vm.loading) return
        focus.clearFocus()
        vm.loading = true
        scope.launch {
            val res = SearchEngine.search(ctx, q, AppSettings(ctx).enabledSources())
            vm.status = res.joinToString("  •  ") { r ->
                "${r.source.name}: " + (r.error?.let { "hata ($it)" } ?: "${r.items.size}")
            }
            vm.results = Filters.apply(q, res.flatMap { it.items }, vm.filter())
            vm.searched = true
            vm.loading = false
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        item {
            OutlinedTextField(
                value = vm.query,
                onValueChange = { vm.query = it },
                label = { Text("Ürün ara (ör. iphone 15 128gb)") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = { doSearch() }) { Icon(Icons.Default.Search, "Ara") }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { doSearch() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { vm.showFilters = !vm.showFilters }) {
                    Text(if (vm.showFilters) "Filtreleri gizle ▴" else "Filtreler ▾")
                }
                Spacer(Modifier.weight(1f))
                if (vm.searched && vm.query.isNotBlank()) {
                    OutlinedButton(onClick = { trackQuery = true }) { Text("Aramayı takip et") }
                }
            }
        }
        if (vm.showFilters) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row {
                        OutlinedTextField(
                            value = vm.minText, onValueChange = { vm.minText = it },
                            label = { Text("Min ₺") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(
                            value = vm.maxText, onValueChange = { vm.maxText = it },
                            label = { Text("Max ₺") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = vm.exclude, onValueChange = { vm.exclude = it },
                        label = { Text("Hariç tut (ör. kılıf kapak yenilenmiş)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = vm.strict, onCheckedChange = { vm.strict = it })
                        Spacer(Modifier.width(8.dp))
                        Text("Tüm kelimeler başlıkta geçsin", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        if (vm.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (vm.status.isNotBlank() && !vm.loading) {
            item {
                Text(
                    vm.status,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (vm.searched && !vm.loading && vm.results.isEmpty()) {
            item { Text("Sonuç bulunamadı. Filtreleri gevşetmeyi veya 'tüm kelimeler' seçeneğini kapatmayı dene.") }
        }
        itemsIndexed(vm.results) { index, r ->
            ResultCard(
                r = r,
                best = index == 0,
                onOpen = { openUrl(ctx, r.url) },
                onTrack = { trackResult = r },
            )
        }
    }

    trackResult?.let { r ->
        TargetDialog(
            title = "Ürünü takip et",
            askUrl = false,
            info = "${r.title}\nŞu an: ${PriceParser.format(r.price)} (${r.source})",
            onDismiss = { trackResult = null },
            onConfirm = { _, target, drop ->
                val now = System.currentTimeMillis()
                val item = TrackedItem(
                    id = UUID.randomUUID().toString(),
                    type = TrackType.URL,
                    title = r.title,
                    url = r.url,
                    targetPrice = target,
                    notifyOnDrop = drop,
                    lastPrice = r.price,
                    lowestPrice = r.price,
                    lastStore = r.source,
                    lastUrl = r.url,
                    lastChecked = now,
                    history = listOf(PricePoint(now, r.price)),
                )
                Store.add(item)
                trackResult = null
                Toast.makeText(ctx, "Takibe eklendi", Toast.LENGTH_SHORT).show()
                scope.launch { Checker.check(ctx, item) }
            },
        )
    }

    if (trackQuery) {
        val f = vm.filter()
        TargetDialog(
            title = "Aramayı takip et",
            askUrl = false,
            info = "\"${vm.query.trim()}\" tüm kaynaklarda düzenli aranır, filtrelere uyan en ucuz sonuç izlenir." +
                (vm.results.firstOrNull()?.let { "\nŞu anki en ucuz: ${PriceParser.format(it.price)} (${it.source})" } ?: ""),
            onDismiss = { trackQuery = false },
            onConfirm = { _, target, drop ->
                val now = System.currentTimeMillis()
                val best = vm.results.firstOrNull()
                val item = TrackedItem(
                    id = UUID.randomUUID().toString(),
                    type = TrackType.QUERY,
                    title = vm.query.trim(),
                    query = vm.query.trim(),
                    targetPrice = target,
                    notifyOnDrop = drop,
                    minPrice = f.minPrice,
                    maxPrice = f.maxPrice,
                    strictMatch = f.strict,
                    excludeWords = f.exclude,
                    lastPrice = best?.price,
                    lowestPrice = best?.price,
                    lastStore = best?.source ?: "",
                    lastUrl = best?.url ?: "",
                    lastChecked = if (best != null) now else 0,
                    history = best?.let { listOf(PricePoint(now, it.price)) } ?: emptyList(),
                )
                Store.add(item)
                trackQuery = false
                Toast.makeText(ctx, "Arama takibe eklendi", Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@Composable
private fun ResultCard(r: SearchResult, best: Boolean, onOpen: () -> Unit, onTrack: () -> Unit) {
    Card(
        colors = if (best) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        else CardDefaults.cardColors(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            if (best) {
                Text("En uygun", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Text(r.title, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    PriceParser.format(r.price),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(8.dp))
                Text(r.source, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = onOpen) { Text("Aç") }
                TextButton(onClick = onTrack) { Text("Takip et") }
            }
        }
    }
}
