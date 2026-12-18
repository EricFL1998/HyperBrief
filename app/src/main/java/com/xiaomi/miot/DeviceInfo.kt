package com.xiaomi.miot

import android.os.Bundle
import android.os.Parcel
import android.os.Parcelable

class DeviceInfo private constructor(parcel: Parcel) : Parcelable {
    val did = parcel.readString().orEmpty()
    val name = parcel.readString().orEmpty()
    private val icon = parcel.readString()
    private val subtitle = parcel.readString()
    private val online = parcel.readInt()
    private val properties = parcel.readBundle(javaClass.classLoader)
    private val flag1 = parcel.readInt()
    private val flag2 = parcel.readInt()
    private val model = parcel.readString()

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeString(did)
        parcel.writeString(name)
        parcel.writeString(icon)
        parcel.writeString(subtitle)
        parcel.writeInt(online)
        parcel.writeBundle(properties)
        parcel.writeInt(flag1)
        parcel.writeInt(flag2)
        parcel.writeString(model)
    }

    override fun describeContents() = 0

    companion object CREATOR : Parcelable.Creator<DeviceInfo> {
        override fun createFromParcel(parcel: Parcel) = DeviceInfo(parcel)
        override fun newArray(size: Int): Array<DeviceInfo?> = arrayOfNulls(size)
    }
}
