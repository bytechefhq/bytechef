/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.domain.WorkspaceApiKey;
import com.bytechef.automation.configuration.exception.WorkspaceApiKeyErrorType;
import com.bytechef.automation.configuration.facade.WorkspaceApiKeyFacade;
import com.bytechef.automation.configuration.facade.WorkspaceApiKeyFacadeImpl;
import com.bytechef.automation.configuration.repository.WorkspaceApiKeyRepository;
import com.bytechef.automation.configuration.security.ApiKeyOwnershipResolver;
import com.bytechef.automation.configuration.security.WorkspaceOwnershipResolver;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyServiceImpl;
import com.bytechef.ee.automation.configuration.config.WorkspacePermissionIntTestConfiguration;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.repository.CustomRoleRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.service.CustomRoleScopeResolver;
import com.bytechef.ee.automation.configuration.service.WorkspaceService;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserServiceImpl;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.facade.ApiKeyFacade;
import com.bytechef.platform.security.facade.ApiKeyFacadeImpl;
import com.bytechef.platform.security.repository.ApiKeyRepository;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.service.ApiKeyServiceImpl;
import com.bytechef.platform.security.service.OwnedApiKeyCreatorImpl;
import com.bytechef.platform.user.domain.Authority;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.facade.UserInvitationFacade;
import com.bytechef.platform.user.repository.UserRepository;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.AuthorityServiceImpl;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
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
        WorkspaceApiKeyFacadeIntTest.WorkspaceApiKeyFacadeIntTestConfiguration.class,
        WorkspacePermissionIntTestConfiguration.class
    },
    properties = {
        "bytechef.edition=ee", "spring.liquibase.contexts=mono,dev"
    })
class WorkspaceApiKeyFacadeIntTest {

    private static final long CUSTOM_ROLE_ID = 911L;

    @Autowired
    private ApiKeyFacade apiKeyFacade;

    @Autowired
    private ApiKeyRepository apiKeyRepository;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private AuthorityService authorityService;

    @MockitoBean
    private CustomRoleScopeResolver customRoleScopeResolver;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WorkspaceApiKeyFacade workspaceApiKeyFacade;

    @Autowired
    private WorkspaceApiKeyRepository workspaceApiKeyRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @MockitoBean
    private CustomRoleRepository customRoleRepository;

    @MockitoBean
    private UserInvitationFacade userInvitationFacade;

    @MockitoBean
    private WorkspaceService workspaceService;

    @Autowired
    private WorkspaceUserFacade workspaceUserFacade;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        Workspace workspace = workspaceRepository.save(new Workspace("API Key " + UUID.randomUUID()));

        workspaceId = workspace.getId();

        when(workspaceService.workspaceExists(workspaceId)).thenReturn(true);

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
    void testCreateRefusesATenantAdminWhoIsNotAMember() {
        User user = authenticate(AuthorityConstants.ADMIN);

        assertThatThrownBy(() -> workspaceApiKeyFacade.create(workspaceId, newApiKey()))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> {
                    assertThat(configurationException.getEntityClass()).isEqualTo(WorkspaceApiKey.class);
                    assertThat(configurationException.getErrorKey())
                        .isEqualTo(WorkspaceApiKeyErrorType.OWNER_NOT_WORKSPACE_MEMBER.getErrorKey());
                })
            .hasMessage(
                "You are not a member of this workspace. Add yourself to it first, then create the API key.");

        assertThat(getOwnedApiKeys(user)).isEmpty();
        assertThat(workspaceApiKeyRepository.findAllByWorkspaceId(workspaceId)).isEmpty();
    }

    @Test
    void testCreateRefusesATenantAdminWhoIsAMemberOfAnotherWorkspaceOnly() {
        User user = authenticate(AuthorityConstants.ADMIN);

        Workspace otherWorkspace = workspaceRepository.save(new Workspace("Other " + UUID.randomUUID()));

        workspaceUserRepository.save(
            WorkspaceUser.forRole(user.getId(), otherWorkspace.getId(), WorkspaceRole.ADMIN));

        assertThatThrownBy(() -> workspaceApiKeyFacade.create(workspaceId, newApiKey()))
            .isInstanceOf(ConfigurationException.class);

        assertThat(getOwnedApiKeys(user)).isEmpty();
    }

    @Test
    void testCreateAllowsATenantAdminWithABuiltInRole() {
        User user = authenticate(AuthorityConstants.ADMIN);

        workspaceUserRepository.save(WorkspaceUser.forRole(user.getId(), workspaceId, WorkspaceRole.VIEWER));

        assertCreates(user);
    }

    @Test
    void testCreateAllowsATenantAdminWithACustomRole() {
        when(customRoleScopeResolver.resolveScopes(CUSTOM_ROLE_ID)).thenReturn(Optional.of(Set.of()));

        User user = authenticate(AuthorityConstants.ADMIN);

        workspaceUserRepository.save(WorkspaceUser.forCustomRole(user.getId(), workspaceId, CUSTOM_ROLE_ID));

        assertCreates(user);
    }

    @Test
    void testCreateAllowsAMemberWithABuiltInRole() {
        User user = authenticate(AuthorityConstants.USER);

        workspaceUserRepository.save(WorkspaceUser.forRole(user.getId(), workspaceId, WorkspaceRole.EDITOR));

        assertCreates(user);
    }

    @Test
    void testCreateAllowsAMemberWhoseCustomRoleHoldsTheScope() {
        when(customRoleScopeResolver.resolveScopes(CUSTOM_ROLE_ID)).thenReturn(Optional.of(Set.of("API_KEY_CREATE")));

        User user = authenticate(AuthorityConstants.USER);

        workspaceUserRepository.save(WorkspaceUser.forCustomRole(user.getId(), workspaceId, CUSTOM_ROLE_ID));

        assertCreates(user);
    }

    @ParameterizedTest
    @CsvSource({
        "DEVELOPMENT, PRODUCTION, Development", "STAGING, DEVELOPMENT, Staging", "PRODUCTION, DEVELOPMENT, Production"
    })
    void testCreateRefusesATenantAdminWithoutARoleInTheEnvironmentOfTheKey(
        Environment apiKeyEnvironment, Environment roleEnvironment, String environmentLabel) {

        User user = authenticate(AuthorityConstants.ADMIN);

        workspaceUserRepository.save(
            WorkspaceUser.forRole(user.getId(), workspaceId, WorkspaceRole.ADMIN, roleEnvironment));

        ApiKey newApiKey = newApiKey();

        newApiKey.setEnvironment(apiKeyEnvironment);

        assertThatThrownBy(() -> workspaceApiKeyFacade.create(workspaceId, newApiKey))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> {
                    assertThat(configurationException.getEntityClass()).isEqualTo(WorkspaceApiKey.class);
                    assertThat(configurationException.getErrorKey())
                        .isEqualTo(WorkspaceApiKeyErrorType.OWNER_WITHOUT_ROLE_IN_ENVIRONMENT.getErrorKey());
                })
            .hasMessage(
                "You have no role in the " + environmentLabel +
                    " environment. Add one first, then create the API key.");

        assertThat(getOwnedApiKeys(user)).isEmpty();
        assertThat(workspaceApiKeyRepository.findAllByWorkspaceId(workspaceId)).isEmpty();
    }

    @Test
    void testCreateAllowsATenantAdminAfterAddingThemselvesToTheWorkspace() {
        User workspaceAdmin = userRepository.save(newUser(AuthorityConstants.USER));

        workspaceUserRepository.save(
            WorkspaceUser.forRole(workspaceAdmin.getId(), workspaceId, WorkspaceRole.ADMIN));

        User user = authenticate(AuthorityConstants.ADMIN);

        assertThatThrownBy(() -> workspaceApiKeyFacade.create(workspaceId, newApiKey()))
            .isInstanceOf(ConfigurationException.class);

        workspaceUserFacade.addWorkspaceUser(user.getId(), workspaceId, WorkspaceRole.EDITOR, null);

        assertThat(workspaceUserFacade.getWorkspaceWorkspaceUsers(workspaceId))
            .filteredOn(workspaceUser -> user.getId()
                .equals(workspaceUser.getUserId()))
            .singleElement()
            .satisfies(
                workspaceUser -> assertThat(workspaceUser.getWorkspaceRole())
                    .isEqualTo(WorkspaceRole.EDITOR.ordinal()));

        assertCreates(user);

        workspaceUserFacade.removeWorkspaceUser(user.getId(), workspaceId);

        assertThat(workspaceUserFacade.getWorkspaceWorkspaceUsers(workspaceId))
            .extracting(WorkspaceUser::getUserId)
            .containsExactly(workspaceAdmin.getId());
        assertThatThrownBy(() -> workspaceApiKeyFacade.create(workspaceId, newApiKey()))
            .isInstanceOf(ConfigurationException.class);
    }

    @Test
    void testCreateAllowsATenantAdminWithARoleInTheEnvironmentOfTheKeyOnly() {
        User user = authenticate(AuthorityConstants.ADMIN);

        workspaceUserRepository.save(
            WorkspaceUser.forRole(user.getId(), workspaceId, WorkspaceRole.VIEWER, Environment.DEVELOPMENT));

        assertCreates(user);
    }

    @Test
    void testCreateAllowsAMemberWithARoleInTheEnvironmentOfTheKeyOnly() {
        User user = authenticate(AuthorityConstants.USER);

        workspaceUserRepository.save(
            WorkspaceUser.forRole(user.getId(), workspaceId, WorkspaceRole.EDITOR, Environment.DEVELOPMENT));

        assertCreates(user);
    }

    @Test
    void testCreateDeniesAMemberWithARoleInAnotherEnvironmentOnly() {
        User user = authenticate(AuthorityConstants.USER);

        workspaceUserRepository.save(
            WorkspaceUser.forRole(user.getId(), workspaceId, WorkspaceRole.EDITOR, Environment.PRODUCTION));

        assertThatThrownBy(() -> workspaceApiKeyFacade.create(workspaceId, newApiKey()))
            .isInstanceOf(AccessDeniedException.class);

        assertThat(getOwnedApiKeys(user)).isEmpty();
    }

    @Test
    void testCreateDeniesAUserWhoIsNotAMemberAsBefore() {
        User user = authenticate(AuthorityConstants.USER);

        assertThatThrownBy(() -> workspaceApiKeyFacade.create(workspaceId, newApiKey()))
            .isInstanceOf(AccessDeniedException.class);

        assertThat(getOwnedApiKeys(user)).isEmpty();
    }

    @Test
    void testExistingKeyOfATenantAdminWhoIsNotAMemberStaysListedAndDeletable() {
        User user = authenticate(AuthorityConstants.ADMIN);

        ApiKey apiKey = newApiKey();

        apiKey.setType(PlatformType.AUTOMATION);
        apiKey.setUserId(user.getId());

        apiKey = apiKeyService.create(apiKey);

        workspaceApiKeyRepository.save(new WorkspaceApiKey(apiKey.getId(), workspaceId));

        assertThat(workspaceApiKeyFacade.getApiKeys(workspaceId, Environment.DEVELOPMENT.ordinal()))
            .extracting(ApiKey::getId)
            .containsExactly(apiKey.getId());

        workspaceApiKeyFacade.delete(apiKey.getId());

        assertThat(getOwnedApiKeys(user)).isEmpty();
    }

    @Test
    void testAdminAndEmbeddedKeysOfATenantAdminWithoutAWorkspaceAreStillCreated() {
        User user = authenticate(AuthorityConstants.ADMIN);

        apiKeyFacade.create(newApiKey(), null);
        apiKeyFacade.create(newApiKey(), PlatformType.EMBEDDED);

        assertThat(getOwnedApiKeys(user))
            .extracting(ApiKey::getType)
            .containsExactlyInAnyOrder(null, PlatformType.EMBEDDED);
    }

    private void assertCreates(User user) {
        String secretKey = workspaceApiKeyFacade.create(workspaceId, newApiKey());

        assertThat(apiKeyRepository.findBySecretKey(secretKey))
            .hasValueSatisfying(apiKey -> {
                assertThat(apiKey.getUserId()).isEqualTo(user.getId());
                assertThat(workspaceApiKeyRepository.findByApiKeyId(apiKey.getId())).isPresent();
            });
    }

    private User authenticate(String authorityName) {
        User user = userRepository.save(newUser(authorityName));

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated(
                user.getLogin(), null, List.of(new SimpleGrantedAuthority(authorityName))));

        SecurityContextHolder.setContext(securityContext);

        return user;
    }

    private List<ApiKey> getOwnedApiKeys(User user) {
        return apiKeyRepository.findAll()
            .stream()
            .filter(apiKey -> user.getId()
                .equals(apiKey.getUserId()))
            .toList();
    }

    private static ApiKey newApiKey() {
        ApiKey apiKey = new ApiKey();

        apiKey.setEnvironment(Environment.DEVELOPMENT);
        apiKey.setName("workspace key");

        return apiKey;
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
        ApiKeyFacadeImpl.class, ApiKeyOwnershipResolver.class, ApiKeyServiceImpl.class, AuthorityServiceImpl.class,
        OwnedApiKeyCreatorImpl.class, WorkspaceApiKeyFacadeImpl.class, WorkspaceApiKeyServiceImpl.class,
        WorkspaceOwnershipResolver.class, WorkspaceUserFacadeImpl.class, WorkspaceUserServiceImpl.class
    })
    static class WorkspaceApiKeyFacadeIntTestConfiguration {
    }
}
