package com.dcal.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import timber.log.Timber

/**
 * Stub receiver; real alarm rescheduling lands in Phase 9.
 * Receiver is registered in the manifest with android:enabled="false" until
 * Phase 9 flips it on at runtime via PackageManager.setComponentEnabledSetting.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Timber.i("Boot completed received — alarm rescheduling not yet implemented")
        }
    }
}
