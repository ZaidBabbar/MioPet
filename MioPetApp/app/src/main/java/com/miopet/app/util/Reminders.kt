package com.miopet.app.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.miopet.app.R
import com.miopet.app.core.DAY_MS
import com.miopet.app.core.Reminder
import com.miopet.app.core.ReminderTime
import com.miopet.app.core.ReminderType
import com.miopet.app.core.Repeat
import com.miopet.app.core.fmt
import java.time.ZoneId
import java.util.concurrent.TimeUnit

object Notifier {
    const val CHANNEL = "miopet_reminders"

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "MioPet reminders", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    fun hasPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(ctx: Context, id: Int, title: String, text: String) {
        ensureChannel(ctx)
        if (!hasPermission(ctx)) return
        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
        val pi = PendingIntent.getActivity(ctx, id, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        try {
            ctx.getSystemService(NotificationManager::class.java).notify(id, n)
        } catch (e: SecurityException) {
            // permission revoked while running: ignore
        }
    }
}

object ReminderScheduler {
    private val zone: ZoneId get() = ZoneId.systemDefault()

    /** Schedules (or re-schedules) the next notification for one reminder. */
    fun schedule(ctx: Context, r: Reminder, petName: String) {
        if (!r.enabled) {
            cancel(ctx, r.id)
            return
        }
        val now = System.currentTimeMillis()
        val next = ReminderTime.nextTrigger(r, now, zone)
        if (next == null) {
            cancel(ctx, r.id)
            return
        }
        val req = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(next - now, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    "id" to r.id,
                    "petId" to r.petId,
                    "petName" to petName,
                    "title" to r.title,
                    "type" to r.type.name,
                    "hour" to r.hour,
                    "minute" to r.minute,
                    "repeat" to r.repeat.name,
                    "weekdays" to r.weekdays.joinToString(","),
                    "onceDate" to (r.onceDate ?: -1L)
                )
            )
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("rem_${r.id}", ExistingWorkPolicy.REPLACE, req)
    }

    fun cancel(ctx: Context, reminderId: String) {
        WorkManager.getInstance(ctx).cancelUniqueWork("rem_$reminderId")
    }

    fun cancelAll(ctx: Context) {
        WorkManager.getInstance(ctx).cancelAllWork()
    }

    /** Food stock reminders at 7 and 3 days left. */
    fun scheduleFood(ctx: Context, petId: String, petName: String, daysLeft: Double?) {
        val wm = WorkManager.getInstance(ctx)
        val prefs = ctx.getSharedPreferences("miopet_food", Context.MODE_PRIVATE)
        for (level in listOf(7, 3)) {
            val work = "food_${petId}_$level"
            val flag = "notified_${petId}_$level"
            if (daysLeft == null) {
                wm.cancelUniqueWork(work)
                prefs.edit().remove(flag).apply()
                continue
            }
            if (daysLeft > level) {
                prefs.edit().remove(flag).apply()
                val delay = ((daysLeft - level) * DAY_MS).toLong().coerceAtLeast(1000L)
                val req = OneTimeWorkRequestBuilder<FoodWorker>()
                    .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                    .setInputData(workDataOf("petName" to petName, "level" to level, "petId" to petId))
                    .build()
                wm.enqueueUniqueWork(work, ExistingWorkPolicy.REPLACE, req)
            } else {
                wm.cancelUniqueWork(work)
                if (!prefs.getBoolean(flag, false)) {
                    prefs.edit().putBoolean(flag, true).apply()
                    Notifier.show(ctx, work.hashCode(), "MioPet · $petName", foodText(petName, daysLeft))
                }
            }
        }
    }

    fun foodText(petName: String, daysLeft: Double) =
        "Food for $petName: about ${fmt(daysLeft.coerceAtLeast(0.0))} days left. Estimate only, not nutrition advice."
}

class ReminderWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val d = inputData
        val id = d.getString("id") ?: return Result.success()
        val petName = d.getString("petName") ?: "your pet"
        val title = d.getString("title") ?: "Reminder"
        val type = d.getString("type") ?: ""
        val label = ReminderType.entries.firstOrNull { it.name == type }?.label ?: "Reminder"
        Notifier.show(applicationContext, id.hashCode(), "MioPet · $petName", "$label: $title")

        val repeat = Repeat.entries.firstOrNull { it.name == d.getString("repeat") } ?: Repeat.ONCE
        if (repeat != Repeat.ONCE) {
            val r = Reminder(
                id = id,
                petId = d.getString("petId") ?: "",
                title = title,
                type = ReminderType.entries.firstOrNull { it.name == type } ?: ReminderType.FEEDING,
                hour = d.getInt("hour", 8),
                minute = d.getInt("minute", 0),
                repeat = repeat,
                weekdays = (d.getString("weekdays") ?: "").split(",").mapNotNull { it.toIntOrNull() }.toSet(),
                enabled = true
            )
            ReminderScheduler.schedule(applicationContext, r, petName)
        }
        return Result.success()
    }
}

class FoodWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val petName = inputData.getString("petName") ?: "your pet"
        val level = inputData.getInt("level", 7)
        val petId = inputData.getString("petId") ?: ""
        applicationContext.getSharedPreferences("miopet_food", Context.MODE_PRIVATE)
            .edit().putBoolean("notified_${petId}_$level", true).apply()
        Notifier.show(applicationContext, "food_${petId}_$level".hashCode(), "MioPet · $petName", ReminderScheduler.foodText(petName, level.toDouble()))
        return Result.success()
    }
}
