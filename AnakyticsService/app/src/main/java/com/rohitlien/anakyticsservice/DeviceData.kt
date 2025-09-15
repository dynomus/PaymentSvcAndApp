// AnalyticsData.kt (shared module)
package com.rohitlien.anakyticsservice

import android.os.Parcel
import android.os.Parcelable

data class DeviceData(
    val timestampMs: Long,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val cpuUsage: Float,
    val memoryUsage: Long
) : Parcelable {
    constructor(parcel: Parcel) : this(
        parcel.readLong(),
        parcel.readInt(),
        parcel.readByte() != 0.toByte(),
        parcel.readFloat(),
        parcel.readLong(),
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeLong(timestampMs)
        parcel.writeInt(batteryPercent)
        parcel.writeByte(if (isCharging) 1 else 0)
        parcel.writeFloat(cpuUsage)
        parcel.writeLong(memoryUsage)
    }

    override fun describeContents(): Int = 0

    companion object CREATOR : Parcelable.Creator<DeviceData> {
        override fun createFromParcel(parcel: Parcel): DeviceData = DeviceData(parcel)
        override fun newArray(size: Int): Array<DeviceData?> = arrayOfNulls(size)
    }
}
