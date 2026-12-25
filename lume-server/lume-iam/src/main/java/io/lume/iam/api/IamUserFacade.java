package io.lume.iam.api;

import java.util.List;
import java.util.Optional;

/**
 * Public facade exposed by {@code lume-iam} for cross-module communication.
 */
public interface IamUserFacade {

    Optional<UserSummary> findById(Long userId);

    List<Long> listActiveUserIds();

    long countActiveUsers();

    long countActiveRoles();
}
