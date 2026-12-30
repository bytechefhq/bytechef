/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.service;

import com.bytechef.ee.platform.user.repository.ScimUserRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.util.UserIdentifierUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional(readOnly = true)
@ConditionalOnEEVersion
public class ScimUserServiceImpl implements ScimUserService {

    private final ScimUserRepository scimUserRepository;

    @SuppressFBWarnings("EI")
    public ScimUserServiceImpl(ScimUserRepository scimUserRepository) {
        this.scimUserRepository = scimUserRepository;
    }

    @Override
    public long countUsers(long identityProviderId) {
        return scimUserRepository.countByIdentityProviderId(identityProviderId);
    }

    @Override
    public Optional<User> fetchAccountByEmail(String email) {
        return fetchSameEmailUser(scimUserRepository.findAllByEmailIgnoreCaseOrderById(email), email);
    }

    @Override
    public Optional<User> fetchUser(long identityProviderId, long id) {
        return scimUserRepository.findByIdentityProviderIdAndId(identityProviderId, id);
    }

    @Override
    public Optional<User> fetchUserByEmail(long identityProviderId, String email) {
        return fetchSameEmailUser(
            scimUserRepository.findAllByIdentityProviderIdAndEmailIgnoreCaseOrderById(identityProviderId, email),
            email);
    }

    @Override
    public Optional<User> fetchUserByScimUserName(long identityProviderId, String scimUserName) {
        return scimUserRepository.findByIdentityProviderIdAndScimUserNameKey(
            identityProviderId, UserIdentifierUtils.normalize(scimUserName))
            .filter(user -> UserIdentifierUtils.isSame(user.getScimUserName(), scimUserName));
    }

    @Override
    public Page<User> getUsers(long identityProviderId, Pageable pageable) {
        return scimUserRepository.findAllByIdentityProviderId(identityProviderId, pageable);
    }

    @Override
    public List<User> getUsersByExternalId(long identityProviderId, String externalId) {
        return scimUserRepository.findAllByIdentityProviderIdAndExternalIdOrderById(identityProviderId, externalId);
    }

    private static Optional<User> fetchSameEmailUser(List<User> users, String email) {
        List<User> sameEmailUsers = users.stream()
            .filter(user -> UserIdentifierUtils.isSame(user.getEmail(), email))
            .toList();

        return sameEmailUsers.size() == 1 ? Optional.of(sameEmailUsers.getFirst()) : Optional.empty();
    }
}
