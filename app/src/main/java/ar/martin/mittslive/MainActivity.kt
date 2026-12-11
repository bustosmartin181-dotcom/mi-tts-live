package ar.martin.mittslive

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.materialswitch.MaterialSwitch
import ar.martin.mittslive.core.Speech
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs
    private lateinit var status: TextView
    private lateinit var log: TextView
    private lateinit var btn: Button
    private var testTts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        val user = findViewById<EditText>(R.id.user)
        val key = findViewById<EditText>(R.id.apiKey)
        status = findViewById(R.id.status)
        log = findViewById(R.id.log)
        btn = findViewById(R.id.connect)

        user.setText(prefs.user)
        key.setText(prefs.apiKey)

        bindSwitch(R.id.swComments, prefs.comments) { prefs.comments = it }
        bindSwitch(R.id.swNames, prefs.readNames) { prefs.readNames = it }
        bindSwitch(R.id.swGifts, prefs.gifts) { prefs.gifts = it }
        bindSwitch(R.id.swFollows, prefs.follows) { prefs.follows = it }
        bindSwitch(R.id.swLikes, prefs.likes) { prefs.likes = it }
        bindSwitch(R.id.swSounds, prefs.sounds) { prefs.sounds = it }

        val rate = findViewById<SeekBar>(R.id.rate)
        rate.progress = ((prefs.rate - 0.5f) * 10).toInt().coerceIn(0, 15)
        rate.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                prefs.rate = 0.5f + p / 10f
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })

        btn.setOnClickListener {
            prefs.user = user.text.toString().trim().removePrefix("@")
            prefs.apiKey = key.text.toString().trim()
            if (AppState.running) {
                startService(Intent(this, LiveService::class.java).setAction(LiveService.ACTION_STOP))
            } else {
                if (prefs.user.isBlank()) {
                    Toast.makeText(this, "Poné tu usuario de TikTok", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                askNotifPermission()
                ContextCompat.startForegroundService(
                    this, Intent(this, LiveService::class.java).setAction(LiveService.ACTION_START)
                )
            }
            refresh()
        }

        findViewById<Button>(R.id.testVoice).setOnClickListener { testVoice() }
    }

    private fun bindSwitch(id: Int, value: Boolean, save: (Boolean) -> Unit) {
        val sw = findViewById<MaterialSwitch>(id)
        sw.isChecked = value
        sw.setOnCheckedChangeListener { _, c -> save(c) }
    }

    private fun testVoice() {
        testTts?.shutdown()
        testTts = TextToSpeech(this) { st ->
            val t = testTts ?: return@TextToSpeech
            if (st != TextToSpeech.SUCCESS) {
                Toast.makeText(this, "No anda la voz del teléfono", Toast.LENGTH_LONG).show()
                return@TextToSpeech
            }
            val r = t.setLanguage(Locale("es", "AR"))
            if (r < 0) t.setLanguage(Locale("es"))
            t.setSpeechRate(prefs.rate)
            t.speak(Speech.comment("Juan", "hola Martín, ¿cómo va el vivo? 🔥"), TextToSpeech.QUEUE_ADD, null, "a")
            t.speak(Speech.gift("María", "Rosa", 5), TextToSpeech.QUEUE_ADD, null, "b")
            t.speak(Speech.follow("Pedro"), TextToSpeech.QUEUE_ADD, null, "c")
        }
    }

    private fun askNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    private fun refresh() {
        status.text = AppState.status
        btn.text = if (AppState.running) "Desconectar" else "Conectar"
        log.text = AppState.logText()
    }

    override fun onResume() {
        super.onResume()
        AppState.listener = { refresh() }
        refresh()
    }

    override fun onPause() {
        AppState.listener = null
        super.onPause()
    }

    override fun onDestroy() {
        testTts?.shutdown()
        super.onDestroy()
    }
}
