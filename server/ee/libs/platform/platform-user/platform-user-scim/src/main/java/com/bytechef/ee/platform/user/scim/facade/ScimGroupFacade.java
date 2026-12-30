/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.facade;

import com.bytechef.ee.platform.user.domain.ScimGroup;
import com.bytechef.ee.platform.user.domain.ScimGroupContent;
import com.bytechef.ee.platform.user.domain.ScimGroupMember;
import com.bytechef.ee.platform.user.domain.ScimGroupUpdate;
import com.bytechef.ee.platform.user.scim.annotation.ConditionalOnScim;
import com.bytechef.ee.platform.user.scim.audit.ScimGroupAuditEvents;
import com.bytechef.ee.platform.user.scim.audit.ScimGroupAuditMapper;
import com.bytechef.ee.platform.user.scim.filter.ScimGroupFilter;
import com.bytechef.ee.platform.user.scim.model.ScimGroupResource;
import com.bytechef.ee.platform.user.scim.model.ScimMember;
import com.bytechef.ee.platform.user.scim.model.ScimPatchRequest;
import com.bytechef.ee.platform.user.service.ScimGroupService;
import com.bytechef.platform.audit.Audited;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnScim
@Transactional
public class ScimGroupFacade {

    private static final String EXTERNAL_ID = "externalId";

    private final ScimGroupService scimGroupService;

    @SuppressFBWarnings("EI")
    public ScimGroupFacade(ScimGroupService scimGroupService) {
        this.scimGroupService = scimGroupService;
    }

    public static void validate(ScimGroupResource scimGroupResource) {
        toScimGroupContent(scimGroupResource);
    }

    public static void validate(ScimPatchRequest scimPatchRequest) {
        ScimGroupPatchOperations.parse(scimPatchRequest);
    }

    @Transactional(readOnly = true)
    public long countGroups(long identityProviderId) {
        return scimGroupService.countGroups(identityProviderId);
    }

    @Audited(event = ScimGroupAuditEvents.SCIM_GROUP_CREATED, mapper = ScimGroupAuditMapper.class)
    public ScimGroupUpdate createGroup(long identityProviderId, ScimGroupResource scimGroupResource) {
        return scimGroupService.create(identityProviderId, toScimGroupContent(scimGroupResource));
    }

    @Audited(event = ScimGroupAuditEvents.SCIM_GROUP_DELETED, mapper = ScimGroupAuditMapper.class)
    public boolean deleteGroup(long identityProviderId, long id) {
        return scimGroupService.delete(identityProviderId, id);
    }

    @Transactional(readOnly = true)
    public Optional<ScimGroup> fetchGroup(long identityProviderId, long id) {
        return scimGroupService.fetchGroup(identityProviderId, id);
    }

    @Transactional(readOnly = true)
    public Page<ScimGroup> getGroups(long identityProviderId, Pageable pageable) {
        return scimGroupService.getGroups(identityProviderId, pageable);
    }

    @Transactional(readOnly = true)
    public List<ScimGroup> getGroups(long identityProviderId, ScimGroupFilter scimGroupFilter) {
        String displayName = scimGroupFilter.displayName();
        String externalId = scimGroupFilter.externalId();

        if (displayName == null) {
            return externalId == null ? List.of()
                : scimGroupService.getGroupsByExternalId(identityProviderId, externalId);
        }

        return scimGroupService.fetchGroupByDisplayName(identityProviderId, displayName)
            .filter(scimGroup -> externalId == null || externalId.equals(scimGroup.getExternalId()))
            .stream()
            .toList();
    }

    @Transactional(readOnly = true)
    public List<ScimGroupMember> getMembers(long identityProviderId, Collection<Long> ids) {
        return scimGroupService.getMembers(identityProviderId, ids);
    }

    @Audited(event = ScimGroupAuditEvents.SCIM_GROUP_PATCHED, mapper = ScimGroupAuditMapper.class)
    public Optional<ScimGroupUpdate> patchGroup(long identityProviderId, long id, ScimPatchRequest scimPatchRequest) {
        return scimGroupService.update(identityProviderId, id, ScimGroupPatchOperations.parse(scimPatchRequest));
    }

    @Audited(event = ScimGroupAuditEvents.SCIM_GROUP_UPDATED, mapper = ScimGroupAuditMapper.class)
    public Optional<ScimGroupUpdate> replaceGroup(
        long identityProviderId, long id, ScimGroupResource scimGroupResource) {

        ScimGroupContent scimGroupContent = toScimGroupContent(scimGroupResource);

        return scimGroupService.update(identityProviderId, id, currentScimGroupContent -> scimGroupContent);
    }

    private static ScimGroupContent toScimGroupContent(ScimGroupResource scimGroupResource) {
        Set<String> memberIds = new LinkedHashSet<>();
        List<ScimMember> scimMembers = scimGroupResource.members();

        if (scimMembers != null) {
            for (ScimMember scimMember : scimMembers) {
                if (scimMember == null) {
                    throw ScimValues.createMissingMemberValueException();
                }

                memberIds.add(ScimValues.toMemberId(scimMember.value(), scimMember.ref(), scimMember.type()));
            }
        }

        return new ScimGroupContent(
            ScimValues.checkGroupName(scimGroupResource.displayName()),
            ScimValues.checkMaxLength(
                EXTERNAL_ID, scimGroupResource.externalId(), ScimValues.EXTERNAL_ID_MAX_LENGTH),
            memberIds);
    }
}
