package net.likelion.spring4aws.infra.persistence;

import java.util.List;
import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.domain.chat.ChatMessage;
import net.likelion.spring4aws.domain.chat.ChatMessageRepository;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ChatMessageRepositoryAdapter implements ChatMessageRepository {

    private final SpringDataChatMessageJpaRepository jpaRepository;
    private final QuerydslChatMessageRepository querydslRepository;

    @Override
    public ChatMessage save(ChatMessage message) {
        return jpaRepository.save(message);
    }

    @Override
    public List<ChatMessage> findRecentBefore(Long beforeId, int limit) {
        return querydslRepository.findRecentBefore(beforeId, limit);
    }

    @Override
    public List<ChatMessage> findAfter(Long afterId, int limit) {
        return querydslRepository.findAfter(afterId, limit);
    }
}
