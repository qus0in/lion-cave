package net.likelion.spring4aws.app.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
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
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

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
                return 3;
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
        givenSenderAndSavableMessage();

        ChatMessageEvent event = chatUseCase.sendMessage(1L, "  안녕하세요!  ");

        assertThat(event.id()).isEqualTo(99L);
        assertThat(event.senderUsername()).isEqualTo("lion01");
        assertThat(event.senderAvatarUrl()).isEqualTo("/local-storage/avatars/1/a.png");
        assertThat(event.content()).isEqualTo("안녕하세요!");
        verify(chatEventBrokerPort).publishMessage(event);
    }

    @Test
    @DisplayName("트랜잭션 안에서는 커밋이 끝난 뒤에만 브로커로 발행한다")
    void publishesOnlyAfterCommit() {
        givenSenderAndSavableMessage();
        TransactionSynchronizationManager.initSynchronization();
        try {
            ChatMessageEvent event = chatUseCase.sendMessage(1L, "커밋 전");

            verify(chatEventBrokerPort, never()).publishMessage(any());

            TransactionSynchronizationUtils.triggerAfterCommit();
            verify(chatEventBrokerPort).publishMessage(event);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("브로커 발행이 실패해도 이미 저장된 메시지 전송은 성공으로 응답한다")
    void publishFailureDoesNotFailAlreadySavedMessage() {
        givenSenderAndSavableMessage();
        willThrow(new IllegalStateException("broker down")).given(chatEventBrokerPort).publishMessage(any());

        ChatMessageEvent event = chatUseCase.sendMessage(1L, "저장은 성공");

        assertThat(event.id()).isEqualTo(99L);
    }

    @Test
    @DisplayName("재연결 리플레이는 한 페이지 이내의 누락 메시지를 ID 오름차순 그대로 돌려준다")
    void replaysMissedMessagesWithinOnePage() {
        Member sender = createMember(1L, "lion01", null);
        // limit = maxPageSize(3) + 1 = 4
        given(chatMessageRepository.findAfter(10L, 4)).willReturn(List.of(
                createMessage(11L, sender, "a"), createMessage(12L, sender, "b"), createMessage(13L, sender, "c")
        ));
        given(objectStoragePort.resolvePublicUrl(null)).willReturn(null);

        ChatReplayView replay = chatUseCase.getMessagesAfter(10L);

        assertThat(replay.overflow()).isFalse();
        assertThat(replay.messages()).extracting(ChatMessageEvent::id).containsExactly(11L, 12L, 13L);
    }

    @Test
    @DisplayName("누락 메시지가 한 페이지를 넘으면 일부만 보내지 않고 overflow로 재동기화를 요구한다")
    void reportsOverflowWhenGapExceedsOnePage() {
        Member sender = createMember(1L, "lion01", null);
        given(chatMessageRepository.findAfter(10L, 4)).willReturn(List.of(
                createMessage(11L, sender, "a"), createMessage(12L, sender, "b"),
                createMessage(13L, sender, "c"), createMessage(14L, sender, "d")
        ));

        ChatReplayView replay = chatUseCase.getMessagesAfter(10L);

        assertThat(replay.overflow()).isTrue();
        assertThat(replay.messages()).isEmpty();
    }

    @Test
    @DisplayName("재개 지점이 없으면 리플레이하지 않는다")
    void skipsReplayWithoutResumePoint() {
        assertThat(chatUseCase.getMessagesAfter(null)).isEqualTo(ChatReplayView.none());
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

    private void givenSenderAndSavableMessage() {
        Member sender = createMember(1L, "lion01", "avatars/1/a.png");
        given(memberRepository.findById(1L)).willReturn(Optional.of(sender));
        given(objectStoragePort.resolvePublicUrl("avatars/1/a.png")).willReturn("/local-storage/avatars/1/a.png");
        given(chatMessageRepository.save(any(ChatMessage.class))).willAnswer(invocation -> {
            ChatMessage msg = invocation.getArgument(0);
            setField(msg, "id", 99L);
            setField(msg, "createdAt", Instant.parse("2026-12-18T00:00:00Z"));
            return msg;
        });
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
