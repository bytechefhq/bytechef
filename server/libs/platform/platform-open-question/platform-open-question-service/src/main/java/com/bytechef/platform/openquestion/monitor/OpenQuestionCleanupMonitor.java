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

import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class OpenQuestionCleanupMonitor {

    private static final Duration RETENTION = Duration.ofDays(1);

    private static final Logger log = LoggerFactory.getLogger(OpenQuestionCleanupMonitor.class);

    private final OpenQuestionService openQuestionService;
    private final TenantService tenantService;

    @SuppressFBWarnings("EI")
    public OpenQuestionCleanupMonitor(OpenQuestionService openQuestionService, TenantService tenantService) {
        this.openQuestionService = openQuestionService;
        this.tenantService = tenantService;
    }

    @Scheduled(initialDelayString = "PT10M", fixedDelayString = "PT1H")
    @SchedulerLock(name = "openQuestionCleanupMonitor", lockAtLeastFor = "PT5M", lockAtMostFor = "PT50M")
    public void deleteExpiredOpenQuestions() {
        Instant now = Instant.now();

        Instant expiredBefore = now.minus(RETENTION);

        for (String tenantId : tenantService.getTenantIds()) {
            try {
                TenantContext.runWithTenantId(
                    tenantId, () -> openQuestionService.deleteExpiredBefore(expiredBefore));
            } catch (RuntimeException runtimeException) {
                log.warn("Could not delete the expired open questions of tenant {}", tenantId, runtimeException);
            }
        }
    }
}
