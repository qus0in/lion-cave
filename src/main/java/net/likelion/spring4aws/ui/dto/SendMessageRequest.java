package net.likelion.spring4aws.ui.dto;

import jakarta.validation.constraints.NotBlank;

public record SendMessageRequest(
        @NotBlank(message = "{validation.chat.content.required}")
        String content
) {
}
