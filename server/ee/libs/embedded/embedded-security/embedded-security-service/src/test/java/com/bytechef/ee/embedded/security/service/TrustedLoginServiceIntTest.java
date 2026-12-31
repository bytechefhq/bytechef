/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.service.ResourceVisibilityResolver;
import com.bytechef.ee.automation.configuration.repository.EmbeddedUserRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.service.EmbeddedScopeCacheService;
import com.bytechef.ee.automation.configuration.service.PermissionScopeRegistry;
import com.bytechef.ee.automation.configuration.service.WorkspaceScopeCache;
import com.bytechef.ee.embedded.security.config.EmbeddedSecurityIntTestConfiguration;
import com.bytechef.ee.embedded.security.domain.TrustedLogin;
import com.bytechef.ee.embedded.security.exception.TrustedLoginErrorType;
import com.bytechef.ee.embedded.security.repository.TrustedLoginRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = EmbeddedSecurityIntTestConfiguration.class,
    properties = {
        "bytechef.edition=ee", "spring.liquibase.change-log=classpath:config/liquibase/embedded-security-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@Import(PostgreSQLContainerConfiguration.class)
@MockitoBean(types = {
    EmbeddedScopeCacheService.class, EmbeddedUserRepository.class, PermissionScopeRegistry.class,
    ProjectRepository.class, ResourceVisibilityResolver.class, UserService.class, WorkspaceScopeCache.class,
    WorkspaceUserRepository.class
})
class TrustedLoginServiceIntTest {

    private static final long DEVELOPMENT_ID = Environment.DEVELOPMENT.ordinal();
    private static final String ISSUER_URI = "https://login.example.test/api/auth";
    private static final long PRODUCTION_ID = Environment.PRODUCTION.ordinal();

    @Autowired
    private TrustedLoginRepository trustedLoginRepository;

    @Autowired
    private TrustedLoginService trustedLoginService;

    @AfterEach
    void afterEach() {
        trustedLoginRepository.deleteAll();
    }

    @Test
    void testCreate() {
        TrustedLogin trustedLogin = trustedLoginService.create(
            newTrustedLogin(Environment.PRODUCTION, ISSUER_URI, "company_id"));

        TrustedLogin savedTrustedLogin = trustedLoginService.getTrustedLogin(trustedLogin.getId());

        assertThat(savedTrustedLogin.getEnvironment()).isEqualTo(Environment.PRODUCTION);
        assertThat(savedTrustedLogin.getExternalUserIdClaim()).isEqualTo("company_id");
        assertThat(savedTrustedLogin.getIssuerUri()).isEqualTo(ISSUER_URI);
        assertThat(savedTrustedLogin.getName()).isEqualTo("Product login");
    }

    @Test
    void testCreateRejectsTheSameIssuerTwiceInOneEnvironment() {
        trustedLoginService.create(newTrustedLogin(Environment.PRODUCTION, ISSUER_URI, "company_id"));

        assertThatThrownBy(
            () -> trustedLoginService.create(newTrustedLogin(Environment.PRODUCTION, ISSUER_URI, "sub")))
                .isInstanceOfSatisfying(
                    ConfigurationException.class,
                    exception -> assertThat(exception.getErrorKey())
                        .isEqualTo(TrustedLoginErrorType.ISSUER_ALREADY_TRUSTED.getErrorKey()));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "login.example.test", "ftp://login.example.test", "http://93.184.216.34", "https://127.0.0.1",
        "https://169.254.169.254", "https://login.example.test/?tenant=1", "https://login.example.test/#fragment",
        "https://user:password@login.example.test"
    })
    void testCreateRejectsAnIssuerThatCannotBeUsed(String issuerUri) {
        assertThatThrownBy(
            () -> trustedLoginService.create(newTrustedLogin(Environment.PRODUCTION, issuerUri, "company_id")))
                .isInstanceOfSatisfying(
                    ConfigurationException.class,
                    exception -> assertThat(exception.getErrorKey())
                        .isEqualTo(TrustedLoginErrorType.INVALID_ISSUER_URI.getErrorKey()));
    }

    @Test
    void testCreateRequiresTheExternalUserIdClaim() {
        assertThatThrownBy(
            () -> trustedLoginService.create(newTrustedLogin(Environment.PRODUCTION, ISSUER_URI, " ")))
                .isInstanceOfSatisfying(
                    ConfigurationException.class,
                    exception -> assertThat(exception.getErrorKey())
                        .isEqualTo(TrustedLoginErrorType.EXTERNAL_USER_ID_CLAIM_REQUIRED.getErrorKey()));
    }

    @Test
    void testDelete() {
        TrustedLogin trustedLogin = trustedLoginService.create(
            newTrustedLogin(Environment.PRODUCTION, ISSUER_URI, "company_id"));

        trustedLoginService.delete(trustedLogin.getId());

        assertThat(trustedLoginService.fetchTrustedLogin(ISSUER_URI, PRODUCTION_ID)).isEmpty();
    }

    @Test
    void testFetchTrustedLoginMatchesTheExactIssuerInItsEnvironment() {
        trustedLoginService.create(newTrustedLogin(Environment.PRODUCTION, ISSUER_URI, "company_id"));

        assertThat(trustedLoginService.fetchTrustedLogin(ISSUER_URI, PRODUCTION_ID)).isPresent();
        assertThat(trustedLoginService.fetchTrustedLogin(ISSUER_URI, DEVELOPMENT_ID)).isEmpty();
        assertThat(trustedLoginService.fetchTrustedLogin(ISSUER_URI + "/", PRODUCTION_ID)).isEmpty();
    }

    @Test
    void testGetTrustedLoginOfAnUnknownIdFails() {
        assertThatThrownBy(() -> trustedLoginService.getTrustedLogin(Long.MAX_VALUE))
            .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void testGetTrustedLoginsReturnsTheLoginsOfOneEnvironment() {
        trustedLoginService.create(newTrustedLogin(Environment.PRODUCTION, ISSUER_URI, "company_id"));
        trustedLoginService.create(newTrustedLogin(Environment.DEVELOPMENT, ISSUER_URI, "sub"));

        assertThat(trustedLoginService.getTrustedLogins(PRODUCTION_ID))
            .singleElement()
            .satisfies(trustedLogin -> assertThat(trustedLogin.getExternalUserIdClaim()).isEqualTo("company_id"));
    }

    @Test
    void testUpdateKeepsTheEnvironment() {
        TrustedLogin trustedLogin = trustedLoginService.create(
            newTrustedLogin(Environment.PRODUCTION, ISSUER_URI, "company_id"));

        TrustedLogin changedTrustedLogin = newTrustedLogin(
            Environment.DEVELOPMENT, "https://login.example.test/other", "account_id");

        changedTrustedLogin.setId(trustedLogin.getId());
        changedTrustedLogin.setName("Renamed");

        trustedLoginService.update(changedTrustedLogin);

        TrustedLogin savedTrustedLogin = trustedLoginService.getTrustedLogin(trustedLogin.getId());

        assertThat(savedTrustedLogin.getEnvironment()).isEqualTo(Environment.PRODUCTION);
        assertThat(savedTrustedLogin.getExternalUserIdClaim()).isEqualTo("account_id");
        assertThat(savedTrustedLogin.getIssuerUri()).isEqualTo("https://login.example.test/other");
        assertThat(savedTrustedLogin.getName()).isEqualTo("Renamed");
    }

    private static TrustedLogin newTrustedLogin(
        Environment environment, String issuerUri, String externalUserIdClaim) {

        TrustedLogin trustedLogin = new TrustedLogin();

        trustedLogin.setEnvironment(environment);
        trustedLogin.setExternalUserIdClaim(externalUserIdClaim);
        trustedLogin.setIssuerUri(issuerUri);
        trustedLogin.setName("Product login");

        return trustedLogin;
    }
}
