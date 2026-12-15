package com.aquasense.customer.application;

import java.util.Map;
import java.util.Set;

final class ServiceConnectionStatusTransitions {

    private static final Map<String, Set<String>> ALLOWED = Map.of(
            "PENDING", Set.of("ACTIVE", "CLOSED"),
            "ACTIVE", Set.of("SUSPENDED", "DISCONNECTED", "CLOSED"),
            "SUSPENDED", Set.of("ACTIVE", "DISCONNECTED", "CLOSED"),
            "DISCONNECTED", Set.of("ACTIVE", "CLOSED"),
            "CLOSED", Set.of());

    private ServiceConnectionStatusTransitions() {}

    static void validateTransition(String fromStatus, String toStatus) {
        if (fromStatus.equals(toStatus)) {
            return;
        }
        Set<String> targets = ALLOWED.getOrDefault(fromStatus, Set.of());
        if (!targets.contains(toStatus)) {
            throw new InvalidConnectionStatusTransitionException(fromStatus, toStatus);
        }
    }
}