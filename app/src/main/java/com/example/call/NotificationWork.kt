package com.example.call

import android.Manifest
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.app.job.JobWorkItem
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.model.CallKind
import com.example.network.PocketBaseApiClient
import com.example.storage.SessionAndMuteStore
import kotlinx.coroutines.*

/** Only a private, immutable notification PendingIntent can enter this activity. */
class CallAnswerActivity : ComponentActivity() {
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        openCall()
    }
    private val video get() = intent.getBooleanExtra("video", false)
    private fun required() = if (video) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        else arrayOf(Manifest.permission.RECORD_AUDIO)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            if (granted()) openCall() else permissions.launch(required())
        }
    }

    private fun granted() = required().all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    private fun openCall() {
        val id = intent.getStringExtra(SystemNotificationAndFcmManager.EXTRA_CALL_ID).orEmpty()
        val coordinator = SystemNotificationAndFcmManager.getOrCreateCallCoordinator(applicationContext)
        startActivity(Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(SystemNotificationAndFcmManager.EXTRA_CALL_ID, id))
        if (granted()) {
            coordinator.restoreAndAnswerCallFromNotification(id, if (video) CallKind.VIDEO else CallKind.AUDIO)
        } else {
            android.widget.Toast.makeText(this, "Allow call permissions to answer.", android.widget.Toast.LENGTH_LONG).show()
        }
        finish()
    }
}

/**
 * One system-managed queue per installation. Never tie a broadcast's lifetime
 * to a network request. JobWorkItem preserves the original client message ID
 * if Android stops and redelivers a reply. No password or token is enqueued.
 */
class NotificationWork : JobService() {
    companion object {
        private const val JOB_ID = 81924

        fun enqueue(context: Context, request: Intent): Boolean {
            val owner = SessionAndMuteStore(context).getUserRecord()?.id ?: return false
            val info = JobInfo.Builder(JOB_ID, ComponentName(context, NotificationWork::class.java))
                .setOverrideDeadline(0L).build()
            return runCatching {
                val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
                scheduler.enqueue(info, JobWorkItem(request.putExtra("owner", owner))) == JobScheduler.RESULT_SUCCESS
            }.getOrDefault(false)
        }
    }

    private var active: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        active = CoroutineScope(Dispatchers.IO).launch {
            try {
                while (isActive) {
                    // A null dequeue completes the job atomically with the empty queue.
                    val item = params.dequeueWork() ?: break
                    val request = item.intent ?: Intent()
                    val store = SessionAndMuteStore(applicationContext)
                    if (store.getAuthToken().isNotBlank() && request.getStringExtra("owner") == store.getUserRecord()?.id) {
                        when (request.action) {
                            SystemNotificationAndFcmManager.ACTION_CALL_DECLINE ->
                                runCatching { PocketBaseApiClient(store).rejectCall(request.getStringExtra("call").orEmpty()) }
                            SystemNotificationAndFcmManager.ACTION_CALL_END ->
                                runCatching { PocketBaseApiClient(store).endCall(request.getStringExtra("call").orEmpty()) }
                            else -> NotificationActionReceiver.submitDirectReply(
                                applicationContext, request.getStringExtra("conversation").orEmpty(),
                                request.getStringExtra("peer").orEmpty(), request.getStringExtra("text").orEmpty(),
                                request.getStringExtra("id").orEmpty()
                            )
                        }
                    }
                    ensureActive()
                    params.completeWork(item)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (isActive) jobFinished(params, true)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        active?.cancel()
        return true
    }
}
