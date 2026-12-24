/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.openquestion.monitor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
public class OpenQuestionCleanupMonitorTest {

    private static final String FIRST_TENANT_ID = "000001";
    private static final String SECOND_TENANT_ID = "000002";

    private final OpenQuestionService openQuestionService = mock(OpenQuestionService.class);
    private final TenantService tenantService = mock(TenantService.class);
    private final Map<String, List<Instant>> tenantExpiresAts = new HashMap<>();

    private final OpenQuestionCleanupMonitor openQuestionCleanupMonitor = new OpenQuestionCleanupMonitor(
        openQuestionService, tenantService);

    private Instant recentlyExpiredAt;

    @BeforeEach
    public void beforeEach() {
        Instant now = Instant.now();

        recentlyExpiredAt = now.minus(Duration.ofHours(23));

        Instant longExpiredAt = now.minus(Duration.ofHours(25));

        for (String tenantId : List.of(FIRST_TENANT_ID, SECOND_TENANT_ID)) {
            tenantExpiresAts.put(tenantId, new ArrayList<>(List.of(recentlyExpiredAt, longExpiredAt)));
        }

        when(tenantService.getTenantIds()).thenReturn(List.of(FIRST_TENANT_ID, SECOND_TENANT_ID));

        doAnswer(invocation -> {
            deleteExpiredBefore(invocation.getArgument(0));

            return null;
        }).when(openQuestionService)
            .deleteExpiredBefore(any());
    }

    @Test
    public void testRowsExpiredForMoreThanADayAreDeletedInEveryTenant() {
        openQuestionCleanupMonitor.deleteExpiredOpenQuestions();

        assertThat(tenantExpiresAts.get(FIRST_TENANT_ID)).containsExactly(recentlyExpiredAt);
        assertThat(tenantExpiresAts.get(SECOND_TENANT_ID)).containsExactly(recentlyExpiredAt);
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
    }

    @Test
    public void testFailedTenantDoesNotStopTheOthers() {
        tenantExpiresAts.remove(FIRST_TENANT_ID);

        openQuestionCleanupMonitor.deleteExpiredOpenQuestions();

        assertThat(tenantExpiresAts.get(SECOND_TENANT_ID)).containsExactly(recentlyExpiredAt);
    }

    private void deleteExpiredBefore(Instant instant) {
        List<Instant> expiresAts = tenantExpiresAts.get(TenantContext.getCurrentTenantId());

        if (expiresAts == null) {
            throw new IllegalStateException("The tenant has no table");
        }

        expiresAts.removeIf(expiresAt -> expiresAt.isBefore(instant));
    }
}
