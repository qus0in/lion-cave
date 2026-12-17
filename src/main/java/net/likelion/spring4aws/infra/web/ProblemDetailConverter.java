package net.likelion.spring4aws.infra.web;

import java.net.URI;
import net.likelion.spring4aws.domain.error.ErrorDescriptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

public final class ProblemDetailConverter {

    private ProblemDetailConverter() {
    }

    public static ProblemDetail toProblemDetail(ErrorDescriptor descriptor) {
        HttpStatus status = HttpStatus.resolve(descriptor.status());
        ProblemDetail problem = ProblemDetail.forStatus(status != null ? status : HttpStatus.INTERNAL_SERVER_ERROR);
        problem.setType(URI.create(descriptor.type()));
        problem.setTitle(descriptor.title());
        problem.setDetail(descriptor.detail());
        URI safeInstance = toSafeUri(descriptor.instance());
        if (safeInstance != null) {
            problem.setInstance(safeInstance);
        }
        problem.setProperty("code", descriptor.code());
        problem.setProperty("timestamp", descriptor.timestamp());
        if (!descriptor.fieldErrors().isEmpty()) {
            problem.setProperty("fieldErrors", descriptor.fieldErrors());
        }
        return problem;
    }

    static URI toSafeUri(String rawUri) {
        if (rawUri == null || rawUri.isBlank()) {
            return null;
        }
        try {
            return URI.create(rawUri);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
