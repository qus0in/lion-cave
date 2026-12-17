package net.likelion.spring4aws.domain.chat;

import net.likelion.spring4aws.domain.error.BusinessException;
import net.likelion.spring4aws.domain.error.ErrorCode;

public final class ChatMessagePolicy {

    private ChatMessagePolicy() {
    }

    public static String validateAndNormalize(String rawContent, int maxLength) {
        if (rawContent == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "error.chat.empty-message");
        }
        String normalized = rawContent.replace("\r\n", "\n").replace('\r', '\n').trim();
        if (normalized.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "error.chat.empty-message");
        }
        if (normalized.length() > maxLength) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "error.chat.message-too-long", maxLength);
        }
        return normalized;
    }
}
