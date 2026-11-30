package com.hitesh.usermanagementservice.dto;

public record PasswordResetTokenStatusResponse(
        boolean valid,
        String message
) {
}
