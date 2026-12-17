package net.likelion.spring4aws.ui.api;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.app.auth.AuthenticatedMember;
import net.likelion.spring4aws.app.chat.ChatHistoryView;
import net.likelion.spring4aws.app.chat.ChatStreamPort;
import net.likelion.spring4aws.app.chat.ChatUseCase;
import net.likelion.spring4aws.domain.port.ChatMessageEvent;
import net.likelion.spring4aws.ui.dto.SendMessageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatApiController {

    private final ChatUseCase chatUseCase;
    private final ChatStreamPort chatStreamPort;

    @GetMapping("/messages")
    public ResponseEntity<ChatHistoryView> getMessages(
            @RequestParam(name = "beforeId", required = false) Long beforeId,
            @RequestParam(name = "size", required = false) Integer size
    ) {
        return ResponseEntity.ok(chatUseCase.getHistory(beforeId, size));
    }

    @PostMapping("/messages")
    public ResponseEntity<ChatMessageEvent> sendMessage(
            @AuthenticationPrincipal AuthenticatedMember principal,
            @Valid @RequestBody SendMessageRequest request
    ) {
        ChatMessageEvent sent = chatUseCase.sendMessage(principal.memberId(), request.content());
        return ResponseEntity.status(HttpStatus.CREATED).body(sent);
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(
            @AuthenticationPrincipal AuthenticatedMember principal,
            @RequestHeader(name = "Last-Event-ID", required = false) String lastEventIdHeader,
            HttpServletResponse response
    ) {
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Cache-Control", "no-cache");
        Long lastEventId = parseLastEventId(lastEventIdHeader);
        return chatStreamPort.subscribe(principal.memberId(), principal.sessionId(), lastEventId);
    }

    private Long parseLastEventId(String headerValue) {
        if (headerValue == null || headerValue.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(headerValue.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
