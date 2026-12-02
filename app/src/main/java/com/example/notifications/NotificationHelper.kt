package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.NotificationCategory
import com.example.localization.localizedDescription
import com.example.localization.localizedTitle

object NotificationIntentExtras {
    const val EXTRA_NAV_ROUTE = "aqar_extra_nav_route"
    const val EXTRA_NOTIFICATION_LOG_ID = "aqar_extra_notification_log_id"
    const val EXTRA_DEDUP_KEY = "aqar_extra_dedup_key"
    const val EXTRA_TARGET_ENTITY_ID = "aqar_extra_target_entity_id"
    const val EXTRA_TENANT_ID = "aqar_extra_tenant_id"
    const val EXTRA_INSTALLMENT_ID = "aqar_extra_installment_id"
    const val EXTRA_PAYMENT_ID = "aqar_extra_payment_id"
    const val EXTRA_CATEGORY = "aqar_extra_category"
}

enum class NotificationPermissionState {
    GRANTED,
    RUNTIME_PERMISSION_REQUIRED,
    SYSTEM_DISABLED
}

object NotificationPermissionHelper {

    fun requiresRuntimePermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun hasPostNotificationPermission(context: Context): Boolean {
        if (!requiresRuntimePermission()) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun areSystemNotificationsEnabled(context: Context): Boolean {
        return try {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        } catch (_: Exception) {
            true
        }
    }

    fun canDispatchSystemNotifications(context: Context): Boolean {
        return hasPostNotificationPermission(context) && areSystemNotificationsEnabled(context)
    }

    fun resolvePermissionState(context: Context): NotificationPermissionState {
        return when {
            !hasPostNotificationPermission(context) -> NotificationPermissionState.RUNTIME_PERMISSION_REQUIRED
            !areSystemNotificationsEnabled(context) -> NotificationPermissionState.SYSTEM_DISABLED
            else -> NotificationPermissionState.GRANTED
        }
    }

    fun buildAppNotificationSettingsIntent(context: Context): Intent {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.fromParts("package", context.packageName, null)
            }
        }
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

object NotificationChannelHelper {

    fun ensureChannels(context: Context, languageCode: String = "ar") {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val channels = NotificationCategory.entries.map { category ->
            val importance = when (category) {
                NotificationCategory.RENT_PAYMENT,
                NotificationCategory.CONTRACT_EXPIRY -> NotificationManager.IMPORTANCE_HIGH
                NotificationCategory.TASK_REMINDER,
                NotificationCategory.MAINTENANCE -> NotificationManager.IMPORTANCE_DEFAULT
            }
            NotificationChannel(
                category.channelId,
                category.localizedTitle(languageCode),
                importance
            ).apply {
                description = category.localizedDescription(languageCode)
                enableVibration(true)
                setShowBadge(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        }
        manager.createNotificationChannels(channels)
    }
}

interface SystemNotificationPoster {
    fun postNotification(context: Context, item: ScheduledNotificationItem): Boolean
    fun cancelNotification(context: Context, notificationId: Int)
}

object AndroidSystemNotificationPoster : SystemNotificationPoster {

    private const val ACCENT_COLOR_EMERALD = 0xFF064E3B.toInt()

    fun buildTapIntent(context: Context, item: ScheduledNotificationItem): Intent {
        val resolvedTenantId = item.tenantId
            ?: item.targetRoute.takeIf { it.startsWith("tenant_detail/") }
                ?.removePrefix("tenant_detail/")
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
        val resolvedInstallmentId = item.installmentId?.takeIf { it > 0L }
        val resolvedPaymentId = item.paymentId?.takeIf { it > 0L }
            ?: item.targetEntityId?.takeIf { it > 0L && item.category == NotificationCategory.RENT_PAYMENT }

        return Intent(context, MainActivity::class.java).apply {
            action = "com.example.notifications.OPEN_${item.dedupKey}"
            data = Uri.Builder()
                .scheme("aqarplus")
                .authority("notification")
                .appendPath(item.category.name.lowercase())
                .appendQueryParameter("dedupKey", item.dedupKey)
                .appendQueryParameter("notifId", item.notificationId.toString())
                .apply {
                    item.targetEntityId?.let { appendQueryParameter("targetEntityId", it.toString()) }
                    resolvedTenantId?.let { appendQueryParameter("tenantId", it.toString()) }
                    resolvedInstallmentId?.let { appendQueryParameter("installmentId", it.toString()) }
                    resolvedPaymentId?.let { appendQueryParameter("paymentId", it.toString()) }
                }
                .build()
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(NotificationIntentExtras.EXTRA_NAV_ROUTE, item.targetRoute)
            putExtra(NotificationIntentExtras.EXTRA_DEDUP_KEY, item.dedupKey)
            putExtra(NotificationIntentExtras.EXTRA_CATEGORY, item.category.name)
            item.targetEntityId?.let { putExtra(NotificationIntentExtras.EXTRA_TARGET_ENTITY_ID, it) }
            resolvedTenantId?.let { putExtra(NotificationIntentExtras.EXTRA_TENANT_ID, it) }
            resolvedInstallmentId?.let { putExtra(NotificationIntentExtras.EXTRA_INSTALLMENT_ID, it) }
            resolvedPaymentId?.let { putExtra(NotificationIntentExtras.EXTRA_PAYMENT_ID, it) }
        }
    }

    fun buildTapPendingIntent(context: Context, item: ScheduledNotificationItem): PendingIntent {
        val tapIntent = buildTapIntent(context, item)
        return PendingIntent.getActivity(
            context,
            item.notificationId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    override fun postNotification(context: Context, item: ScheduledNotificationItem): Boolean {
        if (!NotificationPermissionHelper.canDispatchSystemNotifications(context)) {
            return false
        }
        NotificationChannelHelper.ensureChannels(context)

        val pendingIntent = buildTapPendingIntent(context, item)

        val priority = when (item.category) {
            NotificationCategory.RENT_PAYMENT,
            NotificationCategory.CONTRACT_EXPIRY -> NotificationCompat.PRIORITY_HIGH
            NotificationCategory.TASK_REMINDER,
            NotificationCategory.MAINTENANCE -> NotificationCompat.PRIORITY_DEFAULT
        }

        val notification = NotificationCompat.Builder(context, item.category.channelId)
            .setSmallIcon(R.drawable.ic_notification_aqar)
            .setContentTitle(item.title)
            .setContentText(item.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.body))
            .setColor(ACCENT_COLOR_EMERALD)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(priority)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setWhen(item.triggerAtMillis)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(item.notificationId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override fun cancelNotification(context: Context, notificationId: Int) {
        try {
            NotificationManagerCompat.from(context).cancel(notificationId)
        } catch (_: Exception) {
            // Ignore cancellation errors on restricted environments
        }
    }
}
