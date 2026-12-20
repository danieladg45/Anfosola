package com.wakeuppower.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.wakeuppower.app.data.AlarmDatabase
import com.wakeuppower.app.util.AlarmScheduler

/**
 * Vuelve a programar todas las alarmas activas después de que el
 * teléfono se reinicia (AlarmManager pierde las alarmas al apagar el equipo).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            CoroutineScope(Dispatchers.IO).launch {
                val dao = AlarmDatabase.getInstance(context).alarmDao()
                dao.getAllEnabled().forEach { alarm ->
                    AlarmScheduler.schedule(context, alarm)
                }
            }
        }
    }
}
