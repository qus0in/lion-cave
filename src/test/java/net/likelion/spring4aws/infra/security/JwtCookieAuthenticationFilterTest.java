package net.likelion.spring4aws.infra.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.Optional;
import net.likelion.spring4aws.app.auth.AuthCookieFactory;
import net.likelion.spring4aws.app.auth.AuthenticatedMember;
import net.likelion.spring4aws.domain.port.ActiveSessionPort;
import net.likelion.spring4aws.domain.port.SessionEndReason;
import net.likelion.spring4aws.domain.port.TokenClaims;
import net.likelion.spring4aws.domain.port.TokenProviderPort;
import net.likelion.spring4aws.infra.config.properties.AppCookieProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

@Tag("regression")
@ExtendWith(MockitoExtension.class)
@DisplayName("JwtCookieAuthenticationFilter 회귀 테스트")
class JwtCookieAuthenticationFilterTest {

    private static final String COOKIE_NAME = "ACCESS_TOKEN";

    @Mock
    private TokenProviderPort tokenProviderPort;
    @Mock
    private ActiveSessionPort activeSessionPort;
    @Mock
    private AuthCookieFactory authCookieFactory;

    private final AppCookieProperties cookieProperties = new AppCookieProperties(
            COOKIE_NAME, true, false, AppCookieProperties.SameSite.LAX, "/"
    );
    private final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/members/me");
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @BeforeEach
    void setUp() {
        lenient().when(authCookieFactory.createExpiredCookie())
                .thenReturn(ResponseCookie.from(COOKIE_NAME, "").path("/").maxAge(0).build());
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Nested
    @DisplayName("세션 상태 판정")
    class SessionState {

        @Test
        @DisplayName("토큰의 세션이 현재 활성 세션이면 인증 주체를 설정한다")
        void authenticatesActiveSession() throws Exception {
            givenCookieToken("jwt", claims("sid-1"));
            given(activeSessionPort.findActiveSessionId(1L)).willReturn(Optional.of("sid-1"));

            doFilter(true);

            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            assertThat(authentication).isNotNull();
            assertThat(authentication.getPrincipal()).isEqualTo(new AuthenticatedMember(1L, "lion01", "sid-1"));
            assertThat(request.getAttribute(JwtCookieAuthenticationFilter.ATTR_AUTH_FAILURE_REASON)).isNull();
        }

        @Test
        @DisplayName("다른 세션이 활성 상태면 중복 로그인으로 거부하고 쿠키를 만료시킨다")
        void rejectsSupersededSessionAsDuplicateLogin() throws Exception {
            givenCookieToken("jwt", claims("sid-old"));
            given(activeSessionPort.findActiveSessionId(1L)).willReturn(Optional.of("sid-new"));

            doFilter(true);

            assertRejected(SessionEndReason.DUPLICATE_LOGIN);
        }

        @Test
        @DisplayName("활성 세션이 없으면(로그아웃·TTL 만료) 중복 로그인이 아닌 세션 만료로 거부한다")
        void rejectsAbsentSessionAsExpired() throws Exception {
            givenCookieToken("jwt", claims("sid-1"));
            given(activeSessionPort.findActiveSessionId(1L)).willReturn(Optional.empty());

            doFilter(true);

            assertRejected(SessionEndReason.EXPIRED);
        }

        @Test
        @DisplayName("서명·만료 검증에 실패한 토큰은 세션 만료로 거부한다")
        void rejectsInvalidTokenAsExpired() throws Exception {
            request.setCookies(new Cookie(COOKIE_NAME, "broken"));
            given(tokenProviderPort.parseAndVerify("broken")).willReturn(Optional.empty());

            doFilter(true);

            assertRejected(SessionEndReason.EXPIRED);
        }

        @Test
        @DisplayName("토큰이 없는 요청에는 거부 사유를 남기지 않는다")
        void leavesNoReasonWithoutToken() throws Exception {
            doFilter(true);

            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
            assertThat(request.getAttribute(JwtCookieAuthenticationFilter.ATTR_AUTH_FAILURE_REASON)).isNull();
            assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).isNull();
        }
    }

    @Nested
    @DisplayName("Bearer 폴백 정책")
    class BearerFallback {

        @Test
        @DisplayName("폴백이 허용되면 Authorization 헤더의 토큰으로 인증한다")
        void authenticatesWithBearerHeaderWhenAllowed() throws Exception {
            request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer header-jwt");
            given(tokenProviderPort.parseAndVerify("header-jwt")).willReturn(Optional.of(claims("sid-1")));
            given(activeSessionPort.findActiveSessionId(1L)).willReturn(Optional.of("sid-1"));

            doFilter(true);

            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        }

        @Test
        @DisplayName("폴백이 꺼져 있으면 Authorization 헤더의 토큰을 읽지 않는다")
        void ignoresBearerHeaderWhenDisabled() throws Exception {
            request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer header-jwt");

            doFilter(false);

            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
            verify(tokenProviderPort, never()).parseAndVerify(anyString());
        }
    }

    private void doFilter(boolean allowBearerFallback) throws Exception {
        JwtCookieAuthenticationFilter filter = new JwtCookieAuthenticationFilter(
                tokenProviderPort, activeSessionPort, cookieProperties, authCookieFactory, () -> allowBearerFallback
        );
        filter.doFilter(request, response, new MockFilterChain());
    }

    private void givenCookieToken(String token, TokenClaims claims) {
        request.setCookies(new Cookie(COOKIE_NAME, token));
        given(tokenProviderPort.parseAndVerify(token)).willReturn(Optional.of(claims));
    }

    private TokenClaims claims(String sessionId) {
        return new TokenClaims(1L, "lion01", sessionId, Instant.parse("2026-12-18T01:00:00Z"));
    }

    private void assertRejected(SessionEndReason expectedReason) {
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(request.getAttribute(JwtCookieAuthenticationFilter.ATTR_AUTH_FAILURE_REASON))
                .isEqualTo(expectedReason);
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE)).contains(COOKIE_NAME + "=;").contains("Max-Age=0");
    }
}
