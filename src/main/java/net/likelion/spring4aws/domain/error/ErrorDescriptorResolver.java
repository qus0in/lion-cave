package net.likelion.spring4aws.domain.error;

import java.util.Map;

public interface ErrorDescriptorResolver {

    ErrorDescriptor resolve(ErrorCode errorCode, String requestUri);

    ErrorDescriptor resolve(
            ErrorCode errorCode,
            String detailKey,
            Object[] messageArgs,
            String requestUri,
            Map<String, String> fieldErrors
    );
}
