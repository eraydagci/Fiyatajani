package com.fiyatajani.app.work

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fiyatajani.app.MainActivity
import com.fiyatajani.app.R
import com.fiyatajani.app.data.AppSettings
import com.fiyatajani.app.data.Store
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

/** Arka planda periyodik çalışan fiyat kontrolü. */
class PriceCheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Store.init(applicationContext)
        val items = Store.items.value.filter { it.enabled }
        for (item in items) {
            Checker.check(applicationContext, item)
            delay(1500) // sitelere nazik davran
        }
        return Result.success()
    }
}

object Scheduler {
    private const val WORK = "price_check"

    fun schedule(ctx: Context, replace: Boolean = false) {
        val s = AppSettings(ctx)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (s.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val req = PeriodicWorkRequestBuilder<PriceCheckWorker>(s.intervalMinutes.toLong(), TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            WORK,
            if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            req,
        )
    }
}

object Notifier {
    private const val CHANNEL = "price_alerts"

    fun createChannel(ctx: Context) {
        val ch = NotificationChannel(CHANNEL, "Fiyat uyarıları", NotificationManager.IMPORTANCE_HIGH)
        ch.description = "Hedef fiyata ulaşıldığında veya fiyat düştüğünde"
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    fun hasPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun notify(ctx: Context, id: Int, title: String, text: String, url: String?) {
        if (!hasPermission(ctx)) return
        val intent = if (!url.isNullOrBlank()) Intent(Intent.ACTION_VIEW, Uri.parse(url))
        else Intent(ctx, MainActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(
            ctx, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(text.lineSequence().firstOrNull() ?: text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(id, n)
        } catch (_: SecurityException) {
        }
    }
}
