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

package com.bytechef.test.jsonasssert;

import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.AgentChannelComponentDefinition;
import com.bytechef.component.definition.AgentChannelDefinition;
import com.bytechef.component.definition.AgentReplyDefinition;
import com.bytechef.component.definition.AgentRequestDefinition;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.RiskLevel;
import com.bytechef.component.definition.TriggerDefinition;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * @author Ivica Cardic
 */
final class ComponentDefinitionMixIns {

    private static final Map<Class<?>, Class<?>> MIX_INS = Map.of(
        ActionDefinition.class, ActionDefinitionMixIn.class,
        AgentChannelComponentDefinition.class, AgentChannelComponentDefinitionMixIn.class,
        AgentChannelDefinition.class, AgentChannelDefinitionMixIn.class,
        AgentReplyDefinition.class, AgentReplyDefinitionMixIn.class,
        AgentRequestDefinition.class, AgentRequestDefinitionMixIn.class,
        ClusterElementDefinition.class, ClusterElementDefinitionMixIn.class,
        TriggerDefinition.class, TriggerDefinitionMixIn.class);

    private ComponentDefinitionMixIns() {
    }

    static Map<Class<?>, Class<?>> getMixIns() {
        return MIX_INS;
    }

    private interface ActionDefinitionMixIn {

        @JsonInclude(JsonInclude.Include.NON_ABSENT)
        Optional<AgentReplyDefinition> getAgentReplyDefinition();

        @JsonInclude(JsonInclude.Include.NON_ABSENT)
        Optional<RiskLevel> getRiskLevel();
    }

    private interface AgentChannelComponentDefinitionMixIn {

        @JsonInclude(JsonInclude.Include.NON_EMPTY)
        List<AgentChannelDefinition> getAgentChannels();
    }

    private interface AgentChannelDefinitionMixIn {

        @JsonIgnore
        Optional<ActionDefinition> getReplyAction();

        @JsonInclude(JsonInclude.Include.NON_ABSENT)
        String getReplyActionName();

        @JsonIgnore
        TriggerDefinition getTrigger();
    }

    private interface AgentReplyDefinitionMixIn {

        @JsonInclude(JsonInclude.Include.NON_ABSENT)
        Optional<String> getThreadIdProperty();
    }

    private interface AgentRequestDefinitionMixIn {

        @JsonInclude(JsonInclude.Include.NON_ABSENT)
        Optional<String> getMessageIdPath();

        @JsonInclude(JsonInclude.Include.NON_ABSENT)
        Optional<String> getPersonIdPath();

        @JsonInclude(JsonInclude.Include.NON_ABSENT)
        Optional<String> getThreadIdPath();

        @JsonInclude(JsonInclude.Include.NON_ABSENT)
        Optional<String> getUnverifiedPathsReason();
    }

    private interface ClusterElementDefinitionMixIn {

        @JsonInclude(JsonInclude.Include.NON_ABSENT)
        Optional<RiskLevel> getRiskLevel();
    }

    private interface TriggerDefinitionMixIn {

        @JsonInclude(JsonInclude.Include.NON_ABSENT)
        Optional<AgentRequestDefinition> getAgentRequestDefinition();
    }
}
