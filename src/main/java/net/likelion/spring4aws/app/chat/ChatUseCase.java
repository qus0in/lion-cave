package net.likelion.spring4aws.app.chat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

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

        publishAfterCommit(event);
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
    public List<ChatMessageEvent> getMessagesAfter(Long afterId) {
        if (afterId == null || afterId < 1L) {
            return List.of();
        }
        return chatMessageRepository.findAfter(afterId, chatPolicyConfig.maxPageSize())
                .stream()
                .map(this::toEvent)
                .toList();
    }

    private int clampPageSize(Integer requestedSize) {
        if (requestedSize == null) {
            return chatPolicyConfig.defaultPageSize();
        }
        return Math.max(1, Math.min(requestedSize, chatPolicyConfig.maxPageSize()));
    }

    private void publishAfterCommit(ChatMessageEvent event) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    chatEventBrokerPort.publishMessage(event);
                }
            });
            return;
        }
        chatEventBrokerPort.publishMessage(event);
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
