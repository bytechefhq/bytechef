/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import com.bytechef.ee.automation.configuration.domain.ScimGroupWorkspaceRole;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.repository.ScimGroupWorkspaceRoleMember;
import com.bytechef.ee.automation.configuration.repository.ScimGroupWorkspaceRoleName;
import com.bytechef.ee.automation.configuration.repository.ScimGroupWorkspaceRoleRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class ScimGroupMembershipReconciler {

    private static final Logger log = LoggerFactory.getLogger(ScimGroupMembershipReconciler.class);

    private static final int MAX_ATTEMPTS = 3;

    private final ScimGroupMembershipWriter scimGroupMembershipWriter;
    private final ScimGroupWorkspaceRoleRepository scimGroupWorkspaceRoleRepository;
    private final TransactionTemplate newTransactionTemplate;
    private final TransactionTemplate transactionTemplate;
    private final WorkspaceUserRepository workspaceUserRepository;

    @SuppressFBWarnings("EI")
    public ScimGroupMembershipReconciler(
        PlatformTransactionManager transactionManager, ScimGroupMembershipWriter scimGroupMembershipWriter,
        ScimGroupWorkspaceRoleRepository scimGroupWorkspaceRoleRepository,
        WorkspaceUserRepository workspaceUserRepository) {

        this.scimGroupMembershipWriter = scimGroupMembershipWriter;
        this.scimGroupWorkspaceRoleRepository = scimGroupWorkspaceRoleRepository;
        this.newTransactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.workspaceUserRepository = workspaceUserRepository;

        this.newTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void reconcileAll() {
        reconcileWorkspaces(
            newTransactionTemplate.execute(
                transactionStatus -> scimGroupWorkspaceRoleRepository.findWorkspaceIds()));
    }

    public void reconcileIdentityProvider(long identityProviderId) {
        reconcileWorkspaces(
            newTransactionTemplate.execute(
                transactionStatus -> scimGroupWorkspaceRoleRepository.findWorkspaceIdsByIdentityProviderId(
                    identityProviderId)));
    }

    public void reconcileWorkspace(long workspaceId) {
        transactionTemplate.executeWithoutResult(transactionStatus -> reconcile(workspaceId));
    }

    private void reconcileWorkspaces(Collection<Long> workspaceIds) {
        for (long workspaceId : workspaceIds) {
            try {
                reconcileWithRetry(workspaceId);
            } catch (RuntimeException runtimeException) {
                log.warn("Could not update the SCIM group roles of workspace {}", workspaceId, runtimeException);
            }
        }
    }

    private void reconcileWithRetry(long workspaceId) {
        for (int attempt = 1;; attempt++) {
            try {
                newTransactionTemplate.executeWithoutResult(transactionStatus -> reconcile(workspaceId));

                return;
            } catch (RuntimeException runtimeException) {
                if (attempt == MAX_ATTEMPTS || !isConflict(runtimeException)) {
                    throw runtimeException;
                }
            }
        }
    }

    private static boolean isConflict(Throwable throwable) {
        for (Throwable cause = throwable; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConcurrencyFailureException || cause instanceof DataIntegrityViolationException) {
                return true;
            }
        }

        return false;
    }

    private void reconcile(long workspaceId) {
        if (!scimGroupWorkspaceRoleRepository.existsByWorkspaceId(workspaceId)) {
            return;
        }

        workspaceUserRepository.lockWorkspace(workspaceId);

        Map<Long, ScimGroupWorkspaceRole> scimGroupWorkspaceRoles = scimGroupWorkspaceRoleRepository
            .findAllByWorkspaceIdOrderByPositionAscIdAsc(workspaceId)
            .stream()
            .collect(Collectors.toMap(ScimGroupWorkspaceRole::getId, Function.identity()));
        Map<Long, String> scimGroupNames = scimGroupWorkspaceRoleRepository.findAllNames(workspaceId)
            .stream()
            .collect(
                Collectors.toMap(
                    ScimGroupWorkspaceRoleName::scimGroupWorkspaceRoleId, ScimGroupWorkspaceRoleName::scimGroupName));

        Map<Long, ScimGroupWorkspaceRole> winningLinks = findWinningLinks(workspaceId, scimGroupWorkspaceRoles);
        List<WorkspaceUser> workspaceUsers = workspaceUserRepository.findAllByWorkspaceId(workspaceId);
        Set<Long> memberUserIds = new HashSet<>();

        for (WorkspaceUser workspaceUser : workspaceUsers) {
            long userId = workspaceUser.getUserId();

            memberUserIds.add(userId);

            if (!workspaceUser.isGroupManaged()) {
                continue;
            }

            ScimGroupWorkspaceRole winningLink = winningLinks.get(userId);

            if (winningLink == null) {
                ScimGroupWorkspaceRole currentLink = scimGroupWorkspaceRoles.get(
                    workspaceUser.getScimGroupWorkspaceRoleId());

                scimGroupMembershipWriter.remove(
                    userId, workspaceId, describeRole(currentLink), scimGroupNames.get(currentLink.getId()),
                    currentLink.getId(), workspaceUser);
            } else if (!isUpToDate(workspaceUser, winningLink)) {
                workspaceUser.assignScimGroup(winningLink);

                scimGroupMembershipWriter.update(
                    userId, workspaceId, describeRole(winningLink), scimGroupNames.get(winningLink.getId()),
                    winningLink.getId(), workspaceUser);
            }
        }

        for (Map.Entry<Long, ScimGroupWorkspaceRole> entry : winningLinks.entrySet()) {
            long userId = entry.getKey();

            if (!memberUserIds.contains(userId)) {
                ScimGroupWorkspaceRole winningLink = entry.getValue();

                scimGroupMembershipWriter.grant(
                    userId, workspaceId, describeRole(winningLink), scimGroupNames.get(winningLink.getId()),
                    winningLink.getId(), WorkspaceUser.forScimGroup(userId, winningLink));
            }
        }
    }

    private Map<Long, ScimGroupWorkspaceRole> findWinningLinks(
        long workspaceId, Map<Long, ScimGroupWorkspaceRole> scimGroupWorkspaceRoles) {

        Map<Long, ScimGroupWorkspaceRole> winningLinks = new LinkedHashMap<>();

        for (ScimGroupWorkspaceRoleMember member : scimGroupWorkspaceRoleRepository.findAllMembers(workspaceId)) {
            ScimGroupWorkspaceRole scimGroupWorkspaceRole = scimGroupWorkspaceRoles.get(
                member.scimGroupWorkspaceRoleId());

            if (scimGroupWorkspaceRole != null) {
                winningLinks.putIfAbsent(member.userId(), scimGroupWorkspaceRole);
            }
        }

        return winningLinks;
    }

    private static String describeRole(ScimGroupWorkspaceRole scimGroupWorkspaceRole) {
        WorkspaceRole workspaceRole = scimGroupWorkspaceRole.getWorkspaceRole();

        return workspaceRole == null ? "customRole:" + scimGroupWorkspaceRole.getCustomRoleId() : workspaceRole.name();
    }

    private static boolean isUpToDate(WorkspaceUser workspaceUser, ScimGroupWorkspaceRole scimGroupWorkspaceRole) {
        WorkspaceRole workspaceRole = scimGroupWorkspaceRole.getWorkspaceRole();
        Integer workspaceRoleOrdinal = workspaceRole == null ? null : workspaceRole.ordinal();

        return Objects.equals(workspaceUser.getScimGroupWorkspaceRoleId(), scimGroupWorkspaceRole.getId()) &&
            Objects.equals(workspaceUser.getCustomRoleId(), scimGroupWorkspaceRole.getCustomRoleId()) &&
            Objects.equals(workspaceUser.getWorkspaceRole(), workspaceRoleOrdinal);
    }
}
