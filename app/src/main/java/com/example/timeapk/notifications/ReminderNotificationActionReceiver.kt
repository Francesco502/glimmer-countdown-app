package com.example.timeapk.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.timeapk.TimeApplication
import com.example.timeapk.widget.WidgetUpdater
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class ReminderNotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val eventId = intent.getIntExtra(EXTRA_EVENT_ID, -1)
        if (eventId < 0) return
        val notificationId = intent.getIntExtra(
            EXTRA_NOTIFICATION_ID,
            ReminderNotificationDelivery.EVENT_NOTIFICATION_ID_BASE + eventId
        )
        val appContext = context.applicationContext ?: context

        when (action) {
            ACTION_SNOOZE_1H -> {
                ReminderNotificationDelivery.cancelNotification(appContext, notificationId)
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
                val isMilestone = intent.getBooleanExtra(EXTRA_IS_MILESTONE, false)
                val daysLeft = intent.getIntExtra(EXTRA_DAYS_LEFT, 0)
                val milestoneLabel = intent.getStringExtra(EXTRA_MILESTONE_LABEL)
                val milestoneDays = intent.getLongExtra(EXTRA_MILESTONE_DAYS, -1L).takeIf { it > 0L }
                val milestoneYears = intent.getIntExtra(EXTRA_MILESTONE_YEARS, -1).takeIf { it > 0 }
                enqueueSnoozeWork(
                    context = appContext,
                    eventId = eventId,
                    notificationId = notificationId,
                    title = title,
                    isMilestone = isMilestone,
                    daysLeft = daysLeft,
                    milestoneLabel = milestoneLabel,
                    milestoneDays = milestoneDays,
                    milestoneYears = milestoneYears
                )
            }
            ACTION_ARCHIVE -> {
                ReminderNotificationDelivery.cancelNotification(appContext, notificationId)
                val pendingResult = goAsync()
                receiverScope.launch {
                    try {
                        withTimeoutOrNull(ARCHIVE_TIMEOUT_MILLIS) {
                            archiveEvent(appContext, eventId)
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (t: Throwable) {
                        Log.w(TAG, "Failed to archive eventId=$eventId from notification action", t)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    private suspend fun archiveEvent(appContext: Context, eventId: Int) {
        val app = appContext as? TimeApplication ?: return
        if (app.repository.setEventArchived(eventId, true)) {
            cancelReminder(appContext, eventId)
            cancelMilestoneReminders(appContext, eventId)
            RescheduleAllWorker.enqueue(appContext, "notification_action_archive")
            WidgetUpdater.refreshCountdownWidgets(appContext)
        }
    }

    companion object {
        private const val TAG = "ReminderActionReceiver"
        private const val ARCHIVE_TIMEOUT_MILLIS = 8_000L
        private const val SNOOZE_WORK_PREFIX = "snooze_reminder_"
        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        const val ACTION_SNOOZE_1H = "com.example.timeapk.notifications.ACTION_SNOOZE_1H"
        const val ACTION_ARCHIVE = "com.example.timeapk.notifications.ACTION_ARCHIVE"
        const val EXTRA_EVENT_ID = "event_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_IS_MILESTONE = "is_milestone"
        const val EXTRA_DAYS_LEFT = "days_left"
        const val EXTRA_MILESTONE_LABEL = "milestone_label"
        const val EXTRA_MILESTONE_DAYS = "milestone_days"
        const val EXTRA_MILESTONE_YEARS = "milestone_years"

        fun snoozeIntent(
            context: Context,
            eventId: Int,
            notificationId: Int,
            title: String,
            isMilestone: Boolean,
            daysLeft: Int,
            milestoneLabel: String? = null,
            milestoneDays: Long? = null,
            milestoneYears: Int? = null
        ): Intent = Intent(context, ReminderNotificationActionReceiver::class.java).apply {
            action = ACTION_SNOOZE_1H
            putExtra(EXTRA_EVENT_ID, eventId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_IS_MILESTONE, isMilestone)
            putExtra(EXTRA_DAYS_LEFT, daysLeft)
            if (milestoneLabel != null) putExtra(EXTRA_MILESTONE_LABEL, milestoneLabel)
            if (milestoneDays != null) putExtra(EXTRA_MILESTONE_DAYS, milestoneDays)
            if (milestoneYears != null) putExtra(EXTRA_MILESTONE_YEARS, milestoneYears)
        }

        fun archiveIntent(
            context: Context,
            eventId: Int,
            notificationId: Int
        ): Intent = Intent(context, ReminderNotificationActionReceiver::class.java).apply {
            action = ACTION_ARCHIVE
            putExtra(EXTRA_EVENT_ID, eventId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }

        internal fun buildSnoozeWorkData(
            eventId: Int,
            title: String,
            isMilestone: Boolean,
            daysLeft: Int,
            milestoneLabel: String? = null,
            milestoneDays: Long? = null,
            milestoneYears: Int? = null
        ): Data = Data.Builder()
            .putInt(EXTRA_EVENT_ID, eventId)
            .putString(EXTRA_TITLE, title)
            .putBoolean(EXTRA_IS_MILESTONE, isMilestone)
            .putInt(EXTRA_DAYS_LEFT, daysLeft)
            .apply {
                if (milestoneLabel != null) putString(EXTRA_MILESTONE_LABEL, milestoneLabel)
                if (milestoneDays != null) putLong(EXTRA_MILESTONE_DAYS, milestoneDays)
                if (milestoneYears != null) putInt(EXTRA_MILESTONE_YEARS, milestoneYears)
            }
            .build()

        private fun enqueueSnoozeWork(
            context: Context,
            eventId: Int,
            notificationId: Int,
            title: String,
            isMilestone: Boolean,
            daysLeft: Int,
            milestoneLabel: String?,
            milestoneDays: Long?,
            milestoneYears: Int?
        ) {
            runCatching {
                val inputData = buildSnoozeWorkData(
                    eventId = eventId,
                    title = title,
                    isMilestone = isMilestone,
                    daysLeft = daysLeft,
                    milestoneLabel = milestoneLabel,
                    milestoneDays = milestoneDays,
                    milestoneYears = milestoneYears
                )
                val request = OneTimeWorkRequestBuilder<SnoozedReminderWorker>()
                    .setInitialDelay(ReminderNotificationDelivery.SNOOZE_DELAY_MINUTES, TimeUnit.MINUTES)
                    .setInputData(inputData)
                    .addTag("$REMIND_TAG_PREFIX$eventId")
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    "$SNOOZE_WORK_PREFIX$notificationId",
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            }.onFailure { t ->
                Log.w(TAG, "Failed to enqueue snooze work for eventId=$eventId", t)
            }
        }
    }
}

class SnoozedReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val eventId = inputData.getInt(ReminderNotificationActionReceiver.EXTRA_EVENT_ID, -1)
        if (eventId < 0) return Result.failure()
        val fallbackTitle = inputData.getString(ReminderNotificationActionReceiver.EXTRA_TITLE).orEmpty()
        val isMilestone = inputData.getBoolean(ReminderNotificationActionReceiver.EXTRA_IS_MILESTONE, false)
        val daysLeft = inputData.getInt(ReminderNotificationActionReceiver.EXTRA_DAYS_LEFT, 0)
        val milestoneLabel = inputData.getString(ReminderNotificationActionReceiver.EXTRA_MILESTONE_LABEL)
        val milestoneDays = inputData.getLong(ReminderNotificationActionReceiver.EXTRA_MILESTONE_DAYS, -1L)
            .takeIf { it > 0L }
        val milestoneYears = inputData.getInt(ReminderNotificationActionReceiver.EXTRA_MILESTONE_YEARS, -1)
            .takeIf { it > 0 }

        ReminderNotificationDelivery.deliverSnoozedReminder(
            context = applicationContext,
            eventId = eventId,
            fallbackTitle = fallbackTitle,
            isMilestone = isMilestone,
            daysLeft = daysLeft,
            milestoneLabel = milestoneLabel,
            milestoneDays = milestoneDays,
            milestoneYears = milestoneYears
        )
        return Result.success()
    }
}
