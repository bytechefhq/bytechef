/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.domain.IdentityProviderDomain;
import com.bytechef.ee.platform.user.event.ScimGroupsChangedEvent;
import com.bytechef.ee.platform.user.repository.IdentityProviderRepository;
import com.bytechef.ee.platform.user.util.ScimKeyUtils;
import com.bytechef.encryption.EncryptionImpl;
import com.bytechef.encryption.EncryptionKey;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RecordApplicationEvents
@SpringBootTest(
    classes = IdentityProviderServiceIntTest.IdentityProviderServiceTestConfiguration.class,
    properties = {
        "bytechef.edition=ee",
        "spring.liquibase.change-log=classpath:config/liquibase/platform-user-audit-testint.xml"
    })
@Import(PostgreSQLContainerConfiguration.class)
class IdentityProviderServiceIntTest {

    private static final String METADATA_URI = "https://idp.example.com/metadata";

    @Autowired
    private ApplicationEvents applicationEvents;

    @Autowired
    private IdentityProviderRepository identityProviderRepository;

    @Autowired
    private IdentityProviderService identityProviderService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private UserService userService;

    @AfterEach
    void afterEach() {
        identityProviderRepository.deleteAll();
    }

    @Test
    void testCreateStoresASamlIdentityProviderWithoutOidcSettings() {
        IdentityProvider identityProvider = identityProviderService.create(newSamlIdentityProvider());

        Optional<IdentityProvider> storedIdentityProvider = identityProviderService.fetchByDomain("example.com");

        assertThat(storedIdentityProvider).contains(identityProvider);
        assertThat(storedIdentityProvider.orElseThrow())
            .returns(METADATA_URI, IdentityProvider::getMetadataUri)
            .returns(null, IdentityProvider::getClientId)
            .returns(null, IdentityProvider::getClientSecret)
            .returns(null, IdentityProvider::getIssuerUri);
    }

    @Test
    void testDeleteUnbindsTheUsersOfTheIdentityProviderFirst() {
        IdentityProvider identityProvider = identityProviderService.create(newOidcIdentityProvider());

        long identityProviderId = identityProvider.getId();

        doAnswer(invocation -> {
            assertThat(identityProviderRepository.existsById(identityProviderId)).isTrue();

            return null;
        }).when(userService)
            .unbindIdentityProvider(identityProviderId);

        identityProviderService.delete(identityProviderId);

        assertThat(identityProviderRepository.existsById(identityProviderId)).isFalse();

        verify(userService).unbindIdentityProvider(identityProviderId);
    }

    @Test
    void testDeleteAnnouncesThatTheGroupsAreGone() {
        long identityProviderId = createOidcIdentityProvider();

        identityProviderService.delete(identityProviderId);

        assertThat(applicationEvents.stream(ScimGroupsChangedEvent.class))
            .containsExactly(new ScimGroupsChangedEvent(identityProviderId, true));
    }

    @Test
    void testUpdateKeepsASamlIdentityProviderWithoutOidcSettings() {
        IdentityProvider identityProvider = identityProviderService.create(newSamlIdentityProvider());

        IdentityProvider changedIdentityProvider = newSamlIdentityProvider();

        changedIdentityProvider.setId(identityProvider.getId());
        changedIdentityProvider.setName("Renamed");

        identityProviderService.update(changedIdentityProvider);

        assertThat(identityProviderService.getIdentityProvider(identityProvider.getId()))
            .returns("Renamed", IdentityProvider::getName)
            .returns(null, IdentityProvider::getClientSecret);
    }

    @Test
    void testUpdateWithoutAClientSecretKeepsTheStoredOne() {
        IdentityProvider identityProvider = identityProviderService.create(newOidcIdentityProvider());

        IdentityProvider changedIdentityProvider = newOidcIdentityProvider();

        changedIdentityProvider.setClientSecret(null);
        changedIdentityProvider.setId(identityProvider.getId());

        identityProviderService.update(changedIdentityProvider);

        IdentityProvider storedIdentityProvider = identityProviderService.getIdentityProvider(
            identityProvider.getId());

        assertThat(identityProviderService.getDecryptedClientSecret(storedIdentityProvider))
            .isEqualTo("client-secret");
    }

    @ParameterizedTest
    @MethodSource("incompleteIdentityProviders")
    void testCreateRejectsAnIdentityProviderWithoutARequiredSetting(
        String message, IdentityProvider identityProvider) {

        assertThatThrownBy(() -> identityProviderService.create(identityProvider))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(message);

        assertThat(identityProviderRepository.findAll()).isEmpty();
    }

    @Test
    void testUpdateRejectsAnOidcIdentityProviderWithoutAnIssuer() {
        IdentityProvider identityProvider = identityProviderService.create(newOidcIdentityProvider());

        IdentityProvider changedIdentityProvider = newOidcIdentityProvider();

        changedIdentityProvider.setId(identityProvider.getId());
        changedIdentityProvider.setIssuerUri(null);

        assertThatThrownBy(() -> identityProviderService.update(changedIdentityProvider))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("issuerUri is required for an OIDC identity provider");
    }

    @Test
    void testGenerateScimKeyStoresOnlyItsHash() {
        long id = createOidcIdentityProvider();

        String scimKey = identityProviderService.generateScimKey(id);

        assertThat(scimKey).startsWith("scim_public_")
            .hasSize("scim_public_".length() + 43);
        assertThat(identityProviderService.fetchByScimKey(scimKey))
            .map(IdentityProvider::getId)
            .contains(id);
        assertThat(identityProviderService.getIdentityProvider(id)
            .isScimKeyConfigured()).isTrue();

        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT * FROM identity_provider WHERE id = ?", id);

        assertThat(row).containsEntry("scim_key_hash", ScimKeyUtils.hash(scimKey))
            .containsEntry("scim_api_key", null)
            .doesNotContainValue(scimKey);
    }

    @Test
    void testGenerateScimKeyCarriesTheCurrentTenant() {
        long id = createOidcIdentityProvider();

        String scimKey = Objects.requireNonNull(
            TenantContext.callWithTenantId("000007", () -> identityProviderService.generateScimKey(id)));

        assertThat(ScimKeyUtils.fetchTenantId(scimKey)).contains("000007");
    }

    @Test
    void testGenerateScimKeyStopsThePreviousKey() {
        long id = createOidcIdentityProvider();

        String firstScimKey = identityProviderService.generateScimKey(id);
        String secondScimKey = identityProviderService.generateScimKey(id);

        assertThat(identityProviderService.fetchByScimKey(firstScimKey)).isEmpty();
        assertThat(identityProviderService.fetchByScimKey(secondScimKey)).isPresent();
    }

    @Test
    void testRevokeScimKeyStopsTheKey() {
        long id = createOidcIdentityProvider();

        String scimKey = identityProviderService.generateScimKey(id);

        identityProviderService.revokeScimKey(id);

        assertThat(identityProviderService.fetchByScimKey(scimKey)).isEmpty();
        assertThat(identityProviderService.getIdentityProvider(id)
            .isScimKeyConfigured()).isFalse();
    }

    @Test
    void testScimKeyOfAnUnknownIdentityProvider() {
        assertThatThrownBy(() -> identityProviderService.generateScimKey(Long.MAX_VALUE))
            .isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> identityProviderService.revokeScimKey(Long.MAX_VALUE))
            .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void testFetchByScimKeyFindsADisabledIdentityProvider() {
        IdentityProvider identityProvider = newOidcIdentityProvider();

        identityProvider.setEnabled(false);

        long id = identityProviderService.create(identityProvider)
            .getId();

        String scimKey = identityProviderService.generateScimKey(id);

        assertThat(identityProviderService.fetchByScimKey(scimKey)).isPresent();
    }

    @Test
    void testFetchByScimKeyDoesNotReadTheOldColumn() {
        long id = createOidcIdentityProvider();

        jdbcTemplate.update("UPDATE identity_provider SET scim_api_key = 'plain-key' WHERE id = ?", id);

        assertThat(identityProviderService.fetchByScimKey("plain-key")).isEmpty();
        assertThat(identityProviderService.getIdentityProvider(id)
            .isScimKeyConfigured()).isFalse();
    }

    @Test
    void testUpdateKeepsTheScimKey() {
        long id = createOidcIdentityProvider();

        String scimKey = identityProviderService.generateScimKey(id);

        IdentityProvider changedIdentityProvider = newOidcIdentityProvider();

        changedIdentityProvider.setId(id);

        assertThat(identityProviderService.update(changedIdentityProvider)
            .isScimKeyConfigured()).isTrue();
        assertThat(identityProviderService.fetchByScimKey(scimKey)).isPresent();
    }

    @Test
    void testUpdateOfAProviderReadBeforeTheRevokeDoesNotRestoreTheScimKey() {
        long id = createOidcIdentityProvider();

        String scimKey = identityProviderService.generateScimKey(id);

        IdentityProvider identityProvider = identityProviderService.getIdentityProvider(id);

        identityProviderService.revokeScimKey(id);

        identityProvider.setClientSecret(null);

        assertThat(identityProviderService.update(identityProvider)
            .isScimKeyConfigured()).isFalse();
        assertThat(identityProviderService.fetchByScimKey(scimKey)).isEmpty();
    }

    @Test
    void testToStringDoesNotContainTheScimKeyHash() {
        long id = createOidcIdentityProvider();

        String scimKey = identityProviderService.generateScimKey(id);

        assertThat(identityProviderService.getIdentityProvider(id)
            .toString()).doesNotContain(ScimKeyUtils.hash(scimKey))
                .doesNotContain(scimKey);
    }

    private long createOidcIdentityProvider() {
        return identityProviderService.create(newOidcIdentityProvider())
            .getId();
    }

    private static Stream<Arguments> incompleteIdentityProviders() {
        return Stream.of(
            Arguments.of(
                "clientId is required for an OIDC identity provider",
                newOidcIdentityProvider(identityProvider -> identityProvider.setClientId(" "))),
            Arguments.of(
                "clientSecret is required for an OIDC identity provider",
                newOidcIdentityProvider(identityProvider -> identityProvider.setClientSecret(null))),
            Arguments.of(
                "issuerUri is required for an OIDC identity provider",
                newOidcIdentityProvider(identityProvider -> identityProvider.setIssuerUri(null))),
            Arguments.of(
                "metadataUri is required for a SAML identity provider",
                newSamlIdentityProvider(identityProvider -> identityProvider.setMetadataUri(null))));
    }

    private static IdentityProvider newOidcIdentityProvider() {
        return newOidcIdentityProvider(identityProvider -> {});
    }

    private static IdentityProvider newOidcIdentityProvider(Consumer<IdentityProvider> identityProviderConsumer) {
        IdentityProvider identityProvider = newIdentityProvider("OIDC");

        identityProvider.setClientId("client-id");
        identityProvider.setClientSecret("client-secret");
        identityProvider.setIssuerUri("https://idp.example.com");

        identityProviderConsumer.accept(identityProvider);

        return identityProvider;
    }

    private static IdentityProvider newSamlIdentityProvider() {
        return newSamlIdentityProvider(identityProvider -> {});
    }

    private static IdentityProvider newSamlIdentityProvider(Consumer<IdentityProvider> identityProviderConsumer) {
        IdentityProvider identityProvider = newIdentityProvider("SAML");

        identityProvider.setMetadataUri(METADATA_URI);

        identityProviderConsumer.accept(identityProvider);

        return identityProvider;
    }

    private static IdentityProvider newIdentityProvider(String type) {
        IdentityProvider identityProvider = new IdentityProvider();

        identityProvider.setDomains(Set.of(new IdentityProviderDomain("example.com")));
        identityProvider.setEnabled(true);
        identityProvider.setName("Example");
        identityProvider.setType(type);

        return identityProvider;
    }

    @Configuration
    @EnableAutoConfiguration
    @Import({
        EncryptionImpl.class, IdentityProviderJdbcConfiguration.class, IdentityProviderServiceImpl.class
    })
    static class IdentityProviderServiceTestConfiguration {

        @Bean
        EncryptionKey encryptionKey() {
            return () -> "tTB1/UBIbYLuCXVi4PPfzA==";
        }
    }

    @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
    static class IdentityProviderJdbcConfiguration extends AbstractIntTestJdbcConfiguration {
    }
}
