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

    /**
     * The browser sends {@code Last-Event-ID} only when the same EventSource reconnects by itself. A newly
     * created EventSource cannot set headers, so the client also passes the last message it rendered as the
     * {@code lastEventId} query parameter. The header wins because it is the more recent of the two.
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(
            @AuthenticationPrincipal AuthenticatedMember principal,
            @RequestHeader(name = "Last-Event-ID", required = false) String lastEventIdHeader,
            @RequestParam(name = "lastEventId", required = false) String lastEventIdParam,
            HttpServletResponse response
    ) {
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Cache-Control", "no-cache");
        Long lastEventId = parseLastEventId(lastEventIdHeader);
        if (lastEventId == null) {
            lastEventId = parseLastEventId(lastEventIdParam);
        }
        return chatStreamPort.subscribe(principal.memberId(), principal.sessionId(), lastEventId);
    }

    private Long parseLastEventId(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(rawValue.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
