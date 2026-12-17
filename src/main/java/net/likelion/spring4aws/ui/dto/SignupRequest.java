package net.likelion.spring4aws.ui.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SignupRequest(
        @NotBlank(message = "{validation.username.required}")
        @Size(min = 3, max = 20, message = "{validation.username.size}")
        String username,

        @NotBlank(message = "{validation.password.required}")
        @Size(min = 6, max = 72, message = "{validation.password.size}")
        String password
) {
}
