package net.likelion.spring4aws.domain.error;

import java.util.Locale;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    BAD_REQUEST(400, "BAD_REQUEST", "error.api.bad-request.title", "error.api.bad-request.detail"),
    VALIDATION_FAILED(400, "VALIDATION_FAILED", "error.api.validation.title", "error.api.validation.detail"),
    UNAUTHORIZED(401, "UNAUTHORIZED", "error.api.unauthorized.title", "error.api.unauthorized.detail"),
    DUPLICATE_LOGIN(401, "DUPLICATE_LOGIN", "error.api.duplicate-login.title", "error.api.duplicate-login.detail"),
    FORBIDDEN(403, "FORBIDDEN", "error.api.forbidden.title", "error.api.forbidden.detail"),
    NOT_FOUND(404, "NOT_FOUND", "error.api.not-found.title", "error.api.not-found.detail"),
    METHOD_NOT_ALLOWED(405, "METHOD_NOT_ALLOWED", "error.api.method-not-allowed.title", "error.api.method-not-allowed.detail"),
    CONFLICT(409, "CONFLICT", "error.api.conflict.title", "error.api.conflict.detail"),
    PAYLOAD_TOO_LARGE(413, "PAYLOAD_TOO_LARGE", "error.api.payload-too-large.title", "error.api.payload-too-large.detail"),
    UNSUPPORTED_MEDIA_TYPE(415, "UNSUPPORTED_MEDIA_TYPE", "error.api.unsupported-media-type.title", "error.api.unsupported-media-type.detail"),
    INTERNAL_ERROR(500, "INTERNAL_ERROR", "error.api.internal.title", "error.api.internal.detail");

    private static final String URN_PREFIX = "urn:spring4aws:error:";

    private final int httpStatus;
    private final String code;
    private final String titleKey;
    private final String detailKey;

    public String toUrn() {
        return URN_PREFIX + code.toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
