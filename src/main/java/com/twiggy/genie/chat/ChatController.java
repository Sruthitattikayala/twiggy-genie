package com.twiggy.genie.chat;

import com.twiggy.genie.chat.ChatDtos.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final GenieChatService chatService;

    public ChatController(GenieChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping
    public ChatResponse sendMessage(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody ChatRequest request
    ) {
        return chatService.chat(currentUserId(jwt), request);
    }

    @GetMapping("/conversations")
    public List<ConversationSummary> listConversations(@AuthenticationPrincipal Jwt jwt) {
        return chatService.listConversations(currentUserId(jwt));
    }

    @GetMapping("/conversations/{conversationId}/messages")
    public List<ChatMessageView> getMessages(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID conversationId
    ) {
        return chatService.getMessages(currentUserId(jwt), conversationId);
    }

    @GetMapping("/tool-logs")
    public List<ToolLogView> getToolLogs(@AuthenticationPrincipal Jwt jwt) {
        return chatService.getToolLogs(currentUserId(jwt));
    }

    private UUID currentUserId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
