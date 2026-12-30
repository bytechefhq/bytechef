/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.user.domain.ScimGroup;
import com.bytechef.ee.platform.user.domain.ScimGroupUpdate;
import com.bytechef.ee.platform.user.scim.model.ScimGroupResource;
import com.bytechef.ee.platform.user.service.ScimGroupService;
import com.bytechef.platform.audit.AuditInvocation;
import com.bytechef.platform.audit.AuditOutcome;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ScimGroupAuditMapperTest {

    private static final long GROUP_ID = 7L;
    private static final long IDENTITY_PROVIDER_ID = 5L;

    private final ScimGroupService scimGroupService = mock(ScimGroupService.class);
    private final ScimGroupAuditMapper scimGroupAuditMapper = new ScimGroupAuditMapper(scimGroupService);

    @Test
    void testCaptureOfACreationReadsNothing() {
        assertThat(
            scimGroupAuditMapper.capture(
                createAuditInvocation(ScimGroupAuditEvents.SCIM_GROUP_CREATED, Map.of(), null, null))).isNull();

        verifyNoInteractions(scimGroupService);
    }

    @Test
    void testCaptureReturnsTheNameOfTheGroupOfTheIdentityProvider() {
        when(scimGroupService.fetchGroup(IDENTITY_PROVIDER_ID, GROUP_ID))
            .thenReturn(Optional.of(createGroup("Finance")));

        AuditInvocation auditInvocation = createAuditInvocation(
            ScimGroupAuditEvents.SCIM_GROUP_UPDATED, createArguments(), null, null);

        assertThat(scimGroupAuditMapper.capture(auditInvocation)).isEqualTo("Finance");
    }

    @Test
    void testMapACreatedGroup() {
        AuditInvocation auditInvocation = createAuditInvocation(
            ScimGroupAuditEvents.SCIM_GROUP_CREATED, Map.of("scimGroupResource", createResource("Finance")),
            new ScimGroupUpdate(createGroup("Finance"), 2, 0, 1), null);

        assertThat(scimGroupAuditMapper.map(auditInvocation)).containsExactly(
            Map.entry("groupId", "group-7"), Map.entry("name", "Finance"), Map.entry("addedMembers", "2"),
            Map.entry("removedMembers", "0"), Map.entry("skippedMembers", "1"));
    }

    @Test
    void testMapARenamedGroup() {
        AuditInvocation auditInvocation = createAuditInvocation(
            ScimGroupAuditEvents.SCIM_GROUP_UPDATED, createArguments(),
            Optional.of(new ScimGroupUpdate(createGroup("Accounting"), 0, 3, 0)), "Finance");

        assertThat(scimGroupAuditMapper.map(auditInvocation)).containsExactly(
            Map.entry("groupId", "group-7"), Map.entry("name", "Accounting"), Map.entry("previousName", "Finance"),
            Map.entry("addedMembers", "0"), Map.entry("removedMembers", "3"), Map.entry("skippedMembers", "0"));
    }

    @Test
    void testMapADeletedGroup() {
        AuditInvocation auditInvocation = createAuditInvocation(
            ScimGroupAuditEvents.SCIM_GROUP_DELETED, createArguments(), true, "Finance");

        assertThat(scimGroupAuditMapper.map(auditInvocation)).containsExactly(
            Map.entry("groupId", "group-7"), Map.entry("name", "Finance"));
    }

    @Test
    void testMapAFailedCreationHoldsTheRequestedName() {
        AuditInvocation auditInvocation = new AuditInvocation(
            ScimGroupAuditEvents.SCIM_GROUP_CREATED, Map.of("scimGroupResource", createResource("Finance")), null, null,
            AuditOutcome.ERROR, IllegalStateException.class);

        assertThat(scimGroupAuditMapper.map(auditInvocation)).containsExactly(Map.entry("name", "Finance"));
        assertThat(scimGroupAuditMapper.shouldRecord(auditInvocation)).isTrue();
    }

    @Test
    void testARequestThatMatchedNoGroupIsNotRecorded() {
        assertThat(
            scimGroupAuditMapper.shouldRecord(
                createAuditInvocation(
                    ScimGroupAuditEvents.SCIM_GROUP_UPDATED, createArguments(), Optional.empty(), null))).isFalse();
        assertThat(
            scimGroupAuditMapper.shouldRecord(
                createAuditInvocation(ScimGroupAuditEvents.SCIM_GROUP_DELETED, createArguments(), false, null)))
                    .isFalse();
        assertThat(
            scimGroupAuditMapper.shouldRecord(
                createAuditInvocation(ScimGroupAuditEvents.SCIM_GROUP_DELETED, createArguments(), true, null)))
                    .isTrue();
    }

    private static Map<String, Object> createArguments() {
        return Map.of("id", GROUP_ID, "identityProviderId", IDENTITY_PROVIDER_ID);
    }

    private static AuditInvocation createAuditInvocation(
        String event, Map<String, Object> arguments, @Nullable Object result, @Nullable Object captured) {

        return new AuditInvocation(event, arguments, result, captured, AuditOutcome.SUCCESS, null);
    }

    private static ScimGroup createGroup(String displayName) {
        ScimGroup scimGroup = new ScimGroup();

        scimGroup.setDisplayName(displayName);
        scimGroup.setId(GROUP_ID);
        scimGroup.setIdentityProviderId(IDENTITY_PROVIDER_ID);

        return scimGroup;
    }

    private static ScimGroupResource createResource(String displayName) {
        return new ScimGroupResource(List.of(ScimGroupResource.SCHEMA), null, null, displayName, null, null);
    }
}
