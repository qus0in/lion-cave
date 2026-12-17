package net.likelion.spring4aws.domain.member;

import java.util.regex.Pattern;
import net.likelion.spring4aws.domain.error.BusinessException;
import net.likelion.spring4aws.domain.error.ErrorCode;

public final class UsernamePolicy {

    public static final int MIN_LENGTH = 3;
    public static final int MAX_LENGTH = 20;
    private static final Pattern ALLOWED_PATTERN = Pattern.compile("^[A-Za-z0-9_가-힣]{3,20}$");

    private UsernamePolicy() {
    }

    public static String validateAndNormalize(String rawUsername) {
        if (rawUsername == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "error.auth.invalid-username");
        }
        String normalized = rawUsername.trim();
        if (!ALLOWED_PATTERN.matcher(normalized).matches()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "error.auth.invalid-username");
        }
        return normalized;
    }
}
