package com.hitesh.usermanagementservice.dto;

import jakarta.validation.constraints.NotBlank;

public record ChangePasswordRequest(
        String currentPassword,

        @NotBlank(message = "New password is required")
        @ValidPassword
        String newPassword
) {
}
