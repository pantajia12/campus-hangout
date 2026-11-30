package com.campushangout.android.core.model

import com.campushangout.android.core.network.ApiEnvelope
import com.campushangout.android.core.network.NetworkFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Knock, friend and recommendation responses as the server sends them (docs/api/social.md, section 6). */
class FriendModelsTest {

    private val json = NetworkFactory.json

    @Test
    fun `reads recommendations with shared interests, languages and a score`() {
        val body = """
            {"success":true,"data":[{
              "user":{"userId":51,"displayName":"Minji","nationality":"KR","major":"Software","avatarColor":3},
              "sharedInterestIds":[1,13],"sharedLanguageIds":[2],"score":0.62
            }],"error":null}
        """.trimIndent()
        val item = json.decodeFromString<ApiEnvelope<List<Recommendation>>>(body).data!!.single()
        assertEquals("Minji", item.user.displayName)
        assertEquals(listOf(1L, 13L), item.sharedInterestIds)
        assertEquals(0.62, item.score, 0.0001)
    }

    @Test
    fun `reads a pending knock without a room and an accepted one with its chat`() {
        val body = """
            {"success":true,"data":[
              {"id":3,"from":{"userId":1,"displayName":"Mina","avatarColor":2},"to":{"userId":2,"displayName":"Hakon"},
               "message":"Hi!","status":"PENDING","roomId":null,"createdAt":"2026-12-01T09:00:00Z"},
              {"id":4,"from":{"userId":1,"displayName":"Mina"},"to":{"userId":3,"displayName":"Leo"},
               "message":"Coffee?","status":"ACCEPTED","roomId":77,"createdAt":"2026-12-01T09:05:00Z"}
            ],"error":null}
        """.trimIndent()
        val knocks = json.decodeFromString<ApiEnvelope<List<Knock>>>(body).data!!
        assertNull(knocks[0].roomId)
        assertEquals(77L, knocks[1].roomId)
        assertEquals(1, knocks[1].to.avatarColor)
    }

    @Test
    fun `reads knock socket events, which may have no room`() {
        val received = json.decodeFromString<SocketEvent>("""{"type":"KNOCK_RECEIVED","knockId":9}""")
        assertEquals(FriendValues.SOCKET_KNOCK_RECEIVED, received.type)
        assertNull(received.roomId)
        val accepted = json.decodeFromString<SocketEvent>("""{"type":"KNOCK_ACCEPTED","roomId":12,"knockId":9}""")
        assertEquals(12L, accepted.roomId)
        assertEquals(9L, accepted.knockId)
    }
}
