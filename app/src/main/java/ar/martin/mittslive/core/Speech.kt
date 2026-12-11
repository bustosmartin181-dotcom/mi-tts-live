package ar.martin.mittslive.core

/** Arma las frases que se leen en voz alta. */
object Speech {

    private val urlRegex = Regex("""(https?://\S+|www\.\S+)""", RegexOption.IGNORE_CASE)
    private const val MAX_LEN = 200

    /** Saca links, emojis y símbolos raros para que la voz no lea cualquier cosa. */
    fun clean(text: String): String {
        val noUrl = urlRegex.replace(text, " ")
        val sb = StringBuilder()
        var i = 0
        while (i < noUrl.length) {
            val cp = noUrl.codePointAt(i)
            val keep = Character.isLetterOrDigit(cp) || Character.isWhitespace(cp) ||
                cp in "¿?¡!.,;:'\"()-%$".map { it.code }
            if (keep) sb.appendCodePoint(cp) else sb.append(' ')
            i += Character.charCount(cp)
        }
        val out = sb.toString().replace(Regex("\\s+"), " ").trim()
        return if (out.length > MAX_LEN) out.take(MAX_LEN) else out
    }

    fun comment(user: String, text: String): String? {
        val t = clean(text)
        if (t.isBlank()) return null
        return "${cleanName(user)} dice: $t"
    }

    fun gift(user: String, gift: String, count: Int): String {
        val g = clean(gift).ifBlank { "un regalo" }
        val qty = if (count > 1) "$count $g" else g
        return "¡Gracias ${cleanName(user)} por $qty!"
    }

    fun follow(user: String): String = "¡Gracias por seguirme, ${cleanName(user)}!"

    fun like(user: String, count: Int): String {
        val c = if (count > 1) "$count me gusta" else "un me gusta"
        return "${cleanName(user)} te mandó $c"
    }

    fun cleanName(user: String): String = clean(user).ifBlank { "Alguien" }
}

/**
 * Los likes llegan a montones. Esto junta los likes por usuario
 * y deja anunciar como mucho uno cada [windowMs] por persona.
 */
class LikeThrottle(private val windowMs: Long = 30_000) {
    private val lastSaid = HashMap<String, Long>()
    private val pending = HashMap<String, Int>()

    /** Devuelve la cantidad a anunciar, o null si todavía no toca. */
    fun add(user: String, count: Int, nowMs: Long): Int? {
        val total = (pending[user] ?: 0) + count
        val last = lastSaid[user]
        return if (last == null || nowMs - last >= windowMs) {
            lastSaid[user] = nowMs
            pending.remove(user)
            total
        } else {
            pending[user] = total
            null
        }
    }
}
