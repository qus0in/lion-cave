package net.likelion.spring4aws.app.auth;

public record AuthResult(
        Long memberId,
        String username,
        String sessionId,
        String accessToken,
        long expiresInSeconds
) {
}
