/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.ai.mcp.server.tool;

import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.web.mcp.McpApiKeyEntity;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
public final class PlatformTypeGatedToolCallback implements ToolCallback {

    private static final Logger log = LoggerFactory.getLogger(PlatformTypeGatedToolCallback.class);

    private final boolean adminRequired;
    private final ToolCallback delegate;
    private final Set<PlatformType> platformTypes;

    public PlatformTypeGatedToolCallback(ToolCallback delegate, Set<PlatformType> platformTypes,
        boolean adminRequired) {

        this.adminRequired = adminRequired;
        this.delegate = delegate;
        this.platformTypes = Set.copyOf(platformTypes);
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        checkCaller();

        return delegate.call(toolInput);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        checkCaller();

        return delegate.call(toolInput, toolContext);
    }

    public boolean isAvailableTo(@Nullable Authentication authentication) {
        if (!isAuthenticated(authentication)) {
            return false;
        }

        PlatformType callerPlatformType = getCallerPlatformType(authentication);

        if (callerPlatformType != null && !platformTypes.contains(callerPlatformType)) {
            return false;
        }

        return !adminRequired || hasAdminAuthority(authentication);
    }

    private void checkCaller() {
        ToolDefinition toolDefinition = delegate.getToolDefinition();

        SecurityContext securityContext = SecurityContextHolder.getContext();

        Authentication authentication = securityContext.getAuthentication();

        if (!isAuthenticated(authentication)) {
            log.warn("Refused tool {}: no authenticated caller is bound to the calling thread", toolDefinition.name());

            throw new IllegalStateException(
                toolDefinition.name() + " could not verify the caller. Try again later.");
        }

        checkCallerPlatformType(toolDefinition, authentication);

        if (adminRequired && !hasAdminAuthority(authentication)) {
            log.warn("Refused tool {} for {}: it requires the admin authority", toolDefinition.name(),
                authentication.getName());

            throw new IllegalArgumentException(
                toolDefinition.name() + " is available only to admins; a workspace API key never carries the " +
                    "admin authority.");
        }
    }

    private void checkCallerPlatformType(ToolDefinition toolDefinition, Authentication authentication) {
        if (!(authentication.getPrincipal() instanceof McpApiKeyEntity mcpApiKeyEntity)) {
            return;
        }

        PlatformType callerPlatformType = mcpApiKeyEntity.getType();

        if (callerPlatformType == null || platformTypes.contains(callerPlatformType)) {
            return;
        }

        log.warn(
            "Refused tool {} for API key {}: it serves {} keys, not {}", toolDefinition.name(),
            mcpApiKeyEntity.getApiKeyId(), platformTypes, callerPlatformType);

        String keyDescription = callerPlatformType == PlatformType.EMBEDDED
            ? "an Embedded API key, which reaches only the Embedded integration and automation tools and the " +
                "component, task and documentation lookups"
            : "a workspace API key, which reaches only the automation tools";

        throw new IllegalArgumentException(
            toolDefinition.name() + " is not available with " + keyDescription + ".");
    }

    private static @Nullable PlatformType getCallerPlatformType(Authentication authentication) {
        if (authentication.getPrincipal() instanceof McpApiKeyEntity mcpApiKeyEntity) {
            return mcpApiKeyEntity.getType();
        }

        return null;
    }

    private static boolean hasAdminAuthority(Authentication authentication) {
        for (GrantedAuthority grantedAuthority : authentication.getAuthorities()) {
            if (AuthorityConstants.ADMIN.equals(grantedAuthority.getAuthority())) {
                return true;
            }
        }

        return false;
    }

    private static boolean isAuthenticated(@Nullable Authentication authentication) {
        return authentication != null && !(authentication instanceof AnonymousAuthenticationToken) &&
            authentication.isAuthenticated();
    }
}
