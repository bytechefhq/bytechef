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

package com.bytechef.automation.getting.started.signal;

import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class AutomationGettingStartedSignalRecorder {

    private static final Logger log = LoggerFactory.getLogger(AutomationGettingStartedSignalRecorder.class);

    private static final String DATE = "date";

    private final String key;
    private final PropertyService propertyService;
    private final Set<String> recordedTenantIds = ConcurrentHashMap.newKeySet();

    @SuppressFBWarnings("EI")
    public AutomationGettingStartedSignalRecorder(String key, PropertyService propertyService) {
        this.key = key;
        this.propertyService = propertyService;
    }

    public void record() {
        String tenantId = TenantContext.getCurrentTenantId();

        if (recordedTenantIds.contains(tenantId)) {
            return;
        }

        try {
            List<Property> properties = propertyService.getProperties(List.of(key), Property.Scope.AUTOMATION, null);

            if (properties.isEmpty()) {
                Instant now = Instant.now();

                propertyService.save(key, Map.of(DATE, now.toString()), Property.Scope.AUTOMATION, null);
            }

            recordedTenantIds.add(tenantId);
        } catch (RuntimeException exception) {
            log.warn("Failed to record the Getting Started signal {}", key, exception);
        }
    }
}
