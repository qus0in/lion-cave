package net.likelion.spring4aws.app.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import net.likelion.spring4aws.domain.chat.ChatMessage;
import net.likelion.spring4aws.domain.chat.ChatMessageRepository;
import net.likelion.spring4aws.domain.member.Member;
import net.likelion.spring4aws.domain.member.MemberRepository;
import net.likelion.spring4aws.domain.port.ChatEventBrokerPort;
import net.likelion.spring4aws.domain.port.ChatMessageEvent;
import net.likelion.spring4aws.domain.port.ObjectStoragePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("ChatUseCase 단위 테스트")
class ChatUseCaseTest {

    @Mock
    private ChatMessageRepository chatMessageRepository;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private ObjectStoragePort objectStoragePort;
    @Mock
    private ChatEventBrokerPort chatEventBrokerPort;

    private ChatUseCase chatUseCase;

    @BeforeEach
    void setUp() {
        ChatPolicyConfig policyConfig = new ChatPolicyConfig() {
            @Override
            public int maxMessageLength() {
                return 1000;
            }

            @Override
            public int defaultPageSize() {
                return 2;
            }

            @Override
            public int maxPageSize() {
                return 50;
            }

            @Override
            public long sseTimeoutMillis() {
                return 60_000L;
            }

            @Override
            public long heartbeatIntervalMillis() {
                return 25_000L;
            }
        };
        chatUseCase = new ChatUseCase(
                chatMessageRepository,
                memberRepository,
                objectStoragePort,
                chatEventBrokerPort,
                policyConfig
        );
    }

    @Test
    @DisplayName("메시지 전송 시 저장 후 아바타 URL이 포함된 이벤트를 브로커로 발행한다")
    void sendsAndPublishesMessageEvent() {
        Member sender = createMember(1L, "lion01", "avatars/1/a.png");
        given(memberRepository.findById(1L)).willReturn(Optional.of(sender));
        given(objectStoragePort.resolvePublicUrl("avatars/1/a.png")).willReturn("/local-storage/avatars/1/a.png");
        given(chatMessageRepository.save(any(ChatMessage.class))).willAnswer(invocation -> {
            ChatMessage msg = invocation.getArgument(0);
            setField(msg, "id", 99L);
            setField(msg, "createdAt", Instant.parse("2026-12-18T00:00:00Z"));
            return msg;
        });

        ChatMessageEvent event = chatUseCase.sendMessage(1L, "  안녕하세요!  ");

        assertThat(event.id()).isEqualTo(99L);
        assertThat(event.senderUsername()).isEqualTo("lion01");
        assertThat(event.senderAvatarUrl()).isEqualTo("/local-storage/avatars/1/a.png");
        assertThat(event.content()).isEqualTo("안녕하세요!");
        verify(chatEventBrokerPort).publishMessage(event);
    }

    @Test
    @DisplayName("커서 히스토리 조회 시 size+1 건 조회로 hasMore와 시간순 정렬 및 nextBeforeId를 계산한다")
    void computesCursorPaginationAndChronologicalOrder() {
        Member sender = createMember(1L, "lion01", null);
        ChatMessage m3 = createMessage(30L, sender, "third");
        ChatMessage m2 = createMessage(20L, sender, "second");
        ChatMessage m1 = createMessage(10L, sender, "first");

        // Repository returns descending by ID (limit = defaultPageSize(2) + 1 = 3)
        given(chatMessageRepository.findRecentBefore(null, 3)).willReturn(List.of(m3, m2, m1));
        given(objectStoragePort.resolvePublicUrl(null)).willReturn(null);

        ChatHistoryView history = chatUseCase.getHistory(null, null);

        assertThat(history.hasMore()).isTrue();
        assertThat(history.nextBeforeId()).isEqualTo(20L);
        assertThat(history.messages()).extracting(ChatMessageEvent::id).containsExactly(20L, 30L);
    }

    private Member createMember(Long id, String username, String avatarKey) {
        Member m = Member.register(username, "{bcrypt}$2a$10$hash");
        setField(m, "id", id);
        if (avatarKey != null) {
            m.updateAvatar(avatarKey);
        }
        return m;
    }

    private ChatMessage createMessage(Long id, Member sender, String content) {
        ChatMessage msg = ChatMessage.create(sender, content, 1000);
        setField(msg, "id", id);
        setField(msg, "createdAt", Instant.parse("2026-12-18T00:00:00Z"));
        return msg;
    }

    private void setField(Object target, String name, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(name);
            f.setAccessible(true);
            f.set(target, value);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
