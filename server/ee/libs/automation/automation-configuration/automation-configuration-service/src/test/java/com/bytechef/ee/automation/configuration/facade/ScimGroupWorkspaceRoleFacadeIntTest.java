/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.ee.automation.configuration.audit.ScimGroupWorkspaceRoleAuditEvents;
import com.bytechef.ee.automation.configuration.audit.ScimGroupWorkspaceRoleAuditMapper;
import com.bytechef.ee.automation.configuration.config.WorkspacePermissionIntTestConfiguration;
import com.bytechef.ee.automation.configuration.domain.ScimGroupWorkspaceRole;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.dto.ScimGroupWorkspaceRoleInputDTO;
import com.bytechef.ee.automation.configuration.exception.ScimGroupWorkspaceRoleErrorType;
import com.bytechef.ee.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.security.scope.WorkspacePermissionScopeProvider;
import com.bytechef.ee.automation.configuration.service.ScimGroupWorkspaceRoleServiceImpl;
import com.bytechef.ee.automation.configuration.service.WorkspaceScopeCache;
import com.bytechef.ee.platform.audit.aspect.AuditAspect;
import com.bytechef.ee.platform.audit.aspect.AuditCaptureAspect;
import com.bytechef.ee.platform.audit.aspect.AuditMapperResolver;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.ee.platform.audit.service.AuditEventServiceImpl;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.security.constant.AuthorityConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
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
        WorkspacePermissionIntTestConfiguration.class, ScimGroupWorkspaceRoleFacadeIntTest.FacadeConfiguration.class
    },
    properties = {
        "bytechef.edition=ee", "bytechef.audit.enabled=true", "spring.liquibase.contexts=mono"
    })
class ScimGroupWorkspaceRoleFacadeIntTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @Autowired
    private ScimGroupWorkspaceRoleFacade scimGroupWorkspaceRoleFacade;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private WorkspaceScopeCache workspaceScopeCache;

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

        authenticate("tenantadmin" + loginSuffix, AuthorityConstants.ADMIN);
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
    void testSavedLinksGiveTheirRolesInTheOrderOfTheList() {
        long salesGroupId = insertScimGroup("Sales");

        join(scimGroupId, userId);
        join(salesGroupId, userId);

        List<ScimGroupWorkspaceRole> links = scimGroupWorkspaceRoleFacade.saveLinks(
            identityProviderId,
            List.of(toInput(scimGroupId, WorkspaceRole.VIEWER), toInput(salesGroupId, WorkspaceRole.EDITOR)));

        assertThat(getRole()).isEqualTo(WorkspaceRole.VIEWER.ordinal());

        List<ScimGroupWorkspaceRole> reorderedLinks = scimGroupWorkspaceRoleFacade.saveLinks(
            identityProviderId,
            List.of(toInput(salesGroupId, WorkspaceRole.EDITOR), toInput(scimGroupId, WorkspaceRole.VIEWER)));

        assertThat(getRole()).isEqualTo(WorkspaceRole.EDITOR.ordinal());
        assertThat(reorderedLinks).containsExactly(links.get(1), links.get(0));
        assertThat(scimGroupWorkspaceRoleFacade.getLinks(identityProviderId)).containsExactlyElementsOf(reorderedLinks);
    }

    @Test
    void testChangingTheRoleOfALinkKeepsTheMembership() {
        join(scimGroupId, userId);

        scimGroupWorkspaceRoleFacade.saveLinks(
            identityProviderId, List.of(toInput(scimGroupId, WorkspaceRole.VIEWER)));

        Long workspaceUserId = getWorkspaceUsers().getFirst()
            .getId();

        scimGroupWorkspaceRoleFacade.saveLinks(
            identityProviderId, List.of(toInput(scimGroupId, WorkspaceRole.ADMIN)));

        assertThat(getWorkspaceUsers()).singleElement()
            .satisfies(workspaceUser -> {
                assertThat(workspaceUser.getId()).isEqualTo(workspaceUserId);
                assertThat(workspaceUser.getWorkspaceRole()).isEqualTo(WorkspaceRole.ADMIN.ordinal());
            });
    }

    @Test
    void testRemovingEveryLinkEndsTheAccessAtOnce() {
        join(scimGroupId, userId);

        scimGroupWorkspaceRoleFacade.saveLinks(
            identityProviderId, List.of(toInput(scimGroupId, WorkspaceRole.EDITOR)));

        assertThat(workspaceScopeCache.getWorkspaceScopes(userId, workspaceId)).isNotEmpty();

        scimGroupWorkspaceRoleFacade.saveLinks(identityProviderId, List.of());

        assertThat(getWorkspaceUsers()).isEmpty();
        assertThat(workspaceScopeCache.getWorkspaceScopes(userId, workspaceId)).isEmpty();
        assertThat(workspaceUserRepository.findAllByUserIdAndWorkspaceId(adminUserId, workspaceId)).hasSize(1);
    }

    @Test
    void testInvalidLinksAreRefusedAndChangeNothing() {
        ScimGroupWorkspaceRoleInputDTO link = toInput(scimGroupId, WorkspaceRole.EDITOR);

        scimGroupWorkspaceRoleFacade.saveLinks(identityProviderId, List.of(link));

        long otherIdentityProviderId = insert(
            "INSERT INTO identity_provider (name, type, client_id, client_secret, issuer_uri) " +
                "VALUES ('Entra', 'OIDC', 'client', 'secret', 'https://entra.example.com')");

        assertRefused(
            () -> scimGroupWorkspaceRoleFacade.saveLinks(otherIdentityProviderId, List.of(link)),
            ScimGroupWorkspaceRoleErrorType.GROUP_NOT_FOUND);
        assertRefused(
            () -> scimGroupWorkspaceRoleFacade.saveLinks(
                identityProviderId, List.of(link, toInput(scimGroupId, WorkspaceRole.VIEWER))),
            ScimGroupWorkspaceRoleErrorType.DUPLICATE_LINK);
        assertRefused(
            () -> scimGroupWorkspaceRoleFacade.saveLinks(
                identityProviderId, List.of(toInput(scimGroupId, null))),
            ScimGroupWorkspaceRoleErrorType.ROLE_SELECTION_INVALID);
        assertRefused(
            () -> scimGroupWorkspaceRoleFacade.saveLinks(
                identityProviderId,
                List.of(new ScimGroupWorkspaceRoleInputDTO(scimGroupId, workspaceId, null, Long.MAX_VALUE))),
            ScimGroupWorkspaceRoleErrorType.CUSTOM_ROLE_NOT_FOUND);
        assertRefused(
            () -> scimGroupWorkspaceRoleFacade.saveLinks(
                identityProviderId,
                List.of(
                    new ScimGroupWorkspaceRoleInputDTO(scimGroupId, Long.MAX_VALUE, WorkspaceRole.EDITOR, null))),
            ScimGroupWorkspaceRoleErrorType.WORKSPACE_NOT_FOUND);

        assertThat(scimGroupWorkspaceRoleFacade.getLinks(identityProviderId)).singleElement()
            .satisfies(savedLink -> assertThat(savedLink.getWorkspaceRole()).isEqualTo(WorkspaceRole.EDITOR));
    }

    @Test
    void testAnAdminOfTheWorkspaceAloneIsDenied() {
        authenticate("workspaceadmin" + loginSuffix, AuthorityConstants.USER);

        assertThatThrownBy(() -> scimGroupWorkspaceRoleFacade.getLinks(identityProviderId))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> scimGroupWorkspaceRoleFacade.saveLinks(identityProviderId, List.of()))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testAChangeOfTheLinksIsAudited() {
        scimGroupWorkspaceRoleFacade.saveLinks(
            identityProviderId, List.of(toInput(scimGroupId, WorkspaceRole.EDITOR)));

        persistenceAuditEventRepository.deleteAll();

        scimGroupWorkspaceRoleFacade.saveLinks(
            identityProviderId, List.of(toInput(scimGroupId, WorkspaceRole.VIEWER)));

        assertThat(findAuditEvents(ScimGroupWorkspaceRoleAuditEvents.SCIM_GROUP_WORKSPACE_ROLES_UPDATED))
            .singleElement()
            .satisfies(persistentAuditEvent -> assertThat(persistentAuditEvent.getData())
                .containsEntry("identityProviderId", String.valueOf(identityProviderId))
                .containsEntry("links", scimGroupId + ":" + workspaceId + ":VIEWER")
                .containsEntry("linkCount", "1")
                .containsEntry("previousLinks", scimGroupId + ":" + workspaceId + ":EDITOR")
                .containsEntry("previousLinkCount", "1"));
    }

    private static void assertRefused(ThrowingCallable throwingCallable, ScimGroupWorkspaceRoleErrorType errorType) {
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

    private Integer getRole() {
        return getWorkspaceUsers().getFirst()
            .getWorkspaceRole();
    }

    private ScimGroupWorkspaceRoleInputDTO toInput(long linkedScimGroupId, WorkspaceRole workspaceRole) {
        return new ScimGroupWorkspaceRoleInputDTO(linkedScimGroupId, workspaceId, workspaceRole, null);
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
        ScimGroupWorkspaceRoleAuditMapper.class, ScimGroupWorkspaceRoleFacadeImpl.class,
        ScimGroupWorkspaceRoleServiceImpl.class, WorkspacePermissionScopeProvider.class
    })
    static class FacadeConfiguration {

    }
}
