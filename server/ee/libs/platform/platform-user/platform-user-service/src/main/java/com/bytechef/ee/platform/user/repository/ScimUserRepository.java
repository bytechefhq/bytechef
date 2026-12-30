/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.repository;

import com.bytechef.platform.user.domain.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ScimUserRepository extends Repository<User, Long> {

    long countByIdentityProviderId(long identityProviderId);

    List<User> findAllByEmailIgnoreCaseOrderById(String email);

    Page<User> findAllByIdentityProviderId(long identityProviderId, Pageable pageable);

    List<User> findAllByIdentityProviderIdAndEmailIgnoreCaseOrderById(long identityProviderId, String email);

    List<User> findAllByIdentityProviderIdAndExternalIdOrderById(long identityProviderId, String externalId);

    Optional<User> findByIdentityProviderIdAndId(long identityProviderId, long id);

    Optional<User> findByIdentityProviderIdAndScimUserNameKey(long identityProviderId, String scimUserNameKey);
}
