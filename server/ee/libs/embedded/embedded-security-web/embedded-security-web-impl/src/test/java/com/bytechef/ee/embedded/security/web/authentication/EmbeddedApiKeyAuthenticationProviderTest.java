/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.web.authentication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.security.ConnectedUserAuthentication;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.exception.UserNotActivatedException;
import com.bytechef.platform.security.service.ApiKeyService;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedApiKeyAuthenticationProviderTest {

    private static final String EXTERNAL_USER_ID = "customer-z";
    private static final long API_KEY_ID = 9L;
    private static final long ENVIRONMENT_ID = 2L;

    private ApiKeyService apiKeyService;
    private ConnectedUserService connectedUserService;
    private EmbeddedApiKeyAuthenticationProvider provider;

    @BeforeEach
    void setUp() {
        apiKeyService = mock(ApiKeyService.class);
        connectedUserService = mock(ConnectedUserService.class);

        provider = new EmbeddedApiKeyAuthenticationProvider(apiKeyService, connectedUserService);

        ApiKey apiKey = new ApiKey();

        apiKey.setId(API_KEY_ID);
        apiKey.setType(PlatformType.EMBEDDED);

        when(apiKeyService.fetchApiKey("secret", ENVIRONMENT_ID))
            .thenReturn(Optional.of(apiKey));
    }

    @Test
    void testAuthenticationReusesAnExistingConnectedUser() {
        ConnectedUser existingConnectedUser = connectedUser(42L);

        when(connectedUserService.fetchConnectedUser(EXTERNAL_USER_ID, ENVIRONMENT_ID))
            .thenReturn(Optional.of(existingConnectedUser));

        Authentication authentication = provider.authenticate(
            new EmbeddedApiKeyAuthenticationToken(ENVIRONMENT_ID, EXTERNAL_USER_ID, "secret", "tenant"));

        verify(connectedUserService, never()).createConnectedUser(EXTERNAL_USER_ID, ENVIRONMENT_ID);

        EmbeddedApiKeyAuthenticationToken authenticationToken = (EmbeddedApiKeyAuthenticationToken) authentication;

        assertThat(authenticationToken.connectedUserId()).isEqualTo(42L);
        assertThat(authenticationToken.externalUserId()).isEqualTo(EXTERNAL_USER_ID);
        assertThat(authenticationToken.environmentId()).isEqualTo(ENVIRONMENT_ID);
        assertThat(authenticationToken.getApiKeyId()).isEqualTo(API_KEY_ID);
        assertThat(authenticationToken.getConnectedUserId()).isEqualTo(42L);

        verify(apiKeyService).updateLastUsedDate(API_KEY_ID);
    }

    @Test
    void testAuthenticationWithoutSecretKeyDoesNotRecordApiKeyUse() {
        when(connectedUserService.fetchConnectedUser(EXTERNAL_USER_ID, ENVIRONMENT_ID))
            .thenReturn(Optional.of(connectedUser(42L)));

        provider.authenticate(new EmbeddedApiKeyAuthenticationToken(ENVIRONMENT_ID, EXTERNAL_USER_ID, null, "tenant"));

        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @Test
    void testAuthenticationOfADisabledConnectedUserDoesNotRecordApiKeyUse() {
        when(connectedUserService.fetchConnectedUser(EXTERNAL_USER_ID, ENVIRONMENT_ID))
            .thenReturn(Optional.of(new ConnectedUser(Map.of(), null, false, EXTERNAL_USER_ID, 42L, null, 0)));

        assertThatThrownBy(() -> provider.authenticate(
            new EmbeddedApiKeyAuthenticationToken(ENVIRONMENT_ID, EXTERNAL_USER_ID, "secret", "tenant")))
                .isInstanceOf(UserNotActivatedException.class);

        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        false, true
    })
    void testAuthenticationCarriesConnectionDialogAllowedOverToTheAuthenticatedToken(
        boolean connectionDialogAllowed) {

        when(connectedUserService.fetchConnectedUser(EXTERNAL_USER_ID, ENVIRONMENT_ID))
            .thenReturn(Optional.of(connectedUser(42L)));

        Authentication authentication = provider.authenticate(
            new EmbeddedApiKeyAuthenticationToken(
                ENVIRONMENT_ID, EXTERNAL_USER_ID, null, "tenant", connectionDialogAllowed, null));

        EmbeddedApiKeyAuthenticationToken authenticationToken = (EmbeddedApiKeyAuthenticationToken) authentication;

        assertThat(authenticationToken.isAuthenticated()).isTrue();
        assertThat(authenticationToken.connectionDialogAllowed()).isEqualTo(connectionDialogAllowed);
    }

    @Test
    void testAuthenticationCarriesTheMcpServerOverToTheAuthenticatedToken() {
        when(connectedUserService.fetchConnectedUser(EXTERNAL_USER_ID, ENVIRONMENT_ID))
            .thenReturn(Optional.of(connectedUser(42L)));

        EmbeddedApiKeyAuthenticationToken authenticationToken =
            (EmbeddedApiKeyAuthenticationToken) provider.authenticate(
                new EmbeddedApiKeyAuthenticationToken(ENVIRONMENT_ID, EXTERNAL_USER_ID, null, "tenant", true, 7L));

        assertThat(authenticationToken.mcpServerId()).isEqualTo(7L);
    }

    @Test
    void testAuthenticationRejectsAnUnknownApiKey() {
        when(apiKeyService.fetchApiKey("unknown", ENVIRONMENT_ID))
            .thenReturn(Optional.empty());

        assertThatThrownBy(() -> provider.authenticate(
            new EmbeddedApiKeyAuthenticationToken(ENVIRONMENT_ID, EXTERNAL_USER_ID, "unknown", "tenant")))
                .isInstanceOf(BadCredentialsException.class);

        verify(connectedUserService, never()).fetchConnectedUser(EXTERNAL_USER_ID, ENVIRONMENT_ID);
    }

    @Test
    void testAuthenticationRejectsAnAutomationApiKey() {
        assertRejectedApiKeyType(PlatformType.AUTOMATION);
    }

    @Test
    void testAuthenticationRejectsAnAdminApiKey() {
        assertRejectedApiKeyType(null);
    }

    @Test
    void testAuthenticationPropagatesAFailedApiKeyLookup() {
        DataAccessResourceFailureException dataAccessResourceFailureException =
            new DataAccessResourceFailureException("Database unavailable");

        when(apiKeyService.fetchApiKey("secret", ENVIRONMENT_ID))
            .thenThrow(dataAccessResourceFailureException);

        assertThatThrownBy(() -> provider.authenticate(
            new EmbeddedApiKeyAuthenticationToken(ENVIRONMENT_ID, EXTERNAL_USER_ID, "secret", "tenant")))
                .isSameAs(dataAccessResourceFailureException);
    }

    @Test
    void testAuthenticationReusesTheConnectedUserAConcurrentRequestCreatedFirst() {
        when(connectedUserService.fetchConnectedUser(EXTERNAL_USER_ID, ENVIRONMENT_ID))
            .thenReturn(Optional.empty())
            .thenReturn(Optional.of(connectedUser(44L)));
        when(connectedUserService.createConnectedUser(EXTERNAL_USER_ID, ENVIRONMENT_ID))
            .thenThrow(new DuplicateKeyException("uk_connected_user_environment_external_id"));

        Authentication authentication = provider.authenticate(
            new EmbeddedApiKeyAuthenticationToken(ENVIRONMENT_ID, EXTERNAL_USER_ID, "secret", "tenant"));

        EmbeddedApiKeyAuthenticationToken authenticationToken = (EmbeddedApiKeyAuthenticationToken) authentication;

        assertThat(authenticationToken.connectedUserId()).isEqualTo(44L);
    }

    @Test
    void testAuthenticationCreatesAConnectedUserOnFirstCall() {
        when(connectedUserService.fetchConnectedUser(EXTERNAL_USER_ID, ENVIRONMENT_ID))
            .thenReturn(Optional.empty());
        when(connectedUserService.createConnectedUser(EXTERNAL_USER_ID, ENVIRONMENT_ID))
            .thenReturn(connectedUser(43L));

        Authentication authentication = provider.authenticate(
            new EmbeddedApiKeyAuthenticationToken(ENVIRONMENT_ID, EXTERNAL_USER_ID, "secret", "tenant"));

        verify(connectedUserService).createConnectedUser(EXTERNAL_USER_ID, ENVIRONMENT_ID);

        EmbeddedApiKeyAuthenticationToken authenticationToken = (EmbeddedApiKeyAuthenticationToken) authentication;

        assertThat(authenticationToken.connectedUserId()).isEqualTo(43L);
        assertThat(authenticationToken.externalUserId()).isEqualTo(EXTERNAL_USER_ID);
    }

    @Test
    void testAuthenticatedTokenCarriesConnectedUserAndEnvironment() {
        when(connectedUserService.fetchConnectedUser(EXTERNAL_USER_ID, ENVIRONMENT_ID))
            .thenReturn(Optional.of(connectedUser(42L)));

        Authentication authentication = provider.authenticate(
            new EmbeddedApiKeyAuthenticationToken(ENVIRONMENT_ID, EXTERNAL_USER_ID, "secret", "tenant"));

        assertThat(authentication).isInstanceOf(ConnectedUserAuthentication.class);

        ConnectedUserAuthentication connectedUserAuthentication = (ConnectedUserAuthentication) authentication;

        assertThat(connectedUserAuthentication.connectedUserId()).isEqualTo(42L);
        assertThat(connectedUserAuthentication.externalUserId()).isEqualTo(EXTERNAL_USER_ID);
        assertThat(connectedUserAuthentication.environmentId()).isEqualTo(ENVIRONMENT_ID);
        assertThat(connectedUserAuthentication.apiKeyAuthenticated()).isTrue();
    }

    @Test
    void testAConnectedUserTokenIsNotApiKeyAuthenticated() {
        when(connectedUserService.fetchConnectedUser(EXTERNAL_USER_ID, ENVIRONMENT_ID))
            .thenReturn(Optional.of(connectedUser(42L)));

        Authentication authentication = provider.authenticate(
            new EmbeddedApiKeyAuthenticationToken(ENVIRONMENT_ID, EXTERNAL_USER_ID, null, "tenant"));

        ConnectedUserAuthentication connectedUserAuthentication = (ConnectedUserAuthentication) authentication;

        assertThat(connectedUserAuthentication.apiKeyAuthenticated()).isFalse();

        verify(apiKeyService, never()).fetchApiKey(anyString(), anyLong());
    }

    private void assertRejectedApiKeyType(PlatformType type) {
        ApiKey apiKey = new ApiKey();

        apiKey.setId(API_KEY_ID);
        apiKey.setType(type);

        when(apiKeyService.fetchApiKey("other-type", ENVIRONMENT_ID))
            .thenReturn(Optional.of(apiKey));

        assertThatThrownBy(() -> provider.authenticate(
            new EmbeddedApiKeyAuthenticationToken(ENVIRONMENT_ID, EXTERNAL_USER_ID, "other-type", "tenant")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Embedded API key required");

        verify(connectedUserService, never()).fetchConnectedUser(EXTERNAL_USER_ID, ENVIRONMENT_ID);
        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
    }

    private static ConnectedUser connectedUser(long id) {
        return new ConnectedUser(Map.of(), null, true, EXTERNAL_USER_ID, id, null, 0);
    }
}
