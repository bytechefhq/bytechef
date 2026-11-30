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

package com.bytechef.ai.mcp.server.security.web.authentication;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.mcp.McpApiKeyCredentials;
import com.bytechef.platform.security.web.mcp.McpApiKeyEntity;
import com.bytechef.platform.security.web.mcp.McpApiKeyEntityRepository;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springaicommunity.mcp.security.server.apikey.authentication.ApiKeyAuthenticationToken;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;

/**
 * @author Ivica Cardic
 */
public class ManagementMcpServerApiKeyAuthenticationProvider implements AuthenticationProvider {

    private static final Logger log = LoggerFactory.getLogger(ManagementMcpServerApiKeyAuthenticationProvider.class);

    private final ApiKeyService apiKeyService;
    private final McpApiKeyEntityRepository mcpApiKeyEntityRepository;
    private final PermissionService permissionService;
    private final PropertyService propertyService;
    private final WorkspaceApiKeyService workspaceApiKeyService;

    @SuppressFBWarnings("EI")
    public ManagementMcpServerApiKeyAuthenticationProvider(
        ApiKeyService apiKeyService, AuthorityService authorityService, PermissionService permissionService,
        PropertyService propertyService, UserService userService, WorkspaceApiKeyService workspaceApiKeyService) {

        this.apiKeyService = apiKeyService;
        this.mcpApiKeyEntityRepository = new McpApiKeyEntityRepository(apiKeyService, authorityService, userService);
        this.permissionService = permissionService;
        this.propertyService = propertyService;
        this.workspaceApiKeyService = workspaceApiKeyService;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        ApiKeyAuthenticationToken apiKeyAuthenticationToken = (ApiKeyAuthenticationToken) authentication;

        if (!(apiKeyAuthenticationToken.getCredentials() instanceof McpApiKeyCredentials mcpApiKeyCredentials)) {
            throw new BadCredentialsException("Authorization credentials do not exist");
        }

        String mcpServerSecretKey = mcpApiKeyCredentials.getMcpServerSecretKey();

        if (mcpServerSecretKey != null) {
            Property property = propertyService.fetchProperty("mcp.server", Property.Scope.PLATFORM, null)
                .orElseThrow(() -> new BadCredentialsException("Invalid MCP server secret key"));

            if (!isMcpServerSecretKeyEqual(property.get("secretKey"), mcpServerSecretKey)) {
                throw new BadCredentialsException("Invalid MCP server secret key");
            }
        }

        String secretKey = mcpApiKeyCredentials.getSecret();

        if (secretKey == null) {
            throw new BadCredentialsException("Authorization token does not exist");
        }

        McpApiKeyEntity mcpApiKeyEntity = mcpApiKeyEntityRepository.findByKeyId(secretKey);

        if (mcpApiKeyEntity == null) {
            throw new BadCredentialsException("Invalid API key");
        }

        PlatformType type = mcpApiKeyEntity.getType();

        if (type != null && type != PlatformType.AUTOMATION) {
            throw new BadCredentialsException("Invalid API key");
        }

        Environment requestedEnvironment = mcpApiKeyCredentials.getRequestedEnvironment();

        if (type == PlatformType.AUTOMATION) {
            if (requestedEnvironment != null && requestedEnvironment != mcpApiKeyEntity.getEnvironment()) {
                throw new BadCredentialsException("X-ENVIRONMENT does not match the API key environment");
            }

            mcpApiKeyEntity = bindWorkspace(mcpApiKeyEntity);
        } else if (requestedEnvironment != null) {
            mcpApiKeyEntity = mcpApiKeyEntity.withEnvironment(requestedEnvironment);
        }

        apiKeyService.updateLastUsedDate(mcpApiKeyEntity.getApiKeyId());

        return ApiKeyAuthenticationToken.authenticated(mcpApiKeyEntity, mcpApiKeyEntity.getAuthorities());
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return ApiKeyAuthenticationToken.class.isAssignableFrom(authentication);
    }

    private McpApiKeyEntity bindWorkspace(McpApiKeyEntity mcpApiKeyEntity) {
        Optional<Long> workspaceIdOptional = workspaceApiKeyService.fetchApiKeyWorkspaceId(
            mcpApiKeyEntity.getApiKeyId());

        if (workspaceIdOptional.isEmpty()) {
            log.debug("Rejected API key {}: it belongs to no workspace", mcpApiKeyEntity.getApiKeyId());

            throw new BadCredentialsException("Invalid API key");
        }

        long workspaceId = workspaceIdOptional.get();

        McpApiKeyEntity workspaceMcpApiKeyEntity = mcpApiKeyEntity.withWorkspaceId(workspaceId);

        Authentication apiKeyAuthentication = ApiKeyAuthenticationToken.authenticated(
            workspaceMcpApiKeyEntity, workspaceMcpApiKeyEntity.getAuthorities());

        boolean workspaceMember = SecurityUtils.runAs(
            apiKeyAuthentication, () -> permissionService.getMyWorkspaceRole(workspaceId) != null);

        if (!workspaceMember) {
            log.debug(
                "Rejected API key {}: its owner is no longer a member of workspace {}",
                mcpApiKeyEntity.getApiKeyId(), workspaceId);

            throw new BadCredentialsException("Invalid API key");
        }

        return workspaceMcpApiKeyEntity;
    }

    private static boolean isMcpServerSecretKeyEqual(@Nullable Object configuredSecretKey, String presentedSecretKey) {
        if (!(configuredSecretKey instanceof String configuredSecretKeyString)) {
            return false;
        }

        return MessageDigest.isEqual(
            configuredSecretKeyString.getBytes(StandardCharsets.UTF_8),
            presentedSecretKey.getBytes(StandardCharsets.UTF_8));
    }
}
