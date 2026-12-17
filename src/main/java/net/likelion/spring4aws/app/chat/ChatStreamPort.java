package net.likelion.spring4aws.app.chat;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

public interface ChatStreamPort {

    SseEmitter subscribe(Long memberId, String sessionId, Long lastEventId);

    int activeConnectionCount();
}
