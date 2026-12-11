package ar.martin.mittslive

import android.os.Handler
import android.os.Looper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Estado compartido entre el servicio y la pantalla (estado + registro). */
object AppState {
    private val main = Handler(Looper.getMainLooper())
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val lines = ArrayDeque<String>()
    private const val MAX_LINES = 120

    @Volatile var status: String = "Desconectado"
        private set
    @Volatile var running: Boolean = false

    var listener: (() -> Unit)? = null

    fun setStatus(s: String) {
        status = s
        log("Estado: $s")
    }

    fun log(msg: String) {
        synchronized(lines) {
            lines.addLast("${fmt.format(Date())}  $msg")
            while (lines.size > MAX_LINES) lines.removeFirst()
        }
        main.post { listener?.invoke() }
    }

    fun logText(): String = synchronized(lines) { lines.reversed().joinToString("\n") }
}
