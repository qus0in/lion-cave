package net.likelion.spring4aws.app.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.Optional;
import net.likelion.spring4aws.domain.error.BusinessException;
import net.likelion.spring4aws.domain.error.ErrorCode;
import net.likelion.spring4aws.domain.member.Member;
import net.likelion.spring4aws.domain.member.MemberRepository;
import net.likelion.spring4aws.domain.port.ActiveSessionPort;
import net.likelion.spring4aws.domain.port.PasswordHasherPort;
import net.likelion.spring4aws.domain.port.SessionEndReason;
import net.likelion.spring4aws.domain.port.SessionEvictionPublisherPort;
import net.likelion.spring4aws.domain.port.TokenProviderPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthUseCase 단위 테스트")
class AuthUseCaseTest {

    @Mock
    private MemberRepository memberRepository;
    @Mock
    private PasswordHasherPort passwordHasherPort;
    @Mock
    private TokenProviderPort tokenProviderPort;
    @Mock
    private ActiveSessionPort activeSessionPort;
    @Mock
    private SessionEvictionPublisherPort sessionEvictionPublisherPort;

    private AuthUseCase authUseCase;

    @BeforeEach
    void setUp() {
        authUseCase = new AuthUseCase(
                memberRepository,
                passwordHasherPort,
                tokenProviderPort,
                activeSessionPort,
                sessionEvictionPublisherPort
        );
    }

    @Nested
    @DisplayName("회원가입 시")
    class Signup {

        @Test
        @DisplayName("유효한 아이디와 비밀번호로 가입하면 회원을 저장하고 단일 세션과 JWT를 발급한다")
        void signsUpAndIssuesSession() {
            // given
            given(memberRepository.existsByUsername("lion01")).willReturn(false);
            given(passwordHasherPort.encode("secret123")).willReturn("hashed-pw");
            given(memberRepository.save(any(Member.class))).willAnswer(invocation -> {
                Member m = invocation.getArgument(0);
                setMemberId(m, 1L);
                return m;
            });
            given(tokenProviderPort.accessExpirationSeconds()).willReturn(3600L);
            given(activeSessionPort.register(eq(1L), anyString(), eq(Duration.ofSeconds(3600L))))
                    .willReturn(Optional.empty());
            given(tokenProviderPort.issueAccessToken(eq(1L), eq("lion01"), anyString())).willReturn("jwt-token");

            // when
            AuthResult result = authUseCase.signup("lion01", "secret123");

            // then
            assertThat(result.memberId()).isEqualTo(1L);
            assertThat(result.username()).isEqualTo("lion01");
            assertThat(result.accessToken()).isEqualTo("jwt-token");
            verify(sessionEvictionPublisherPort, never()).publishSessionEvicted(anyLong(), anyString(), any());
        }

        @Test
        @DisplayName("이미 존재하는 아이디면 CONFLICT 예외를 발생시킨다")
        void rejectsDuplicateUsername() {
            given(memberRepository.existsByUsername("lion01")).willReturn(true);

            assertThatThrownBy(() -> authUseCase.signup("lion01", "secret123"))
                    .isInstanceOf(BusinessException.class)
                    .extracting(ex -> ((BusinessException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.CONFLICT);
        }
    }

    @Nested
    @DisplayName("로그인 및 다중 로그인 제한 시")
    class Login {

        @Test
        @DisplayName("기존 활성 세션이 있는 계정으로 재로그인하면 이전 세션 만료 이벤트를 발행한다")
        void evictsPreviousSessionOnDuplicateLogin() {
            // given
            Member member = Member.register("lion01", "hashed-pw");
            setMemberId(member, 10L);
            given(memberRepository.findByUsername("lion01")).willReturn(Optional.of(member));
            given(passwordHasherPort.matches("secret123", "hashed-pw")).willReturn(true);
            given(tokenProviderPort.accessExpirationSeconds()).willReturn(3600L);
            given(activeSessionPort.register(eq(10L), anyString(), eq(Duration.ofSeconds(3600L))))
                    .willReturn(Optional.of("old-session-id"));
            given(tokenProviderPort.issueAccessToken(eq(10L), eq("lion01"), anyString())).willReturn("new-jwt");

            // when
            AuthResult result = authUseCase.login("lion01", "secret123");

            // then
            assertThat(result.accessToken()).isEqualTo("new-jwt");
            verify(sessionEvictionPublisherPort)
                    .publishSessionEvicted(10L, "old-session-id", SessionEndReason.DUPLICATE_LOGIN);
        }

        @Test
        @DisplayName("이전 세션 퇴출 알림 발행이 실패해도 로그인은 성공한다")
        void loginSucceedsEvenIfEvictionPublishFails() {
            Member member = Member.register("lion01", "hashed-pw");
            setMemberId(member, 10L);
            given(memberRepository.findByUsername("lion01")).willReturn(Optional.of(member));
            given(passwordHasherPort.matches("secret123", "hashed-pw")).willReturn(true);
            given(tokenProviderPort.accessExpirationSeconds()).willReturn(3600L);
            given(activeSessionPort.register(eq(10L), anyString(), eq(Duration.ofSeconds(3600L))))
                    .willReturn(Optional.of("old-session-id"));
            given(tokenProviderPort.issueAccessToken(eq(10L), eq("lion01"), anyString())).willReturn("new-jwt");
            willThrow(new IllegalStateException("broker down")).given(sessionEvictionPublisherPort)
                    .publishSessionEvicted(10L, "old-session-id", SessionEndReason.DUPLICATE_LOGIN);

            AuthResult result = authUseCase.login("lion01", "secret123");

            assertThat(result.accessToken()).isEqualTo("new-jwt");
        }

        @Test
        @DisplayName("비밀번호 해시 업그레이드 대상이면 로그인 시 JPA 더티 체킹으로 해시를 투명 갱신한다")
        void upgradesPasswordHashOnLoginViaDirtyChecking() {
            Member member = Member.register("lion01", "{bcrypt}old-hash");
            setMemberId(member, 10L);
            given(memberRepository.findByUsername("lion01")).willReturn(Optional.of(member));
            given(passwordHasherPort.matches("secret123", "{bcrypt}old-hash")).willReturn(true);
            given(passwordHasherPort.upgradeEncoding("{bcrypt}old-hash")).willReturn(true);
            given(passwordHasherPort.encode("secret123")).willReturn("{argon2}new-hash");
            given(tokenProviderPort.accessExpirationSeconds()).willReturn(3600L);
            given(activeSessionPort.register(eq(10L), anyString(), eq(Duration.ofSeconds(3600L))))
                    .willReturn(Optional.empty());
            given(tokenProviderPort.issueAccessToken(eq(10L), eq("lion01"), anyString())).willReturn("jwt");

            authUseCase.login("lion01", "secret123");

            assertThat(member.getPasswordHash()).isEqualTo("{argon2}new-hash");
        }

        @Test
        @DisplayName("비밀번호가 일치하지 않으면 UNAUTHORIZED 예외를 던진다")
        void rejectsWrongPassword() {
            Member member = Member.register("lion01", "hashed-pw");
            setMemberId(member, 10L);
            given(memberRepository.findByUsername("lion01")).willReturn(Optional.of(member));
            given(passwordHasherPort.matches("wrong-pw", "hashed-pw")).willReturn(false);

            assertThatThrownBy(() -> authUseCase.login("lion01", "wrong-pw"))
                    .isInstanceOf(BusinessException.class)
                    .extracting(ex -> ((BusinessException) ex).getErrorCode())
                    .isEqualTo(ErrorCode.UNAUTHORIZED);
        }
    }

    @Nested
    @DisplayName("로그아웃 시")
    class Logout {

        @Test
        @DisplayName("현재 활성 세션이면 제거하고 열려 있는 스트림을 닫도록 로그아웃 사유로 알린다")
        void clearsActiveSessionAndNotifiesLogout() {
            given(activeSessionPort.clearIfMatches(10L, "sid-1")).willReturn(true);

            authUseCase.logout(10L, "sid-1");

            verify(sessionEvictionPublisherPort).publishSessionEvicted(10L, "sid-1", SessionEndReason.LOGOUT);
        }

        @Test
        @DisplayName("이미 다른 로그인으로 교체된 세션의 뒤늦은 로그아웃은 아무것도 알리지 않는다")
        void staleLogoutDoesNotNotify() {
            given(activeSessionPort.clearIfMatches(10L, "sid-old")).willReturn(false);

            authUseCase.logout(10L, "sid-old");

            verify(sessionEvictionPublisherPort, never()).publishSessionEvicted(anyLong(), anyString(), any());
        }
    }

    private void setMemberId(Member member, Long id) {
        try {
            Field idField = Member.class.getDeclaredField("id");
            idField.setAccessible(true);
            idField.set(member, id);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
