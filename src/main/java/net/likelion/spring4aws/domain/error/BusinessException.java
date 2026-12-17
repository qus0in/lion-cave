package net.likelion.spring4aws.domain.error;

import java.util.Arrays;
import lombok.Getter;

@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String detailMessageKey;
    private final Object[] messageArgs;

    public BusinessException(ErrorCode errorCode) {
        this(errorCode, errorCode.getDetailKey());
    }

    public BusinessException(ErrorCode errorCode, String detailMessageKey, Object... messageArgs) {
        super(errorCode.getCode() + ":" + detailMessageKey);
        this.errorCode = errorCode;
        this.detailMessageKey = detailMessageKey;
        this.messageArgs = messageArgs == null ? new Object[0] : Arrays.copyOf(messageArgs, messageArgs.length);
    }

    public Object[] getMessageArgs() {
        return Arrays.copyOf(messageArgs, messageArgs.length);
    }
}
