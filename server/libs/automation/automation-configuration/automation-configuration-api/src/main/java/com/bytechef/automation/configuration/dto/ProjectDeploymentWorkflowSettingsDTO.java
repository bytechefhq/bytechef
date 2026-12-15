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

package com.bytechef.automation.configuration.dto;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record ProjectDeploymentWorkflowSettingsDTO(
    String workflowId, @Nullable String label, boolean enabled, List<ConnectionSettings> connections,
    List<InputSettings> inputs) {

    public record ConnectionSettings(
        String workflowNodeName, String workflowConnectionKey, String componentName, int componentVersion,
        boolean required, @Nullable Long connectionId) {
    }

    public record InputSettings(
        String name, @Nullable String label, @Nullable String type, boolean required, boolean valueSet) {
    }
}
