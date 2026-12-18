package net.likelion.spring4aws.infra.security;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.app.auth.AuthCookieFactory;
import net.likelion.spring4aws.app.auth.AuthTransportPolicy;
import net.likelion.spring4aws.domain.port.ActiveSessionPort;
import net.likelion.spring4aws.domain.port.TokenProviderPort;
import net.likelion.spring4aws.infra.config.properties.AppCookieProperties;
import net.likelion.spring4aws.infra.config.properties.AppStorageProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.util.StringUtils;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final Environment environment;

    private String contentSecurityPolicy() {
        String cdn = storageProperties.type() == AppStorageProperties.StorageType.S3
                ? " https://" + URI.create(storageProperties.cloudFrontBaseUrl()).getRawAuthority() : "";
        return String.join("; ",
                "default-src 'self'",
                "script-src 'self' https://cdn.jsdelivr.net",
                "style-src 'self' https://cdn.jsdelivr.net",
                "font-src 'self' https://cdn.jsdelivr.net",
                "img-src 'self' data: blob:" + cdn,
                "connect-src 'self'",
                "frame-ancestors 'self'",
                "base-uri 'self'",
                "form-action 'self'"
        );
    }

    private final ProblemDetailAuthenticationEntryPoint authenticationEntryPoint;
    private final ProblemDetailAccessDeniedHandler accessDeniedHandler;
    private final AppCookieProperties cookieProperties;
    private final AppStorageProperties storageProperties;
    private final AuthTransportPolicy authTransportPolicy;
    private final TokenProviderPort tokenProviderPort;
    private final ActiveSessionPort activeSessionPort;
    private final AuthCookieFactory authCookieFactory;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        JwtCookieAuthenticationFilter jwtCookieAuthenticationFilter = new JwtCookieAuthenticationFilter(
                tokenProviderPort,
                activeSessionPort,
                cookieProperties,
                authCookieFactory,
                authTransportPolicy
        );
        CsrfCookieEagerFilter csrfCookieEagerFilter = new CsrfCookieEagerFilter();

        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepository.setCookieCustomizer(cookie -> cookie
                .secure(cookieProperties.secure())
                .sameSite(cookieProperties.sameSite().headerValue())
                .path(cookieProperties.path())
        );

        CsrfTokenRequestAttributeHandler csrfRequestHandler = new CsrfTokenRequestAttributeHandler();
        csrfRequestHandler.setCsrfRequestAttributeName(null);

        RequestMatcher bearerFallbackCsrfBypass = this::isBearerFallbackRequest;

        boolean local = environment.matchesProfiles("local & !prod");
        if (local) {
            http.csrf(csrf -> csrf.ignoringRequestMatchers("/h2-console/**"));
        }
        http.authorizeHttpRequests(auth -> {
            if (local) {
                auth.requestMatchers("/h2-console/**").permitAll()
                        .requestMatchers(HttpMethod.GET, storageProperties.localServePath() + "/**").permitAll();
            } else {
                auth.requestMatchers("/h2-console/**").denyAll();
            }
        });
        return http
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(httpBasic -> httpBasic.disable())
                .formLogin(formLogin -> formLogin.disable())
                .logout(logout -> logout.disable())
                .headers(headers -> headers
                        .frameOptions(frame -> frame.sameOrigin())
                        .referrerPolicy(referrer -> referrer.policy(
                                ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .contentSecurityPolicy(csp -> csp.policyDirectives(contentSecurityPolicy()))
                )
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfRepository)
                        .csrfTokenRequestHandler(csrfRequestHandler)
                        .ignoringRequestMatchers(bearerFallbackCsrfBypass)
                )
                .authorizeHttpRequests(auth -> auth
                        // An ASYNC re-dispatch (SSE completion, timeout or client disconnect) continues a request
                        // that was already authorized on its REQUEST dispatch. The JWT filter does not run again
                        // for it, so without this rule every stream end is denied after the response is committed.
                        .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/actuator/**").denyAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/signup", "/api/auth/login").permitAll()
                        .requestMatchers(
                                "/",
                                "/login",
                                "/signup",
                                "/favicon.svg",
                                "/css/**",
                                "/js/**",
                                "/error",
                                "/error/**"
                        ).permitAll()
                        .anyRequest().authenticated()
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                )
                .addFilterBefore(jwtCookieAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(csrfCookieEagerFilter, CsrfFilter.class)
                .build();
    }

    private boolean isBearerFallbackRequest(HttpServletRequest request) {
        if (!authTransportPolicy.allowBearerFallback()) {
            return false;
        }
        String uri = request.getRequestURI();
        if (uri == null || !uri.startsWith("/api/")) {
            return false;
        }
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(authHeader) && authHeader.startsWith("Bearer ")) {
            return true;
        }
        boolean isAuthEntrypoint = "/api/auth/login".equals(uri) || "/api/auth/signup".equals(uri);
        return isAuthEntrypoint && AuthTransportPolicy.TRANSPORT_BEARER.equalsIgnoreCase(
                request.getHeader(AuthTransportPolicy.TRANSPORT_HEADER));
    }
}
