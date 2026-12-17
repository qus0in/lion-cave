package net.likelion.spring4aws.domain.member;

import java.nio.charset.StandardCharsets;
import net.likelion.spring4aws.domain.error.BusinessException;
import net.likelion.spring4aws.domain.error.ErrorCode;

public final class PasswordPolicy {

    public static final int MIN_LENGTH = 6;
    public static final int MAX_UTF8_BYTES = 72;

    private PasswordPolicy() {
    }

    public static void validate(String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "error.auth.invalid-password");
        }
        int charLen = rawPassword.length();
        int byteLen = rawPassword.getBytes(StandardCharsets.UTF_8).length;
        if (charLen < MIN_LENGTH || byteLen > MAX_UTF8_BYTES) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "error.auth.invalid-password");
        }
    }
}
