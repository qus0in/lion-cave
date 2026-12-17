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
import net.likelion.spring4aws.app.auth.AuthenticatedMember;
import net.likelion.spring4aws.domain.port.ActiveSessionPort;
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

    public static final String ATTR_AUTH_FAILURE_REASON = "spring4aws.authFailureReason";
    public static final String REASON_DUPLICATE_LOGIN = "duplicate_login";
    private static final String BEARER_PREFIX = "Bearer ";

    private final TokenProviderPort tokenProviderPort;
    private final ActiveSessionPort activeSessionPort;
    private final AppCookieProperties cookieProperties;
    private final AuthCookieFactory authCookieFactory;

    public JwtCookieAuthenticationFilter(TokenProviderPort tokenProviderPort,
                                         ActiveSessionPort activeSessionPort,
                                         AppCookieProperties cookieProperties,
                                         AuthCookieFactory authCookieFactory) {
        this.tokenProviderPort = tokenProviderPort;
        this.activeSessionPort = activeSessionPort;
        this.cookieProperties = cookieProperties;
        this.authCookieFactory = authCookieFactory;
    }
    
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Optional<String> tokenOpt = extractToken(request);
        if (tokenOpt.isPresent()) {
            Optional<TokenClaims> claimsOpt = tokenProviderPort.parseAndVerify(tokenOpt.get());
            if (claimsOpt.isPresent()) {
                TokenClaims claims = claimsOpt.get();
                if (activeSessionPort.isActive(claims.memberId(), claims.sessionId())) {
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
                } else {
                    log.warn("Rejected inactive/evicted JWT session memberId={} path={}",
                            claims.memberId(), request.getRequestURI());
                    request.setAttribute(ATTR_AUTH_FAILURE_REASON, REASON_DUPLICATE_LOGIN);
                    clearAuthCookie(response);
                    SecurityContextHolder.clearContext();
                }
            } else {
                clearAuthCookie(response);
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }

    private Optional<String> extractToken(HttpServletRequest request) {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(authorization) && authorization.startsWith(BEARER_PREFIX)) {
            return Optional.of(authorization.substring(BEARER_PREFIX.length()).trim());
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
