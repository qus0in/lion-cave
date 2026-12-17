package net.likelion.spring4aws.infra.web;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import net.likelion.spring4aws.domain.error.ErrorCode;
import net.likelion.spring4aws.domain.error.ErrorDescriptor;
import net.likelion.spring4aws.domain.error.ErrorDescriptorResolver;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MessageSourceErrorDescriptorResolver implements ErrorDescriptorResolver {

    private final MessageSource messageSource;

    @Override
    public ErrorDescriptor resolve(ErrorCode errorCode, String requestUri) {
        return resolve(errorCode, errorCode.getDetailKey(), new Object[0], requestUri, null);
    }

    @Override
    public ErrorDescriptor resolve(
            ErrorCode errorCode,
            String detailKey,
            Object[] messageArgs,
            String requestUri,
            Map<String, String> fieldErrors
    ) {
        Locale locale = LocaleContextHolder.getLocale();
        String title = resolveMessage(errorCode.getTitleKey(), null, locale);
        String detail = resolveMessage(detailKey, messageArgs, locale);
        return new ErrorDescriptor(
                errorCode.getHttpStatus(),
                errorCode.toUrn(),
                title,
                detail,
                requestUri,
                errorCode.getCode(),
                Instant.now().toString(),
                fieldErrors
        );
    }

    private String resolveMessage(String key, Object[] args, Locale locale) {
        return messageSource.getMessage(key, args, key, locale);
    }
}
