/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.user.domain.IdentityProvider;
import com.bytechef.ee.platform.user.domain.IdentityProviderDomain;
import com.bytechef.ee.platform.user.repository.IdentityProviderRepository;
import com.bytechef.encryption.EncryptionImpl;
import com.bytechef.encryption.EncryptionKey;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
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
@Import(PostgreSQLContainerConfiguration.class)
class IdentityProviderServiceIntTest {

    private static final String METADATA_URI = "https://idp.example.com/metadata";

    @Autowired
    private IdentityProviderRepository identityProviderRepository;

    @Autowired
    private IdentityProviderService identityProviderService;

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
