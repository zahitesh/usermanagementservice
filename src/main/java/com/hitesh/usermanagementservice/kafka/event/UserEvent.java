package com.hitesh.usermanagementservice.kafka.event;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record UserEvent(
        String eventId,
        String eventType,
        String userId,
        String email,
        String fullName,
        Boolean verified,
        Boolean active,
        String reason,
        String resetLink,
        Long expiresInMinutes,
        Instant occurredAt
) {
    public UserEvent(
            String eventId,
            String eventType,
            String userId,
            String email,
            String fullName,
            Boolean verified,
            Boolean active,
            String reason,
            Instant occurredAt
    ) {
        this(eventId, eventType, userId, email, fullName, verified, active, reason, null, null, occurredAt);
    }
}
