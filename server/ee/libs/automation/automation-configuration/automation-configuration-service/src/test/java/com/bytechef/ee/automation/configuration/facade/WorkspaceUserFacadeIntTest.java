/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.ee.automation.configuration.audit.WorkspaceUserAuditEvents;
import com.bytechef.ee.automation.configuration.config.WorkspacePermissionIntTestConfiguration;
import com.bytechef.ee.automation.configuration.domain.ScimGroupWorkspaceRole;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.dto.WorkspaceScimGroupsDTO;
import com.bytechef.ee.automation.configuration.exception.WorkspaceUserErrorType;
import com.bytechef.ee.automation.configuration.repository.ScimGroupWorkspaceRoleRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.security.scope.WorkspacePermissionScopeProvider;
import com.bytechef.ee.automation.configuration.service.CustomRoleScopeResolver;
import com.bytechef.ee.automation.configuration.service.WorkspaceServiceImpl;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserServiceImpl;
import com.bytechef.ee.platform.audit.aspect.AuditAspect;
import com.bytechef.ee.platform.audit.aspect.AuditCaptureAspect;
import com.bytechef.ee.platform.audit.aspect.AuditMapperResolver;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.ee.platform.audit.service.AuditEventServiceImpl;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.facade.UserInvitationFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        WorkspacePermissionIntTestConfiguration.class, WorkspaceUserFacadeIntTest.FacadeConfiguration.class
    },
    properties = {
        "bytechef.edition=ee", "bytechef.audit.enabled=true", "spring.liquibase.contexts=mono"
    })
class WorkspaceUserFacadeIntTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @Autowired
    private ScimGroupWorkspaceRoleRepository scimGroupWorkspaceRoleRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private WorkspaceUserFacade workspaceUserFacade;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    private long adminUserId;
    private long identityProviderId;
    private String loginSuffix;
    private long scimGroupId;
    private long userId;
    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        loginSuffix = "-" + System.nanoTime();
        identityProviderId = insert(
            "INSERT INTO identity_provider (name, type, client_id, client_secret, issuer_uri) " +
                "VALUES ('Okta', 'OIDC', 'client', 'secret', 'https://idp.example.com')");
        scimGroupId = insertScimGroup("Marketing");
        adminUserId = insertUser("workspaceadmin");
        userId = insertUser("anna");
        workspaceId = workspaceRepository.save(new Workspace("workspace-" + UUID.randomUUID()))
            .getId();

        workspaceUserRepository.save(WorkspaceUser.forRole(adminUserId, workspaceId, WorkspaceRole.ADMIN));
        persistenceAuditEventRepository.deleteAll();

        authenticate("workspaceadmin" + loginSuffix, AuthorityConstants.USER);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        jdbcTemplate.update("DELETE FROM identity_provider");
        jdbcTemplate.update("DELETE FROM workspace_user WHERE workspace_id = ?", workspaceId);
        jdbcTemplate.update("DELETE FROM workspace WHERE id = ?", workspaceId);
        jdbcTemplate.update("DELETE FROM \"user\" WHERE email LIKE '%@scim.example.com'");

        persistenceAuditEventRepository.deleteAll();
    }

    @Test
    void testARoleGivenByAGroupIsLocked() {
        saveGroupRole(WorkspaceRole.EDITOR);

        assertRefused(
            () -> workspaceUserFacade.updateWorkspaceUserRole(userId, workspaceId, WorkspaceRole.VIEWER),
            WorkspaceUserErrorType.GROUP_MANAGED);
        assertRefused(
            () -> workspaceUserFacade.setEnvironmentRole(
                userId, workspaceId, Environment.STAGING, WorkspaceRole.VIEWER, null),
            WorkspaceUserErrorType.GROUP_MANAGED);
        assertRefused(
            () -> workspaceUserFacade.removeEnvironmentRole(userId, workspaceId, Environment.STAGING),
            WorkspaceUserErrorType.GROUP_MANAGED);
        assertRefused(
            () -> workspaceUserFacade.removeWorkspaceUser(userId, workspaceId), WorkspaceUserErrorType.GROUP_MANAGED);

        long customRoleId = insertCustomRole();

        try {
            assertRefused(
                () -> workspaceUserFacade.assignCustomRole(userId, workspaceId, customRoleId),
                WorkspaceUserErrorType.GROUP_MANAGED);
        } finally {
            jdbcTemplate.update("DELETE FROM custom_role WHERE id = ?", customRoleId);
        }

        assertThat(getWorkspaceUsers()).singleElement()
            .satisfies(workspaceUser -> {
                assertThat(workspaceUser.isGroupManaged()).isTrue();
                assertThat(workspaceUser.getWorkspaceRole()).isEqualTo(WorkspaceRole.EDITOR.ordinal());
            });
    }

    @Test
    void testTurningManagedByGroupOnReplacesEveryRoleGivenByHand() {
        workspaceUserRepository.save(
            WorkspaceUser.forRole(userId, workspaceId, WorkspaceRole.VIEWER, Environment.STAGING));
        workspaceUserRepository.save(
            WorkspaceUser.forRole(userId, workspaceId, WorkspaceRole.ADMIN, Environment.DEVELOPMENT));

        ScimGroupWorkspaceRole link = saveLink(WorkspaceRole.EDITOR);

        workspaceUserFacade.setManagedByGroup(workspaceId, List.of(userId), true);

        assertThat(getWorkspaceUsers()).singleElement()
            .satisfies(workspaceUser -> {
                assertThat(workspaceUser.getEnvironment()).isNull();
                assertThat(workspaceUser.getScimGroupWorkspaceRoleId()).isEqualTo(link.getId());
                assertThat(workspaceUser.getWorkspaceRole()).isEqualTo(WorkspaceRole.EDITOR.ordinal());
            });
        assertThat(findAuditEvents(WorkspaceUserAuditEvents.WORKSPACE_USER_GROUP_MANAGEMENT_UPDATED)).singleElement()
            .satisfies(persistentAuditEvent -> assertThat(persistentAuditEvent.getData())
                .containsEntry("userId", String.valueOf(userId))
                .containsEntry("managedByGroup", "true")
                .containsEntry("role", "EDITOR")
                .containsEntry("groupLinkId", String.valueOf(link.getId()))
                .hasEntrySatisfying(
                    "previousRole", previousRole -> assertThat(previousRole).contains("STAGING:VIEWER")));
    }

    @Test
    void testTurningManagedByGroupOffKeepsTheRole() {
        saveGroupRole(WorkspaceRole.EDITOR);

        workspaceUserFacade.setManagedByGroup(workspaceId, List.of(userId), false);

        assertThat(getWorkspaceUsers()).singleElement()
            .satisfies(workspaceUser -> {
                assertThat(workspaceUser.isGroupManaged()).isFalse();
                assertThat(workspaceUser.getWorkspaceRole()).isEqualTo(WorkspaceRole.EDITOR.ordinal());
            });

        workspaceUserFacade.updateWorkspaceUserRole(userId, workspaceId, WorkspaceRole.VIEWER);

        assertThat(getWorkspaceUsers()).singleElement()
            .extracting(WorkspaceUser::getWorkspaceRole)
            .isEqualTo(WorkspaceRole.VIEWER.ordinal());
    }

    @Test
    void testTurningManagedByGroupOnChangesNobodyWhenOneMemberHasNoGroup() {
        long otherUserId = insertUser("bruno");

        workspaceUserRepository.save(WorkspaceUser.forRole(userId, workspaceId, WorkspaceRole.VIEWER));
        workspaceUserRepository.save(WorkspaceUser.forRole(otherUserId, workspaceId, WorkspaceRole.VIEWER));

        saveLink(WorkspaceRole.EDITOR);

        assertRefused(
            () -> workspaceUserFacade.setManagedByGroup(workspaceId, List.of(userId, otherUserId), true),
            WorkspaceUserErrorType.NO_MATCHING_GROUP);

        assertThat(getWorkspaceUsers()).singleElement()
            .extracting(WorkspaceUser::getWorkspaceRole)
            .isEqualTo(WorkspaceRole.VIEWER.ordinal());
    }

    @Test
    void testManagedByGroupIsRefusedForSomeoneWhoIsNotAMember() {
        saveLink(WorkspaceRole.EDITOR);

        assertRefused(
            () -> workspaceUserFacade.setManagedByGroup(workspaceId, List.of(userId), true),
            WorkspaceUserErrorType.NOT_MEMBER);
    }

    @Test
    void testManagedByGroupCannotDemoteTheLastAdminOrTheCaller() {
        scimGroupWorkspaceRoleRepository.save(
            new ScimGroupWorkspaceRole(
                identityProviderId, scimGroupId, workspaceId, WorkspaceRole.VIEWER, null, 0));

        join(scimGroupId, adminUserId);

        assertRefused(
            () -> workspaceUserFacade.setManagedByGroup(workspaceId, List.of(adminUserId), true),
            WorkspaceUserErrorType.SELF_DEMOTION_FORBIDDEN);

        authenticate("tenantadmin", AuthorityConstants.ADMIN);

        assertRefused(
            () -> workspaceUserFacade.setManagedByGroup(workspaceId, List.of(adminUserId), true),
            WorkspaceUserErrorType.LAST_ADMIN_PROTECTED);
    }

    @Test
    void testManagedByGroupCannotGrantMoreThanTheCallerHolds() {
        long managerUserId = insertUser("manager");
        long customRoleId = insertCustomRole();

        try {
            workspaceUserRepository.save(WorkspaceUser.forCustomRole(managerUserId, workspaceId, customRoleId));
            workspaceUserRepository.save(WorkspaceUser.forRole(userId, workspaceId, WorkspaceRole.VIEWER));

            saveLink(WorkspaceRole.ADMIN);
            authenticate("manager" + loginSuffix, AuthorityConstants.USER);

            assertThatThrownBy(() -> workspaceUserFacade.setManagedByGroup(workspaceId, List.of(userId), true))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("scopes you do not hold");
        } finally {
            workspaceUserRepository.deleteAll(workspaceUserRepository.findAllByWorkspaceId(workspaceId));
            jdbcTemplate.update("DELETE FROM custom_role WHERE id = ?", customRoleId);
        }
    }

    @Test
    void testManagedByGroupNeedsMemberManagement() {
        workspaceUserRepository.save(WorkspaceUser.forRole(userId, workspaceId, WorkspaceRole.VIEWER));

        saveLink(WorkspaceRole.VIEWER);
        authenticate("anna" + loginSuffix, AuthorityConstants.USER);

        assertThatThrownBy(() -> workspaceUserFacade.setManagedByGroup(workspaceId, List.of(userId), true))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> workspaceUserFacade.setManagedByGroup(workspaceId, List.of(userId), false))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testRemovingAHandGivenRoleGivesTheRoleOfTheGroupAtOnce() {
        workspaceUserRepository.save(WorkspaceUser.forRole(userId, workspaceId, WorkspaceRole.VIEWER));

        ScimGroupWorkspaceRole link = saveLink(WorkspaceRole.EDITOR);

        workspaceUserFacade.removeWorkspaceUser(userId, workspaceId);

        assertThat(getWorkspaceUsers()).singleElement()
            .satisfies(workspaceUser -> {
                assertThat(workspaceUser.getScimGroupWorkspaceRoleId()).isEqualTo(link.getId());
                assertThat(workspaceUser.getWorkspaceRole()).isEqualTo(WorkspaceRole.EDITOR.ordinal());
            });
    }

    @Test
    void testAMemberCannotDetachTheirOwnRoleFromTheGroup() {
        saveGroupRole(WorkspaceRole.ADMIN);
        authenticate("anna" + loginSuffix, AuthorityConstants.USER);

        assertRefused(
            () -> workspaceUserFacade.setManagedByGroup(workspaceId, List.of(userId), false),
            WorkspaceUserErrorType.SELF_GROUP_RELEASE_FORBIDDEN);

        assertThat(getWorkspaceUsers()).singleElement()
            .satisfies(workspaceUser -> assertThat(workspaceUser.isGroupManaged()).isTrue());

        authenticate("workspaceadmin" + loginSuffix, AuthorityConstants.USER);

        workspaceUserFacade.setManagedByGroup(workspaceId, List.of(userId), false);

        assertThat(getWorkspaceUsers()).singleElement()
            .satisfies(workspaceUser -> assertThat(workspaceUser.isGroupManaged()).isFalse());
    }

    @Test
    void testRemovingAMemberCannotGrantMoreThanTheCallerHolds() {
        long managerUserId = insertUser("manager");
        long customRoleId = insertCustomRole();

        try {
            workspaceUserRepository.save(WorkspaceUser.forCustomRole(managerUserId, workspaceId, customRoleId));
            workspaceUserRepository.save(WorkspaceUser.forRole(userId, workspaceId, WorkspaceRole.VIEWER));

            saveLink(WorkspaceRole.ADMIN);
            join(scimGroupId, managerUserId);
            authenticate("manager" + loginSuffix, AuthorityConstants.USER);

            for (long removedUserId : List.of(userId, managerUserId)) {
                assertThatThrownBy(() -> workspaceUserFacade.removeWorkspaceUser(removedUserId, workspaceId))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("scopes you do not hold");
            }

            assertThat(getWorkspaceUsers()).singleElement()
                .extracting(WorkspaceUser::getWorkspaceRole)
                .isEqualTo(WorkspaceRole.VIEWER.ordinal());
        } finally {
            workspaceUserRepository.deleteAll(workspaceUserRepository.findAllByWorkspaceId(workspaceId));
            jdbcTemplate.update("DELETE FROM custom_role WHERE id = ?", customRoleId);
        }
    }

    @Test
    void testAnUnchangedManagedByGroupIsNotRecorded() {
        saveGroupRole(WorkspaceRole.EDITOR);

        workspaceUserFacade.setManagedByGroup(workspaceId, List.of(userId), true);

        assertThat(findAuditEvents(WorkspaceUserAuditEvents.WORKSPACE_USER_GROUP_MANAGEMENT_UPDATED)).isEmpty();
    }

    @Test
    void testWorkspaceScimGroupsNameTheGroupsAndTheirMembers() {
        ScimGroupWorkspaceRole link = saveLink(WorkspaceRole.EDITOR);

        authenticate("tenantadmin", AuthorityConstants.ADMIN);

        WorkspaceScimGroupsDTO workspaceScimGroups = workspaceUserFacade.getWorkspaceScimGroups(workspaceId);

        assertThat(workspaceScimGroups.scimGroupNames()).containsOnly(
            Map.entry(link.getId(), "Marketing"));
        assertThat(workspaceScimGroups.memberUserIds()).containsOnly(userId);
    }

    private static void assertRefused(ThrowingCallable throwingCallable, WorkspaceUserErrorType errorType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOf(ConfigurationException.class)
            .extracting(thrown -> ((ConfigurationException) thrown).getErrorKey())
            .isEqualTo(errorType.getErrorKey());
    }

    private static void authenticate(String login, String authority) {
        SecurityContextHolder.setContext(
            new SecurityContextImpl(
                new UsernamePasswordAuthenticationToken(
                    login, "n/a", List.of(new SimpleGrantedAuthority(authority)))));
    }

    private List<PersistentAuditEvent> findAuditEvents(String eventType) {
        return persistenceAuditEventRepository.findAllFiltered(AuditEventFilter.empty(), PageRequest.of(0, 100))
            .getContent()
            .stream()
            .filter(persistentAuditEvent -> eventType.equals(persistentAuditEvent.getEventType()))
            .toList();
    }

    private List<WorkspaceUser> getWorkspaceUsers() {
        return workspaceUserRepository.findAllByUserIdAndWorkspaceId(userId, workspaceId);
    }

    private long insertCustomRole() {
        return insert(
            "INSERT INTO custom_role (name, created_date, created_by, last_modified_date, last_modified_by, version) " +
                "VALUES ('Reviewer', now(), 'test', now(), 'test', 0)");
    }

    private void saveGroupRole(WorkspaceRole workspaceRole) {
        workspaceUserRepository.save(WorkspaceUser.forScimGroup(userId, saveLink(workspaceRole)));
    }

    private ScimGroupWorkspaceRole saveLink(WorkspaceRole workspaceRole) {
        join(scimGroupId, userId);

        return scimGroupWorkspaceRoleRepository.save(
            new ScimGroupWorkspaceRole(identityProviderId, scimGroupId, workspaceId, workspaceRole, null, 0));
    }

    @SuppressFBWarnings(
        value = "SQL_INJECTION_SPRING_JDBC", justification = "The statements are constants of this test")
    private long insert(String sql, Object... arguments) {
        return Objects.requireNonNull(jdbcTemplate.queryForObject(sql + " RETURNING id", Long.class, arguments));
    }

    private long insertScimGroup(String displayName) {
        return insert(
            "INSERT INTO scim_group (identity_provider_id, display_name, display_name_key, created_date, created_by, " +
                "last_modified_date, last_modified_by, version) VALUES (?, ?, ?, now(), 'test', now(), 'test', 0)",
            identityProviderId, displayName, displayName.toLowerCase(Locale.ROOT));
    }

    private long insertUser(String login) {
        return insert(
            "INSERT INTO \"user\" (uuid, login, email, password_hash, activated, created_date, created_by, " +
                "last_modified_date, last_modified_by, version) " +
                "VALUES (gen_random_uuid(), ?, ?, 'x', true, now(), 'test', now(), 'test', 0)",
            login + loginSuffix, login + loginSuffix + "@scim.example.com");
    }

    private void join(long scimGroupId, long memberUserId) {
        jdbcTemplate.update("INSERT INTO scim_group_member VALUES (?, ?)", scimGroupId, memberUserId);
    }

    @Configuration
    @ComponentScan(
        basePackages = "com.bytechef.ee.automation.configuration.service", useDefaultFilters = false,
        includeFilters = @ComponentScan.Filter(type = FilterType.REGEX, pattern = ".*ScimGroupMembership.*"))
    @Import({
        AuditAspect.class, AuditCaptureAspect.class, AuditEventServiceImpl.class, AuditMapperResolver.class,
        WorkspacePermissionScopeProvider.class, WorkspaceServiceImpl.class, WorkspaceUserFacadeImpl.class,
        WorkspaceUserServiceImpl.class
    })
    static class FacadeConfiguration {

        @Bean
        @Primary
        CustomRoleScopeResolver memberManagerScopeResolver() {
            return customRoleId -> Optional.of(Set.of("WORKSPACE_MEMBER_MANAGE"));
        }

        @Bean
        UserInvitationFacade userInvitationFacade() {
            return mock(UserInvitationFacade.class);
        }
    }
}
