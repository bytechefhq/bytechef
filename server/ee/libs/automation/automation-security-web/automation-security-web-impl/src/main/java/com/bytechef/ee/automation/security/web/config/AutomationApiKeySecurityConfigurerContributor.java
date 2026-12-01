/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.security.web.config;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.ee.automation.security.web.configurer.AutomationApiKeySecurityConfigurer;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.web.config.SecurityConfigurerContributor;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.HttpSecurityBuilder;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
public class AutomationApiKeySecurityConfigurerContributor implements SecurityConfigurerContributor {

    private final ApiKeyService apiKeyService;
    private final EnvironmentService environmentService;
    private final AuthorityService authorityService;
    private final PermissionService permissionService;
    private final UserService userService;
    private final WorkspaceApiKeyService workspaceApiKeyService;

    @SuppressFBWarnings("EI")
    public AutomationApiKeySecurityConfigurerContributor(
        ApiKeyService apiKeyService, EnvironmentService environmentService, AuthorityService authorityService,
        PermissionService permissionService, UserService userService, WorkspaceApiKeyService workspaceApiKeyService) {

        this.apiKeyService = apiKeyService;
        this.environmentService = environmentService;
        this.authorityService = authorityService;
        this.permissionService = permissionService;
        this.userService = userService;
        this.workspaceApiKeyService = workspaceApiKeyService;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends AbstractHttpConfigurer<T, B>, B extends HttpSecurityBuilder<B>> T getSecurityConfigurerAdapter() {
        return (T) new AutomationApiKeySecurityConfigurer(
            apiKeyService, environmentService, authorityService, permissionService, userService,
            workspaceApiKeyService);
    }
}
