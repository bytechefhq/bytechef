/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.security.web.configurer;

import static org.springframework.security.web.util.matcher.RegexRequestMatcher.regexMatcher;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.ee.automation.security.web.authentication.AutomationApiKeyAuthenticationProvider;
import com.bytechef.ee.automation.security.web.authentication.AutomationApiKeyAuthenticationToken;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.web.configurer.AbstractApiKeyHttpConfigurer;
import com.bytechef.platform.security.web.filter.AbstractApiKeyAuthenticationConverter;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.core.Authentication;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AutomationApiKeySecurityConfigurer extends AbstractApiKeyHttpConfigurer {

    protected static final String PATH_PATTERN = "^/api/automation/v[0-9]+/.+";

    public AutomationApiKeySecurityConfigurer(
        ApiKeyService apiKeyService, EnvironmentService environmentService, AuthorityService authorityService,
        PermissionService permissionService, UserService userService, WorkspaceApiKeyService workspaceApiKeyService) {

        super(
            PATH_PATTERN, new AutomationApiKeyAuthenticationConverter(environmentService),
            new AutomationApiKeyAuthenticationProvider(
                apiKeyService, authorityService, permissionService, userService, workspaceApiKeyService));
    }

    @Override
    protected void registerCsrfOverride(CsrfConfigurer<?> csrf) {
        csrf.ignoringRequestMatchers(regexMatcher(PATH_PATTERN));
    }

    private static class AutomationApiKeyAuthenticationConverter extends AbstractApiKeyAuthenticationConverter {

        AutomationApiKeyAuthenticationConverter(EnvironmentService environmentService) {
            super(environmentService);
        }

        @Override
        protected Authentication doConvert(int environment, String authToken, String tenantId) {
            return new AutomationApiKeyAuthenticationToken(environment, authToken, tenantId);
        }
    }
}
