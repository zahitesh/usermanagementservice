package com.hitesh.usermanagementservice.kafka.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderStatusUpdatedEvent(
        String eventId,
        UUID orderId,
        String orderNumber,
        String confirmationNumber,
        String userId,
        String userEmail,
        String previousStatus,
        String currentStatus,
        String paymentStatus,
        String trackingNumber,
        String carrier,
        String location,
        String description,
        BigDecimal totalAmount,
        String currency,
        Instant updatedAt
) {
}
