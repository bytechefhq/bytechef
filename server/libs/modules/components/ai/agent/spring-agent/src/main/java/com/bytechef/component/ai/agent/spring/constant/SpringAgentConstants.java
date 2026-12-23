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

package com.bytechef.component.ai.agent.spring.constant;

/**
 * @author Ivica Cardic
 */
public final class SpringAgentConstants {

    public static final String BRANCHES = "branches";
    public static final String CONDITION = "condition";
    public static final String CONVERSATION = "conversation";
    public static final String FROM = "from";
    public static final String MAX_AGENT_RUNS = "maxAgentRuns";
    public static final String MAX_ROUNDS = "maxRounds";
    public static final String ON_VIOLATION = "onViolation";
    public static final String SELECTION = "selection";
    public static final String SPRING_AGENT = "springAgent";
    public static final String START_NODE = "startNode";
    public static final String TIMEOUT_SECONDS = "timeoutSeconds";
    public static final String TO = "to";
    public static final String TRANSITIONS = "transitions";
    public static final String UNTIL = "until";

    public static final int DEFAULT_MAX_AGENT_RUNS = 100;
    public static final int DEFAULT_MAX_ROUNDS = 5;

    /**
     * What an agent sees of the agents that ran before it.
     */
    public enum Conversation {
        ISOLATED, SHARED
    }

    /**
     * What happens when a guardrail finds a violation.
     */
    public enum OnViolation {
        CONTINUE, STOP
    }

    /**
     * Which members of a parallel group count.
     */
    public enum Selection {
        ALL, FIRST
    }

    private SpringAgentConstants() {
    }
}
