package com.hitesh.usermanagementservice.repository;

import com.hitesh.usermanagementservice.domain.AuthProvider;
import com.hitesh.usermanagementservice.domain.SocialAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SocialAccountRepository extends JpaRepository<SocialAccount, UUID> {

    Optional<SocialAccount> findByProviderAndProviderUserId(AuthProvider provider, String providerUserId);

    List<SocialAccount> findAllByUserId(UUID userId);

    Optional<SocialAccount> findByUserIdAndProvider(UUID userId, AuthProvider provider);
}
