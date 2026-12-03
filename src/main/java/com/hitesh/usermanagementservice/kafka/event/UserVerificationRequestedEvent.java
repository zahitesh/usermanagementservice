package com.hitesh.usermanagementservice.kafka.event;

import java.time.Instant;
import java.util.UUID;

public record UserVerificationRequestedEvent(
        String eventId,
        UUID orderId,
        String orderNumber,
        String userId,
        String userEmail,
        Instant requestedAt
) {
}
