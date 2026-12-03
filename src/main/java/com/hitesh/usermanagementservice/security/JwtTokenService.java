package com.hitesh.usermanagementservice.security;

import com.hitesh.usermanagementservice.config.AppProperties;
import com.hitesh.usermanagementservice.domain.Role;
import com.hitesh.usermanagementservice.domain.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class JwtTokenService {

    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();

    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;

    public String generateToken(User user) {
        long nowEpoch = Instant.now().getEpochSecond();
        long expEpoch = nowEpoch + appProperties.getSecurity().getJwtExpirationSeconds();

        Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("sub", user.getId().toString());
        claims.put("email", user.getEmail());
        claims.put("roles", user.getRoles().stream().map(Role::name).toList());
        claims.put("iat", nowEpoch);
        claims.put("exp", expEpoch);

        try {
            String encodedHeader = URL_ENCODER.encodeToString(objectMapper.writeValueAsBytes(header));
            String encodedPayload = URL_ENCODER.encodeToString(objectMapper.writeValueAsBytes(claims));
            String signingInput = encodedHeader + "." + encodedPayload;
            String signature = signHmacSha256(signingInput);
            return signingInput + "." + signature;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate JWT token", ex);
        }
    }

    public Optional<JwtClaims> parseAndVerify(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parts = token.trim().split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            String signingInput = parts[0] + "." + parts[1];
            String expectedSig = signHmacSha256(signingInput);
            if (!MessageDigest.isEqual(
                    expectedSig.getBytes(StandardCharsets.UTF_8),
                    parts[2].getBytes(StandardCharsets.UTF_8)
            )) {
                return Optional.empty();
            }

            byte[] payloadBytes = URL_DECODER.decode(parts[1]);
            JsonNode node = objectMapper.readTree(payloadBytes);
            long exp = node.hasNonNull("exp") ? node.get("exp").asLong() : 0L;
            if (exp <= Instant.now().getEpochSecond()) {
                return Optional.empty();
            }

            UUID userId = UUID.fromString(node.get("sub").asText());
            String email = node.hasNonNull("email") ? node.get("email").asText() : null;
            List<String> roles = new ArrayList<>();
            if (node.has("roles") && node.get("roles").isArray()) {
                for (JsonNode r : node.get("roles")) {
                    roles.add(r.asText());
                }
            }
            return Optional.of(new JwtClaims(userId, email, roles, exp));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private String signHmacSha256(String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        byte[] secretBytes = appProperties.getSecurity().getJwtSecret().getBytes(StandardCharsets.UTF_8);
        mac.init(new SecretKeySpec(secretBytes, "HmacSHA256"));
        return URL_ENCODER.encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }

    public record JwtClaims(UUID userId, String email, List<String> roles, long expiresAtEpoch) {
    }
}
