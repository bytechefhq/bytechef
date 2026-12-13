/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.public_.web.rest;

import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.web.authentication.AbstractApiKeyAuthenticationToken;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ApiKeyScopeResolver {

    private static final String ACCESS_DENIED_MESSAGE = "Access is denied";

    private final WorkspaceApiKeyService workspaceApiKeyService;

    ApiKeyScopeResolver(WorkspaceApiKeyService workspaceApiKeyService) {
        this.workspaceApiKeyService = workspaceApiKeyService;
    }

    ApiKeyScope resolve() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        Authentication authentication = securityContext.getAuthentication();

        if (!(authentication instanceof AbstractApiKeyAuthenticationToken apiKeyAuthenticationToken) ||
            apiKeyAuthenticationToken.getPlatformType() != PlatformType.AUTOMATION ||
            apiKeyAuthenticationToken.getApiKeyId() == null) {

            throw new AccessDeniedException(ACCESS_DENIED_MESSAGE);
        }

        long workspaceId = workspaceApiKeyService
            .fetchApiKeyWorkspaceId(Objects.requireNonNull(apiKeyAuthenticationToken.getApiKeyId()))
            .orElseThrow(() -> new AccessDeniedException(ACCESS_DENIED_MESSAGE));

        return new ApiKeyScope(
            workspaceId, Environment.values()[Math.toIntExact(apiKeyAuthenticationToken.getEnvironmentId())]);
    }

    ApiKeyScope resolve(@Nullable Long requestedWorkspaceId) {
        ApiKeyScope apiKeyScope = resolve();

        if (!Objects.equals(apiKeyScope.workspaceId(), requestedWorkspaceId)) {
            throw new AccessDeniedException(ACCESS_DENIED_MESSAGE);
        }

        return apiKeyScope;
    }

    record ApiKeyScope(long workspaceId, Environment environment) {
    }
}
