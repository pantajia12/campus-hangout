package com.campushangout.server.social.chat.controller

import com.campushangout.server.common.auth.AuthUser
import com.campushangout.server.common.auth.CurrentUser
import com.campushangout.server.common.response.ApiResponse
import com.campushangout.server.social.chat.ChatRules
import com.campushangout.server.social.chat.dto.ChatSummaryResponse
import com.campushangout.server.social.chat.dto.MarkReadRequest
import com.campushangout.server.social.chat.dto.MessagePageResponse
import com.campushangout.server.social.chat.dto.MessageResponse
import com.campushangout.server.social.chat.dto.SendMessageRequest
import com.campushangout.server.social.chat.service.ChatService
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1")
class ChatController(private val chatService: ChatService) {

    @GetMapping("/rooms/{roomId}/messages")
    fun messages(
        @CurrentUser user: AuthUser,
        @PathVariable roomId: Long,
        @RequestParam(name = "before", required = false) before: Long?,
        @RequestParam(name = "size", defaultValue = "" + ChatRules.DEFAULT_PAGE_SIZE) size: Int,
    ): ResponseEntity<ApiResponse<MessagePageResponse>> =
        ResponseEntity.ok(ApiResponse.ok(chatService.messages(roomId, user.userId, before, size)))

    @PostMapping("/rooms/{roomId}/messages")
    fun send(
        @CurrentUser user: AuthUser,
        @PathVariable roomId: Long,
        @Valid @RequestBody request: SendMessageRequest,
    ): ResponseEntity<ApiResponse<MessageResponse>> =
        ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(chatService.send(roomId, user.userId, request.content.orEmpty())))

    @PostMapping("/rooms/{roomId}/read")
    fun markRead(
        @CurrentUser user: AuthUser,
        @PathVariable roomId: Long,
        @RequestBody request: MarkReadRequest,
    ): ResponseEntity<ApiResponse<Unit>> {
        chatService.markRead(roomId, user.userId, request.lastReadMessageId)
        return ResponseEntity.ok(ApiResponse.ok())
    }

    @GetMapping("/me/chats")
    fun chats(@CurrentUser user: AuthUser): ResponseEntity<ApiResponse<List<ChatSummaryResponse>>> =
        ResponseEntity.ok(ApiResponse.ok(chatService.chats(user.userId)))
}
