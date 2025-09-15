// AnalyticsService.kt (in analytics app/module)
package com.rohitlien.anakyticsservice

import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Binder
import android.os.Debug
import android.os.IBinder
import android.util.Log
import kotlinx.coroutines.*
import java.io.RandomAccessFile
import java.lang.Exception
import java.util.concurrent.atomic.AtomicReference
import kotlin.random.Random

class AnalyticsService : Service() {

    private val TAG = "AnalyticsService"
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val latestData = AtomicReference(DeviceData(System.currentTimeMillis(), 10, false,0.4f,1028L))

    // AIDL generated interface (IAnalyticsService.Stub)
    private val binder = object : IAnalyticsService.Stub() {

        override fun getCurrentStats(): DeviceData {
            // Called on binder thread pool - keep it responsive.
            // Validate the caller before returning data.
            if (!isCallerAuthorized()) {
                Log.w(TAG, "Unauthorized binder caller: uid=${Binder.getCallingUid()}")
                // Throw a security exception which the client will see as SecurityException
                throw SecurityException("Caller not authorized to use AnalyticsService")
            }

            // Simulate small, fast metric collection. If heavy work is needed,
            // you can block briefly or implement an async callback pattern.
            return gatherMockMetrics()
        }
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "AnalyticsService created in process: ${android.os.Process.myPid()}")

        // will start collection of device data

    }

    private fun startMetricCollection() {
        serviceScope.launch {
            while (isActive) {
                val battery = getBatteryLevel()
                val cpu = getCpuUsage()
                val mem = getMemoryUsage()
                val isCharging = isCharging()
                latestData.set(DeviceData(System.currentTimeMillis(),battery,isCharging, cpu, mem))
                delay(5_000) // collect every 5 seconds
            }
        }
    }
    private fun getBatteryLevel(): Int {
        val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    private fun isCharging(): Boolean {
        val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
        return bm.isCharging
    }

    private fun getCpuUsage(): Float {
        return try {
            val reader = RandomAccessFile("/proc/stat", "r")
            val load = reader.readLine()
            reader.close()
            val toks = load.split("\\s+".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
            val idle = toks[4].toLong()
            val total = toks.drop(1).take(7).sumOf { it.toLong() }
            val usage = (total - idle).toFloat() / total
            usage * 100f
        } catch (e: Exception) {
            -1f
        }
    }

    private fun getMemoryUsage(): Long {
        val memInfo = Debug.MemoryInfo()
        Debug.getMemoryInfo(memInfo)
        return memInfo.totalPss.toLong() * 1024 // bytes
    }

    override fun onBind(intent: Intent?): IBinder? {
        Log.i(TAG, "Client bound to service")
        return binder
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    /**
     * Validate if caller is signed with the same certificate as this service
     * and the caller has required permission i.e. READ_ANALYTICS
     */
    private fun isCallerAuthorized(): Boolean {
        try {
            val callingUid = Binder.getCallingUid()
            val pm = packageManager

            // Ensure caller has the permission
            val hasPermission = pm.checkPermission(
                "com.rohitlien.permission.READ_ANALYTICS",
                pm.getPackagesForUid(callingUid)?.firstOrNull() ?: return false
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasPermission) {
                Log.w(TAG, "Caller UID $callingUid lacks required READ_ANALYTICS permission")
                return false
            }

            // Check signatures match
            val callerPackages = pm.getPackagesForUid(callingUid)
            if (callerPackages == null || callerPackages.isEmpty()) {
                Log.w(TAG, "No package for callingUid: $callingUid")
                return false
            }
            val callerPackage = callerPackages[0]

            val result = pm.checkSignatures(packageName, callerPackage)
            if (result == PackageManager.SIGNATURE_MATCH) {
                return true
            } else {
                Log.w(TAG, "Signature mismatch for caller package: $callerPackage")
                return false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error validating caller: ${e.message}", e)
            return false
        }
    }

    /**
     * Mock metric gathering
     */
    private fun gatherMockMetrics(): DeviceData {
        val now = System.currentTimeMillis()
        val batteryPercent = Random.nextInt(10, 100)
        val isCharging = Random.nextBoolean()
        val totalMemory = 2L * 1024 * 1024 * 1024 // 2GB
        val freeMemory = Random.nextLong(100L * 1024 * 1024, totalMemory)
        val cpuUsage = 0.5f

        return DeviceData(
            timestampMs = now,
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            cpuUsage = cpuUsage,
            memoryUsage = freeMemory,
        )
    }
}
