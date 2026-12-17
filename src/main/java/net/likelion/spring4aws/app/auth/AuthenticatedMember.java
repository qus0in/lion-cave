package net.likelion.spring4aws.app.auth;

public record AuthenticatedMember(
        Long memberId,
        String username,
        String sessionId
) {
}
