/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.configuration.service.ScimGroupMembershipReconciler;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ScimGroupMembershipReconciliationJobTest {

    private final ScimGroupMembershipReconciler scimGroupMembershipReconciler = mock(
        ScimGroupMembershipReconciler.class);
    private final TenantService tenantService = mock(TenantService.class);

    @Test
    void testEveryTenantIsCheckedEvenAfterOneFails() {
        List<String> tenantIds = new ArrayList<>();

        when(tenantService.getTenantIds()).thenReturn(List.of("000001", "000002", "000003"));
        doAnswer(invocation -> {
            tenantIds.add(TenantContext.getCurrentTenantId());

            if (tenantIds.size() == 2) {
                throw new IllegalStateException("database");
            }

            return null;
        }).when(scimGroupMembershipReconciler)
            .reconcileAll();

        new ScimGroupMembershipReconciliationJob(scimGroupMembershipReconciler, tenantService)
            .reconcileScimGroupMemberships();

        assertThat(tenantIds).containsExactly("000001", "000002", "000003");
    }
}
