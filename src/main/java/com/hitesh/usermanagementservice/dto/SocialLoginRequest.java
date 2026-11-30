package com.hitesh.usermanagementservice.dto;

import jakarta.validation.constraints.NotBlank;

public record SocialLoginRequest(
        @NotBlank(message = "Social provider is required (e.g. GOOGLE, GITHUB, FACEBOOK)")
        String provider,

        @NotBlank(message = "Provider token is required")
        String token
) {
}
