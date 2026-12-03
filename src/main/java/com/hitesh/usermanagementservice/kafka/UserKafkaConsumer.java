package com.hitesh.usermanagementservice.kafka;

import com.hitesh.usermanagementservice.domain.User;
import com.hitesh.usermanagementservice.kafka.event.OrderStatusUpdatedEvent;
import com.hitesh.usermanagementservice.kafka.event.UserEvent;
import com.hitesh.usermanagementservice.kafka.event.UserVerificationRequestedEvent;
import com.hitesh.usermanagementservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class UserKafkaConsumer {

    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final UserEventProducer userEventProducer;

    @KafkaListener(
            topics = "${app.kafka.topics.user-verification-requested:order.user.verification.requested}",
            groupId = "${spring.kafka.consumer.group-id:user-management-group}"
    )
    public void onUserVerificationRequested(String payload) {
        try {
            UserVerificationRequestedEvent request = objectMapper.readValue(payload, UserVerificationRequestedEvent.class);
            log.info("Received user verification request for orderNumber={} userId={} email={}",
                    request.orderNumber(), request.userId(), request.userEmail());

            Optional<User> userOpt = findUser(request.userId(), request.userEmail());
            Instant now = Instant.now();

            if (userOpt.isEmpty()) {
                userEventProducer.publishUserEvent(new UserEvent(
                        UUID.randomUUID().toString(),
                        "USER_NOT_FOUND",
                        request.userId(),
                        request.userEmail(),
                        null,
                        false,
                        false,
                        "User not found for order " + request.orderNumber(),
                        now
                ));
                return;
            }

            User user = userOpt.get();
            boolean active = user.isEnabled() && !user.isAccountLocked(now);
            String eventType = active ? "USER_VERIFIED" : "USER_SUSPENDED";
            String reason = active ? "User account verified and active" : "User account is disabled or locked";

            userEventProducer.publishUserEvent(new UserEvent(
                    UUID.randomUUID().toString(),
                    eventType,
                    request.userId() != null ? request.userId() : user.getId().toString(),
                    user.getEmail(),
                    user.getFirstName() + " " + user.getLastName(),
                    active,
                    user.isEnabled(),
                    reason,
                    now
            ));
        } catch (Exception ex) {
            log.error("Failed to process user verification request: {}", ex.getMessage(), ex);
        }
    }

    @KafkaListener(
            topics = "${app.kafka.topics.order-status-updated:order.status.updated}",
            groupId = "${spring.kafka.consumer.group-id:user-management-group}"
    )
    public void onOrderStatusUpdated(String payload) {
        try {
            OrderStatusUpdatedEvent event = objectMapper.readValue(payload, OrderStatusUpdatedEvent.class);
            log.info("Observed order status update for userId={} orderNumber={} {} -> {}",
                    event.userId(), event.orderNumber(), event.previousStatus(), event.currentStatus());
        } catch (Exception ex) {
            log.error("Failed to process order status update payload: {}", ex.getMessage(), ex);
        }
    }

    private Optional<User> findUser(String userId, String userEmail) {
        if (userId != null && !userId.isBlank()) {
            try {
                Optional<User> byId = userRepository.findById(UUID.fromString(userId.trim()));
                if (byId.isPresent()) {
                    return byId;
                }
            } catch (IllegalArgumentException ignored) {
                // userId may be an email or non-UUID identifier
                Optional<User> byEmail = userRepository.findByEmailIgnoreCase(userId.trim());
                if (byEmail.isPresent()) {
                    return byEmail;
                }
            }
        }
        if (userEmail != null && !userEmail.isBlank()) {
            return userRepository.findByEmailIgnoreCase(userEmail.trim());
        }
        return Optional.empty();
    }
}
