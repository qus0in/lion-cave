package net.likelion.spring4aws.infra.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;

public final class HttpRequestClassifier {

    private HttpRequestClassifier() {
    }

    public static boolean isApiRequest(HttpServletRequest request) {
        if (request == null) {
            return false;
        }
        String uri = request.getRequestURI();
        if (uri != null && uri.startsWith("/api/")) {
            return true;
        }
        String accept = request.getHeader("Accept");
        if (accept == null || accept.isBlank()) {
            return false;
        }
        if (accept.contains(MediaType.TEXT_HTML_VALUE)) {
            return false;
        }
        return accept.contains(MediaType.APPLICATION_JSON_VALUE)
                || accept.contains(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    }
}
