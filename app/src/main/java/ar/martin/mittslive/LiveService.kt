package ar.martin.mittslive

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import ar.martin.mittslive.core.EventParser
import ar.martin.mittslive.core.LikeThrottle
import ar.martin.mittslive.core.LiveEvent
import ar.martin.mittslive.core.Speech
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Servicio que queda corriendo mientras estás en vivo:
 * se conecta a tu vivo y lee los eventos en voz alta.
 */
class LiveService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val ACTION_START = "start"
        const val ACTION_STOP = "stop"
        private const val CHANNEL = "vivo"
        private const val NOTIF_ID = 7
        private const val RETRY_MS = 20_000L
        private const val MAX_QUEUE = 12
    }

    private val main = Handler(Looper.getMainLooper())
    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private var ws: WebSocket? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var tone: ToneGenerator? = null
    private val likes = LikeThrottle()
    private var stoppedByUser = false
    private var rawLogged = 0
    private var pendingInQueue = 0

    private lateinit var prefs: Prefs

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        tts = TextToSpeech(this, this)
        tone = try { ToneGenerator(AudioManager.STREAM_MUSIC, 80) } catch (e: Exception) { null }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAll()
            return START_NOT_STICKY
        }
        goForeground("Conectando con @${prefs.user}…")
        stoppedByUser = false
        AppState.running = true
        connect()
        return START_STICKY
    }

    // ---------- Voz ----------
    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val t = tts ?: return
            val ar = t.setLanguage(Locale("es", "AR"))
            if (ar == TextToSpeech.LANG_MISSING_DATA || ar == TextToSpeech.LANG_NOT_SUPPORTED) {
                t.setLanguage(Locale("es"))
            }
            t.setSpeechRate(prefs.rate)
            ttsReady = true
            AppState.log("Voz lista")
        } else {
            AppState.log("No se pudo iniciar la voz del teléfono")
        }
    }

    private fun say(text: String, important: Boolean = false) {
        val t = tts ?: return
        if (!ttsReady) return
        // Si hay demasiados comentarios en cola, se descartan para no atrasarse.
        if (!important && t.isSpeaking && pendingInQueue >= MAX_QUEUE) return
        pendingInQueue++
        t.setSpeechRate(prefs.rate)
        t.speak(text, TextToSpeech.QUEUE_ADD, null, "m${System.nanoTime()}")
        main.postDelayed({ if (pendingInQueue > 0) pendingInQueue-- }, 4000)
    }

    private fun beep() {
        if (prefs.sounds) tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 250)
    }

    // ---------- Conexión ----------
    private fun connect() {
        ws?.cancel()
        val user = prefs.user.trim().removePrefix("@")
        if (user.isBlank()) {
            AppState.setStatus("Falta tu usuario de TikTok")
            return
        }
        val urlB = "https://ws.eulerstream.com".toHttpUrl().newBuilder()
            .addQueryParameter("uniqueId", user)
        if (prefs.apiKey.isNotBlank()) urlB.addQueryParameter("apiKey", prefs.apiKey.trim())
        // OkHttp acepta https:// y lo pasa a wss:// solo.
        val req = Request.Builder().url(urlB.build()).build()
        AppState.setStatus("Conectando con @$user…")
        ws = client.newWebSocket(req, Listener())
    }

    private fun scheduleRetry(reason: String) {
        if (stoppedByUser) return
        AppState.setStatus("$reason Reintento en ${RETRY_MS / 1000} s")
        updateNotif("$reason Reintentando…")
        main.postDelayed({ if (!stoppedByUser) connect() }, RETRY_MS)
    }

    private inner class Listener : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            main.post {
                AppState.setStatus("Conectado a @${prefs.user.removePrefix("@")} ✔")
                updateNotif("Conectado: leyendo tu vivo")
                say("Conectado al vivo", important = true)
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (rawLogged < 6) {
                rawLogged++
                AppState.log("Mensaje crudo: " + text.take(600))
            }
            val events = EventParser.parse(text)
            main.post { events.forEach { handle(it) } }
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            if (rawLogged < 6) {
                rawLogged++
                AppState.log("Llegó un mensaje binario (${bytes.size} bytes): no lo puedo leer todavía")
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            main.post { onClose(code, reason) }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            main.post {
                val code = response?.code
                AppState.log("Error de conexión: ${t.message ?: t.javaClass.simpleName}" +
                    (code?.let { " (HTTP $it)" } ?: ""))
                scheduleRetry("Se cortó la conexión.")
            }
        }
    }

    private fun onClose(code: Int, reason: String) {
        if (stoppedByUser) return
        AppState.log("Cerrado: código $code ${reason.take(100)}")
        when (code) {
            4404 -> scheduleRetry("No estás en vivo todavía.")
            4401 -> {
                AppState.setStatus("Clave de Euler inválida. Revisala en Ajustes.")
                stopAll()
            }
            4429 -> scheduleRetry("Demasiadas conexiones.")
            4005 -> {
                say("Terminó el vivo", important = true)
                scheduleRetry("Terminó el vivo.")
            }
            else -> scheduleRetry("Se cerró la conexión.")
        }
    }

    private fun handle(e: LiveEvent) {
        when (e) {
            is LiveEvent.Comment -> if (prefs.comments) {
                val txt = if (prefs.readNames) Speech.comment(e.user, e.text)
                else Speech.clean(e.text).takeIf { it.isNotBlank() }
                txt?.let { say(it) }
            }
            is LiveEvent.Gift -> if (prefs.gifts) {
                beep(); say(Speech.gift(e.user, e.giftName, e.count), important = true)
            }
            is LiveEvent.Follow -> if (prefs.follows) {
                beep(); say(Speech.follow(e.user), important = true)
            }
            is LiveEvent.Like -> if (prefs.likes) {
                likes.add(e.user, e.count, System.currentTimeMillis())?.let { say(Speech.like(e.user, it)) }
            }
            LiveEvent.Ended -> AppState.log("TikTok avisó que terminó el vivo")
        }
    }

    // ---------- Notificación ----------
    private fun buildNotif(text: String): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Vivo de TikTok", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, LiveService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("Mi TTS Live")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, "Desconectar", stop)
            .build()
    }

    private fun goForeground(text: String) {
        val n = buildNotif(text)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun updateNotif(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotif(text))
    }

    private fun stopAll() {
        stoppedByUser = true
        AppState.running = false
        main.removeCallbacksAndMessages(null)
        ws?.close(1000, "chau")
        ws = null
        AppState.setStatus("Desconectado")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stoppedByUser = true
        AppState.running = false
        ws?.cancel()
        tts?.stop(); tts?.shutdown()
        tone?.release()
        super.onDestroy()
    }
}
