package com.wakeuppower.app

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.View
import android.view.WindowManager
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.wakeuppower.app.data.Alarm
import com.wakeuppower.app.data.AlarmDatabase
import com.wakeuppower.app.databinding.ActivityAlarmRingBinding
import com.wakeuppower.app.util.MotivationalPhrases
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

/**
 * Pantalla que se muestra a pantalla completa cuando suena la alarma.
 * No se puede cerrar con el botón "atrás". Solo se apaga resolviendo
 * el reto anti-snooze (matemáticas o secuencia de botones).
 */
class AlarmRingActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var binding: ActivityAlarmRingBinding
    private var tts: TextToSpeech? = null
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var alarm: Alarm? = null

    private var correctAnswer: Int = 0
    private var buttonSequence: List<Int> = emptyList()
    private var buttonProgress = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAlarmRingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Mostrar sobre pantalla de bloqueo y encender pantalla
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )

        binding.tvClock.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

        startLoudAlarm()
        startStrongVibration()
        startPulseAnimation()

        val alarmId = intent.getIntExtra("alarm_id", -1)
        lifecycleScope.launch {
            alarm = if (alarmId != -1) {
                AlarmDatabase.getInstance(this@AlarmRingActivity).alarmDao().getById(alarmId)
            } else null

            val phrase = MotivationalPhrases.generatePhrase(
                alarm?.userName ?: "",
                alarm?.christianMode ?: false
            )
            binding.tvSubtitle.text = phrase

            tts = TextToSpeech(this@AlarmRingActivity, this@AlarmRingActivity)

            setupChallenge()
        }
    }

    // --- Bloqueo del botón atrás: no se puede cerrar la alarma así ---
    override fun onBackPressed() {
        // Intencionalmente vacío: la alarma solo se apaga resolviendo el reto
    }

    // --- Texto a voz ---
    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("es", "ES")
            val voices = tts?.voices
            val wantMale = alarm?.voiceIsMale ?: false
            val chosen = voices?.firstOrNull { v ->
                v.locale.language == "es" &&
                        (if (wantMale) v.name.contains("male", true) && !v.name.contains("female", true)
                         else v.name.contains("female", true))
            }
            if (chosen != null) tts?.voice = chosen

            tts?.setPitch(if (alarm?.voiceIsMale == true) 0.9f else 1.1f)
            tts?.setSpeechRate(1.05f)

            speakLoop()
        }
    }

    private fun speakLoop() {
        val phrase = binding.tvSubtitle.text.toString()
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                // Repite el mensaje motivador cada pocos segundos mientras la alarma siga activa
                runOnUiThread {
                    if (!isFinishing) {
                        val newPhrase = MotivationalPhrases.generatePhrase(
                            alarm?.userName ?: "", alarm?.christianMode ?: false
                        )
                        binding.tvSubtitle.text = newPhrase
                        tts?.speak(newPhrase, TextToSpeech.QUEUE_FLUSH, null, "wakeup")
                    }
                }
            }
            override fun onError(utteranceId: String?) {}
        })
        tts?.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "wakeup")
    }

    // --- Sonido fuerte de alarma ---
    private fun startLoudAlarm() {
        val alarmUri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        mediaPlayer = MediaPlayer().apply {
            setAudioStreamType(AudioManager.STREAM_ALARM)
            setDataSource(this@AlarmRingActivity, alarmUri)
            isLooping = true
            setVolume(1.0f, 1.0f)
            prepare()
            start()
        }
        volumeControlStream = AudioManager.STREAM_ALARM
    }

    // --- Vibración fuerte y continua ---
    private fun startStrongVibration() {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as Vibrator
        }
        val pattern = longArrayOf(0, 500, 300, 500, 300)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, 0)
        }
    }

    // --- Animación de "pulso" en el reloj para dar sensación de urgencia ---
    private fun startPulseAnimation() {
        val animator = ObjectAnimator.ofFloat(binding.tvClock, View.SCALE_X, 1f, 1.1f, 1f)
        animator.duration = 700
        animator.repeatCount = ValueAnimator.INFINITE
        animator.start()
        val animatorY = ObjectAnimator.ofFloat(binding.tvClock, View.SCALE_Y, 1f, 1.1f, 1f)
        animatorY.duration = 700
        animatorY.repeatCount = ValueAnimator.INFINITE
        animatorY.start()
    }

    // --- Sistema anti-snooze ---
    private fun setupChallenge() {
        val type = alarm?.challengeType ?: "math"
        if (type == "buttons") setupButtonSequenceChallenge() else setupMathChallenge()
    }

    private fun setupMathChallenge() {
        val a = (2..15).random()
        val b = (2..15).random()
        correctAnswer = a + b
        binding.tvChallengeQuestion.text = "$a + $b = ?"

        val options = mutableSetOf(correctAnswer)
        while (options.size < 4) {
            options.add(correctAnswer + (-5..5).random().let { if (it == 0) 1 else it })
        }
        val shuffled = options.toMutableList().apply { shuffle() }

        binding.gridChallengeOptions.removeAllViews()
        shuffled.forEach { value ->
            val btn = Button(this).apply {
                text = value.toString()
                setBackgroundResource(R.drawable.bg_challenge_button)
                setTextColor(getColor(R.color.white_text))
                layoutParams = android.widget.GridLayout.LayoutParams().apply {
                    width = 220
                    height = 140
                    setMargins(12, 12, 12, 12)
                }
                setOnClickListener {
                    if (value == correctAnswer) {
                        stopAlarmAndFinish()
                    } else {
                        binding.tvChallengeFeedback.text = "Incorrecto, intenta de nuevo."
                        val a2 = (2..15).random()
                        val b2 = (2..15).random()
                        correctAnswer = a2 + b2
                        binding.tvChallengeQuestion.text = "$a2 + $b2 = ?"
                        setupMathChallenge()
                    }
                }
            }
            binding.gridChallengeOptions.addView(btn)
        }
    }

    private fun setupButtonSequenceChallenge() {
        binding.tvChallengeQuestion.text = "Presiona en orden: 1 → 2 → 3 → 4"
        buttonSequence = listOf(1, 2, 3, 4)
        buttonProgress = 0

        binding.gridChallengeOptions.removeAllViews()
        val shuffledLabels = buttonSequence.shuffled()
        shuffledLabels.forEach { label ->
            val btn = Button(this).apply {
                text = label.toString()
                setBackgroundResource(R.drawable.bg_challenge_button)
                setTextColor(getColor(R.color.white_text))
                layoutParams = android.widget.GridLayout.LayoutParams().apply {
                    width = 220
                    height = 140
                    setMargins(12, 12, 12, 12)
                }
                setOnClickListener {
                    val expected = buttonSequence[buttonProgress]
                    if (label == expected) {
                        buttonProgress++
                        binding.tvChallengeFeedback.text = "Correcto ($buttonProgress/${buttonSequence.size})"
                        if (buttonProgress == buttonSequence.size) {
                            stopAlarmAndFinish()
                        }
                    } else {
                        buttonProgress = 0
                        binding.tvChallengeFeedback.text = "Orden incorrecto, empieza de nuevo."
                    }
                }
            }
            binding.gridChallengeOptions.addView(btn)
        }
    }

    private fun stopAlarmAndFinish() {
        mediaPlayer?.stop()
        mediaPlayer?.release()
        vibrator?.cancel()
        tts?.stop()
        tts?.shutdown()
        finish()
    }

    override fun onDestroy() {
        mediaPlayer?.release()
        vibrator?.cancel()
        tts?.shutdown()
        super.onDestroy()
    }
}
