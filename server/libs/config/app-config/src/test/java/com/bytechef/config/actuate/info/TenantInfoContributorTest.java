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

package com.bytechef.config.actuate.info;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.config.ApplicationProperties;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.info.Info;

/**
 * @author Ivica Cardic
 */
class TenantInfoContributorTest {

    @Test
    void testDeletionIsOfferedInMultiTenantModeOnly() {
        assertThat(contribute(ApplicationProperties.Tenant.Mode.MULTI, true))
            .isEqualTo(Map.of("deletion", Map.of("enabled", "true", "gracePeriodSeconds", "86400")));
        assertThat(contribute(ApplicationProperties.Tenant.Mode.SINGLE, true))
            .isEqualTo(Map.of("deletion", Map.of("enabled", "false", "gracePeriodSeconds", "86400")));
        assertThat(contribute(ApplicationProperties.Tenant.Mode.MULTI, false))
            .isEqualTo(Map.of("deletion", Map.of("enabled", "false", "gracePeriodSeconds", "86400")));
    }

    private static Object contribute(ApplicationProperties.Tenant.Mode mode, boolean deletionEnabled) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Tenant tenant = applicationProperties.getTenant();

        tenant.setMode(mode);

        ApplicationProperties.Tenant.Deletion deletion = tenant.getDeletion();

        deletion.setEnabled(deletionEnabled);
        deletion.setGracePeriod(Duration.ofDays(1));

        TenantInfoContributor tenantInfoContributor = new TenantInfoContributor(applicationProperties);

        Info.Builder builder = new Info.Builder();

        tenantInfoContributor.contribute(builder);

        Info info = builder.build();

        return info.get("tenant");
    }
}
