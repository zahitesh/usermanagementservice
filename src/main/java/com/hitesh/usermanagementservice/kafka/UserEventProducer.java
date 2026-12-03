package com.hitesh.usermanagementservice.kafka;

import com.hitesh.usermanagementservice.config.AppProperties;
import com.hitesh.usermanagementservice.domain.User;
import com.hitesh.usermanagementservice.kafka.event.UserEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class UserEventProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final AppProperties appProperties;

    public void publishUserRegistered(User user) {
        UserEvent event = new UserEvent(
                UUID.randomUUID().toString(),
                "USER_REGISTERED",
                user.getId().toString(),
                user.getEmail(),
                user.getFirstName() + " " + user.getLastName(),
                true,
                user.isEnabled(),
                "User registered",
                Instant.now()
        );
        send(event);
    }

    public void publishPasswordResetRequested(User user, String resetLink, long expiresInMinutes) {
        UserEvent event = new UserEvent(
                UUID.randomUUID().toString(),
                "PASSWORD_RESET_REQUESTED",
                user.getId().toString(),
                user.getEmail(),
                user.getFirstName() + " " + user.getLastName(),
                true,
                user.isEnabled(),
                "Password reset link requested",
                resetLink,
                expiresInMinutes,
                Instant.now()
        );
        send(event);
    }

    public void publishUserEvent(UserEvent event) {
        send(event);
    }

    private void send(UserEvent event) {
        String topic = appProperties.getKafka().getTopics().getUserEvents();
        String key = event.userId() != null ? event.userId() : event.email();
        try {
            String json = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(topic, key, json).whenComplete((result, ex) -> {
                if (ex != null) {
                    log.warn("Failed to publish user Kafka event type={} key={}: {}",
                            event.eventType(), key, ex.getMessage());
                } else {
                    log.info("Published user Kafka event type={} key={} to topic={}",
                            event.eventType(), key, topic);
                }
            });
        } catch (Exception ex) {
            log.warn("Error serializing user Kafka event: {}", ex.getMessage());
        }
    }
}
