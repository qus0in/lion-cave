package net.likelion.spring4aws.domain.error;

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
    CONFLICT(409, "CONFLICT", "error.api.conflict.title", "error.api.conflict.detail"),
    PAYLOAD_TOO_LARGE(413, "PAYLOAD_TOO_LARGE", "error.api.payload-too-large.title", "error.api.payload-too-large.detail"),
    INTERNAL_ERROR(500, "INTERNAL_ERROR", "error.api.internal.title", "error.api.internal.detail");

    private final int httpStatus;
    private final String code;
    private final String titleKey;
    private final String detailKey;
}
