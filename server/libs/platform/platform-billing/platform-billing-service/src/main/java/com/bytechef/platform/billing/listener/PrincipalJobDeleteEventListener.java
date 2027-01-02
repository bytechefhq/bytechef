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

package com.bytechef.platform.billing.listener;

import com.bytechef.platform.billing.service.BillingUsageService;
import com.bytechef.platform.workflow.execution.event.PrincipalJobDeleteEvent;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
@ConditionalOnProperty(prefix = "billing", name = "enabled", havingValue = "true")
public class PrincipalJobDeleteEventListener {

    private final BillingUsageService billingUsageService;

    @SuppressFBWarnings("EI")
    public PrincipalJobDeleteEventListener(BillingUsageService billingUsageService) {
        this.billingUsageService = billingUsageService;
    }

    @EventListener
    public void onPrincipalJobDelete(PrincipalJobDeleteEvent principalJobDeleteEvent) {
        billingUsageService.recordDeletedJob(principalJobDeleteEvent.jobId());
    }
}
