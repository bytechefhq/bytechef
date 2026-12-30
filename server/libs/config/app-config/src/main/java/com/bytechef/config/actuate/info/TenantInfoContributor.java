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

import com.bytechef.config.ApplicationProperties;
import java.time.Duration;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.actuate.info.Info;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class TenantInfoContributor implements InfoContributor {

    private final boolean deletionAvailable;
    private final @Nullable Duration deletionGracePeriod;

    public TenantInfoContributor(ApplicationProperties applicationProperties) {
        ApplicationProperties.Tenant tenant = applicationProperties.getTenant();

        ApplicationProperties.Tenant.Deletion deletion = tenant.getDeletion();

        this.deletionAvailable = tenant.isDeletionAvailable();
        this.deletionGracePeriod = deletion.getGracePeriod();
    }

    @Override
    public void contribute(Info.Builder builder) {
        long gracePeriodSeconds = deletionGracePeriod == null ? 0 : deletionGracePeriod.toSeconds();

        builder.withDetail(
            "tenant",
            Map.of(
                "deletion",
                Map.of(
                    "enabled", String.valueOf(deletionAvailable),
                    "gracePeriodSeconds", String.valueOf(gracePeriodSeconds))));
    }
}
