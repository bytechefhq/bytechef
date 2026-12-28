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

package com.bytechef.automation.ai.agent.util;

import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.ASK_USER_QUESTION;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.AUTO_MEMORY;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.BUILT_IN_TOOLS;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.MAX_TOOL_CALLS;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.REASONING_EFFORT;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.SKILL_MANAGEMENT;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.STREAM_RESPONSE;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.THINKING;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.WEB_SEARCH;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.WEB_SEARCH_CONNECTION_ID;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.WEB_SEARCH_PROVIDER;

import com.bytechef.commons.util.MapUtils;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class AiAgentSettingsUtils {

    private static final int TOOL_CALLS_UPPER_LIMIT = 1000;

    public enum ReasoningEffort {

        LOW, MEDIUM, HIGH;

        public String toParameterValue() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public enum WebSearchProvider {

        BRAVE, FIRECRAWL, NATIVE;

        public boolean isConnectionBacked() {
            return this != NATIVE;
        }
    }

    private AiAgentSettingsUtils() {
    }

    public static boolean isStreamResponseEnabled(Map<String, ?> settings) {
        return MapUtils.getBoolean(settings, STREAM_RESPONSE, true);
    }

    public static boolean isThinkingEnabled(Map<String, ?> settings) {
        return MapUtils.getBoolean(settings, THINKING, false);
    }

    public static ReasoningEffort getReasoningEffort(Map<String, ?> settings) {
        String value = MapUtils.getString(settings, REASONING_EFFORT);

        if (value == null) {
            return ReasoningEffort.MEDIUM;
        }

        try {
            return ReasoningEffort.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return ReasoningEffort.MEDIUM;
        }
    }

    public static @Nullable Integer getMaxToolCalls(Map<String, ?> settings) {
        Integer maxToolCalls = MapUtils.getInteger(settings, MAX_TOOL_CALLS);

        return maxToolCalls == null ? null : Math.clamp(maxToolCalls, 1, TOOL_CALLS_UPPER_LIMIT);
    }

    public static boolean isAskUserQuestionEnabled(Map<String, ?> settings) {
        return isEnabled(settings, ASK_USER_QUESTION, true);
    }

    public static boolean isAutoMemoryEnabled(Map<String, ?> settings) {
        return isEnabled(settings, AUTO_MEMORY, true);
    }

    public static boolean isSkillManagementEnabled(Map<String, ?> settings) {
        return isEnabled(settings, SKILL_MANAGEMENT, true);
    }

    public static boolean isWebSearchEnabled(Map<String, ?> settings) {
        return isEnabled(settings, WEB_SEARCH, false);
    }

    public static WebSearchProvider getWebSearchProvider(Map<String, ?> settings) {
        String value = MapUtils.getString(builtInTools(settings), WEB_SEARCH_PROVIDER);

        if (value == null) {
            return WebSearchProvider.BRAVE;
        }

        try {
            return WebSearchProvider.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return WebSearchProvider.BRAVE;
        }
    }

    public static boolean isConnectionBackedWebSearchEnabled(Map<String, ?> settings) {
        WebSearchProvider webSearchProvider = getWebSearchProvider(settings);

        return isWebSearchEnabled(settings) && webSearchProvider.isConnectionBacked();
    }

    public static boolean isNativeWebSearchEnabled(Map<String, ?> settings) {
        return isWebSearchEnabled(settings) && getWebSearchProvider(settings) == WebSearchProvider.NATIVE;
    }

    public static @Nullable Long getWebSearchConnectionId(Map<String, ?> settings) {
        return MapUtils.getLong(builtInTools(settings), WEB_SEARCH_CONNECTION_ID);
    }

    private static boolean isEnabled(Map<String, ?> settings, String key, boolean defaultValue) {
        return MapUtils.getBoolean(builtInTools(settings), key, defaultValue);
    }

    private static Map<String, ?> builtInTools(Map<String, ?> settings) {
        return MapUtils.getMap(settings, BUILT_IN_TOOLS, Map.of());
    }
}
