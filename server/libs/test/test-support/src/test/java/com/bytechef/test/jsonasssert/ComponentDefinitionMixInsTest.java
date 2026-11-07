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

import static com.bytechef.component.definition.AgentChannelDefinition.CONVERSATION_ID;
import static com.bytechef.component.definition.AgentChannelDefinition.MESSAGE;
import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.agentChannel;
import static com.bytechef.component.definition.ComponentDsl.agentChannelRequest;
import static com.bytechef.component.definition.ComponentDsl.agentReply;
import static com.bytechef.component.definition.ComponentDsl.agentRequest;
import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class ComponentDefinitionMixInsTest {

    @Test
    void testUndeclaredUnverifiedPathsReasonIsAbsentFromSerializedDefinition() {
        ModifiableTriggerDefinition triggerDefinition = conformingTrigger();

        ComponentDefinition componentDefinition = component("chat").triggers(triggerDefinition);

        Map<String, ?> triggerMap = firstOf(toMap(componentDefinition), "triggers");
        Map<?, ?> agentRequestMap = (Map<?, ?>) triggerMap.get("agentRequestDefinition");

        assertFalse(agentRequestMap.containsKey("unverifiedPathsReason"), agentRequestMap.toString());
    }

    @Test
    void testUndeclaredDescriptorsAreAbsentFromSerializedDefinition() {
        ComponentDefinition componentDefinition = component("plain")
            .triggers(trigger("plainTrigger").type(TriggerType.STATIC_WEBHOOK))
            .actions(action("plainAction").properties(string("text")));

        Map<String, ?> componentMap = toMap(componentDefinition);

        assertFalse(componentMap.containsKey("agentChannels"), componentMap.toString());

        Map<String, ?> actionMap = firstOf(componentMap, "actions");

        assertFalse(actionMap.containsKey("agentReplyDefinition"), actionMap.toString());
        assertFalse(actionMap.containsKey("riskLevel"), actionMap.toString());

        Map<String, ?> triggerMap = firstOf(componentMap, "triggers");

        assertFalse(triggerMap.containsKey("agentRequestDefinition"), triggerMap.toString());
    }

    @Test
    void testDeclaredDescriptorsAreSerialized() {
        ModifiableTriggerDefinition triggerDefinition = conformingTrigger();

        ModifiableActionDefinition actionDefinition = action("responseToRequest")
            .properties(string(MESSAGE))
            .agentReply(agentReply().message(MESSAGE));

        ComponentDefinition componentDefinition = component("chat")
            .triggers(triggerDefinition)
            .actions(actionDefinition)
            .agentChannels(agentChannel("chat", triggerDefinition, actionDefinition).title("Chat"));

        Map<String, ?> componentMap = toMap(componentDefinition);

        assertEquals(1, ((List<?>) componentMap.get("agentChannels")).size(), componentMap.toString());

        Map<String, ?> actionMap = firstOf(componentMap, "actions");
        Map<?, ?> agentReplyMap = (Map<?, ?>) actionMap.get("agentReplyDefinition");

        assertEquals(MESSAGE, agentReplyMap.get("messageProperty"), actionMap.toString());

        Map<String, ?> triggerMap = firstOf(componentMap, "triggers");
        Map<?, ?> agentRequestMap = (Map<?, ?>) triggerMap.get("agentRequestDefinition");

        assertEquals(CONVERSATION_ID, agentRequestMap.get("conversationIdPath"), triggerMap.toString());
    }

    @Test
    void testSerializedAgentChannelCarriesNamesInsteadOfNestedDefinitions() {
        ModifiableTriggerDefinition triggerDefinition = conformingTrigger();

        ModifiableActionDefinition actionDefinition = action("responseToRequest")
            .properties(string(MESSAGE))
            .agentReply(agentReply().message(MESSAGE));

        ComponentDefinition componentDefinition = component("chat")
            .triggers(triggerDefinition)
            .actions(actionDefinition)
            .agentChannels(agentChannel("chat", triggerDefinition, actionDefinition));

        Map<String, ?> agentChannelMap = firstOf(toMap(componentDefinition), "agentChannels");

        assertFalse(agentChannelMap.containsKey("trigger"), agentChannelMap.toString());
        assertFalse(agentChannelMap.containsKey("replyAction"), agentChannelMap.toString());

        assertEquals("newChatRequest", agentChannelMap.get("triggerName"), agentChannelMap.toString());
        assertEquals("responseToRequest", agentChannelMap.get("replyActionName"), agentChannelMap.toString());
    }

    @Test
    void testSerializedAgentChannelWithNoReplyActionOmitsTheReplyActionName() {
        ModifiableTriggerDefinition triggerDefinition = conformingTrigger();

        ComponentDefinition componentDefinition = component("chat")
            .triggers(triggerDefinition)
            .agentChannels(agentChannel("chat", triggerDefinition));

        Map<String, ?> agentChannelMap = firstOf(toMap(componentDefinition), "agentChannels");

        assertFalse(agentChannelMap.containsKey("replyActionName"), agentChannelMap.toString());

        assertEquals("newChatRequest", agentChannelMap.get("triggerName"), agentChannelMap.toString());
    }

    private static ModifiableTriggerDefinition conformingTrigger() {
        return trigger("newChatRequest")
            .type(TriggerType.STATIC_WEBHOOK)
            .output(outputSchema(agentChannelRequest()))
            .agentRequest(agentRequest());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, ?> firstOf(Map<String, ?> componentMap, String key) {
        List<?> list = (List<?>) componentMap.get(key);

        return (Map<String, ?>) list.getFirst();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, ?> toMap(Object definition) {
        JsonMapper jsonMapper = JsonMapper.builder()
            .addMixIns(ComponentDefinitionMixIns.getMixIns())
            .build();

        return jsonMapper.readValue(jsonMapper.writeValueAsString(definition), Map.class);
    }
}
