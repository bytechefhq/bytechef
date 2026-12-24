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

package com.bytechef.component.ai.agent.spring.cluster;

import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.BRANCHES;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.CONDITION;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.CONVERSATION;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.DEFAULT_MAX_ROUNDS;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.FROM;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.MAX_ROUNDS;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.ON_VIOLATION;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.SELECTION;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.START_NODE;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.TIMEOUT_SECONDS;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.TO;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.TRANSITIONS;
import static com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.UNTIL;
import static com.bytechef.component.ai.llm.constant.LLMConstants.ATTACHMENTS;
import static com.bytechef.component.ai.llm.constant.LLMConstants.RESPONSE_PROPERTY;
import static com.bytechef.component.ai.llm.constant.LLMConstants.SYSTEM_PROMPT;
import static com.bytechef.component.ai.llm.constant.LLMConstants.USER_PROMPT;
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.fileEntry;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.platform.component.definition.SpringAgentComponentDefinition.AGENTS;

import com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.Conversation;
import com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.OnViolation;
import com.bytechef.component.ai.agent.spring.constant.SpringAgentConstants.Selection;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.Property;
import com.bytechef.component.definition.Property.ControlType;
import java.util.List;

/**
 * @author Ivica Cardic
 */
public final class SpringAgentMembers {

    private static final String CONDITION_DESCRIPTION =
        "An expression that is true or false. It can use the output of an earlier member, for example " +
            "=triage_1.category == 'billing'.";

    private SpringAgentMembers() {
    }

    public static List<ClusterElementDefinition<?>> all() {
        return List.of(agent(), sequence(), parallel(), conditional(), loop(), graph(), guardrail());
    }

    private static ClusterElementDefinition<MemberType> agent() {
        return member(
            MemberType.AGENT, "Agent", "An agent with its own instructions, model and tools.",
            string(SYSTEM_PROMPT)
                .label("System Prompt")
                .description("The instructions of the agent.")
                .controlType(ControlType.TEXT_AREA)
                .required(false),
            string(USER_PROMPT)
                .label("User Prompt")
                .description(
                    "What the agent is asked. Leave it empty to pass on the output of the member before it, or the " +
                        "prompt of the Spring Agent when this agent is the first one.")
                .controlType(ControlType.TEXT_AREA)
                .required(false),
            array(ATTACHMENTS)
                .label("Attachments")
                .description(
                    "Text files and images for this agent only. Images need a model that supports them. The files of " +
                        "the Spring Agent do not have to be repeated here.")
                .items(fileEntry())
                .required(false),
            string(CONVERSATION)
                .label("Conversation")
                .description("What the agent sees of the agents that ran before it.")
                .options(
                    option("Shared", Conversation.SHARED.name(), "The conversation so far and the agent's prompt."),
                    option("Isolated", Conversation.ISOLATED.name(), "Only the agent's prompt."))
                .defaultValue(Conversation.SHARED.name())
                .required(true),
            RESPONSE_PROPERTY);
    }

    private static ClusterElementDefinition<MemberType> conditional() {
        return member(
            MemberType.CONDITIONAL, "Conditional", "Runs the first member whose condition is true.",
            array(BRANCHES)
                .label("Branches")
                .description(
                    "Checked in this order. A branch without a condition is used when no other branch matches. " +
                        "When nothing matches, the input is passed on unchanged.")
                .items(
                    object()
                        .properties(
                            string(CONDITION)
                                .label("Condition")
                                .description(CONDITION_DESCRIPTION)
                                .required(false),
                            string(TO)
                                .label("Member")
                                .description("The name of the member to run.")
                                .required(true)))
                .required(true));
    }

    private static ClusterElementDefinition<MemberType> graph() {
        return member(
            MemberType.GRAPH, "Graph", "Runs its members along transitions. A transition can lead back.",
            string(START_NODE)
                .label("Start Node")
                .description("The name of the member that runs first. The first member is used when it is empty.")
                .required(false),
            array(TRANSITIONS)
                .label("Transitions")
                .description(
                    "Checked in this order after a member has run. The graph ends when no transition matches.")
                .items(
                    object()
                        .properties(
                            string(FROM)
                                .label("From")
                                .description("The name of the member that has run.")
                                .required(true),
                            string(TO)
                                .label("To")
                                .description("The name of the member that runs next.")
                                .required(true),
                            string(CONDITION)
                                .label("Condition")
                                .description(CONDITION_DESCRIPTION)
                                .required(false)))
                .required(false));
    }

    private static ClusterElementDefinition<MemberType> guardrail() {
        return member(
            MemberType.GUARDRAIL, "Guardrail",
            "Checks or cleans the text that one member passes on to the next one. Conditions can use whether it has " +
                "passed, for example =guardrail_1.passed.",
            string(ON_VIOLATION)
                .label("On Violation")
                .description("What happens when a check finds a violation.")
                .options(
                    option(
                        "End the run", OnViolation.STOP.name(),
                        "The blocked message of the check is the answer of the Spring Agent."),
                    option(
                        "Continue", OnViolation.CONTINUE.name(),
                        "The text is passed on unchanged, and a condition can choose where to go."))
                .defaultValue(OnViolation.STOP.name())
                .required(true));
    }

    private static ClusterElementDefinition<MemberType> loop() {
        return member(
            MemberType.LOOP, "Loop", "Repeats its members, one after the other, until a condition is true.",
            string(UNTIL)
                .label("Until")
                .description("Checked after each round. " + CONDITION_DESCRIPTION)
                .required(false),
            integer(MAX_ROUNDS)
                .label("Maximum Rounds")
                .description("The loop ends after this many rounds, also when the condition is not true.")
                .minValue(1)
                .defaultValue(DEFAULT_MAX_ROUNDS)
                .required(true));
    }

    private static ClusterElementDefinition<MemberType> parallel() {
        return member(
            MemberType.PARALLEL, "Parallel", "Runs its members at the same time, all with the same input.",
            string(SELECTION)
                .label("Wait For")
                .description("Which results to wait for.")
                .options(
                    option("All", Selection.ALL.name(), "Every member has to finish. One that fails stops the run."),
                    option("First", Selection.FIRST.name(), "The first result is used and the others are stopped."))
                .defaultValue(Selection.ALL.name())
                .required(true),
            integer(TIMEOUT_SECONDS)
                .label("Timeout")
                .description("How many seconds to wait. The run fails when the results are not there in time.")
                .minValue(1)
                .required(false));
    }

    private static ClusterElementDefinition<MemberType> sequence() {
        return member(
            MemberType.SEQUENCE, "Sequence",
            "Runs its members one after the other. Each one gets the output of the one before it.");
    }

    private static ClusterElementDefinition<MemberType> member(
        MemberType memberType, String title, String description, Property... properties) {

        return ComponentDsl.<MemberType>clusterElement(memberType.getClusterElementName())
            .title(title)
            .description(description)
            .properties(List.of(properties))
            .type(AGENTS)
            .object(() -> memberType);
    }
}
