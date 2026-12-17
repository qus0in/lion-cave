package net.likelion.spring4aws.infra.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import java.util.List;
import net.likelion.spring4aws.domain.chat.ChatMessage;
import net.likelion.spring4aws.domain.member.Member;
import net.likelion.spring4aws.infra.config.JpaAuditingConfig;
import net.likelion.spring4aws.infra.config.QuerydslConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

@Tag("regression")
@DataJpaTest
@Import({JpaAuditingConfig.class, QuerydslConfig.class, QuerydslChatMessageRepository.class, ChatMessageRepositoryAdapter.class})
@DisplayName("QuerydslChatMessageRepository OpenFeign QueryDSL 커서·증분 회귀 테스트")
class QuerydslChatMessageRepositoryTest {

    @Autowired
    private SpringDataMemberJpaRepository memberRepository;

    @Autowired
    private ChatMessageRepositoryAdapter chatMessageRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("OpenFeign QueryDSL로 beforeId 커서 페이징과 afterId 증분 조회 및 sender fetchJoin이 동작한다")
    void cursorAndIncrementalQueriesWorkWithFetchJoin() {
        Member sender = memberRepository.save(Member.register("chat_lion", "{bcrypt}$2a$10$hash"));
        ChatMessage m1 = chatMessageRepository.save(ChatMessage.create(sender, "msg-1", 1000));
        ChatMessage m2 = chatMessageRepository.save(ChatMessage.create(sender, "msg-2", 1000));
        ChatMessage m3 = chatMessageRepository.save(ChatMessage.create(sender, "msg-3", 1000));
        ChatMessage m4 = chatMessageRepository.save(ChatMessage.create(sender, "msg-4", 1000));
        entityManager.flush();
        entityManager.clear();

        // Latest 2 messages (DESC)
        List<ChatMessage> page1 = chatMessageRepository.findRecentBefore(null, 2);
        assertThat(page1).extracting(ChatMessage::getId).containsExactly(m4.getId(), m3.getId());
        // Verify sender is eagerly fetched (no LazyInitializationException after detach)
        entityManager.clear();
        assertThat(page1.get(0).getSender().getUsername()).isEqualTo("chat_lion");

        // Older page before m3
        List<ChatMessage> page2 = chatMessageRepository.findRecentBefore(m3.getId(), 2);
        assertThat(page2).extracting(ChatMessage::getId).containsExactly(m2.getId(), m1.getId());

        // Boundary: older than m1 -> empty
        assertThat(chatMessageRepository.findRecentBefore(m1.getId(), 2)).isEmpty();

        // SSE Last-Event-ID catch-up after m2 (ASC)
        List<ChatMessage> catchUp = chatMessageRepository.findAfter(m2.getId(), 10);
        assertThat(catchUp).extracting(ChatMessage::getId).containsExactly(m3.getId(), m4.getId());
    }
}
