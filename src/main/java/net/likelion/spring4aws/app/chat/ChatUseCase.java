package net.likelion.spring4aws.app.chat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.app.support.TransactionCallbacks;
import net.likelion.spring4aws.domain.chat.ChatMessage;
import net.likelion.spring4aws.domain.chat.ChatMessageRepository;
import net.likelion.spring4aws.domain.error.BusinessException;
import net.likelion.spring4aws.domain.error.ErrorCode;
import net.likelion.spring4aws.domain.member.Member;
import net.likelion.spring4aws.domain.member.MemberRepository;
import net.likelion.spring4aws.domain.port.ChatEventBrokerPort;
import net.likelion.spring4aws.domain.port.ChatMessageEvent;
import net.likelion.spring4aws.domain.port.ObjectStoragePort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatUseCase {

    private final ChatMessageRepository chatMessageRepository;
    private final MemberRepository memberRepository;
    private final ObjectStoragePort objectStoragePort;
    private final ChatEventBrokerPort chatEventBrokerPort;
    private final ChatPolicyConfig chatPolicyConfig;

    @Transactional
    public ChatMessageEvent sendMessage(Long senderId, String rawContent) {
        Member sender = memberRepository.findById(senderId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));

        ChatMessage message = ChatMessage.create(sender, rawContent, chatPolicyConfig.maxMessageLength());
        ChatMessage saved = chatMessageRepository.save(message);
        ChatMessageEvent event = toEvent(saved);

        // Never broadcast a message that ends up rolled back. A publish failure must not fail the request
        // either: the message is already stored, and a failed response would make the client resend it.
        TransactionCallbacks.afterCommit("publish chat message", () -> chatEventBrokerPort.publishMessage(event));
        log.debug("Chat message saved id={} senderId={}", event.id(), senderId);
        return event;
    }

    @Transactional(readOnly = true)
    public ChatHistoryView getHistory(Long beforeId, Integer requestedSize) {
        int pageSize = clampPageSize(requestedSize);
        List<ChatMessage> fetched = chatMessageRepository.findRecentBefore(beforeId, pageSize + 1);

        boolean hasMore = fetched.size() > pageSize;
        List<ChatMessage> page = hasMore ? fetched.subList(0, pageSize) : fetched;

        List<ChatMessageEvent> chronological = new ArrayList<>(page.size());
        for (ChatMessage msg : page) {
            chronological.add(toEvent(msg));
        }
        Collections.reverse(chronological);

        Long nextBeforeId = hasMore && !chronological.isEmpty() ? chronological.get(0).id() : null;
        return new ChatHistoryView(chronological, hasMore, nextBeforeId);
    }

    @Transactional(readOnly = true)
    public ChatReplayView getMessagesAfter(Long afterId) {
        if (afterId == null || afterId < 0L) {
            return ChatReplayView.none();
        }
        int pageSize = chatPolicyConfig.maxPageSize();
        List<ChatMessage> fetched = chatMessageRepository.findAfter(afterId, pageSize + 1);
        if (fetched.size() > pageSize) {
            return ChatReplayView.tooFarBehind();
        }
        List<ChatMessageEvent> missed = new ArrayList<>(fetched.size());
        for (ChatMessage msg : fetched) {
            missed.add(toEvent(msg));
        }
        return new ChatReplayView(missed, false);
    }

    private int clampPageSize(Integer requestedSize) {
        if (requestedSize == null) {
            return chatPolicyConfig.defaultPageSize();
        }
        return Math.max(1, Math.min(requestedSize, chatPolicyConfig.maxPageSize()));
    }

    private ChatMessageEvent toEvent(ChatMessage message) {
        Member sender = message.getSender();
        Instant createdAt = message.getCreatedAt() != null ? message.getCreatedAt() : Instant.now();
        return new ChatMessageEvent(
                message.getId(),
                sender.getId(),
                sender.getUsername(),
                objectStoragePort.resolvePublicUrl(sender.getAvatarKey()),
                message.getContent(),
                createdAt
        );
    }
}
