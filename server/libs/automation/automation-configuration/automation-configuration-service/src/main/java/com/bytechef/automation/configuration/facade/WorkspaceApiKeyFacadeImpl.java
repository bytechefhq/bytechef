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

package com.bytechef.automation.configuration.facade;

import com.bytechef.automation.configuration.domain.WorkspaceApiKey;
import com.bytechef.automation.configuration.exception.WorkspaceApiKeyErrorType;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.facade.ApiKeyFacade;
import com.bytechef.platform.security.service.ApiKeyService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class WorkspaceApiKeyFacadeImpl implements WorkspaceApiKeyFacade {

    private final ApiKeyFacade apiKeyFacade;
    private final ApiKeyService apiKeyService;
    private final PermissionService permissionService;
    private final WorkspaceApiKeyService workspaceApiKeyService;

    @SuppressFBWarnings("EI")
    public WorkspaceApiKeyFacadeImpl(
        ApiKeyFacade apiKeyFacade, ApiKeyService apiKeyService, PermissionService permissionService,
        WorkspaceApiKeyService workspaceApiKeyService) {

        this.apiKeyFacade = apiKeyFacade;
        this.apiKeyService = apiKeyService;
        this.permissionService = permissionService;
        this.workspaceApiKeyService = workspaceApiKeyService;
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'API_KEY_CREATE', #apiKey.environment)")
    public String create(long workspaceId, ApiKey apiKey) {
        if (!permissionService.hasOwnWorkspaceMembership(workspaceId)) {
            throw new ConfigurationException(
                "You are not a member of this workspace. Add yourself to it first, then create the API key.",
                WorkspaceApiKeyErrorType.OWNER_NOT_WORKSPACE_MEMBER);
        }

        Environment environment = Objects.requireNonNull(apiKey.getEnvironment(), "environment");

        if (!permissionService.hasOwnWorkspaceRole(workspaceId, environment)) {
            throw new ConfigurationException(
                "You have no role in the %s environment. Add one first, then create the API key.".formatted(
                    getEnvironmentLabel(environment)),
                WorkspaceApiKeyErrorType.OWNER_WITHOUT_ROLE_IN_ENVIRONMENT);
        }

        apiKey = apiKeyFacade.createOwnedApiKey(apiKey, PlatformType.AUTOMATION);

        workspaceApiKeyService.create(apiKey.getId(), workspaceId);

        return apiKey.getSecretKey();
    }

    @Override
    @PreAuthorize("hasPermission(#apiKeyId, 'ApiKey', 'API_KEY_DELETE')")
    public void delete(long apiKeyId) {
        apiKeyFacade.getApiKey(apiKeyId);

        workspaceApiKeyService.deleteWorkspaceApiKey(apiKeyId);
        apiKeyService.delete(apiKeyId);
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironmentId(#workspaceId, 'API_KEY_VIEW', #environmentId)")
    public List<ApiKey> getApiKeys(long workspaceId, long environmentId) {
        Set<Long> workspaceApiKeyIds = workspaceApiKeyService.getWorkspaceApiKeys(workspaceId)
            .stream()
            .map(WorkspaceApiKey::getApiKeyId)
            .collect(Collectors.toSet());

        if (workspaceApiKeyIds.isEmpty()) {
            return List.of();
        }

        return apiKeyFacade.getApiKeys(environmentId, PlatformType.AUTOMATION)
            .stream()
            .filter(apiKey -> workspaceApiKeyIds.contains(apiKey.getId()))
            .toList();
    }

    private static String getEnvironmentLabel(Environment environment) {
        String environmentName = environment.name();

        return StringUtils.capitalize(environmentName.toLowerCase(Locale.ROOT));
    }
}
