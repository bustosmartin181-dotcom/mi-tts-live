package ar.martin.mittslive.core

import org.json.JSONArray
import org.json.JSONObject

/** Eventos del vivo que nos interesan. */
sealed class LiveEvent {
    data class Comment(val user: String, val text: String) : LiveEvent()
    data class Gift(val user: String, val giftName: String, val count: Int) : LiveEvent()
    data class Follow(val user: String) : LiveEvent()
    data class Like(val user: String, val count: Int) : LiveEvent()
    object Ended : LiveEvent()
}

/**
 * Lee los mensajes JSON que manda el servidor de Euler Stream.
 * Es "defensivo": prueba varios nombres de campo porque el formato
 * puede variar entre versiones.
 */
object EventParser {

    fun parse(raw: String): List<LiveEvent> {
        val root = try {
            JSONObject(raw)
        } catch (e: Exception) {
            return emptyList()
        }
        val list = mutableListOf<JSONObject>()
        val arr: JSONArray? = root.optJSONArray("messages")
        if (arr != null) {
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { list.add(it) }
        } else if (root.has("type")) {
            list.add(root)
        }
        return list.mapNotNull { parseOne(it) }
    }

    private fun parseOne(msg: JSONObject): LiveEvent? {
        val type = msg.optString("type", msg.optString("method", ""))
        val data = msg.optJSONObject("data") ?: msg
        return when {
            type.contains("Chat", true) -> {
                val text = firstString(data, "content", "comment", "text")
                if (text.isBlank()) null else LiveEvent.Comment(userName(data), text)
            }
            type.contains("Gift", true) -> parseGift(data)
            type.contains("Social", true) || type.contains("Follow", true) -> {
                if (isFollow(type, data)) LiveEvent.Follow(userName(data)) else null
            }
            type.contains("Like", true) -> {
                val c = firstInt(data, "count", "likeCount") ?: 1
                LiveEvent.Like(userName(data), if (c < 1) 1 else c)
            }
            type.contains("StreamEnd", true) || type.contains("LiveEnd", true) -> LiveEvent.Ended
            type.contains("Control", true) -> {
                val action = firstInt(data, "action")
                if (action == 3 || action == 4) LiveEvent.Ended else null
            }
            else -> null
        }
    }

    private fun parseGift(data: JSONObject): LiveEvent? {
        // Regalos en combo: TikTok manda un mensaje por cada toque.
        // Solo anunciamos cuando el combo terminó (repeatEnd).
        val giftObj = data.optJSONObject("gift") ?: data.optJSONObject("giftDetails")
        val giftType = giftObj?.let { firstInt(it, "type", "giftType") } ?: firstInt(data, "giftType")
        val repeatEnd = when (val v = data.opt("repeatEnd")) {
            is Boolean -> v
            is Number -> v.toInt() == 1
            else -> null
        }
        if (giftType == 1 && repeatEnd == false) return null

        val name = giftObj?.let { firstString(it, "name", "giftName", "describe") }
            ?.takeIf { it.isNotBlank() }
            ?: data.optJSONObject("extendedGiftInfo")?.let { firstString(it, "name") }?.takeIf { it.isNotBlank() }
            ?: firstString(data, "giftName").takeIf { it.isNotBlank() }
            ?: "un regalo"
        val count = firstInt(data, "repeatCount", "comboCount") ?: 1
        return LiveEvent.Gift(userName(data), name, if (count < 1) 1 else count)
    }

    private fun isFollow(type: String, data: JSONObject): Boolean {
        if (type.contains("Follow", true)) return true
        val action = firstInt(data, "action")
        if (action == 1) return true
        val display = data.optJSONObject("common")?.optJSONObject("displayText")
        val key = display?.let { firstString(it, "key", "defaultPattern") } ?: ""
        val label = firstString(data, "label", "displayType")
        return key.contains("follow", true) || label.contains("follow", true)
    }

    fun userName(data: JSONObject): String {
        val u = data.optJSONObject("user") ?: data.optJSONObject("fromUser")
        val name = u?.let { firstString(it, "nickname", "nickName", "uniqueId", "displayId") } ?: ""
        return name.ifBlank { "Alguien" }
    }

    private fun firstString(o: JSONObject, vararg keys: String): String {
        for (k in keys) {
            val v = o.opt(k)
            if (v is String && v.isNotBlank()) return v
        }
        return ""
    }

    private fun firstInt(o: JSONObject, vararg keys: String): Int? {
        for (k in keys) {
            when (val v = o.opt(k)) {
                is Number -> return v.toInt()
                is String -> v.toIntOrNull()?.let { return it }
            }
        }
        return null
    }
}
