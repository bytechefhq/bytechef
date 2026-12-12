/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.connected.user.service;

import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.domain.Connection.CredentialStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ConnectedUserService {

    ConnectedUser createConnectedUser(String externalId, long environmentId);

    ConnectedUser createConnectedUser(String externalId, Environment environment);

    ConnectedUser createConnectedUser(
        String externalId, Environment environment, @Nullable String name, @Nullable String email,
        @Nullable Map<String, String> metadata);

    void deleteConnectedUser(long id);

    void enableConnectedUser(long id, boolean enable);

    Optional<ConnectedUser> fetchConnectedUser(long id);

    Optional<ConnectedUser> fetchConnectedUser(String externalId, long environmentId);

    Optional<ConnectedUser> fetchConnectedUser(String externalId, Environment environment);

    ConnectedUser getConnectedUser(String externalId, Environment environment);

    ConnectedUser getConnectedUser(long id);

    Page<ConnectedUser> getConnectedUsers(
        Environment environment, String name, CredentialStatus credentialStatus, LocalDate createDateFrom,
        LocalDate createDateTo, Long integrationId, int pageNumber);

    List<ConnectedUser> getConnectedUsers(List<Long> ids);

    Optional<ConnectedUser> fetchLastEnabledConnectedUser(Environment environment);

    void updateConnectedUser(String externalUserId, Environment environment, Map<String, Object> metadata);

    ConnectedUser updateConnectedUser(
        long id, @Nullable String name, @Nullable String email, @Nullable Map<String, String> metadata, int version);
}
