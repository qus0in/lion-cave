package net.likelion.spring4aws.infra.persistence;

import net.likelion.spring4aws.domain.chat.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataChatMessageJpaRepository extends JpaRepository<ChatMessage, Long> {
}
