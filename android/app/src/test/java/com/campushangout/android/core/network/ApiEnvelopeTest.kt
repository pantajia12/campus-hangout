package com.campushangout.android.core.network

import com.campushangout.android.core.model.Me
import com.campushangout.android.core.model.Page
import com.campushangout.android.core.model.RoomSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app must read the server's envelope and survive fields it does not know yet. */
class ApiEnvelopeTest {

    private val json = NetworkFactory.json

    @Test
    fun `reads a page of rooms and ignores unknown fields`() {
        val body = """
            {"success":true,"data":{"items":[{
              "id":7,"title":"Korean BBQ","startsAt":"2026-12-03T09:30:00Z","location":"Heukseok",
              "maxMembers":6,"memberCount":2,"mode":"ANONYMOUS","joinPolicy":"OPEN","status":"OPEN",
              "myStatus":"NONE","newFieldFromServer":"ignored",
              "category":{"id":1,"code":"FOOD_CAFE","name":"Food & Cafe","nameKo":"맛집·카페"}
            }],"page":0,"size":20,"hasNext":false},"error":null}
        """.trimIndent()

        val envelope = json.decodeFromString<ApiEnvelope<Page<RoomSummary>>>(body)

        assertTrue(envelope.success)
        val room = envelope.data!!.items.single()
        assertEquals(7L, room.id)
        assertEquals("FOOD_CAFE", room.category.code)
        assertFalse(envelope.data!!.hasNext)
    }

    @Test
    fun `reads an error envelope with field details`() {
        val body = """
            {"success":false,"data":null,"error":{"code":"INVALID_INPUT","message":"Invalid input",
             "details":[{"field":"title","reason":"must not be blank"}]}}
        """.trimIndent()

        val envelope = json.decodeFromString<ApiEnvelope<Page<RoomSummary>>>(body)

        assertFalse(envelope.success)
        assertNull(envelope.data)
        assertEquals("INVALID_INPUT", envelope.error!!.code)
        assertEquals("title", envelope.error!!.details!!.single().field)
    }

    @Test
    fun `reads a user who has no profile yet`() {
        val body = """{"success":true,"data":{"userId":3,"email":"a@cau.ac.kr","verified":false,"profile":null}}"""

        val me = json.decodeFromString<ApiEnvelope<Me>>(body).data!!

        assertEquals(3L, me.userId)
        assertNull(me.profile)
    }
}
