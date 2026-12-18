package net.likelion.spring4aws.infra.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.app.auth.AuthCookieFactory;
import net.likelion.spring4aws.app.auth.AuthTransportPolicy;
import net.likelion.spring4aws.app.auth.AuthenticatedMember;
import net.likelion.spring4aws.domain.port.ActiveSessionPort;
import net.likelion.spring4aws.domain.port.SessionEndReason;
import net.likelion.spring4aws.domain.port.TokenClaims;
import net.likelion.spring4aws.domain.port.TokenProviderPort;
import net.likelion.spring4aws.infra.config.properties.AppCookieProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

@Slf4j
public class JwtCookieAuthenticationFilter extends OncePerRequestFilter {

    /** Request attribute holding the {@link SessionEndReason} of a presented but rejected token. */
    public static final String ATTR_AUTH_FAILURE_REASON = "spring4aws.authFailureReason";
    private static final String BEARER_PREFIX = "Bearer ";

    private final TokenProviderPort tokenProviderPort;
    private final ActiveSessionPort activeSessionPort;
    private final AppCookieProperties cookieProperties;
    private final AuthCookieFactory authCookieFactory;
    private final AuthTransportPolicy authTransportPolicy;

    public JwtCookieAuthenticationFilter(TokenProviderPort tokenProviderPort,
                                         ActiveSessionPort activeSessionPort,
                                         AppCookieProperties cookieProperties,
                                         AuthCookieFactory authCookieFactory,
                                         AuthTransportPolicy authTransportPolicy) {
        this.tokenProviderPort = tokenProviderPort;
        this.activeSessionPort = activeSessionPort;
        this.cookieProperties = cookieProperties;
        this.authCookieFactory = authCookieFactory;
        this.authTransportPolicy = authTransportPolicy;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Optional<String> tokenOpt = extractToken(request);
        if (tokenOpt.isPresent()) {
            authenticate(tokenOpt.get(), request, response);
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(String token, HttpServletRequest request, HttpServletResponse response) {
        Optional<TokenClaims> claimsOpt = tokenProviderPort.parseAndVerify(token);
        if (claimsOpt.isEmpty()) {
            reject(request, response, SessionEndReason.EXPIRED);
            return;
        }
        TokenClaims claims = claimsOpt.get();
        Optional<String> activeSessionId = activeSessionPort.findActiveSessionId(claims.memberId());
        if (activeSessionId.isPresent() && activeSessionId.get().equals(claims.sessionId())) {
            AuthenticatedMember principal = new AuthenticatedMember(
                    claims.memberId(),
                    claims.username(),
                    claims.sessionId()
            );
            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    principal,
                    null,
                    List.of(new SimpleGrantedAuthority("ROLE_USER"))
            );
            SecurityContextHolder.getContext().setAuthentication(authentication);
            return;
        }
        // A different active session means another login took over; none at all means logout or TTL expiry.
        SessionEndReason reason = activeSessionId.isPresent()
                ? SessionEndReason.DUPLICATE_LOGIN
                : SessionEndReason.EXPIRED;
        log.warn("Rejected stale JWT session memberId={} reason={} path={}",
                claims.memberId(), reason.code(), request.getRequestURI());
        reject(request, response, reason);
    }

    private void reject(HttpServletRequest request, HttpServletResponse response, SessionEndReason reason) {
        request.setAttribute(ATTR_AUTH_FAILURE_REASON, reason);
        clearAuthCookie(response);
        SecurityContextHolder.clearContext();
    }

    private Optional<String> extractToken(HttpServletRequest request) {
        // The header transport exists only as the cookie-blocked fallback; turning the policy off disables it.
        if (authTransportPolicy.allowBearerFallback()) {
            String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (StringUtils.hasText(authorization) && authorization.startsWith(BEARER_PREFIX)) {
                return Optional.of(authorization.substring(BEARER_PREFIX.length()).trim());
            }
        }
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        for (Cookie cookie : cookies) {
            if (cookieProperties.name().equals(cookie.getName()) && StringUtils.hasText(cookie.getValue())) {
                return Optional.of(cookie.getValue().trim());
            }
        }
        return Optional.empty();
    }

    private void clearAuthCookie(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, authCookieFactory.createExpiredCookie().toString());
    }
}
