package com.hitesh.usermanagementservice;

import com.hitesh.usermanagementservice.domain.AuthProvider;
import com.hitesh.usermanagementservice.domain.PasswordResetToken;
import com.hitesh.usermanagementservice.domain.User;
import com.hitesh.usermanagementservice.dto.ChangePasswordRequest;
import com.hitesh.usermanagementservice.dto.LoginRequest;
import com.hitesh.usermanagementservice.dto.PasswordResetConfirmRequest;
import com.hitesh.usermanagementservice.dto.PasswordResetRequest;
import com.hitesh.usermanagementservice.dto.RegisterRequest;
import com.hitesh.usermanagementservice.dto.SocialLoginRequest;
import com.hitesh.usermanagementservice.dto.UpdateProfileRequest;
import com.hitesh.usermanagementservice.dto.UserProfileResponse;
import com.hitesh.usermanagementservice.exception.SocialAuthenticationException;
import com.hitesh.usermanagementservice.repository.PasswordResetTokenRepository;
import com.hitesh.usermanagementservice.repository.SocialAccountRepository;
import com.hitesh.usermanagementservice.repository.UserRepository;
import com.hitesh.usermanagementservice.security.TokenHashUtils;
import com.hitesh.usermanagementservice.security.social.SocialTokenVerifier;
import com.hitesh.usermanagementservice.security.social.SocialUserInfo;
import com.hitesh.usermanagementservice.service.PasswordResetService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class UserManagementIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SocialAccountRepository socialAccountRepository;

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private PasswordResetService passwordResetService;

    @MockitoBean
    private SocialTokenVerifier socialTokenVerifier;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        passwordResetTokenRepository.deleteAll();
        socialAccountRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void shouldRegisterLoginAndLogoutWithEmailCredentials() throws Exception {
        RegisterRequest register = new RegisterRequest(
                "Alice@Example.com",
                "StrongPass1!",
                "Alice",
                "Smith",
                "+1-555-0100"
        );

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.firstName").value("Alice"))
                .andExpect(jsonPath("$.hasPassword").value(true));

        // Duplicate email should fail with 409 Conflict
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isConflict());

        // Login with valid credentials creates an authenticated session
        LoginRequest login = new LoginRequest("alice@example.com", "StrongPass1!");
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andReturn();

        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertThat(session).isNotNull();

        // Logout invalidates the session
        mockMvc.perform(post("/api/v1/auth/logout").session(session))
                .andExpect(status().isOk());
        assertThat(session.isInvalid()).isTrue();

        // Login with wrong password should fail with 401
        LoginRequest badLogin = new LoginRequest("alice@example.com", "WrongPass1!");
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badLogin)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectInvalidRegistrationPayload() throws Exception {
        RegisterRequest invalid = new RegisterRequest(
                "not-an-email",
                "weak",
                "",
                "Doe",
                null
        );

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists())
                .andExpect(jsonPath("$.fieldErrors.firstName").exists());
    }

    @Test
    void shouldLockAccountAfterMaxFailedLoginAttempts() throws Exception {
        RegisterRequest register = new RegisterRequest(
                "locktest@example.com",
                "StrongPass1!",
                "Lock",
                "Tester",
                null
        );
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated());

        LoginRequest wrongLogin = new LoginRequest("locktest@example.com", "WrongPass1!");
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(wrongLogin)))
                    .andExpect(status().isUnauthorized());
        }

        // 5th failed attempt triggers lock (423 Locked)
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wrongLogin)))
                .andExpect(status().isLocked());

        // Even valid password is rejected while locked
        LoginRequest validLogin = new LoginRequest("locktest@example.com", "StrongPass1!");
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validLogin)))
                .andExpect(status().isLocked());
    }

    @Test
    void shouldRegisterAndLinkSocialProfiles() throws Exception {
        SocialUserInfo googleProfile = new SocialUserInfo(
                AuthProvider.GOOGLE,
                "google-uid-123",
                "social@example.com",
                true,
                "Sam",
                "Social",
                "https://cdn.example.com/sam.png"
        );
        when(socialTokenVerifier.verify(AuthProvider.GOOGLE, "valid-google-token")).thenReturn(googleProfile);

        // First social sign-in creates a new user
        MvcResult firstResult = mockMvc.perform(post("/api/v1/auth/social")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SocialLoginRequest("GOOGLE", "valid-google-token"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("social@example.com"))
                .andExpect(jsonPath("$.emailVerified").value(true))
                .andExpect(jsonPath("$.hasPassword").value(false))
                .andExpect(jsonPath("$.linkedProviders[0]").value("GOOGLE"))
                .andReturn();

        UserProfileResponse firstUser = objectMapper.readValue(
                firstResult.getResponse().getContentAsString(),
                UserProfileResponse.class
        );

        // Second social provider with the same email links to the same user
        SocialUserInfo githubProfile = new SocialUserInfo(
                AuthProvider.GITHUB,
                "gh-999",
                "social@example.com",
                true,
                "Sam",
                "Social",
                "https://avatars.githubusercontent.com/u/999"
        );
        when(socialTokenVerifier.verify(AuthProvider.GITHUB, "valid-github-token")).thenReturn(githubProfile);

        mockMvc.perform(post("/api/v1/auth/social")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SocialLoginRequest("GITHUB", "valid-github-token"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstUser.id().toString()))
                .andExpect(jsonPath("$.linkedProviders.length()").value(2));

        assertThat(userRepository.count()).isEqualTo(1);

        // View linked social accounts using X-User-Email header
        mockMvc.perform(get("/api/v1/users/me/social-accounts")
                        .header("X-User-Email", "social@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Invalid social token returns 401
        when(socialTokenVerifier.verify(AuthProvider.GOOGLE, "bad-token"))
                .thenThrow(new SocialAuthenticationException("Invalid Google ID token"));
        mockMvc.perform(post("/api/v1/auth/social")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SocialLoginRequest("GOOGLE", "bad-token"))))
                .andExpect(status().isUnauthorized());

        // Cannot unlink the last remaining sign-in method when user has no local password
        mockMvc.perform(delete("/api/v1/users/me/social-accounts/GOOGLE")
                        .header("X-User-Email", "social@example.com"))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/users/me/social-accounts/GITHUB")
                        .header("X-User-Email", "social@example.com"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldViewAndModifyProfileAndChangePasswordUsingEmailHeader() throws Exception {
        // Missing email header rejected with 400
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isBadRequest());

        // Unknown email header rejected with 404
        mockMvc.perform(get("/api/v1/users/me")
                        .header("X-User-Email", "missing@example.com"))
                .andExpect(status().isNotFound());

        registerUserSession("profile@example.com", "StrongPass1!", "Jane", "Doe");

        // View profile without cookie using X-User-Email header
        mockMvc.perform(get("/api/v1/users/me")
                        .header("X-User-Email", "Profile@Example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("profile@example.com"))
                .andExpect(jsonPath("$.firstName").value("Jane"));

        // Partial update via PATCH
        UpdateProfileRequest patchReq = new UpdateProfileRequest(
                null,
                "Williams",
                "+1-555-0199",
                null,
                "221B Baker Street",
                null,
                "London",
                null,
                "NW1 6XE",
                "UK"
        );
        mockMvc.perform(patch("/api/v1/users/me")
                        .header("X-User-Email", "profile@example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(patchReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Jane"))
                .andExpect(jsonPath("$.lastName").value("Williams"))
                .andExpect(jsonPath("$.phoneNumber").value("+1-555-0199"))
                .andExpect(jsonPath("$.city").value("London"))
                .andExpect(jsonPath("$.country").value("UK"));

        // Full replace via PUT
        UpdateProfileRequest putReq = new UpdateProfileRequest(
                "Jane",
                "Taylor",
                null,
                null,
                "10 Downing St",
                null,
                "London",
                null,
                "SW1A 2AA",
                "UK"
        );
        mockMvc.perform(put("/api/v1/users/me")
                        .header("X-User-Email", "profile@example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(putReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastName").value("Taylor"))
                .andExpect(jsonPath("$.phoneNumber").doesNotExist());

        // Change password
        mockMvc.perform(put("/api/v1/users/me/password")
                        .header("X-User-Email", "profile@example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChangePasswordRequest("StrongPass1!", "NewStrong2@"))))
                .andExpect(status().isOk());

        // Login with new password succeeds
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("profile@example.com", "NewStrong2@"))))
                .andExpect(status().isOk());
    }

    @Test
    void shouldCompletePasswordResetFlowViaSecureLink() throws Exception {
        // Unknown email returns 200 without creating any token
        mockMvc.perform(post("/api/v1/auth/password-reset/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PasswordResetRequest("unknown@example.com"))))
                .andExpect(status().isOk());
        assertThat(passwordResetTokenRepository.count()).isZero();

        registerUserSession("reset@example.com", "OldPass1!", "Clara", "Oswald");

        // Request reset endpoint creates a token
        mockMvc.perform(post("/api/v1/auth/password-reset/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PasswordResetRequest("reset@example.com"))))
                .andExpect(status().isOk());
        assertThat(passwordResetTokenRepository.count()).isEqualTo(1);

        // Generate secure reset link via service to obtain raw token
        String resetLink = passwordResetService.requestPasswordReset("reset@example.com").orElseThrow();
        String query = URI.create(resetLink).getQuery();
        assertThat(query).startsWith("token=");
        String rawToken = query.substring("token=".length());

        // Validate token endpoint returns valid=true
        mockMvc.perform(get("/api/v1/auth/password-reset/validate").param("token", rawToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));

        // Confirm password reset
        mockMvc.perform(post("/api/v1/auth/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PasswordResetConfirmRequest(rawToken, "BrandNew1!"))))
                .andExpect(status().isOk());

        // Old password no longer works
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("reset@example.com", "OldPass1!"))))
                .andExpect(status().isUnauthorized());

        // New password works
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("reset@example.com", "BrandNew1!"))))
                .andExpect(status().isOk());

        // Token cannot be reused
        mockMvc.perform(get("/api/v1/auth/password-reset/validate").param("token", rawToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false));

        mockMvc.perform(post("/api/v1/auth/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PasswordResetConfirmRequest(rawToken, "AnotherPass1!"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectExpiredPasswordResetToken() throws Exception {
        registerUserSession("expired@example.com", "OldPass1!", "Exp", "User");
        User user = userRepository.findByEmailIgnoreCase("expired@example.com").orElseThrow();

        String rawToken = "expired-raw-token";
        passwordResetTokenRepository.save(PasswordResetToken.builder()
                .user(user)
                .tokenHash(TokenHashUtils.sha256Hex(rawToken))
                .expiresAt(Instant.now().minus(5, ChronoUnit.MINUTES))
                .build());

        mockMvc.perform(get("/api/v1/auth/password-reset/validate").param("token", rawToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false));

        mockMvc.perform(post("/api/v1/auth/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PasswordResetConfirmRequest(rawToken, "NewPass1!"))))
                .andExpect(status().isBadRequest());
    }

    private MockHttpSession registerUserSession(String email, String password, String firstName, String lastName)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest(email, password, firstName, lastName, null)
                        )))
                .andExpect(status().isCreated())
                .andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return session;
    }
}
