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

package com.bytechef.platform.component.runner;

import com.bytechef.commons.util.MapUtils;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.configuration.constant.WorkflowExtConstants;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import tools.jackson.core.type.TypeReference;

/**
 * @author Ivica Cardic
 */
public final class DeclaredComponentConnections {

    private DeclaredComponentConnections() {
    }

    public static Map<String, ComponentConnection> of(
        Map<String, ?> extensions, Map<String, ComponentConnection> componentConnections) {

        Map<String, Map<String, ?>> declaredConnections = MapUtils.getMap(
            extensions, WorkflowExtConstants.CONNECTIONS, new TypeReference<>() {}, Map.of());
        Map<String, ComponentConnection> declaredComponentConnections = new LinkedHashMap<>();

        for (Map.Entry<String, Map<String, ?>> entry : declaredConnections.entrySet()) {
            ComponentConnection componentConnection = componentConnections.get(entry.getKey());
            Map<String, ?> declaredConnection = entry.getValue();

            if (componentConnection != null &&
                Objects.equals(
                    componentConnection.getComponentName(),
                    declaredConnection.get(WorkflowExtConstants.COMPONENT_NAME))) {

                declaredComponentConnections.put(entry.getKey(), componentConnection);
            }
        }

        return declaredComponentConnections;
    }
}
