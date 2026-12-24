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

package com.bytechef.platform.workflow.test.registry;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author Ivica Cardic
 */
public class TransientTestWorkflows {

    private static final String ID_PREFIX = "aiAgentTest:";

    private final Map<String, Workflow> workflows = new ConcurrentHashMap<>();

    public static boolean isTransientId(String id) {
        return id.startsWith(ID_PREFIX);
    }

    public String register(String definition) {
        String id = ID_PREFIX + UUID.randomUUID();

        workflows.put(TenantCacheKeyUtils.getKey(id), new Workflow(id, definition, Workflow.Format.JSON));

        return id;
    }

    public Optional<Workflow> fetch(String id) {
        return Optional.ofNullable(workflows.get(TenantCacheKeyUtils.getKey(id)));
    }

    public void remove(String id) {
        workflows.remove(TenantCacheKeyUtils.getKey(id));
    }
}
