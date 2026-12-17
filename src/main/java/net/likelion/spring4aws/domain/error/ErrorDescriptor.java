package net.likelion.spring4aws.domain.error;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record ErrorDescriptor(
        int status,
        String type,
        String title,
        String detail,
        String instance,
        String code,
        String timestamp,
        Map<String, String> fieldErrors
) {
    public ErrorDescriptor {
        fieldErrors = fieldErrors == null || fieldErrors.isEmpty()
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(fieldErrors));
    }
}
