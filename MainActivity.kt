package com.wakeuppower.app

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.wakeuppower.app.data.Alarm
import com.wakeuppower.app.data.AlarmDatabase
import com.wakeuppower.app.databinding.ActivityMainBinding
import com.wakeuppower.app.util.AlarmScheduler
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: AlarmAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        requestPermissionsIfNeeded()

        val dao = AlarmDatabase.getInstance(this).alarmDao()

        adapter = AlarmAdapter(
            onToggle = { alarm, enabled ->
                lifecycleScope.launch {
                    val updated = alarm.copy(enabled = enabled)
                    dao.update(updated)
                    if (enabled) AlarmScheduler.schedule(this@MainActivity, updated)
                    else AlarmScheduler.cancel(this@MainActivity, updated)
                }
            },
            onDelete = { alarm ->
                lifecycleScope.launch {
                    AlarmScheduler.cancel(this@MainActivity, alarm)
                    dao.delete(alarm)
                }
            }
        )
        binding.recyclerAlarms.layoutManager = LinearLayoutManager(this)
        binding.recyclerAlarms.adapter = adapter

        lifecycleScope.launch {
            dao.getAll().collect { alarms ->
                adapter.submitList(alarms)
            }
        }

        binding.btnAddAlarm.setOnClickListener {
            startActivity(Intent(this, SetAlarmActivity::class.java))
        }
    }

    private fun requestPermissionsIfNeeded() {
        // Alarmas exactas (Android 12+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = getSystemService(AlarmManager::class.java)
            if (!alarmManager.canScheduleExactAlarms()) {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
            }
        }
        // Notificaciones (Android 13+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
            }
        }
    }
}
