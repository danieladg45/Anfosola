package com.wakeuppower.app

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.wakeuppower.app.data.Alarm
import com.wakeuppower.app.data.AlarmDatabase
import com.wakeuppower.app.databinding.ActivitySetAlarmBinding
import com.wakeuppower.app.util.AlarmScheduler
import kotlinx.coroutines.launch

class SetAlarmActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySetAlarmBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySetAlarmBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.timePicker.setIs24HourView(true)

        binding.btnSave.setOnClickListener {
            saveAlarm()
        }
    }

    private fun saveAlarm() {
        val hour = binding.timePicker.hour
        val minute = binding.timePicker.minute

        val days = buildString {
            append(if (binding.cbMon.isChecked) "1" else "0")
            append(if (binding.cbTue.isChecked) "1" else "0")
            append(if (binding.cbWed.isChecked) "1" else "0")
            append(if (binding.cbThu.isChecked) "1" else "0")
            append(if (binding.cbFri.isChecked) "1" else "0")
            append(if (binding.cbSat.isChecked) "1" else "0")
            append(if (binding.cbSun.isChecked) "1" else "0")
        }

        val userName = binding.etName.text.toString().trim()
        val voiceIsMale = binding.rbMale.isChecked
        val christianMode = binding.cbChristian.isChecked
        val challengeType = if (binding.rbButtons.isChecked) "buttons" else "math"

        val alarm = Alarm(
            hour = hour,
            minute = minute,
            days = days,
            userName = userName,
            voiceIsMale = voiceIsMale,
            christianMode = christianMode,
            challengeType = challengeType,
            enabled = true
        )

        lifecycleScope.launch {
            val dao = AlarmDatabase.getInstance(this@SetAlarmActivity).alarmDao()
            val newId = dao.insert(alarm)
            val savedAlarm = alarm.copy(id = newId.toInt())
            AlarmScheduler.schedule(this@SetAlarmActivity, savedAlarm)
            finish()
        }
    }
}
