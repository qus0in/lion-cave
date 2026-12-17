package net.likelion.spring4aws.ui.dto;

public record MemberMeResponse(
        Long memberId,
        String username,
        String avatarKey
) {
}
