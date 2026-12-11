package ar.martin.mittslive.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {

    @Test
    fun comentario_con_envoltorio_messages() {
        val json = """{"messages":[{"type":"WebcastChatMessage","data":{"user":{"nickname":"Juan","uniqueId":"juan99"},"content":"hola Martín"}}]}"""
        val ev = EventParser.parse(json)
        assertEquals(listOf(LiveEvent.Comment("Juan", "hola Martín")), ev)
    }

    @Test
    fun comentario_sin_nickname_usa_uniqueId() {
        val json = """{"type":"WebcastChatMessage","data":{"user":{"uniqueId":"pepe"},"comment":"buenas"}}"""
        assertEquals(listOf(LiveEvent.Comment("pepe", "buenas")), EventParser.parse(json))
    }

    @Test
    fun regalo_en_combo_solo_al_final() {
        val enCurso = """{"messages":[{"type":"WebcastGiftMessage","data":{"user":{"nickname":"Ana"},"gift":{"name":"Rose","type":1},"repeatCount":3,"repeatEnd":false}}]}"""
        assertTrue(EventParser.parse(enCurso).isEmpty())
        val fin = """{"messages":[{"type":"WebcastGiftMessage","data":{"user":{"nickname":"Ana"},"gift":{"name":"Rose","type":1},"repeatCount":5,"repeatEnd":true}}]}"""
        assertEquals(listOf(LiveEvent.Gift("Ana", "Rose", 5)), EventParser.parse(fin))
    }

    @Test
    fun regalo_formato_viejo_giftDetails() {
        val json = """{"messages":[{"type":"WebcastGiftMessage","data":{"user":{"nickname":"Leo"},"giftDetails":{"giftName":"León","giftType":2},"repeatCount":1}}]}"""
        assertEquals(listOf(LiveEvent.Gift("Leo", "León", 1)), EventParser.parse(json))
    }

    @Test
    fun seguidor_y_compartir() {
        val follow = """{"messages":[{"type":"WebcastSocialMessage","data":{"user":{"nickname":"Sol"},"common":{"displayText":{"key":"pm_mt_msg_viewer_follow"}}}}]}"""
        assertEquals(listOf(LiveEvent.Follow("Sol")), EventParser.parse(follow))
        val share = """{"messages":[{"type":"WebcastSocialMessage","data":{"user":{"nickname":"Sol"},"action":3,"common":{"displayText":{"key":"pm_mt_msg_viewer_share"}}}}]}"""
        assertTrue(EventParser.parse(share).isEmpty())
    }

    @Test
    fun likes_y_fin() {
        val json = """{"messages":[{"type":"WebcastLikeMessage","data":{"user":{"nickname":"Tito"},"count":15}},{"type":"WebcastControlMessage","data":{"action":3}}]}"""
        assertEquals(listOf(LiveEvent.Like("Tito", 15), LiveEvent.Ended), EventParser.parse(json))
    }

    @Test
    fun basura_no_rompe() {
        assertTrue(EventParser.parse("no es json").isEmpty())
        assertTrue(EventParser.parse("""{"messages":[{"type":"WebcastRoomUserSeqMessage","data":{}}]}""").isEmpty())
        assertEquals(listOf(LiveEvent.Comment("Alguien", "hola")),
            EventParser.parse("""{"messages":[{"type":"WebcastChatMessage","data":{"content":"hola"}}]}"""))
    }

    @Test
    fun frases() {
        assertEquals("Juan dice: hola Martín, ¿cómo va?", Speech.comment("Juan", "hola Martín, ¿cómo va? 🔥🔥"))
        assertEquals("Ana dice: mirá", Speech.comment("Ana", "mirá https://spam.com/x"))
        assertNull(Speech.comment("Ana", "😂😂😂"))
        assertEquals("¡Gracias María por 5 Rosa!", Speech.gift("María", "Rosa", 5))
        assertEquals("¡Gracias María por Rosa!", Speech.gift("María", "Rosa", 1))
        assertEquals("¡Gracias por seguirme, Alguien!", Speech.follow("✨✨"))
        assertEquals(200, Speech.clean("a".repeat(500)).length)
    }

    @Test
    fun likes_se_agrupan() {
        val t = LikeThrottle(30_000)
        assertEquals(10, t.add("Tito", 10, 0))
        assertNull(t.add("Tito", 5, 1_000))
        assertNull(t.add("Tito", 5, 20_000))
        assertEquals(12, t.add("Tito", 2, 31_000))
        assertEquals(3, t.add("Otro", 3, 31_000))
    }
}
