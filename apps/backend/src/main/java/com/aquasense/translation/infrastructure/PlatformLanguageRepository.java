package com.aquasense.translation.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PlatformLanguageRepository extends JpaRepository<PlatformLanguageEntity, String> {

    List<PlatformLanguageEntity> findByEnabledTrueOrderByCodeAsc();
}
