package net.likelion.spring4aws.ui.dto;

public record AuthResponse(
        Long memberId,
        String username
) {
}
