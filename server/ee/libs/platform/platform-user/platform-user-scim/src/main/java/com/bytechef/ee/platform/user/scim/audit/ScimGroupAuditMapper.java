/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.audit;

import com.bytechef.ee.platform.user.domain.ScimGroup;
import com.bytechef.ee.platform.user.domain.ScimGroupUpdate;
import com.bytechef.ee.platform.user.scim.model.ScimGroupResource;
import com.bytechef.ee.platform.user.scim.util.ScimGroupIds;
import com.bytechef.ee.platform.user.service.ScimGroupService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditInvocation;
import com.bytechef.platform.audit.AuditMapper;
import com.bytechef.platform.audit.AuditOutcome;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ScimGroupAuditMapper implements AuditMapper {

    private final ScimGroupService scimGroupService;

    @SuppressFBWarnings("EI")
    public ScimGroupAuditMapper(ScimGroupService scimGroupService) {
        this.scimGroupService = scimGroupService;
    }

    @Override
    public @Nullable Object capture(AuditInvocation auditInvocation) {
        String event = auditInvocation.event();

        if (event.equals(ScimGroupAuditEvents.SCIM_GROUP_CREATED)) {
            return null;
        }

        long identityProviderId = (Long) auditInvocation.requireArgument("identityProviderId");
        long id = (Long) auditInvocation.requireArgument("id");

        return scimGroupService.fetchGroup(identityProviderId, id)
            .map(ScimGroup::getDisplayName)
            .orElse(null);
    }

    @Override
    public Map<String, String> map(AuditInvocation auditInvocation) {
        Map<String, String> data = new LinkedHashMap<>();

        String previousName = auditInvocation.captured() instanceof String capturedName ? capturedName : null;
        ScimGroupUpdate scimGroupUpdate = toScimGroupUpdate(auditInvocation.result());

        if (scimGroupUpdate == null) {
            if (auditInvocation.argument("id") instanceof Long id) {
                data.put("groupId", ScimGroupIds.toPublicId(id));
            }

            String name = previousName;

            if (name == null && auditInvocation.argument("scimGroupResource") instanceof ScimGroupResource resource) {
                name = resource.displayName();
            }

            if (name != null) {
                data.put("name", name);
            }

            return data;
        }

        ScimGroup scimGroup = scimGroupUpdate.scimGroup();

        data.put("groupId", ScimGroupIds.toPublicId(scimGroup.getId()));
        data.put("name", scimGroup.getDisplayName());

        if (previousName != null && !previousName.equals(scimGroup.getDisplayName())) {
            data.put("previousName", previousName);
        }

        data.put("addedMembers", String.valueOf(scimGroupUpdate.addedMembers()));
        data.put("removedMembers", String.valueOf(scimGroupUpdate.removedMembers()));
        data.put("skippedMembers", String.valueOf(scimGroupUpdate.skippedMembers()));

        return data;
    }

    @Override
    public boolean shouldRecord(AuditInvocation auditInvocation) {
        if (auditInvocation.outcome() != AuditOutcome.SUCCESS) {
            return true;
        }

        Object result = auditInvocation.result();

        return !(result instanceof Optional<?> optional && optional.isEmpty()) && !Boolean.FALSE.equals(result);
    }

    private static @Nullable ScimGroupUpdate toScimGroupUpdate(@Nullable Object result) {
        Object value = result instanceof Optional<?> optional ? optional.orElse(null) : result;

        return value instanceof ScimGroupUpdate scimGroupUpdate ? scimGroupUpdate : null;
    }
}
