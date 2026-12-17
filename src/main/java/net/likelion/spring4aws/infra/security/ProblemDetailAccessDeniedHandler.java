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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProblemDetailAccessDeniedHandler implements AccessDeniedHandler {

    private final ErrorDescriptorResolver errorDescriptorResolver;
    private final ObjectMapper objectMapper;

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException accessDeniedException
    ) throws IOException {
        if (HttpRequestClassifier.isApiRequest(request)) {
            log.warn("Forbidden API access path={}", request.getRequestURI());
            ErrorDescriptor descriptor = errorDescriptorResolver.resolve(ErrorCode.FORBIDDEN, request.getRequestURI());
            ProblemDetail problem = ProblemDetailConverter.toProblemDetail(descriptor);
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            objectMapper.writeValue(response.getWriter(), problem);
            return;
        }
        response.sendError(HttpServletResponse.SC_FORBIDDEN);
    }
}
