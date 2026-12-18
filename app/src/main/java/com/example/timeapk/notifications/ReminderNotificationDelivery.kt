package com.example.timeapk.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.graphics.scale
import com.example.timeapk.LocaleUtils
import com.example.timeapk.MainActivity
import com.example.timeapk.R
import com.example.timeapk.TimeApplication
import com.example.timeapk.data.Event
import com.example.timeapk.data.canArchiveOn
import com.example.timeapk.data.resolvedRemindLeadDays
import com.example.timeapk.permissions.canPostEventReminderNotifications
import com.example.timeapk.permissions.canPostMilestoneNotifications
import com.example.timeapk.ui.common.EventImageStore
import com.example.timeapk.ui.common.categoryLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Notification delivery shared by the WorkManager workers and the exact-alarm receiver.
 * Always re-reads the event by id so renamed or rescheduled events show current data.
 */
internal object ReminderNotificationDelivery {
    private const val TAG = "ReminderDelivery"
    const val EVENT_CHANNEL_ID = "countdown_reminder"
    const val MILESTONE_CHANNEL_ID = "milestone_reminder"
    const val GROUP_KEY = "com.example.timeapk.REMINDERS"
    const val EVENT_NOTIFICATION_ID_BASE = 1000
    const val MILESTONE_NOTIFICATION_ID_BASE = 100000
    const val GROUP_SUMMARY_NOTIFICATION_ID = 999
    const val EXTRA_OPEN_EVENT_ID = MainActivity.EXTRA_OPEN_EVENT_ID
    const val EXTRA_OPEN_SHARE_EVENT_ID = MainActivity.EXTRA_OPEN_SHARE_EVENT_ID
    const val EXTRA_OPEN_SHARE = MainActivity.EXTRA_OPEN_SHARE
    const val SNOOZE_DELAY_MINUTES = 60L
    private const val LARGE_ICON_MAX_EDGE_PX = 256
    private const val ACTION_REQUEST_CODE_SHARE_OFFSET = 200_000
    private const val ACTION_REQUEST_CODE_SNOOZE_OFFSET = 400_000
    private const val ACTION_REQUEST_CODE_ARCHIVE_OFFSET = 600_000
    private const val SEAL_COLOR = 0xFFA3462A.toInt()
    private const val CLOCK_JITTER_TOLERANCE_MILLIS = 120_000L

    /** Creates or refreshes both channels so names and descriptions stay aligned with the active app language. */
    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val localized = LocaleUtils.localizedContext(context)
        ensureChannel(
            nm = nm,
            channelId = EVENT_CHANNEL_ID,
            channelName = localized.getString(R.string.notification_channel_name),
            channelDescription = localized.getString(R.string.notification_channel_desc)
        )
        ensureChannel(
            nm = nm,
            channelId = MILESTONE_CHANNEL_ID,
            channelName = localized.getString(R.string.milestone_notification_channel_name),
            channelDescription = localized.getString(R.string.milestone_notification_channel_desc)
        )
    }

    fun templates(context: Context): ReminderNotificationTemplates {
        val res = context.resources
        return ReminderNotificationTemplates(
            today = res.getString(R.string.notification_text_today),
            joinFormat = res.getString(R.string.notification_text_join_format),
            datePattern = res.getString(R.string.notification_date_pattern),
            locale = res.configuration.locales[0],
            daysLeft = { days -> res.getQuantityString(R.plurals.notification_days_left, days, days) },
            milestoneElapsed = { days ->
                val quantity = days.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                res.getQuantityString(R.plurals.notification_milestone_elapsed, quantity, days)
            },
            milestoneMark = { days ->
                val quantity = days.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                res.getQuantityString(R.plurals.notification_milestone_mark, quantity, days)
            }
        )
    }

    /** Returns true when a notification was posted. */
    suspend fun deliverEventReminder(
        context: Context,
        eventId: Int,
        fallbackTitle: String,
        workDaysLeft: Int,
        triggerAtMillis: Long
    ): Boolean {
        if (!context.canPostEventReminderNotifications()) return false
        val decision = decide(context, eventId, fallbackTitle) { it.remindEnabled }
        if (decision !is ReminderDeliveryDecision.Deliver) return false

        val localized = LocaleUtils.localizedContext(context)
        val templates = templates(localized)
        val referenceDate = referenceDate(triggerAtMillis)
        val occurrenceDate = referenceDate.plusDays(workDaysLeft.toLong())
        decision.event?.let { event ->
            if (workDaysLeft !in event.resolvedRemindLeadDays() ||
                computeOccurrenceOnOrAfter(event, occurrenceDate) != occurrenceDate
            ) return false
        }
        val text = ReminderNotificationTextPolicy.countdownText(templates, workDaysLeft, occurrenceDate)
        post(
            context = localized,
            channelId = EVENT_CHANNEL_ID,
            channelName = localized.getString(R.string.notification_channel_name),
            channelDescription = localized.getString(R.string.notification_channel_desc),
            notificationId = EVENT_NOTIFICATION_ID_BASE + eventId,
            eventId = eventId,
            event = decision.event,
            content = ReminderNotificationTextPolicy.content(decision.title, text, decision.note),
            isMilestone = false,
            daysLeft = workDaysLeft
        )
        return true
    }

    suspend fun deliverMilestoneReminder(
        context: Context,
        eventId: Int,
        fallbackTitle: String,
        milestoneLabel: String,
        milestoneDays: Long?,
        milestoneYears: Int?,
        daysLeft: Int
    ): Boolean {
        if (!context.canPostMilestoneNotifications()) return false
        val milestoneEnabled = (context.applicationContext as? TimeApplication)
            ?.userPrefs?.milestoneRemindEnabledFlow?.first() ?: true
        if (!milestoneEnabled) return false
        val decision = decide(context, eventId, fallbackTitle) { true }
        if (decision !is ReminderDeliveryDecision.Deliver) return false

        val localized = LocaleUtils.localizedContext(context)
        val text = ReminderNotificationTextPolicy.milestoneText(
            templates = templates(localized),
            daysLeft = daysLeft,
            milestoneDays = milestoneDays,
            milestoneYears = milestoneYears,
            label = milestoneLabel
        )
        post(
            context = localized,
            channelId = MILESTONE_CHANNEL_ID,
            channelName = localized.getString(R.string.milestone_notification_channel_name),
            channelDescription = localized.getString(R.string.milestone_notification_channel_desc),
            notificationId = MILESTONE_NOTIFICATION_ID_BASE + eventId,
            eventId = eventId,
            event = decision.event,
            content = ReminderNotificationTextPolicy.content(decision.title, text, decision.note),
            isMilestone = true,
            daysLeft = daysLeft,
            milestoneLabel = milestoneLabel,
            milestoneDays = milestoneDays,
            milestoneYears = milestoneYears
        )
        return true
    }

    suspend fun deliverSnoozedReminder(
        context: Context,
        eventId: Int,
        fallbackTitle: String,
        isMilestone: Boolean,
        daysLeft: Int,
        milestoneLabel: String?,
        milestoneDays: Long?,
        milestoneYears: Int?
    ): Boolean {
        if (isMilestone) {
            if (!context.canPostMilestoneNotifications()) return false
            val milestoneEnabled = (context.applicationContext as? TimeApplication)
                ?.userPrefs?.milestoneRemindEnabledFlow?.first() ?: true
            if (!milestoneEnabled) return false
        } else {
            if (!context.canPostEventReminderNotifications()) return false
        }
        val decision = decide(context, eventId, fallbackTitle) { event ->
            isMilestone || event.remindEnabled
        }
        if (decision !is ReminderDeliveryDecision.Deliver) return false

        val localized = LocaleUtils.localizedContext(context)
        val templates = templates(localized)
        val text = if (isMilestone) {
            ReminderNotificationTextPolicy.milestoneText(
                templates = templates,
                daysLeft = daysLeft,
                milestoneDays = milestoneDays,
                milestoneYears = milestoneYears,
                label = milestoneLabel.orEmpty()
            )
        } else {
            val occurrenceDate = decision.event?.let { event ->
                computeOccurrenceOnOrAfter(event, LocalDate.now())
            }
            ReminderNotificationTextPolicy.countdownText(templates, daysLeft, occurrenceDate)
        }
        val channelId = if (isMilestone) MILESTONE_CHANNEL_ID else EVENT_CHANNEL_ID
        val channelName = localized.getString(
            if (isMilestone) R.string.milestone_notification_channel_name else R.string.notification_channel_name
        )
        val channelDescription = localized.getString(
            if (isMilestone) R.string.milestone_notification_channel_desc else R.string.notification_channel_desc
        )
        val notificationId = if (isMilestone) {
            MILESTONE_NOTIFICATION_ID_BASE + eventId
        } else {
            EVENT_NOTIFICATION_ID_BASE + eventId
        }
        post(
            context = localized,
            channelId = channelId,
            channelName = channelName,
            channelDescription = channelDescription,
            notificationId = notificationId,
            eventId = eventId,
            event = decision.event,
            content = ReminderNotificationTextPolicy.content(decision.title, text, decision.note),
            isMilestone = isMilestone,
            daysLeft = daysLeft,
            milestoneLabel = milestoneLabel,
            milestoneDays = milestoneDays,
            milestoneYears = milestoneYears
        )
        return true
    }

    fun cancelNotification(context: Context, notificationId: Int) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.cancel(notificationId)
        val remainingChildren = runCatching {
            nm.activeNotifications.count { status ->
                status.id != GROUP_SUMMARY_NOTIFICATION_ID && status.notification.group == GROUP_KEY
            }
        }.getOrDefault(0)
        if (!ReminderNotificationTextPolicy.shouldPostGroupSummary(remainingChildren)) {
            nm.cancel(GROUP_SUMMARY_NOTIFICATION_ID)
        }
    }

    internal fun shouldOfferArchiveAction(event: Event?, today: LocalDate): Boolean =
        event != null && !event.isArchived && event.canArchiveOn(today)

    internal fun buildGroupSummaryLines(titles: List<String>, maxLines: Int = 5): List<String> =
        titles.asSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .take(maxLines)
            .toList()

    private suspend fun decide(
        context: Context,
        eventId: Int,
        fallbackTitle: String,
        stillEnabled: (Event) -> Boolean
    ): ReminderDeliveryDecision {
        val app = context.applicationContext as? TimeApplication
        var lookupFailed = app == null
        val latest = try {
            app?.repository?.getEvent(eventId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to re-read eventId=$eventId; using scheduled title", t)
            lookupFailed = true
            null
        }
        return ReminderNotificationTextPolicy.decide(latest, lookupFailed, fallbackTitle) {
            !it.isArchived && stillEnabled(it)
        }
    }

    private fun referenceDate(triggerAtMillis: Long): LocalDate {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        // Prefer the scheduled date so a run delayed past midnight (or fired slightly early) describes the intended day.
        val millis = if (triggerAtMillis in 1..(now + CLOCK_JITTER_TOLERANCE_MILLIS)) triggerAtMillis else now
        return Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    }

    private suspend fun post(
        context: Context,
        channelId: String,
        channelName: String,
        channelDescription: String,
        notificationId: Int,
        eventId: Int,
        event: Event?,
        content: ReminderNotificationContent,
        isMilestone: Boolean,
        daysLeft: Int,
        milestoneLabel: String? = null,
        milestoneDays: Long? = null,
        milestoneYears: Int? = null
    ) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(nm, channelId, channelName, channelDescription)
        val openDetail = openEventPendingIntent(context, eventId, notificationId)
        val subText = resolveSubText(context, event)
        val loadedCover = loadNotificationLargeIcon(context, event?.imagePath)
        val snoozeIntent = PendingIntent.getBroadcast(
            context,
            notificationId + ACTION_REQUEST_CODE_SNOOZE_OFFSET,
            ReminderNotificationActionReceiver.snoozeIntent(
                context = context,
                eventId = eventId,
                notificationId = notificationId,
                title = content.title,
                isMilestone = isMilestone,
                daysLeft = daysLeft,
                milestoneLabel = milestoneLabel,
                milestoneDays = milestoneDays,
                milestoneYears = milestoneYears
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val shareIntent = openSharePendingIntent(
            context = context,
            eventId = eventId,
            requestCode = notificationId + ACTION_REQUEST_CODE_SHARE_OFFSET
        )
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_small)
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setColor(SEAL_COLOR)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setGroup(GROUP_KEY)
            .setContentIntent(openDetail)
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.notification_action_snooze_1h), snoozeIntent)
            .addAction(0, context.getString(R.string.notification_action_share), shareIntent)
        if (!subText.isNullOrBlank()) {
            builder.setSubText(subText)
        }
        if (loadedCover != null && !loadedCover.bitmap.isRecycled) {
            builder.setLargeIcon(loadedCover.bitmap)
        }
        if (shouldOfferArchiveAction(event, LocalDate.now())) {
            val archiveIntent = PendingIntent.getBroadcast(
                context,
                notificationId + ACTION_REQUEST_CODE_ARCHIVE_OFFSET,
                ReminderNotificationActionReceiver.archiveIntent(
                    context = context,
                    eventId = eventId,
                    notificationId = notificationId
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, context.getString(R.string.notification_action_archive), archiveIntent)
        }
        content.bigText?.let { builder.setStyle(NotificationCompat.BigTextStyle().bigText(it)) }
        try {
            nm.notify(notificationId, builder.build())
        } finally {
            if (loadedCover != null && loadedCover.recycleAfterNotify && !loadedCover.bitmap.isRecycled) {
                loadedCover.bitmap.recycle()
            }
        }
        postGroupSummaryIfNeeded(context, nm, channelId)
    }

    private suspend fun resolveSubText(context: Context, event: Event?): String? {
        if (event == null) return null
        val customCategories = runCatching {
            (context.applicationContext as? TimeApplication)?.categoryRepository?.getAllSnapshot()
        }.getOrNull().orEmpty()
        return categoryLabel(context, event.category, customCategories).takeIf { it.isNotBlank() }
    }

    private data class LoadedLargeIcon(
        val bitmap: Bitmap,
        val recycleAfterNotify: Boolean
    )

    private suspend fun loadNotificationLargeIcon(
        context: Context,
        imagePath: String?
    ): LoadedLargeIcon? {
        if (imagePath.isNullOrBlank()) return null
        return runCatching {
            val cached = EventImageStore.loadBitmap(context, imagePath, LARGE_ICON_MAX_EDGE_PX)
                ?: return@runCatching null
            if (cached.isRecycled) return@runCatching null
            val longest = maxOf(cached.width, cached.height)
            if (longest <= LARGE_ICON_MAX_EDGE_PX) {
                // Owned by EventImageStore's LRU cache; never recycle it here.
                LoadedLargeIcon(bitmap = cached, recycleAfterNotify = false)
            } else {
                val factor = LARGE_ICON_MAX_EDGE_PX.toFloat() / longest
                val targetW = (cached.width * factor).roundToInt().coerceAtLeast(1)
                val targetH = (cached.height * factor).roundToInt().coerceAtLeast(1)
                val scaled = cached.scale(targetW, targetH)
                LoadedLargeIcon(bitmap = scaled, recycleAfterNotify = scaled !== cached)
            }
        }.getOrNull()
    }

    private fun postGroupSummaryIfNeeded(context: Context, nm: NotificationManager, channelId: String) {
        val activeChildren = try {
            nm.activeNotifications.filter { status ->
                status.id != GROUP_SUMMARY_NOTIFICATION_ID && status.notification.group == GROUP_KEY
            }
        } catch (t: Throwable) {
            emptyList()
        }
        if (!ReminderNotificationTextPolicy.shouldPostGroupSummary(activeChildren.size)) return
        val openApp = PendingIntent.getActivity(
            context,
            GROUP_SUMMARY_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val summaryText = context.resources.getQuantityString(
            R.plurals.notification_group_summary,
            activeChildren.size,
            activeChildren.size
        )
        val childTitles = buildGroupSummaryLines(
            activeChildren.mapNotNull { status ->
                status.notification.extras?.getString(Notification.EXTRA_TITLE)
                    ?: status.notification.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            }
        )
        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle(summaryText)
            .setSummaryText(summaryText)
        childTitles.forEach(inboxStyle::addLine)

        val summary = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_small)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(summaryText)
            .setStyle(inboxStyle)
            .setColor(SEAL_COLOR)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setGroup(GROUP_KEY)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        nm.notify(GROUP_SUMMARY_NOTIFICATION_ID, summary)
    }

    private fun openEventPendingIntent(context: Context, eventId: Int, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_EVENT_ID, eventId)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun openSharePendingIntent(context: Context, eventId: Int, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_EVENT_ID, eventId)
            putExtra(EXTRA_OPEN_SHARE_EVENT_ID, eventId)
            putExtra(EXTRA_OPEN_SHARE, true)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureChannel(
        nm: NotificationManager,
        channelId: String,
        channelName: String,
        channelDescription: String
    ) {
        val channel = NotificationChannel(channelId, channelName, NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = channelDescription
        }
        nm.createNotificationChannel(channel)
    }
}
