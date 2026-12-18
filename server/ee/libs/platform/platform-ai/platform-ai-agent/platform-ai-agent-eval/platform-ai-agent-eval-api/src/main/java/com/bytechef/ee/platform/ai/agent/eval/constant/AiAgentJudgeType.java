/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.constant;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum AiAgentJudgeType {

    LLM_RULE, CONTAINS_TEXT, REGEX_MATCH, RESPONSE_LENGTH, JSON_SCHEMA, SIMILARITY, STRING_EQUALS, TOOL_USAGE
}
