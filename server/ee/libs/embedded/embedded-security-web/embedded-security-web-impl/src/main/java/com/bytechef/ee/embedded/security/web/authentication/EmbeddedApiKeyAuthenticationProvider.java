/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.security.web.authentication;

import com.bytechef.ee.embedded.connected.user.domain.ConnectedUser;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.exception.UserNotActivatedException;
import com.bytechef.platform.security.service.ApiKeyService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class EmbeddedApiKeyAuthenticationProvider implements AuthenticationProvider {

    private final ApiKeyService apiKeyService;
    private final ConnectedUserService connectedUserService;

    @SuppressFBWarnings("EI")
    public EmbeddedApiKeyAuthenticationProvider(
        ApiKeyService apiKeyService, ConnectedUserService connectedUserService) {

        this.apiKeyService = apiKeyService;
        this.connectedUserService = connectedUserService;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        EmbeddedApiKeyAuthenticationToken embeddedApiKeyAuthenticationToken =
            (EmbeddedApiKeyAuthenticationToken) authentication;

        long environmentId = embeddedApiKeyAuthenticationToken.getEnvironmentId();
        String secretKey = embeddedApiKeyAuthenticationToken.getSecretKey();

        Long apiKeyId = null;

        if (secretKey != null) {
            ApiKey apiKey = apiKeyService.fetchApiKey(secretKey, environmentId)
                .filter(curApiKey -> curApiKey.getType() == PlatformType.EMBEDDED)
                .orElseThrow(() -> new BadCredentialsException("Invalid API key"));

            if (apiKey.getType() != PlatformType.EMBEDDED) {
                throw new BadCredentialsException("Embedded API key required");
            }

            apiKeyId = apiKey.getId();
        }

        String externalUserId = embeddedApiKeyAuthenticationToken.getExternalUserId();

        ConnectedUser connectedUser = connectedUserService.fetchConnectedUser(externalUserId, environmentId)
            .orElseGet(() -> createConnectedUser(externalUserId, environmentId));

        org.springframework.security.core.userdetails.User user = createSpringSecurityUser(
            externalUserId, connectedUser);

        if (apiKeyId != null) {
            apiKeyService.updateLastUsedDate(apiKeyId);
        }

        return new EmbeddedApiKeyAuthenticationToken(
            environmentId, connectedUser.getId(), user, secretKey != null, apiKeyId,
            embeddedApiKeyAuthenticationToken.connectionDialogAllowed(),
            embeddedApiKeyAuthenticationToken.mcpServerId());
    }

    private ConnectedUser createConnectedUser(String externalUserId, long environmentId) {
        try {
            return connectedUserService.createConnectedUser(externalUserId, environmentId);
        } catch (DuplicateKeyException duplicateKeyException) {
            return connectedUserService.fetchConnectedUser(externalUserId, environmentId)
                .orElseThrow(() -> duplicateKeyException);
        }
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return authentication.equals(EmbeddedApiKeyAuthenticationToken.class);
    }

    private org.springframework.security.core.userdetails.User createSpringSecurityUser(
        String externalUserId, ConnectedUser connectedUser) {

        if (!connectedUser.isEnabled()) {
            throw new UserNotActivatedException("Connected User " + externalUserId + " was not enabled");
        }

        return new org.springframework.security.core.userdetails.User(connectedUser.getExternalId(), "", List.of());
    }
}
