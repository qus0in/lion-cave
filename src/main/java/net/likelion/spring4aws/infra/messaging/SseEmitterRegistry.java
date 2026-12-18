package net.likelion.spring4aws.infra.messaging;

import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.app.chat.ChatReplayView;
import net.likelion.spring4aws.app.chat.ChatStreamPort;
import net.likelion.spring4aws.app.chat.ChatUseCase;
import net.likelion.spring4aws.domain.port.ChatMessageEvent;
import net.likelion.spring4aws.domain.port.SessionEndReason;
import net.likelion.spring4aws.infra.config.properties.AppChatProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Slf4j
@Component
@RequiredArgsConstructor
public class SseEmitterRegistry implements ChatStreamPort {

    public static final String EVENT_CONNECTED = "connected";
    public static final String EVENT_MESSAGE = "message";
    public static final String EVENT_HEARTBEAT = "heartbeat";
    public static final String EVENT_RESYNC = "resync";
    public static final String EVENT_SESSION_EXPIRED = "session-expired";

    private final AppChatProperties chatProperties;
    private final ChatUseCase chatUseCase;
    private final ConcurrentHashMap<EmitterKey, SseEmitter> emitters = new ConcurrentHashMap<>();

    @Override
    public SseEmitter subscribe(Long memberId, String sessionId, Long lastEventId) {
        SseEmitter emitter = new SseEmitter(chatProperties.sseTimeoutMillis());
        EmitterKey key = new EmitterKey(memberId, sessionId, UUID.randomUUID().toString());
        emitters.put(key, emitter);

        emitter.onCompletion(() -> removeEmitter(key, "completed"));
        emitter.onTimeout(() -> {
            removeEmitter(key, "timeout");
            emitter.complete();
        });
        emitter.onError(ex -> removeEmitter(key, "error:" + ex.getClass().getSimpleName()));

        log.info("SSE subscribed memberId={} activeConnections={}", memberId, emitters.size());

        boolean sentConnected = sendSafely(key, emitter, SseEmitter.event()
                .name(EVENT_CONNECTED)
                .data(Map.of("status", "connected", "onlineCount", countUniqueMembers())));

        if (sentConnected && lastEventId != null) {
            replayMissedMessages(key, emitter, lastEventId);
        }
        return emitter;
    }

    @Override
    public int activeConnectionCount() {
        return emitters.size();
    }

    public int countUniqueMembers() {
        return (int) emitters.keySet().stream()
                .map(EmitterKey::memberId)
                .distinct()
                .count();
    }

    public void broadcastMessage(ChatMessageEvent event) {
        for (Map.Entry<EmitterKey, SseEmitter> entry : emitters.entrySet()) {
            sendMessageEvent(entry.getKey(), entry.getValue(), event);
        }
    }

    public int evictSession(Long memberId, String evictedSessionId, SessionEndReason reason) {
        if (memberId == null || evictedSessionId == null) {
            return 0;
        }
        int evictedCount = 0;
        for (Map.Entry<EmitterKey, SseEmitter> entry : emitters.entrySet()) {
            EmitterKey key = entry.getKey();
            if (memberId.equals(key.memberId()) && evictedSessionId.equals(key.sessionId())) {
                SseEmitter emitter = emitters.remove(key);
                if (emitter != null) {
                    evictedCount++;
                    try {
                        emitter.send(SseEmitter.event()
                                .name(EVENT_SESSION_EXPIRED)
                                .data(Map.of("reason", reason.code())));
                    } catch (IOException | IllegalStateException ignored) {
                        // Client already disconnected
                    } finally {
                        try {
                            emitter.complete();
                        } catch (IllegalStateException ignored) {
                            // Already completed
                        }
                    }
                }
            }
        }
        if (evictedCount > 0) {
            log.info("Closed live SSE connections of ended session memberId={} reason={} count={}",
                    memberId, reason.code(), evictedCount);
        }
        return evictedCount;
    }

    @Scheduled(fixedDelayString = "${app.chat.heartbeat-interval-millis}")
    public void sendHeartbeats() {
        if (emitters.isEmpty()) {
            return;
        }
        Map<String, Object> payload = Map.of("onlineCount", countUniqueMembers());
        for (Map.Entry<EmitterKey, SseEmitter> entry : emitters.entrySet()) {
            sendSafely(entry.getKey(), entry.getValue(), SseEmitter.event()
                    .name(EVENT_HEARTBEAT)
                    .data(payload));
        }
    }

    @PreDestroy
    public void shutdownAll() {
        for (Map.Entry<EmitterKey, SseEmitter> entry : emitters.entrySet()) {
            SseEmitter emitter = emitters.remove(entry.getKey());
            if (emitter != null) {
                try {
                    emitter.complete();
                } catch (IllegalStateException ignored) {
                    // Already completed
                }
            }
        }
    }

    /**
     * The emitter is registered before the replay so no live message is lost in between. A live message may
     * therefore arrive before or alongside the replayed ones; the client de-duplicates and orders by id.
     */
    private void replayMissedMessages(EmitterKey key, SseEmitter emitter, Long lastEventId) {
        ChatReplayView replay = chatUseCase.getMessagesAfter(lastEventId);
        if (replay.overflow()) {
            sendSafely(key, emitter, SseEmitter.event()
                    .name(EVENT_RESYNC)
                    .data(Map.of("reason", "replay_overflow")));
            return;
        }
        for (ChatMessageEvent msg : replay.messages()) {
            if (!sendMessageEvent(key, emitter, msg)) {
                return;
            }
        }
    }

    private boolean sendMessageEvent(EmitterKey key, SseEmitter emitter, ChatMessageEvent event) {
        return sendSafely(key, emitter, SseEmitter.event()
                .id(String.valueOf(event.id()))
                .name(EVENT_MESSAGE)
                .data(event));
    }

    private boolean sendSafely(EmitterKey key, SseEmitter emitter, SseEmitter.SseEventBuilder eventBuilder) {
        try {
            emitter.send(eventBuilder);
            return true;
        } catch (IOException | IllegalStateException ex) {
            emitters.remove(key);
            log.debug("Removed broken SSE emitter memberId={} reason={}",
                    key.memberId(), ex.getClass().getSimpleName());
            return false;
        }
    }

    private void removeEmitter(EmitterKey key, String reason) {
        if (emitters.remove(key) != null) {
            log.debug("SSE disconnected memberId={} reason={} remaining={}",
                    key.memberId(), reason, emitters.size());
        }
    }

    public record EmitterKey(Long memberId, String sessionId, String connectionId) {
    }
}
