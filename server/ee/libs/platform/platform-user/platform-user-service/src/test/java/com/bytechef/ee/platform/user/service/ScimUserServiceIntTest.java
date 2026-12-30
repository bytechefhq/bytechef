/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = IdentityProviderServiceIntTest.IdentityProviderServiceTestConfiguration.class,
    properties = {
        "bytechef.edition=ee",
        "spring.liquibase.change-log=classpath:config/liquibase/platform-user-audit-testint.xml"
    })
@Import({
    PostgreSQLContainerConfiguration.class, ScimUserServiceImpl.class
})
@Transactional
class ScimUserServiceIntTest {

    private long identityProviderId;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long otherIdentityProviderId;

    @Autowired
    private ScimUserService scimUserService;

    @MockitoBean
    private UserService userService;

    @BeforeEach
    void beforeEach() {
        identityProviderId = createIdentityProvider("Okta");
        otherIdentityProviderId = createIdentityProvider("Entra");
    }

    @Test
    void testUsersAreFoundOnlyThroughTheirIdentityProvider() {
        long userId = createUser("Jane@Example.com", identityProviderId, "shared");
        long otherUserId = createUser("john@example.com", otherIdentityProviderId, "shared");
        long unboundUserId = createUser("mary@example.com", null, "shared");

        assertThat(scimUserService.countUsers(identityProviderId)).isOne();
        assertThat(scimUserService.fetchUser(identityProviderId, userId)).isPresent();
        assertThat(scimUserService.fetchUserByEmail(identityProviderId, "JANE@example.com")).isPresent();
        assertThat(scimUserService.fetchUserByScimUserName(identityProviderId, "jane@EXAMPLE.com"))
            .map(User::getScimUserName)
            .contains("Jane@Example.com");
        assertThat(scimUserService.getUsersByExternalId(identityProviderId, "shared"))
            .extracting(User::getId)
            .containsExactly(userId);

        for (long foreignUserId : List.of(otherUserId, unboundUserId)) {
            assertThat(scimUserService.fetchUser(identityProviderId, foreignUserId)).isEmpty();
        }

        for (String email : List.of("john@example.com", "mary@example.com")) {
            assertThat(scimUserService.fetchUserByEmail(identityProviderId, email)).isEmpty();
            assertThat(scimUserService.fetchUserByScimUserName(identityProviderId, email)).isEmpty();
        }
    }

    @Test
    void testGetUsersReturnsAPageOfTheUsersOfTheIdentityProvider() {
        createUser("anna@example.com", identityProviderId, null);
        createUser("bert@example.com", otherIdentityProviderId, null);

        long carlId = createUser("carl@example.com", identityProviderId, null);

        Page<User> userPage = scimUserService.getUsers(identityProviderId, PageRequest.of(1, 1, Sort.by("id")));

        assertThat(userPage.getTotalElements()).isEqualTo(2);
        assertThat(userPage)
            .extracting(User::getId)
            .containsExactly(carlId);
    }

    @Test
    void testFetchAccountByEmailFindsEveryAccountInAnyCase() {
        long userId = createUser("mary@example.com", null, null);

        assertThat(scimUserService.fetchAccountByEmail("Mary@Example.com"))
            .map(User::getId)
            .contains(userId);
        assertThat(scimUserService.fetchAccountByEmail("nobody@example.com")).isEmpty();
    }

    private long createIdentityProvider(String name) {
        return Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                "INSERT INTO identity_provider (name, issuer_uri, client_id, client_secret) " +
                    "VALUES (?, 'https://idp.example.com', 'client', 'secret') RETURNING id",
                Long.class, name));
    }

    private long createUser(String email, Long userIdentityProviderId, String externalId) {
        String lowerCaseEmail = email.toLowerCase(Locale.ROOT);

        return Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                "INSERT INTO \"user\" (login, email, activated, password_hash, identity_provider_id, " +
                    "scim_user_name, scim_user_name_key, external_id, created_by, last_modified_by, created_date, " +
                    "last_modified_date, version, uuid) " +
                    "VALUES (?, ?, true, 'hash', ?, ?, ?, ?, 'system', 'system', now(), now(), 0, " +
                    "gen_random_uuid()) RETURNING id",
                Long.class, lowerCaseEmail, lowerCaseEmail, userIdentityProviderId, email, lowerCaseEmail,
                externalId));
    }
}
