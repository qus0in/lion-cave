package net.likelion.spring4aws.app.auth;

public record MemberProfileView(
        Long memberId,
        String username,
        String avatarUrl
) {
}
