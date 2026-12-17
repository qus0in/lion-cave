package net.likelion.spring4aws.infra.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.likelion.spring4aws.domain.error.ErrorCode;
import net.likelion.spring4aws.domain.error.ErrorDescriptor;
import net.likelion.spring4aws.domain.error.ErrorDescriptorResolver;
import net.likelion.spring4aws.infra.web.HttpRequestClassifier;
import net.likelion.spring4aws.infra.web.ProblemDetailConverter;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProblemDetailAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ErrorDescriptorResolver errorDescriptorResolver;
    private final ObjectMapper objectMapper;

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException
    ) throws IOException {
        boolean duplicateLogin = JwtCookieAuthenticationFilter.REASON_DUPLICATE_LOGIN.equals(
                request.getAttribute(JwtCookieAuthenticationFilter.ATTR_AUTH_FAILURE_REASON)
        );

        if (HttpRequestClassifier.isApiRequest(request)) {
            ErrorCode errorCode = duplicateLogin ? ErrorCode.DUPLICATE_LOGIN : ErrorCode.UNAUTHORIZED;
            log.warn("Unauthorized API access code={} path={}", errorCode.getCode(), request.getRequestURI());
            ErrorDescriptor descriptor = errorDescriptorResolver.resolve(errorCode, request.getRequestURI());
            ProblemDetail problem = ProblemDetailConverter.toProblemDetail(descriptor);
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            objectMapper.writeValue(response.getWriter(), problem);
            return;
        }

        String redirectTarget = duplicateLogin
                ? "/login?reason=" + JwtCookieAuthenticationFilter.REASON_DUPLICATE_LOGIN
                : "/login";
        response.sendRedirect(redirectTarget);
    }
}
