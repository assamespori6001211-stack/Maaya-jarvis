package com.mayajarvis
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

class Admin : DeviceAdminReceiver()

object DeviceCtl {
  fun comp(c: Context) = ComponentName(c, Admin::class.java)
  fun active(c: Context) = c.getSystemService(DevicePolicyManager::class.java).isAdminActive(comp(c))
  fun enableIntent(c: Context) = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, comp(c))
    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Screen off (lock) ke liye. Password/OTP screen par auto tap nahi hoga.")
  /** Screen lock: Device Admin ho to wahi, warna Accessibility. */
  fun lock(c: Context): String {
    val dpm = c.getSystemService(DevicePolicyManager::class.java)
    if (dpm.isAdminActive(comp(c))) { dpm.lockNow(); return "Screen off ho gayi" }
    return Ctl.me?.lockScreen() ?: "Pehle Accessibility ya Device Admin chaloo karo"
  }
}
