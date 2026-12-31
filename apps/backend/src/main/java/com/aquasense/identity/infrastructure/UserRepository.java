package com.aquasense.identity.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<UserEntity, UUID> {

    Optional<UserEntity> findByIdentityProviderId(String identityProviderId);

    @Modifying
    @Query(value = """
            INSERT INTO users (identity_provider_id, email, full_name, status)
            VALUES (:subject, :email, :fullName, 'ACTIVE')
            ON CONFLICT (identity_provider_id) DO NOTHING
            """, nativeQuery = true)
    void provisionIfAbsent(@Param("subject") String subject, @Param("email") String email,
                           @Param("fullName") String fullName);

    Optional<UserEntity> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    Optional<UserEntity> findByPhoneE164(String phoneE164);
}