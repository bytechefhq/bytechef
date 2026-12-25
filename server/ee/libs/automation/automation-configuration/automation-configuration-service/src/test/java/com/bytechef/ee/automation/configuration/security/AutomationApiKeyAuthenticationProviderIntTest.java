/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.domain.WorkspaceApiKey;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.repository.WorkspaceApiKeyRepository;
import com.bytechef.automation.configuration.security.WorkspaceOwnershipResolver;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyServiceImpl;
import com.bytechef.ee.automation.configuration.config.WorkspacePermissionIntTestConfiguration;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.facade.EnvironmentProjectFacade;
import com.bytechef.ee.automation.configuration.facade.EnvironmentProjectFacadeImpl;
import com.bytechef.ee.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.service.CustomRoleScopeResolver;
import com.bytechef.ee.automation.configuration.service.PermissionScopeRegistry;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowService;
import com.bytechef.ee.automation.security.web.authentication.AutomationApiKeyAuthenticationProvider;
import com.bytechef.ee.automation.security.web.authentication.AutomationApiKeyAuthenticationToken;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.exception.UserNotActivatedException;
import com.bytechef.platform.security.repository.ApiKeyRepository;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.service.ApiKeyServiceImpl;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.repository.UserRepository;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.AuthorityServiceImpl;
import com.bytechef.platform.user.service.UserService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        AutomationApiKeyAuthenticationProviderIntTest.AutomationApiKeyAuthenticationProviderIntTestConfiguration.class,
        WorkspacePermissionIntTestConfiguration.class
    },
    properties = {
        "bytechef.edition=ee", "spring.liquibase.contexts=mono,dev"
    })
@MockitoBean(types = {
    ProjectCodeWorkflowService.class, ProjectDeploymentService.class, ProjectOwnershipService.class,
    ProjectWorkflowFacade.class, ProjectWorkflowService.class
})
class AutomationApiKeyAuthenticationProviderIntTest {

    private static final long CUSTOM_ROLE_ID = 910L;
    private static final Environment ENVIRONMENT = Environment.STAGING;

    @Autowired
    private ApiKeyRepository apiKeyRepository;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private AuthorityService authorityService;

    @MockitoBean
    private CustomRoleScopeResolver customRoleScopeResolver;

    @Autowired
    private EnvironmentProjectFacade environmentProjectFacade;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PermissionScopeRegistry permissionScopeRegistry;

    @Autowired
    private PermissionService permissionService;

    @MockitoBean
    private ProjectFacade projectFacade;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkspaceApiKeyRepository workspaceApiKeyRepository;

    @Autowired
    private WorkspaceApiKeyService workspaceApiKeyService;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    private AutomationApiKeyAuthenticationProvider automationApiKeyAuthenticationProvider;
    private String secretKey;
    private User user;
    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        automationApiKeyAuthenticationProvider = new AutomationApiKeyAuthenticationProvider(
            apiKeyService, authorityService, permissionService, userService, workspaceApiKeyService);

        Workspace workspace = workspaceRepository.save(new Workspace("API Key " + UUID.randomUUID()));

        workspaceId = workspace.getId();

        user = userRepository.save(newUser(AuthorityConstants.USER));
        secretKey = createApiKey(user);

        jdbcTemplate.update(
            "INSERT INTO custom_role (id, name, created_date, created_by, last_modified_date, last_modified_by, " +
                "version) VALUES (?, ?, CURRENT_TIMESTAMP, 'test', CURRENT_TIMESTAMP, 'test', 0) " +
                "ON CONFLICT (id) DO NOTHING",
            CUSTOM_ROLE_ID, "Custom Role " + CUSTOM_ROLE_ID);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testKeyOfACustomRoleMemberDoesExactlyWhatTheRoleAllows() {
        when(customRoleScopeResolver.resolveScopes(CUSTOM_ROLE_ID)).thenReturn(Optional.of(Set.of("WORKFLOW_VIEW")));

        addCustomRoleMember();
        authenticateWithApiKey();

        assertThat(getGrantedScopeNames()).containsExactly("WORKFLOW_VIEW");

        environmentProjectFacade.getProjects(workspaceId);

        verify(projectFacade).getWorkspaceProjects(null, null, false, null, null, null, workspaceId);

        assertThatThrownBy(() -> environmentProjectFacade.deleteWorkflow(workspaceId, "workflow"))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> environmentProjectFacade.deleteProject(workspaceId, ENVIRONMENT, 1L))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testKeyOfACustomRoleMemberWithoutScopesIsAcceptedAndMayDoNothing() {
        when(customRoleScopeResolver.resolveScopes(CUSTOM_ROLE_ID)).thenReturn(Optional.empty());

        addCustomRoleMember();
        authenticateWithApiKey();

        assertThat(getGrantedScopeNames()).isEmpty();
        assertThatThrownBy(() -> environmentProjectFacade.getProjects(workspaceId))
            .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(projectFacade);
    }

    @Test
    void testKeyOfACustomRoleMemberIsDeniedInAnotherWorkspaceOfTheMember() {
        when(customRoleScopeResolver.resolveScopes(CUSTOM_ROLE_ID)).thenReturn(Optional.of(Set.of("WORKFLOW_VIEW")));

        Workspace otherWorkspace = workspaceRepository.save(new Workspace("Other " + UUID.randomUUID()));

        long otherWorkspaceId = otherWorkspace.getId();

        addCustomRoleMember();
        workspaceUserRepository.save(WorkspaceUser.forCustomRole(user.getId(), otherWorkspaceId, CUSTOM_ROLE_ID));

        authenticateWithApiKey();

        assertThatThrownBy(() -> environmentProjectFacade.getProjects(otherWorkspaceId))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testKeyOfABuiltInRoleMemberIsAccepted() {
        workspaceUserRepository.save(WorkspaceUser.forRole(user.getId(), workspaceId, WorkspaceRole.VIEWER));

        authenticateWithApiKey();

        assertThat(getGrantedScopeNames())
            .containsExactlyInAnyOrderElementsOf(permissionScopeRegistry.getScopeNames(WorkspaceRole.VIEWER));
    }

    @Test
    void testKeyOfARemovedCustomRoleMemberIsRefused() {
        WorkspaceUser workspaceUser = addCustomRoleMember();

        workspaceUserRepository.deleteById(workspaceUser.getId());

        assertRefused();
    }

    @Test
    void testKeyOfADeactivatedCustomRoleMemberIsRefused() {
        addCustomRoleMember();

        user.setActivated(false);

        user = userRepository.save(user);

        assertThatThrownBy(this::authenticate).isInstanceOf(UserNotActivatedException.class);
        assertThat(apiKeyRepository.findBySecretKey(secretKey))
            .hasValueSatisfying(apiKey -> assertThat(apiKey.getLastUsedDate()).isNull());
    }

    @Test
    void testKeyOfATenantAdminWhoIsNotAMemberIsRefused() {
        user = userRepository.save(newUser(AuthorityConstants.ADMIN));
        secretKey = createApiKey(user);

        assertRefused();
    }

    @Test
    void testKeyOfATenantAdminWithACustomRoleHoldsOnlyTheScopesOfTheRole() {
        when(customRoleScopeResolver.resolveScopes(CUSTOM_ROLE_ID)).thenReturn(Optional.of(Set.of("WORKFLOW_VIEW")));

        user = userRepository.save(newUser(AuthorityConstants.ADMIN));
        secretKey = createApiKey(user);

        addCustomRoleMember();

        Authentication authentication = authenticateWithApiKey();

        assertThat(authentication.getAuthorities())
            .extracting(GrantedAuthority::getAuthority)
            .doesNotContain(AuthorityConstants.ADMIN);
        assertThat(getGrantedScopeNames()).containsExactly("WORKFLOW_VIEW");
    }

    @Test
    void testKeyOfAMemberWithARoleInTheKeyEnvironmentOnlyIsAccepted() {
        addMember(WorkspaceRole.VIEWER, ENVIRONMENT);
        authenticateWithApiKey();

        assertThat(getGrantedScopeNames())
            .containsExactlyInAnyOrderElementsOf(permissionScopeRegistry.getScopeNames(WorkspaceRole.VIEWER));
    }

    @Test
    void testKeyOfAMemberWithARoleInAnotherEnvironmentOnlyMayDoNothing() {
        addMember(WorkspaceRole.ADMIN, Environment.DEVELOPMENT);
        authenticateWithApiKey();

        assertThat(getGrantedScopeNames()).isEmpty();
        assertThatThrownBy(() -> environmentProjectFacade.getProjects(workspaceId))
            .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(projectFacade);
    }

    @Test
    void testKeyOfAMemberWithARolePerEnvironmentHoldsOnlyTheRoleOfItsEnvironment() {
        when(customRoleScopeResolver.resolveScopes(CUSTOM_ROLE_ID)).thenReturn(Optional.of(Set.of("WORKFLOW_VIEW")));

        addMember(WorkspaceRole.ADMIN, Environment.DEVELOPMENT);
        workspaceUserRepository.save(
            WorkspaceUser.forCustomRole(user.getId(), workspaceId, CUSTOM_ROLE_ID, ENVIRONMENT));
        addMember(WorkspaceRole.EDITOR, Environment.PRODUCTION);

        authenticateWithApiKey();

        assertThat(getGrantedScopeNames()).containsExactly("WORKFLOW_VIEW");
    }

    @Test
    void testKeyOfANonMemberIsRefused() {
        assertRefused();
    }

    private WorkspaceUser addCustomRoleMember() {
        return workspaceUserRepository.save(WorkspaceUser.forCustomRole(user.getId(), workspaceId, CUSTOM_ROLE_ID));
    }

    private void addMember(WorkspaceRole workspaceRole, Environment environment) {
        workspaceUserRepository.save(WorkspaceUser.forRole(user.getId(), workspaceId, workspaceRole, environment));
    }

    private void assertRefused() {
        assertThatThrownBy(this::authenticate)
            .isInstanceOf(BadCredentialsException.class)
            .hasMessage("Invalid API key");
        assertThat(apiKeyRepository.findBySecretKey(secretKey))
            .hasValueSatisfying(apiKey -> assertThat(apiKey.getLastUsedDate()).isNull());
    }

    private Authentication authenticate() {
        return automationApiKeyAuthenticationProvider.authenticate(
            new AutomationApiKeyAuthenticationToken(ENVIRONMENT.ordinal(), secretKey, "public"));
    }

    private Authentication authenticateWithApiKey() {
        Authentication authentication = authenticate();

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);

        return authentication;
    }

    private String createApiKey(User owner) {
        ApiKey apiKey = new ApiKey();

        apiKey.setEnvironment(ENVIRONMENT);
        apiKey.setName("workspace key");
        apiKey.setType(PlatformType.AUTOMATION);
        apiKey.setUserId(owner.getId());

        apiKey = apiKeyService.create(apiKey);

        workspaceApiKeyRepository.save(new WorkspaceApiKey(apiKey.getId(), workspaceId));

        return apiKey.getSecretKey();
    }

    private List<String> getGrantedScopeNames() {
        return permissionScopeRegistry.getScopeNames(WorkspaceRole.ADMIN)
            .stream()
            .filter(scopeName -> permissionService.hasWorkspaceScope(workspaceId, scopeName))
            .toList();
    }

    private User newUser(String authorityName) {
        Authority authority = authorityService.getAuthorities()
            .stream()
            .filter(curAuthority -> authorityName.equals(curAuthority.getName()))
            .findFirst()
            .orElseThrow();

        String login = "user-" + UUID.randomUUID();

        User newUser = new User();

        newUser.setActivated(true);
        newUser.setAuthorities(Set.of(authority));
        newUser.setEmail(login + "@localhost");
        newUser.setLangKey("en");
        newUser.setLogin(login);
        newUser.setPassword("$2a$10$" + "a".repeat(53));
        newUser.setUuid(UUID.randomUUID());

        return newUser;
    }

    @TestConfiguration
    @Import({
        ApiKeyServiceImpl.class, AuthorityServiceImpl.class, EnvironmentProjectFacadeImpl.class,
        WorkspaceApiKeyServiceImpl.class, WorkspaceOwnershipResolver.class
    })
    static class AutomationApiKeyAuthenticationProviderIntTestConfiguration {
    }
}
