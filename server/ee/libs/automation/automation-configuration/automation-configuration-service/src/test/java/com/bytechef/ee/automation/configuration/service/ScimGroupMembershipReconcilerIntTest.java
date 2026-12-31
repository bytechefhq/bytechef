/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.ee.automation.configuration.audit.WorkspaceUserAuditEvents;
import com.bytechef.ee.automation.configuration.config.WorkspacePermissionIntTestConfiguration;
import com.bytechef.ee.automation.configuration.domain.ScimGroupWorkspaceRole;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.listener.ScimGroupsChangedListener;
import com.bytechef.ee.automation.configuration.repository.ScimGroupWorkspaceRoleRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.platform.audit.aspect.AuditAspect;
import com.bytechef.ee.platform.audit.aspect.AuditCaptureAspect;
import com.bytechef.ee.platform.audit.aspect.AuditMapperResolver;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.ee.platform.audit.service.AuditEventServiceImpl;
import com.bytechef.ee.platform.user.event.ScimGroupsChangedEvent;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        WorkspacePermissionIntTestConfiguration.class, ScimGroupMembershipReconcilerIntTest.AuditConfiguration.class
    },
    properties = {
        "bytechef.edition=ee", "bytechef.audit.enabled=true", "spring.liquibase.contexts=mono"
    })
class ScimGroupMembershipReconcilerIntTest {

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @Autowired
    private ScimGroupMembershipReconciler scimGroupMembershipReconciler;

    @Autowired
    private ScimGroupWorkspaceRoleRepository scimGroupWorkspaceRoleRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private WorkspaceScopeCache workspaceScopeCache;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    private long identityProviderId;
    private long marketingGroupId;
    private long platformGroupId;
    private long userId;
    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        identityProviderId = insert(
            "INSERT INTO identity_provider (name, type, client_id, client_secret, issuer_uri) " +
                "VALUES ('Okta', 'OIDC', 'client', 'secret', 'https://idp.example.com')");
        marketingGroupId = insertScimGroup("Marketing");
        platformGroupId = insertScimGroup("Platform");
        userId = insertUser("anna");
        workspaceId = workspaceRepository.save(new Workspace("workspace-" + UUID.randomUUID()))
            .getId();

        persistenceAuditEventRepository.deleteAll();
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("DELETE FROM identity_provider");
        jdbcTemplate.update("DELETE FROM workspace_user WHERE workspace_id = ?", workspaceId);
        jdbcTemplate.update("DELETE FROM workspace WHERE id = ?", workspaceId);
        jdbcTemplate.update("DELETE FROM custom_role");
        jdbcTemplate.update("DELETE FROM \"user\" WHERE email LIKE '%@scim.example.com'");

        persistenceAuditEventRepository.deleteAll();
    }

    @Test
    void testMemberOfALinkedGroupGetsTheRole() {
        ScimGroupWorkspaceRole link = link(marketingGroupId, WorkspaceRole.EDITOR, 0);

        join(marketingGroupId, userId);

        assertThat(workspaceScopeCache.getWorkspaceScopes(userId, workspaceId)).isEmpty();

        scimGroupMembershipReconciler.reconcileIdentityProvider(identityProviderId);

        assertGroupRole(WorkspaceRole.EDITOR, link);
        assertThat(workspaceScopeCache.getWorkspaceScopes(userId, workspaceId)).isNotEmpty();
        assertThat(findAuditEvent(WorkspaceUserAuditEvents.WORKSPACE_USER_GROUP_ROLE_GRANTED).getData())
            .containsEntry("workspaceId", String.valueOf(workspaceId))
            .containsEntry("userId", String.valueOf(userId))
            .containsEntry("role", "EDITOR")
            .containsEntry("group", "Marketing")
            .containsEntry("groupLinkId", String.valueOf(link.getId()));
    }

    @Test
    void testMemberOfAGroupLinkedToACustomRoleGetsThatRole() {
        long customRoleId = insert(
            "INSERT INTO custom_role (name, created_date, created_by, last_modified_date, last_modified_by, version) " +
                "VALUES ('Reviewer', now(), 'test', now(), 'test', 0)");

        scimGroupWorkspaceRoleRepository.save(
            new ScimGroupWorkspaceRole(identityProviderId, marketingGroupId, workspaceId, null, customRoleId, 0));

        join(marketingGroupId, userId);

        scimGroupMembershipReconciler.reconcileWorkspace(workspaceId);

        WorkspaceUser workspaceUser = getOnlyWorkspaceUser();

        assertThat(workspaceUser.getCustomRoleId()).isEqualTo(customRoleId);
        assertThat(workspaceUser.getWorkspaceRole()).isNull();
    }

    @Test
    void testLeavingTheGroupRemovesTheRoleOfTheLastAdmin() {
        link(marketingGroupId, WorkspaceRole.ADMIN, 0);
        join(marketingGroupId, userId);

        scimGroupMembershipReconciler.reconcileWorkspace(workspaceId);

        assertThat(workspaceScopeCache.getWorkspaceScopes(userId, workspaceId)).isNotEmpty();

        leave(marketingGroupId, userId);

        scimGroupMembershipReconciler.reconcileWorkspace(workspaceId);

        assertThat(workspaceUserRepository.findAllByWorkspaceId(workspaceId)).isEmpty();
        assertThat(workspaceScopeCache.getWorkspaceScopes(userId, workspaceId)).isEmpty();
        assertThat(findAuditEvent(WorkspaceUserAuditEvents.WORKSPACE_USER_GROUP_ROLE_REMOVED).getData())
            .containsEntry("role", "ADMIN")
            .containsEntry("group", "Marketing");
    }

    @Test
    void testTheHighestLinkWinsAndTheNextOneAppliesAfterLeaving() {
        ScimGroupWorkspaceRole editorLink = link(marketingGroupId, WorkspaceRole.EDITOR, 1);
        ScimGroupWorkspaceRole viewerLink = link(platformGroupId, WorkspaceRole.VIEWER, 0);

        join(marketingGroupId, userId);
        join(platformGroupId, userId);

        scimGroupMembershipReconciler.reconcileWorkspace(workspaceId);

        Long workspaceUserId = getOnlyWorkspaceUser().getId();

        assertGroupRole(WorkspaceRole.VIEWER, viewerLink);

        leave(platformGroupId, userId);

        scimGroupMembershipReconciler.reconcileWorkspace(workspaceId);

        assertGroupRole(WorkspaceRole.EDITOR, editorLink);
        assertThat(getOnlyWorkspaceUser().getId()).isEqualTo(workspaceUserId);
        assertThat(findAuditEvent(WorkspaceUserAuditEvents.WORKSPACE_USER_GROUP_ROLE_UPDATED).getData())
            .containsEntry("role", "EDITOR")
            .containsEntry("group", "Marketing");
    }

    @Test
    void testChangingTheOrderOrTheRoleOfLinksMovesTheMember() {
        ScimGroupWorkspaceRole editorLink = link(marketingGroupId, WorkspaceRole.EDITOR, 0);
        ScimGroupWorkspaceRole viewerLink = link(platformGroupId, WorkspaceRole.VIEWER, 1);

        join(marketingGroupId, userId);
        join(platformGroupId, userId);

        scimGroupMembershipReconciler.reconcileWorkspace(workspaceId);

        editorLink.setPosition(2);

        scimGroupWorkspaceRoleRepository.save(editorLink);

        scimGroupMembershipReconciler.reconcileWorkspace(workspaceId);

        assertGroupRole(WorkspaceRole.VIEWER, viewerLink);

        viewerLink.assignRole(WorkspaceRole.ADMIN, null);

        scimGroupWorkspaceRoleRepository.save(viewerLink);

        scimGroupMembershipReconciler.reconcileWorkspace(workspaceId);

        assertGroupRole(WorkspaceRole.ADMIN, viewerLink);
    }

    @Test
    void testRolesGivenByHandStay() {
        long environmentUserId = insertUser("bruno");

        workspaceUserRepository.save(WorkspaceUser.forRole(userId, workspaceId, WorkspaceRole.VIEWER));
        workspaceUserRepository.save(
            WorkspaceUser.forRole(environmentUserId, workspaceId, WorkspaceRole.VIEWER, Environment.STAGING));

        link(marketingGroupId, WorkspaceRole.ADMIN, 0);
        join(marketingGroupId, userId);
        join(marketingGroupId, environmentUserId);

        scimGroupMembershipReconciler.reconcileWorkspace(workspaceId);

        leave(marketingGroupId, userId);

        scimGroupMembershipReconciler.reconcileWorkspace(workspaceId);

        assertThat(workspaceUserRepository.findAllByWorkspaceId(workspaceId)).hasSize(2)
            .allSatisfy(workspaceUser -> {
                assertThat(workspaceUser.isGroupManaged()).isFalse();
                assertThat(workspaceUser.getWorkspaceRole()).isEqualTo(WorkspaceRole.VIEWER.ordinal());
            });
    }

    @Test
    void testAScimChangeIsAppliedOnlyAfterItsCommit() {
        link(marketingGroupId, WorkspaceRole.EDITOR, 0);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            join(marketingGroupId, userId);

            applicationEventPublisher.publishEvent(new ScimGroupsChangedEvent(identityProviderId, false));

            assertThat(workspaceUserRepository.findAllByWorkspaceId(workspaceId)).isEmpty();
        });

        assertThat(workspaceUserRepository.findAllByWorkspaceId(workspaceId)).hasSize(1);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            leave(marketingGroupId, userId);

            applicationEventPublisher.publishEvent(new ScimGroupsChangedEvent(identityProviderId, false));

            transactionStatus.setRollbackOnly();
        });

        assertThat(workspaceUserRepository.findAllByWorkspaceId(workspaceId)).hasSize(1);
    }

    @Test
    void testDeletingTheIdentityProviderEndsTheAccess() {
        link(marketingGroupId, WorkspaceRole.EDITOR, 0);
        join(marketingGroupId, userId);

        scimGroupMembershipReconciler.reconcileWorkspace(workspaceId);

        assertThat(workspaceScopeCache.getWorkspaceScopes(userId, workspaceId)).isNotEmpty();

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            jdbcTemplate.update("DELETE FROM identity_provider WHERE id = ?", identityProviderId);

            applicationEventPublisher.publishEvent(new ScimGroupsChangedEvent(identityProviderId, true));
        });

        assertThat(workspaceUserRepository.findAllByWorkspaceId(workspaceId)).isEmpty();
        assertThat(workspaceScopeCache.getWorkspaceScopes(userId, workspaceId)).isEmpty();
    }

    @Test
    void testASecondRunWritesNothing() {
        link(marketingGroupId, WorkspaceRole.EDITOR, 0);
        join(marketingGroupId, userId);

        scimGroupMembershipReconciler.reconcileAll();

        int version = getOnlyWorkspaceUser().getVersion();

        persistenceAuditEventRepository.deleteAll();

        scimGroupMembershipReconciler.reconcileAll();

        assertThat(getOnlyWorkspaceUser().getVersion()).isEqualTo(version);
        assertThat(findAuditEvents()).isEmpty();
    }

    @Test
    void testRunsAtTheSameTimeLeaveOneMembership() {
        link(marketingGroupId, WorkspaceRole.EDITOR, 0);
        join(marketingGroupId, userId);

        List<CompletableFuture<Void>> completableFutures = Stream.generate(
            () -> CompletableFuture.runAsync(() -> scimGroupMembershipReconciler.reconcileWorkspace(workspaceId)))
            .limit(4)
            .toList();

        assertThat(completableFutures).allSatisfy(
            completableFuture -> assertThat(completableFuture).succeedsWithin(Duration.ofSeconds(30)));
        assertThat(workspaceUserRepository.findAllByWorkspaceId(workspaceId)).hasSize(1);
    }

    @Test
    void testChangesOfTwoGroupsAtTheSameTimeEndWithTheHighestLink() {
        link(marketingGroupId, WorkspaceRole.EDITOR, 1);

        ScimGroupWorkspaceRole platformLink = link(platformGroupId, WorkspaceRole.ADMIN, 0);

        List<CompletableFuture<Void>> completableFutures = Stream.of(marketingGroupId, platformGroupId)
            .map(scimGroupId -> CompletableFuture.runAsync(
                () -> transactionTemplate.executeWithoutResult(transactionStatus -> {
                    join(scimGroupId, userId);

                    applicationEventPublisher.publishEvent(new ScimGroupsChangedEvent(identityProviderId, false));
                })))
            .toList();

        assertThat(completableFutures).allSatisfy(
            completableFuture -> assertThat(completableFuture).succeedsWithin(Duration.ofSeconds(30)));
        assertGroupRole(WorkspaceRole.ADMIN, platformLink);
    }

    private void assertGroupRole(WorkspaceRole workspaceRole, ScimGroupWorkspaceRole link) {
        WorkspaceUser workspaceUser = getOnlyWorkspaceUser();

        assertThat(workspaceUser.getUserId()).isEqualTo(userId);
        assertThat(workspaceUser.getEnvironment()).isNull();
        assertThat(workspaceUser.getScimGroupWorkspaceRoleId()).isEqualTo(link.getId());
        assertThat(workspaceUser.getWorkspaceRole()).isEqualTo(workspaceRole.ordinal());
    }

    private PersistentAuditEvent findAuditEvent(String eventType) {
        List<PersistentAuditEvent> persistentAuditEvents = findAuditEvents().stream()
            .filter(persistentAuditEvent -> eventType.equals(persistentAuditEvent.getEventType()))
            .toList();

        assertThat(persistentAuditEvents).hasSize(1);

        return persistentAuditEvents.getFirst();
    }

    private List<PersistentAuditEvent> findAuditEvents() {
        return persistenceAuditEventRepository.findAllFiltered(AuditEventFilter.empty(), PageRequest.of(0, 100))
            .getContent();
    }

    private WorkspaceUser getOnlyWorkspaceUser() {
        List<WorkspaceUser> workspaceUsers = workspaceUserRepository.findAllByWorkspaceId(workspaceId);

        assertThat(workspaceUsers).hasSize(1);

        return workspaceUsers.getFirst();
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
            login + "-scim", login + "@scim.example.com");
    }

    private void join(long scimGroupId, long memberUserId) {
        jdbcTemplate.update("INSERT INTO scim_group_member VALUES (?, ?)", scimGroupId, memberUserId);
    }

    private void leave(long scimGroupId, long memberUserId) {
        jdbcTemplate.update(
            "DELETE FROM scim_group_member WHERE scim_group_id = ? AND user_id = ?", scimGroupId, memberUserId);
    }

    private ScimGroupWorkspaceRole link(long scimGroupId, WorkspaceRole workspaceRole, int position) {
        return scimGroupWorkspaceRoleRepository.save(
            new ScimGroupWorkspaceRole(
                identityProviderId, scimGroupId, workspaceId, workspaceRole, null, position));
    }

    @Configuration
    @Import({
        AuditAspect.class, AuditCaptureAspect.class, AuditEventServiceImpl.class, AuditMapperResolver.class,
        ScimGroupMembershipReconciler.class, ScimGroupMembershipWriter.class, ScimGroupsChangedListener.class
    })
    static class AuditConfiguration {
    }
}
