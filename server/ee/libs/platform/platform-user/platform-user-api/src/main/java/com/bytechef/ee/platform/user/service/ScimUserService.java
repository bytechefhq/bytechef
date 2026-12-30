/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.service;

import com.bytechef.platform.user.domain.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ScimUserService {

    long countUsers(long identityProviderId);

    Optional<User> fetchAccountByEmail(String email);

    Optional<User> fetchUser(long identityProviderId, long id);

    Optional<User> fetchUserByEmail(long identityProviderId, String email);

    Optional<User> fetchUserByScimUserName(long identityProviderId, String scimUserName);

    Page<User> getUsers(long identityProviderId, Pageable pageable);

    List<User> getUsersByExternalId(long identityProviderId, String externalId);
}
