package com.hitesh.usermanagementservice.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Strongly typed configuration properties for security,
 * password reset, and OAuth2 settings.
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Security security = new Security();
    private PasswordReset passwordReset = new PasswordReset();
    private OAuth2 oauth2 = new OAuth2();
    private Kafka kafka = new Kafka();

    @Getter
    @Setter
    public static class Kafka {
        private Topics topics = new Topics();

        @Getter
        @Setter
        public static class Topics {
            private String userEvents = "user.events";
            private String userVerificationRequested = "order.user.verification.requested";
            private String orderStatusUpdated = "order.status.updated";
        }
    }

    @Getter
    @Setter
    public static class Security {
        private int maxFailedLoginAttempts = 5;
        private long lockDurationMinutes = 15;
        private String jwtSecret = "scaler-ecomm-super-secret-jwt-key-2026";
        private long jwtExpirationSeconds = 1800;
    }

    @Getter
    @Setter
    public static class PasswordReset {
        private long tokenExpirationMinutes = 30;
        private String baseUrl = "http://localhost:3000/reset-password";
    }

    @Getter
    @Setter
    public static class OAuth2 {
        private String authorizedRedirectUri;
        private String googleClientId;
    }
}
