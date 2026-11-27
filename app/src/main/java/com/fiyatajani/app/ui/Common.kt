package com.fiyatajani.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fiyatajani.app.model.PricePoint
import com.fiyatajani.app.net.PriceParser

fun openUrl(ctx: Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
    }
}

/** Takip ekleme / düzenleme penceresi. */
@Composable
fun TargetDialog(
    title: String,
    askUrl: Boolean,
    initialUrl: String = "",
    initialTarget: Double? = null,
    initialDrop: Boolean = true,
    info: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (url: String, target: Double?, notifyDrop: Boolean) -> Unit,
) {
    var url by remember { mutableStateOf(initialUrl) }
    var target by remember { mutableStateOf(initialTarget?.let { PriceParser.plain(it) } ?: "") }
    var drop by remember { mutableStateOf(initialDrop) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (info != null) {
                    Text(info, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                }
                if (askUrl) {
                    OutlinedTextField(
                        value = url, onValueChange = { url = it },
                        label = { Text("Ürün linki") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = target, onValueChange = { target = it },
                    label = { Text("Hedef fiyat ₺ (isteğe bağlı)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = drop, onCheckedChange = { drop = it })
                    Text("Her fiyat düşüşünde bildir")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !askUrl || url.trim().startsWith("http"),
                onClick = { onConfirm(url.trim(), PriceParser.parseNumber(target), drop) },
            ) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("İptal") } },
    )
}

@Composable
fun Sparkline(points: List<PricePoint>, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        if (points.size < 2) return@Canvas
        val min = points.minOf { it.price }
        val max = points.maxOf { it.price }
        val range = (max - min).takeIf { it > 0 } ?: 1.0
        val path = Path()
        points.forEachIndexed { i, p ->
            val x = size.width * i / (points.size - 1)
            val y = size.height - ((p.price - min) / range * size.height).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 2.dp.toPx()))
    }
}
