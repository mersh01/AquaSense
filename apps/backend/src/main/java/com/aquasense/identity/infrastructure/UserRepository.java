package com.aquasense.identity.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<UserEntity, UUID> {

    Optional<UserEntity> findByIdentityProviderId(String identityProviderId);

    Optional<UserEntity> findByEmailIgnoreCase(String email);
}