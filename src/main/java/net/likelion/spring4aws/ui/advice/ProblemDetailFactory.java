package net.likelion.spring4aws.ui.advice;

import java.net.URI;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.domain.error.ErrorCode;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ProblemDetailFactory {

    private static final String TYPE_PREFIX = "urn:spring4aws:error:";

    private final MessageSource messageSource;

    public ProblemDetail create(ErrorCode errorCode, String requestUri) {
        return create(errorCode, errorCode.getDetailKey(), new Object[0], requestUri, null);
    }

    public ProblemDetail create(
            ErrorCode errorCode,
            String detailKey,
            Object[] messageArgs,
            String requestUri,
            Map<String, String> fieldErrors
    ) {
        Locale locale = LocaleContextHolder.getLocale();
        HttpStatus status = HttpStatus.resolve(errorCode.getHttpStatus());
        ProblemDetail problemDetail = ProblemDetail.forStatus(status != null ? status : HttpStatus.INTERNAL_SERVER_ERROR);
        problemDetail.setType(URI.create(TYPE_PREFIX + errorCode.getCode().toLowerCase(Locale.ROOT)));
        problemDetail.setTitle(resolveMessage(errorCode.getTitleKey(), null, locale));
        problemDetail.setDetail(resolveMessage(detailKey, messageArgs, locale));
        if (requestUri != null && !requestUri.isBlank()) {
            problemDetail.setInstance(URI.create(requestUri));
        }
        problemDetail.setProperty("code", errorCode.getCode());
        problemDetail.setProperty("timestamp", Instant.now().toString());
        if (fieldErrors != null && !fieldErrors.isEmpty()) {
            problemDetail.setProperty("fieldErrors", fieldErrors);
        }
        return problemDetail;
    }

    private String resolveMessage(String key, Object[] args, Locale locale) {
        return messageSource.getMessage(key, args, key, locale);
    }
}
