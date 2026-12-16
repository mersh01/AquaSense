package com.aquasense.identity.application;

import com.aquasense.identity.api.IdentityUserQueryApi;
import com.aquasense.identity.infrastructure.UserEntity;
import com.aquasense.identity.infrastructure.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Service
public class IdentityUserQueryService implements IdentityUserQueryApi {

    private final UserRepository userRepository;

    public IdentityUserQueryService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserSummary> summarizeUsers(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        List<UserSummary> summaries = new ArrayList<>();
        for (UserEntity user : userRepository.findAllById(userIds)) {
            summaries.add(new UserSummary(user.getId(), user.getFullName(), user.getEmail()));
        }
        return summaries;
    }
}