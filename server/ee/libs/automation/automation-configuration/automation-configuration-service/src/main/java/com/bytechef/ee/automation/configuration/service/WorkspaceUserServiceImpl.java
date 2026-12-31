/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.configuration.audit.WorkspaceUserAuditEvents;
import com.bytechef.ee.automation.configuration.audit.WorkspaceUserAuditMapper;
import com.bytechef.ee.automation.configuration.domain.CustomRole;
import com.bytechef.ee.automation.configuration.domain.ScimGroupWorkspaceRole;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.dto.WorkspaceScimGroupsDTO;
import com.bytechef.ee.automation.configuration.exception.WorkspaceErrorType;
import com.bytechef.ee.automation.configuration.exception.WorkspaceUserErrorType;
import com.bytechef.ee.automation.configuration.repository.CustomRoleRepository;
import com.bytechef.ee.automation.configuration.repository.ScimGroupWorkspaceRoleMember;
import com.bytechef.ee.automation.configuration.repository.ScimGroupWorkspaceRoleName;
import com.bytechef.ee.automation.configuration.repository.ScimGroupWorkspaceRoleRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.security.scope.WorkspacePermissionScope;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.facade.UserInvitationFacade;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
@SuppressFBWarnings({
    "EI2", "NM"
})
public class WorkspaceUserServiceImpl implements WorkspaceUserService {

    private final CustomRoleRepository customRoleRepository;
    private final PermissionScopeRegistry permissionScopeRegistry;
    private final PermissionService permissionService;
    private final ScimGroupWorkspaceRoleRepository scimGroupWorkspaceRoleRepository;
    private final UserInvitationFacade userInvitationFacade;
    private final WorkspaceService workspaceService;
    private final UserService userService;
    private final WorkspaceUserRepository workspaceUserRepository;

    @SuppressFBWarnings("EI")
    public WorkspaceUserServiceImpl(
        CustomRoleRepository customRoleRepository, PermissionScopeRegistry permissionScopeRegistry,
        PermissionService permissionService, ScimGroupWorkspaceRoleRepository scimGroupWorkspaceRoleRepository,
        UserInvitationFacade userInvitationFacade, UserService userService, WorkspaceService workspaceService,
        WorkspaceUserRepository workspaceUserRepository) {

        this.customRoleRepository = customRoleRepository;
        this.permissionScopeRegistry = permissionScopeRegistry;
        this.permissionService = permissionService;
        this.scimGroupWorkspaceRoleRepository = scimGroupWorkspaceRoleRepository;
        this.userInvitationFacade = userInvitationFacade;
        this.userService = userService;
        this.workspaceService = workspaceService;
        this.workspaceUserRepository = workspaceUserRepository;
    }

    @Override
    @Audited(event = WorkspaceUserAuditEvents.WORKSPACE_USER_ADDED, mapper = WorkspaceUserAuditMapper.class)
    public WorkspaceUser inviteWorkspaceUser(long workspaceId, String email, WorkspaceRole workspaceRole) {
        return inviteWorkspaceUser(workspaceId, email, workspaceRole, null);
    }

    @Override
    public WorkspaceUser inviteWorkspaceUser(
        long workspaceId, String email, WorkspaceRole workspaceRole, Long customRoleId) {

        validateWorkspaceExists(workspaceId);
        validateRoleSelection(workspaceRole, customRoleId);
        validateGrantWithinCallerScopes(workspaceId, List.of(Environment.values()), workspaceRole, customRoleId);

        Optional<User> existingUser = userService.fetchUserByEmail(email);

        User user = existingUser.orElseGet(() -> userInvitationFacade.inviteUser(email, AuthorityConstants.USER));

        WorkspaceUser workspaceUser = addWorkspaceUser(user.getId(), workspaceId, workspaceRole, customRoleId);

        if (existingUser.isPresent()) {
            String workspaceName = workspaceService.getWorkspaceName(workspaceId);

            userInvitationFacade.notifyAddedToWorkspace(user, workspaceName);
        }

        return workspaceUser;
    }

    @Override
    public WorkspaceUser assignCustomRole(long userId, long workspaceId, long customRoleId) {
        CustomRole customRole = validateCustomRoleExists(customRoleId);

        validateGrantWithinCallerScopes(workspaceId, List.of(Environment.values()), null, customRoleId);

        workspaceUserRepository.lockWorkspace(workspaceId);

        WorkspaceUser workspaceUser = workspaceUserRepository
            .findByUserIdAndWorkspaceIdAndEnvironmentIsNull(userId, workspaceId)
            .orElseThrow(() -> missingWorkspaceWideMembership(userId, workspaceId));

        validateNotGroupManaged(workspaceUser);
        validateNotSelfRoleChangeToCustomRole(workspaceId, userId, customRole);

        if (isAdmin(workspaceUser)) {
            validateNotLastAdmin(workspaceId, EnumSet.allOf(Environment.class));
        }

        workspaceUser.assignCustomRole(customRoleId);

        return workspaceUserRepository.save(workspaceUser);
    }

    /**
     * The error for "no membership row here". Names the real cause when the target is a tenant admin: they administer
     * every workspace through {@code isTenantAdmin()} and appear in the members view as an inherited entry, so telling
     * an operator they are "not a member" describes the row rather than the access and reads as a bug.
     */
    private ConfigurationException missingMembership(long userId, long workspaceId) {
        boolean tenantAdmin = userService.getUsersByAuthorityName(AuthorityConstants.ADMIN)
            .stream()
            .anyMatch(user -> Objects.equals(user.getId(), userId));

        if (tenantAdmin) {
            return new ConfigurationException(
                "User " + userId + " administers workspace " + workspaceId +
                    " as a tenant admin, which is not a workspace membership and cannot be changed here. " +
                    "Revoke their tenant admin role instead.",
                WorkspaceUserErrorType.INHERITED_MEMBERSHIP);
        }

        return new ConfigurationException(
            "User " + userId + " is not a member of workspace " + workspaceId,
            WorkspaceUserErrorType.NOT_MEMBER);
    }

    private ConfigurationException missingWorkspaceWideMembership(long userId, long workspaceId) {
        if (workspaceUserRepository.existsByUserIdAndWorkspaceId(userId, workspaceId)) {
            return new ConfigurationException(
                "User " + userId + " holds per-environment roles in workspace " + workspaceId +
                    " and so has no workspace-wide role to change. Change their role in each environment instead, or " +
                    "remove them from the workspace and add them back to put them on a workspace-wide role.",
                WorkspaceUserErrorType.EXPLICIT_MODE_MEMBERSHIP);
        }

        return missingMembership(userId, workspaceId);
    }

    private ConfigurationException missingEnvironmentMembership(
        long userId, long workspaceId, Environment environment) {

        if (workspaceUserRepository.existsByUserIdAndWorkspaceId(userId, workspaceId)) {
            return new ConfigurationException(
                "User " + userId + " holds no role specific to environment " + environment.name() + " of workspace "
                    + workspaceId + ". Their access there comes from their workspace-wide role; change or remove that "
                    + "instead.",
                WorkspaceUserErrorType.NO_ENVIRONMENT_ROLE);
        }

        return missingMembership(userId, workspaceId);
    }

    private WorkspaceUser assignScimGroup(long userId, long workspaceId, List<WorkspaceUser> workspaceUsers) {
        ScimGroupWorkspaceRole scimGroupWorkspaceRole = fetchWinningLink(userId, workspaceId)
            .orElseThrow(() -> new ConfigurationException(
                "User " + userId + " is in no group that gives a role in workspace " + workspaceId,
                WorkspaceUserErrorType.NO_MATCHING_GROUP));

        WorkspaceRole workspaceRole = scimGroupWorkspaceRole.getWorkspaceRole();

        validateGrantWithinCallerScopes(
            workspaceId, List.of(Environment.values()), workspaceRole, scimGroupWorkspaceRole.getCustomRoleId());

        if (workspaceRole != WorkspaceRole.ADMIN) {
            Set<Environment> adminEnvironments = resolveAdminEnvironments(workspaceUsers);

            validateNotSelfDemotionFromEnvironments(workspaceId, userId, adminEnvironments);
            validateNotLastAdmin(workspaceId, adminEnvironments);
        }

        workspaceUserRepository.deleteByUserIdAndWorkspaceId(userId, workspaceId);

        return workspaceUserRepository.save(WorkspaceUser.forScimGroup(userId, scimGroupWorkspaceRole));
    }

    private Optional<ScimGroupWorkspaceRole> fetchWinningLink(long userId, long workspaceId) {
        if (!scimGroupWorkspaceRoleRepository.existsByWorkspaceId(workspaceId)) {
            return Optional.empty();
        }

        return scimGroupWorkspaceRoleRepository.findWinningLink(workspaceId, userId);
    }

    private WorkspaceUser releaseFromScimGroup(long workspaceId, WorkspaceUser workspaceUser) {
        validateNotSelfGroupRelease(workspaceId, workspaceUser);
        validateGrantWithinCallerScopes(
            workspaceId, List.of(Environment.values()), fetchBuiltInRole(workspaceUser),
            workspaceUser.getCustomRoleId());

        workspaceUser.releaseFromScimGroup();

        return workspaceUserRepository.save(workspaceUser);
    }

    private void validateNotSelfGroupRelease(long workspaceId, WorkspaceUser workspaceUser) {
        if (permissionService.isTenantAdmin() || !permissionService.isCurrentUser(workspaceUser.getUserId())) {
            return;
        }

        throw new ConfigurationException(
            "Cannot turn off 'Managed by group' for your own membership on workspace " + workspaceId +
                ", because you would keep the role after leaving the group. Ask another admin to make the change.",
            WorkspaceUserErrorType.SELF_GROUP_RELEASE_FORBIDDEN);
    }

    private static void validateNotGroupManaged(WorkspaceUser workspaceUser) {
        if (workspaceUser.isGroupManaged()) {
            throw new ConfigurationException(
                "The role of user " + workspaceUser.getUserId() + " in workspace " + workspaceUser.getWorkspaceId() +
                    " is given by a group of the identity provider. Turn off 'Managed by group' to change it here.",
                WorkspaceUserErrorType.GROUP_MANAGED);
        }
    }

    private CustomRole validateCustomRoleExists(long customRoleId) {
        return customRoleRepository.findById(customRoleId)
            .orElseThrow(() -> new ConfigurationException(
                "Custom role " + customRoleId + " does not exist",
                WorkspaceUserErrorType.CUSTOM_ROLE_NOT_FOUND));
    }

    private void validateWorkspaceExists(long workspaceId) {
        if (!workspaceService.workspaceExists(workspaceId)) {
            throw new ConfigurationException(
                "Workspace " + workspaceId + " does not exist", WorkspaceErrorType.WORKSPACE_NOT_FOUND);
        }
    }

    private void validateGrantWithinCallerScopes(
        long workspaceId, List<Environment> environments, WorkspaceRole workspaceRole, Long customRoleId) {

        Set<String> grantedScopeNames = customRoleId == null
            ? permissionScopeRegistry.getScopeNames(workspaceRole)
            : validateCustomRoleExists(customRoleId).getScopeNames();

        for (Environment environment : environments) {
            List<String> missingScopeNames = grantedScopeNames.stream()
                .filter(scopeName -> !permissionService.hasWorkspaceScope(workspaceId, scopeName, environment))
                .sorted()
                .toList();

            if (!missingScopeNames.isEmpty()) {
                throw new AccessDeniedException(
                    "Cannot grant a role in environment " + environment.name() + " of workspace " + workspaceId
                        + " that carries scopes you do not hold there: " + missingScopeNames);
            }
        }
    }

    private void validateRoleSelection(WorkspaceRole workspaceRole, Long customRoleId) {
        boolean hasBuiltInRole = workspaceRole != null;
        boolean hasCustomRole = customRoleId != null;

        if (hasBuiltInRole == hasCustomRole) {
            throw new ConfigurationException(
                "Exactly one of a built-in role or a custom role must be supplied",
                WorkspaceUserErrorType.ROLE_SELECTION_INVALID);
        }

        if (hasCustomRole) {
            validateCustomRoleExists(customRoleId);
        }
    }

    @Override
    @Audited(event = WorkspaceUserAuditEvents.WORKSPACE_USER_ADDED, mapper = WorkspaceUserAuditMapper.class)
    public WorkspaceUser addWorkspaceUser(long userId, long workspaceId, WorkspaceRole workspaceRole) {
        return addWorkspaceUser(userId, workspaceId, workspaceRole, null);
    }

    @Override
    public WorkspaceUser addWorkspaceUser(
        long userId, long workspaceId, WorkspaceRole workspaceRole, Long customRoleId) {

        validateWorkspaceExists(workspaceId);
        validateRoleSelection(workspaceRole, customRoleId);
        validateGrantWithinCallerScopes(workspaceId, List.of(Environment.values()), workspaceRole, customRoleId);

        workspaceUserRepository.lockWorkspace(workspaceId);

        boolean hasCustomRole = customRoleId != null;

        if (workspaceUserRepository.existsByUserIdAndWorkspaceId(userId, workspaceId)) {
            throw new ConfigurationException(
                "User " + userId + " is already a member of workspace " + workspaceId,
                WorkspaceUserErrorType.ALREADY_MEMBER);
        }

        return workspaceUserRepository.save(
            hasCustomRole
                ? WorkspaceUser.forCustomRole(userId, workspaceId, customRoleId)
                : WorkspaceUser.forRole(userId, workspaceId, workspaceRole));
    }

    @Override
    public WorkspaceUser setEnvironmentRole(
        long userId, long workspaceId, Environment environment, WorkspaceRole workspaceRole, Long customRoleId) {

        Assert.notNull(environment, "'environment' must not be null");

        validateWorkspaceExists(workspaceId);
        validateRoleSelection(workspaceRole, customRoleId);
        validateGrantWithinCallerScopes(workspaceId, List.of(environment), workspaceRole, customRoleId);

        workspaceUserRepository.lockWorkspace(workspaceId);

        if (!workspaceUserRepository.existsByUserIdAndWorkspaceId(userId, workspaceId)) {
            throw missingMembership(userId, workspaceId);
        }

        boolean hasCustomRole = customRoleId != null;

        Optional<WorkspaceUser> implicitWorkspaceUser = workspaceUserRepository
            .findByUserIdAndWorkspaceIdAndEnvironmentIsNull(userId, workspaceId);

        implicitWorkspaceUser.ifPresent(WorkspaceUserServiceImpl::validateNotGroupManaged);

        if (implicitWorkspaceUser.isPresent()
            && !permissionService.hasWorkspaceScopeInEveryEnvironment(workspaceId, "WORKSPACE_MEMBER_MANAGE")) {

            throw new AccessDeniedException(
                "Replacing a workspace-wide role with an environment role requires WORKSPACE_MEMBER_MANAGE in every "
                    + "environment");
        }

        validateNotSelfPromotionInEnvironment(userId, workspaceId, environment, workspaceRole, customRoleId);

        Set<Environment> lostAdminEnvironments = resolveLostAdminEnvironments(
            userId, workspaceId, environment, workspaceRole);

        validateNotSelfDemotionFromEnvironments(workspaceId, userId, lostAdminEnvironments);
        validateEnvironmentsKeepAnAdmin(workspaceId, lostAdminEnvironments);

        implicitWorkspaceUser.ifPresent(workspaceUserRepository::delete);

        Optional<WorkspaceUser> existingWorkspaceUser = workspaceUserRepository
            .findByUserIdAndWorkspaceIdAndEnvironment(userId, workspaceId, environment.ordinal());

        WorkspaceUser savedWorkspaceUser;

        if (existingWorkspaceUser.isPresent()) {
            WorkspaceUser workspaceUser = existingWorkspaceUser.get();

            if (hasCustomRole) {
                workspaceUser.assignCustomRole(customRoleId);
            } else {
                workspaceUser.setWorkspaceRole(workspaceRole.ordinal());
            }

            savedWorkspaceUser = workspaceUserRepository.save(workspaceUser);
        } else {
            savedWorkspaceUser = workspaceUserRepository.save(
                hasCustomRole
                    ? WorkspaceUser.forCustomRole(userId, workspaceId, customRoleId, environment)
                    : WorkspaceUser.forRole(userId, workspaceId, workspaceRole, environment));
        }

        return savedWorkspaceUser;
    }

    @Override
    public void removeEnvironmentRole(long userId, long workspaceId, Environment environment) {
        Assert.notNull(environment, "'environment' must not be null");

        workspaceUserRepository.lockWorkspace(workspaceId);

        Optional<WorkspaceUser> environmentWorkspaceUser = workspaceUserRepository
            .findByUserIdAndWorkspaceIdAndEnvironment(userId, workspaceId, environment.ordinal());

        if (environmentWorkspaceUser.isEmpty()) {
            workspaceUserRepository.findByUserIdAndWorkspaceIdAndEnvironmentIsNull(userId, workspaceId)
                .ifPresent(WorkspaceUserServiceImpl::validateNotGroupManaged);

            throw missingEnvironmentMembership(userId, workspaceId, environment);
        }

        List<WorkspaceUser> memberRows = workspaceUserRepository.findAllByUserIdAndWorkspaceId(userId, workspaceId);

        WorkspaceUser lastEnvironmentWorkspaceUser = environmentWorkspaceUser.get();

        if (memberRows.size() <= 1) {
            if (!permissionService.hasWorkspaceScopeInEveryEnvironment(workspaceId, "WORKSPACE_MEMBER_MANAGE")) {
                throw new AccessDeniedException(
                    "Widening a member's last environment role to a workspace-wide role requires "
                        + "WORKSPACE_MEMBER_MANAGE in every environment");
            }

            Long customRoleId = lastEnvironmentWorkspaceUser.getCustomRoleId();
            WorkspaceRole workspaceRole = fetchBuiltInRole(lastEnvironmentWorkspaceUser);

            validateGrantWithinCallerScopes(workspaceId, List.of(Environment.values()), workspaceRole, customRoleId);

            WorkspaceUser workspaceWideWorkspaceUser = customRoleId == null
                ? WorkspaceUser.forRole(userId, workspaceId, workspaceRole)
                : WorkspaceUser.forCustomRole(userId, workspaceId, customRoleId);

            workspaceUserRepository.delete(lastEnvironmentWorkspaceUser);

            workspaceUserRepository.save(workspaceWideWorkspaceUser);
        } else {
            Set<Environment> lostAdminEnvironments = isAdmin(lastEnvironmentWorkspaceUser)
                ? Set.of(environment)
                : Set.of();

            validateNotSelfDemotionFromEnvironments(workspaceId, userId, lostAdminEnvironments);
            validateEnvironmentsKeepAnAdmin(workspaceId, lostAdminEnvironments);

            workspaceUserRepository.delete(lastEnvironmentWorkspaceUser);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public long countByCustomRoleId(long customRoleId) {
        return workspaceUserRepository.countByCustomRoleId(customRoleId);
    }

    @Override
    public void deleteWorkspaceUser(long userId, long workspaceId) {
        workspaceUserRepository.deleteByUserIdAndWorkspaceId(userId, workspaceId);
    }

    @Override
    @Transactional(readOnly = true)
    public WorkspaceScimGroupsDTO getWorkspaceScimGroups(long workspaceId) {
        if (!scimGroupWorkspaceRoleRepository.existsByWorkspaceId(workspaceId)) {
            return new WorkspaceScimGroupsDTO(Map.of(), Set.of());
        }

        Map<Long, String> scimGroupNames = scimGroupWorkspaceRoleRepository.findAllNames(workspaceId)
            .stream()
            .collect(
                Collectors.toMap(
                    ScimGroupWorkspaceRoleName::scimGroupWorkspaceRoleId, ScimGroupWorkspaceRoleName::scimGroupName));
        Set<Long> memberUserIds = scimGroupWorkspaceRoleRepository.findAllMembers(workspaceId)
            .stream()
            .map(ScimGroupWorkspaceRoleMember::userId)
            .collect(Collectors.toSet());

        return new WorkspaceScimGroupsDTO(scimGroupNames, memberUserIds);
    }

    @Override
    @Audited(
        event = WorkspaceUserAuditEvents.WORKSPACE_USER_GROUP_MANAGEMENT_UPDATED,
        mapper = WorkspaceUserAuditMapper.class)
    public WorkspaceUser setManagedByGroup(long userId, long workspaceId, boolean managed) {
        workspaceUserRepository.lockWorkspace(workspaceId);

        List<WorkspaceUser> workspaceUsers = workspaceUserRepository.findAllByUserIdAndWorkspaceId(userId, workspaceId);

        if (workspaceUsers.isEmpty()) {
            throw missingMembership(userId, workspaceId);
        }

        WorkspaceUser firstWorkspaceUser = workspaceUsers.getFirst();

        if (firstWorkspaceUser.isGroupManaged() == managed) {
            return firstWorkspaceUser;
        }

        return managed
            ? assignScimGroup(userId, workspaceId, workspaceUsers)
            : releaseFromScimGroup(workspaceId, firstWorkspaceUser);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isWorkspaceMember(long userId, long workspaceId) {
        return workspaceUserRepository.existsByUserIdAndWorkspaceId(userId, workspaceId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkspaceUser> getUserWorkspaceUsers(long userId) {
        return workspaceUserRepository.findAllByUserId(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkspaceUser> getWorkspaceWorkspaceUsers(long workspaceId) {
        return workspaceUserRepository.findAllByWorkspaceId(workspaceId);
    }

    @Override
    public boolean removeWorkspaceUser(long userId, long workspaceId) {
        workspaceUserRepository.lockWorkspace(workspaceId);

        List<WorkspaceUser> workspaceUsers = workspaceUserRepository.findAllByUserIdAndWorkspaceId(userId, workspaceId);

        if (workspaceUsers.isEmpty()) {
            throw missingMembership(userId, workspaceId);
        }

        workspaceUsers.forEach(WorkspaceUserServiceImpl::validateNotGroupManaged);

        validateNotLastAdmin(workspaceId, resolveAdminEnvironments(workspaceUsers));

        fetchWinningLink(userId, workspaceId).ifPresent(
            scimGroupWorkspaceRole -> validateGrantWithinCallerScopes(
                workspaceId, List.of(Environment.values()), scimGroupWorkspaceRole.getWorkspaceRole(),
                scimGroupWorkspaceRole.getCustomRoleId()));

        workspaceUserRepository.deleteByUserIdAndWorkspaceId(userId, workspaceId);

        return true;
    }

    @Override
    public WorkspaceUser updateWorkspaceUserRole(long userId, long workspaceId, WorkspaceRole workspaceRole) {
        workspaceUserRepository.lockWorkspace(workspaceId);

        WorkspaceUser workspaceUser = workspaceUserRepository
            .findByUserIdAndWorkspaceIdAndEnvironmentIsNull(userId, workspaceId)
            .orElseThrow(() -> missingWorkspaceWideMembership(userId, workspaceId));

        validateNotGroupManaged(workspaceUser);
        validateGrantWithinCallerScopes(workspaceId, List.of(Environment.values()), workspaceRole, null);
        validateNotSelfDemotion(workspaceId, userId, workspaceUser, workspaceRole);
        validateNotSelfPromotion(workspaceId, userId, workspaceUser, workspaceRole);

        if (isAdmin(workspaceUser) && workspaceRole != WorkspaceRole.ADMIN) {
            validateNotLastAdmin(workspaceId, EnumSet.allOf(Environment.class));
        }

        workspaceUser.setWorkspaceRole(workspaceRole.ordinal());

        return workspaceUserRepository.save(workspaceUser);
    }

    private void validateNotSelfDemotion(
        long workspaceId, long userId, WorkspaceUser workspaceUser, WorkspaceRole targetRole) {

        if (permissionService.isTenantAdmin() || !permissionService.isCurrentUser(userId)) {
            return;
        }

        if (Objects.equals(workspaceUser.getWorkspaceRole(), WorkspaceRole.ADMIN.ordinal())
            && targetRole != WorkspaceRole.ADMIN) {

            throw new ConfigurationException(
                "Cannot demote your own role on workspace " + workspaceId
                    + ". Ask another admin to change your role, or leave the workspace instead.",
                WorkspaceUserErrorType.SELF_DEMOTION_FORBIDDEN);
        }
    }

    private void validateNotSelfPromotion(
        long workspaceId, long userId, WorkspaceUser workspaceUser, WorkspaceRole targetRole) {

        if (permissionService.isTenantAdmin() || !permissionService.isCurrentUser(userId)) {
            return;
        }

        WorkspaceRole currentRole = fetchBuiltInRole(workspaceUser);

        if (currentRole == null) {
            throw new ConfigurationException(
                "Cannot change your own role on workspace " + workspaceId
                    + " while you hold a custom role. Ask another admin to change it.",
                WorkspaceUserErrorType.SELF_PROMOTION_FORBIDDEN);
        }

        if (!currentRole.hasAtLeast(targetRole)) {
            throw new ConfigurationException(
                "Cannot raise your own role on workspace " + workspaceId + " from " + currentRole.name() + " to "
                    + targetRole.name() + ". Ask another admin to grant it.",
                WorkspaceUserErrorType.SELF_PROMOTION_FORBIDDEN);
        }
    }

    private void validateNotSelfPromotionInEnvironment(
        long userId, long workspaceId, Environment environment, WorkspaceRole workspaceRole, Long customRoleId) {

        if (permissionService.isTenantAdmin() || !permissionService.isCurrentUser(userId)) {
            return;
        }

        if (customRoleId != null) {
            throw new ConfigurationException(
                "Cannot move your own role in environment " + environment.name() + " of workspace " + workspaceId
                    + " onto a custom role. Ask another admin to make the change.",
                WorkspaceUserErrorType.SELF_PROMOTION_FORBIDDEN);
        }

        WorkspaceRole currentRole = fetchEnvironmentBuiltInRole(userId, workspaceId, environment);

        if (currentRole == null || !currentRole.hasAtLeast(workspaceRole)) {
            throw new ConfigurationException(
                "Cannot raise your own role in environment " + environment.name() + " of workspace " + workspaceId
                    + " to " + workspaceRole.name() + ". Ask another admin to grant it.",
                WorkspaceUserErrorType.SELF_PROMOTION_FORBIDDEN);
        }
    }

    private WorkspaceRole fetchEnvironmentBuiltInRole(long userId, long workspaceId, Environment environment) {
        Optional<WorkspaceUser> environmentWorkspaceUser = workspaceUserRepository
            .findByUserIdAndWorkspaceIdAndEnvironment(userId, workspaceId, environment.ordinal());

        if (environmentWorkspaceUser.isPresent()) {
            return fetchBuiltInRole(environmentWorkspaceUser.get());
        }

        if (workspaceUserRepository.existsByUserIdAndWorkspaceIdAndEnvironmentIsNotNull(userId, workspaceId)) {
            return null;
        }

        return workspaceUserRepository.findByUserIdAndWorkspaceIdAndEnvironmentIsNull(userId, workspaceId)
            .map(WorkspaceUserServiceImpl::fetchBuiltInRole)
            .orElse(null);
    }

    private void validateNotSelfRoleChangeToCustomRole(long workspaceId, long userId, CustomRole customRole) {
        if (permissionService.isTenantAdmin() || !permissionService.isCurrentUser(userId)) {
            return;
        }

        Set<String> scopeNames = customRole.getScopeNames();

        if (!scopeNames.contains(WorkspacePermissionScope.WORKSPACE_MEMBER_MANAGE.name())) {
            throw new ConfigurationException(
                "Cannot move your own membership on workspace " + workspaceId + " onto custom role "
                    + customRole.getName() + ", which does not grant WORKSPACE_MEMBER_MANAGE. Ask another admin to "
                    + "change your role, or leave the workspace instead.",
                WorkspaceUserErrorType.SELF_DEMOTION_FORBIDDEN);
        }

        throw new ConfigurationException(
            "Cannot move your own membership on workspace " + workspaceId + " onto custom role " + customRole.getName()
                + ". A custom role's scopes cannot be shown to be no more than you already hold. Ask another admin to "
                + "make the change.",
            WorkspaceUserErrorType.SELF_PROMOTION_FORBIDDEN);
    }

    private static WorkspaceRole fetchBuiltInRole(WorkspaceUser workspaceUser) {
        Integer workspaceRoleOrdinal = workspaceUser.getWorkspaceRole();

        if (workspaceRoleOrdinal == null) {
            return null;
        }

        WorkspaceRole[] workspaceRoles = WorkspaceRole.values();

        if (workspaceRoleOrdinal < 0 || workspaceRoleOrdinal >= workspaceRoles.length) {
            return null;
        }

        return workspaceRoles[workspaceRoleOrdinal];
    }

    private Set<Environment> resolveLostAdminEnvironments(
        long userId, long workspaceId, Environment environment, WorkspaceRole workspaceRole) {

        List<WorkspaceUser> workspaceUsers = workspaceUserRepository.findAllByUserIdAndWorkspaceId(userId, workspaceId);

        Set<Environment> currentAdminEnvironments = resolveAdminEnvironments(workspaceUsers);

        if (currentAdminEnvironments.isEmpty()) {
            return Set.of();
        }

        Set<Environment> keptAdminEnvironments = new LinkedHashSet<>();

        for (WorkspaceUser workspaceUser : workspaceUsers) {
            Environment workspaceUserEnvironment = workspaceUser.getEnvironment();

            if (workspaceUserEnvironment != null && workspaceUserEnvironment != environment && isAdmin(workspaceUser)) {
                keptAdminEnvironments.add(workspaceUserEnvironment);
            }
        }

        if (workspaceRole == WorkspaceRole.ADMIN) {
            keptAdminEnvironments.add(environment);
        }

        Set<Environment> lostAdminEnvironments = new LinkedHashSet<>(currentAdminEnvironments);

        lostAdminEnvironments.removeAll(keptAdminEnvironments);

        return lostAdminEnvironments;
    }

    private static Set<Environment> resolveAdminEnvironments(List<WorkspaceUser> workspaceUsers) {
        Set<Environment> adminEnvironments = new LinkedHashSet<>();

        for (WorkspaceUser workspaceUser : workspaceUsers) {
            if (!isAdmin(workspaceUser)) {
                continue;
            }

            Environment environment = workspaceUser.getEnvironment();

            if (environment == null) {
                return new LinkedHashSet<>(List.of(Environment.values()));
            }

            adminEnvironments.add(environment);
        }

        return adminEnvironments;
    }

    private static boolean isAdmin(WorkspaceUser workspaceUser) {
        return Objects.equals(workspaceUser.getWorkspaceRole(), WorkspaceRole.ADMIN.ordinal());
    }

    private void validateEnvironmentsKeepAnAdmin(long workspaceId, Set<Environment> lostAdminEnvironments) {
        if (lostAdminEnvironments.isEmpty() || permissionService.isTenantAdmin()) {
            return;
        }

        for (Environment environment : lostAdminEnvironments) {
            long adminCount = workspaceUserRepository.countAdminsForEnvironment(
                workspaceId, WorkspaceRole.ADMIN.ordinal(), environment.ordinal());

            if (adminCount <= 1) {
                throw new ConfigurationException(
                    "Cannot leave environment " + environment.name() + " of workspace " + workspaceId
                        + " without an admin. Grant another member the ADMIN role there first.",
                    WorkspaceUserErrorType.LAST_ADMIN_PROTECTED);
            }
        }
    }

    private void validateNotSelfDemotionFromEnvironments(
        long workspaceId, long userId, Set<Environment> lostAdminEnvironments) {

        if (lostAdminEnvironments.isEmpty() || permissionService.isTenantAdmin()
            || !permissionService.isCurrentUser(userId)) {

            return;
        }

        throw new ConfigurationException(
            "Cannot withdraw your own ADMIN role from " + lostAdminEnvironments + " on workspace " + workspaceId
                + ". Ask another admin to make the change.",
            WorkspaceUserErrorType.SELF_DEMOTION_FORBIDDEN);
    }

    private void validateNotLastAdmin(long workspaceId, Set<Environment> adminEnvironments) {
        for (Environment environment : adminEnvironments) {
            long adminCount = workspaceUserRepository.countAdminsForEnvironment(
                workspaceId, WorkspaceRole.ADMIN.ordinal(), environment.ordinal());

            if (adminCount <= 1) {
                throw new ConfigurationException(
                    "Cannot remove or demote the last admin of environment " + environment.name() + " of workspace "
                        + workspaceId + ". At least one admin must remain there.",
                    WorkspaceUserErrorType.LAST_ADMIN_PROTECTED);
            }
        }
    }
}
