package net.likelion.spring4aws.ui.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuthResponse(
        Long memberId,
        String username,
        String accessToken
) {
    public static AuthResponse cookieMode(Long memberId, String username) {
        return new AuthResponse(memberId, username, null);
    }

    public static AuthResponse bearerMode(Long memberId, String username, String accessToken) {
        return new AuthResponse(memberId, username, accessToken);
    }
}
