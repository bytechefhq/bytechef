/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import com.bytechef.ee.automation.configuration.domain.ScimGroupWorkspaceRole;
import com.bytechef.ee.automation.configuration.dto.ScimGroupWorkspaceRoleInputDTO;
import com.bytechef.ee.automation.configuration.exception.ScimGroupWorkspaceRoleErrorType;
import com.bytechef.ee.automation.configuration.repository.CustomRoleRepository;
import com.bytechef.ee.automation.configuration.repository.ScimGroupWorkspaceRoleRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class ScimGroupWorkspaceRoleServiceImpl implements ScimGroupWorkspaceRoleService {

    private final CustomRoleRepository customRoleRepository;
    private final ScimGroupMembershipReconciler scimGroupMembershipReconciler;
    private final ScimGroupWorkspaceRoleRepository scimGroupWorkspaceRoleRepository;
    private final WorkspaceScopeCache workspaceScopeCache;
    private final WorkspaceUserRepository workspaceUserRepository;

    @SuppressFBWarnings("EI")
    public ScimGroupWorkspaceRoleServiceImpl(
        CustomRoleRepository customRoleRepository, ScimGroupMembershipReconciler scimGroupMembershipReconciler,
        ScimGroupWorkspaceRoleRepository scimGroupWorkspaceRoleRepository, WorkspaceScopeCache workspaceScopeCache,
        WorkspaceUserRepository workspaceUserRepository) {

        this.customRoleRepository = customRoleRepository;
        this.scimGroupMembershipReconciler = scimGroupMembershipReconciler;
        this.scimGroupWorkspaceRoleRepository = scimGroupWorkspaceRoleRepository;
        this.workspaceScopeCache = workspaceScopeCache;
        this.workspaceUserRepository = workspaceUserRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ScimGroupWorkspaceRole> getLinks(long identityProviderId) {
        return scimGroupWorkspaceRoleRepository.findAllByIdentityProviderIdOrderByPosition(identityProviderId);
    }

    @Override
    public List<ScimGroupWorkspaceRole> saveLinks(
        long identityProviderId, List<ScimGroupWorkspaceRoleInputDTO> links) {

        checkLinks(identityProviderId, links);

        SortedSet<Long> workspaceIds = new TreeSet<>(
            scimGroupWorkspaceRoleRepository.findWorkspaceIdsByIdentityProviderId(identityProviderId));

        for (ScimGroupWorkspaceRoleInputDTO link : links) {
            workspaceIds.add(link.workspaceId());
        }

        lockWorkspaces(workspaceIds);

        Map<LinkKey, ScimGroupWorkspaceRole> currentLinks = getLinks(identityProviderId).stream()
            .collect(
                Collectors.toMap(
                    link -> new LinkKey(link.getScimGroupId(), link.getWorkspaceId()), link -> link,
                    (first, second) -> first, LinkedHashMap::new));
        List<ScimGroupWorkspaceRole> savedLinks = new ArrayList<>();

        for (int position = 0; position < links.size(); position++) {
            ScimGroupWorkspaceRoleInputDTO link = links.get(position);

            ScimGroupWorkspaceRole currentLink = currentLinks.remove(
                new LinkKey(link.scimGroupId(), link.workspaceId()));

            savedLinks
                .add(scimGroupWorkspaceRoleRepository.save(toLink(identityProviderId, link, position, currentLink)));
        }

        if (!currentLinks.isEmpty()) {
            scimGroupWorkspaceRoleRepository.deleteAll(currentLinks.values());

            workspaceScopeCache.evictAllWorkspaceScopeCache();
        }

        for (long workspaceId : workspaceIds) {
            scimGroupMembershipReconciler.reconcileWorkspace(workspaceId);
        }

        return savedLinks;
    }

    private void checkLinks(long identityProviderId, List<ScimGroupWorkspaceRoleInputDTO> links) {
        if (links.isEmpty()) {
            return;
        }

        Set<Long> scimGroupIds = links.stream()
            .map(ScimGroupWorkspaceRoleInputDTO::scimGroupId)
            .collect(Collectors.toSet());

        if (scimGroupWorkspaceRoleRepository.countScimGroups(identityProviderId, scimGroupIds) != scimGroupIds.size()) {
            throw new ConfigurationException(
                "A group does not belong to the identity provider", ScimGroupWorkspaceRoleErrorType.GROUP_NOT_FOUND);
        }

        Set<LinkKey> linkKeys = new HashSet<>();

        for (ScimGroupWorkspaceRoleInputDTO link : links) {
            if (!linkKeys.add(new LinkKey(link.scimGroupId(), link.workspaceId()))) {
                throw new ConfigurationException(
                    "A group can be linked to a workspace only once", ScimGroupWorkspaceRoleErrorType.DUPLICATE_LINK);
            }

            Long customRoleId = link.customRoleId();

            if ((link.workspaceRole() == null) == (customRoleId == null)) {
                throw new ConfigurationException(
                    "Exactly one of a built-in role and a custom role must be supplied",
                    ScimGroupWorkspaceRoleErrorType.ROLE_SELECTION_INVALID);
            }

            if (customRoleId != null && !customRoleRepository.existsById(customRoleId)) {
                throw new ConfigurationException(
                    "Custom role not found: " + customRoleId, ScimGroupWorkspaceRoleErrorType.CUSTOM_ROLE_NOT_FOUND);
            }
        }
    }

    private void lockWorkspaces(SortedSet<Long> workspaceIds) {
        for (long workspaceId : workspaceIds) {
            if (workspaceUserRepository.lockWorkspace(workspaceId)
                .isEmpty()) {

                throw new ConfigurationException(
                    "Workspace not found: " + workspaceId, ScimGroupWorkspaceRoleErrorType.WORKSPACE_NOT_FOUND);
            }
        }
    }

    private static ScimGroupWorkspaceRole toLink(
        long identityProviderId, ScimGroupWorkspaceRoleInputDTO link, int position,
        @Nullable ScimGroupWorkspaceRole currentLink) {

        if (currentLink == null) {
            return new ScimGroupWorkspaceRole(
                identityProviderId, link.scimGroupId(), link.workspaceId(), link.workspaceRole(), link.customRoleId(),
                position);
        }

        currentLink.assignRole(link.workspaceRole(), link.customRoleId());
        currentLink.setPosition(position);

        return currentLink;
    }

    private record LinkKey(long scimGroupId, long workspaceId) {
    }
}
