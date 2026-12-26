/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.security.web.authentication;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.exception.UserNotActivatedException;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AutomationApiKeyAuthenticationProvider implements AuthenticationProvider {

    private static final Logger log = LoggerFactory.getLogger(AutomationApiKeyAuthenticationProvider.class);

    private final ApiKeyService apiKeyService;
    private final AuthorityService authorityService;
    private final PermissionService permissionService;
    private final UserService userService;
    private final WorkspaceApiKeyService workspaceApiKeyService;

    @SuppressFBWarnings("EI")
    public AutomationApiKeyAuthenticationProvider(
        ApiKeyService apiKeyService, AuthorityService authorityService, PermissionService permissionService,
        UserService userService, WorkspaceApiKeyService workspaceApiKeyService) {

        this.apiKeyService = apiKeyService;
        this.authorityService = authorityService;
        this.permissionService = permissionService;
        this.userService = userService;
        this.workspaceApiKeyService = workspaceApiKeyService;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        AutomationApiKeyAuthenticationToken automationApiKeyAuthenticationToken =
            (AutomationApiKeyAuthenticationToken) authentication;

        ApiKey apiKey = apiKeyService
            .fetchApiKey(automationApiKeyAuthenticationToken.getSecretKey(),
                automationApiKeyAuthenticationToken.getEnvironmentId())
            .orElseThrow(() -> new BadCredentialsException("Unknown API secret key"));

        if (apiKey.getType() != PlatformType.AUTOMATION) {
            throw new BadCredentialsException("Automation API key required");
        }

        Long userId = apiKey.getUserId();

        if (userId == null) {
            throw new BadCredentialsException("API key has no owner");
        }

        Environment environment = apiKey.getEnvironment();

        if (environment == null) {
            throw new BadCredentialsException("API key has no environment");
        }

        long workspaceId = workspaceApiKeyService.fetchApiKeyWorkspaceId(apiKey.getId())
            .orElseThrow(() -> {
                log.debug("Rejected API key {}: it belongs to no workspace", apiKey.getId());

                return new BadCredentialsException("Invalid API key");
            });

        org.springframework.security.core.userdetails.User user = userService.fetchUser(userId)
            .map(this::createSpringSecurityUser)
            .orElseThrow(() -> new UsernameNotFoundException("User " + userId + " was not found in the database"));

        AutomationApiKeyAuthenticationToken authenticatedToken = new AutomationApiKeyAuthenticationToken(
            automationApiKeyAuthenticationToken.getEnvironmentId(), user, apiKey.getId(),
            new ApiKeyBoundPrincipal(environment, workspaceId));

        boolean workspaceMember = SecurityUtils.runAs(
            authenticatedToken, () -> permissionService.isCurrentUserWorkspaceMember(workspaceId));

        if (!workspaceMember) {
            log.debug(
                "Rejected API key {}: its owner is no longer a member of workspace {}", apiKey.getId(), workspaceId);

            throw new BadCredentialsException("Invalid API key");
        }

        apiKeyService.updateLastUsedDate(apiKey.getId());

        return authenticatedToken;
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return authentication.equals(AutomationApiKeyAuthenticationToken.class);
    }

    private org.springframework.security.core.userdetails.User createSpringSecurityUser(User user) {
        if (!user.isActivated()) {
            throw new UserNotActivatedException("User " + user.getLogin() + " was not activated");
        }

        List<SimpleGrantedAuthority> grantedAuthorities = user.getAuthorityIds()
            .stream()
            .map(authorityService::fetchAuthority)
            .map(Optional::get)
            .map(Authority::getName)
            .filter(authorityName -> !Objects.equals(authorityName, AuthorityConstants.ADMIN))
            .map(SimpleGrantedAuthority::new)
            .toList();

        return new org.springframework.security.core.userdetails.User(
            user.getLogin(), user.getPassword(), grantedAuthorities);
    }
}
