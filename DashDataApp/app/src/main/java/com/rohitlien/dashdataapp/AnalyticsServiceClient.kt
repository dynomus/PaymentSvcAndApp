package com.rohitlien.dashdataapp

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.*
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.rohitlien.dashdataapp.DeviceData
import com.rohitlien.dashdataapp.IAnalyticsService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Singleton / manager for binding to AnalyticsService.
 *
 * Usage:
 *  - Call `bind()` early (e.g., onStart) and `unbind()` in onStop.
 *  - Or use `observeWithLifecycle()` to auto-manage binding with a LifecycleOwner.
 *
 * The getCurrentStats() function is suspendable and executes the binder call off the main thread.
 */
class AnalyticsServiceClient(private val context: Context) {

    private val TAG = "AnalyticsServiceClient"

    // Atomic reference to ensure thread-safety
    private val analyticsAidlRef = AtomicReference<IAnalyticsService?>(null)

    // Track whether we've initiated binding
    private var isBound = false

    // Death recipient to know if binder dies
    private val deathRecipient = IBinder.DeathRecipient {
        Log.w(TAG, "Analytics service binder died")
        analyticsAidlRef.set(null)
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            Log.i(TAG, "onServiceConnected: $name")
            val analytics = IAnalyticsService.Stub.asInterface(service)
            analytics?.asBinder()?.let { binder ->
                try {
                    binder.linkToDeath(deathRecipient, 0)
                } catch (e: RemoteException) {
                    Log.e(TAG, "linkToDeath failed: ${e.message}")
                }
            }
            analyticsAidlRef.set(analytics)
            synchronized(this@AnalyticsServiceClient) {
                isBound = true
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            Log.w(TAG, "onServiceDisconnected: $name")
            analyticsAidlRef.set(null)
            synchronized(this@AnalyticsServiceClient) { isBound = false }
        }
    }

    /**
     * Bind to the analytics service. Caller should call unbind() when appropriate.
     * This is safe to call multiple times.
     */
    fun bind() {
        synchronized(this) {
            if (isBound) return
            val intent = Intent("com.rohitlien.analytics.BIND").apply {
                setPackage("com.rohitlien.anakyticsservice")
            }
            // Here using Context.BIND_AUTO_CREATE so service is started if needed.
            val bound = context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            Log.i(TAG, "bindService result=$bound")
        }
    }

    fun unbind() {
        synchronized(this) {
            if (!isBound) return
            try {
                context.unbindService(connection)
            } catch (e: IllegalArgumentException) {
                // already unbound
                e.printStackTrace()
            } finally {
                analyticsAidlRef.set(null)
                isBound = false
            }
        }
    }

    /**
     * Convenience lifecycle observer for automatic binding/unbinding.
     * Use: analyticsClient.attachToLifecycle(lifecycle)
     */
    fun observeWithLifecycle(lifecycle: Lifecycle) {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                bind()
            }
            override fun onStop(owner: LifecycleOwner) {
                unbind()
            }
        })
    }

    /**
     * Suspend-friendly API that calls getCurrentStats over AIDL.
     * Throws RemoteException / SecurityException if binder fails or caller not permitted
     */
    suspend fun getCurrentStats(timeoutMs: Long = 5000L): DeviceData = withContext(Dispatchers.IO) {
        val analytics = analyticsAidlRef.get()
            ?: throw IllegalStateException("Analytics service not bound")

        try {
            val data = analytics.getCurrentStats()
        } catch (e: RemoteException) {
            throw e
        } catch (se: SecurityException) {
            // propagate SecurityException to caller to let them handle authorization errors
            throw se
        } catch (t: Throwable) {
            throw t
        }
    }
}
