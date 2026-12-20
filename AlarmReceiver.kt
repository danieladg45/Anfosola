package com.wakeuppower.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.wakeuppower.app.data.AlarmDatabase
import com.wakeuppower.app.util.AlarmScheduler

/**
 * Recibe la señal de AlarmManager cuando llega la hora configurada.
 * Lanza la pantalla de alarma a pantalla completa y reprograma la
 * siguiente ocurrencia (para alarmas repetitivas).
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getIntExtra("alarm_id", -1)
        if (alarmId == -1) return

        // Lanzar pantalla de alarma inmediatamente
        val ringIntent = Intent(context, AlarmRingActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_NO_USER_ACTION or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra("alarm_id", alarmId)
        }
        context.startActivity(ringIntent)

        // Reprogramar si es una alarma repetitiva
        CoroutineScope(Dispatchers.IO).launch {
            val dao = AlarmDatabase.getInstance(context).alarmDao()
            val alarm = dao.getById(alarmId)
            if (alarm != null && alarm.enabled && alarm.days.contains('1')) {
                AlarmScheduler.schedule(context, alarm)
            }
        }
    }
}
