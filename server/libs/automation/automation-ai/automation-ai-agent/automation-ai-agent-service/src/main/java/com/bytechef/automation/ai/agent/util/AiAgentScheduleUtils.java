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

import com.bytechef.automation.ai.agent.exception.AiAgentErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.scheduler.TriggerScheduler;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public final class AiAgentScheduleUtils {

    private static final String DEFAULT_TIMEZONE = "UTC";
    private static final String EXPRESSION = "expression";
    private static final String TIMEZONE = "timezone";

    private AiAgentScheduleUtils() {
    }

    public static void validateSchedule(
        String agentLabel, Map<String, ?> parameters, TriggerScheduler triggerScheduler) {

        if (!(parameters.get(EXPRESSION) instanceof String expression) || expression.isBlank()) {
            return;
        }

        String timezone = parameters.get(TIMEZONE) instanceof String value && !value.isBlank()
            ? value : DEFAULT_TIMEZONE;

        try {
            triggerScheduler.validateScheduleTrigger("0 " + expression.strip(), timezone);
        } catch (IllegalArgumentException exception) {
            throw new ConfigurationException(
                ("Agent '%s' cannot be scheduled (cron expression '%s'): %s. Use five fields, without seconds: minute "
                    +
                    "hour day-of-month month day-of-week, with ? in the day field that does not matter, such as " +
                    "\"0 9 ? * MON-FRI\" or \"0 9 * * ?\", and a time zone such as \"Europe/Zagreb\" or \"UTC\"")
                        .formatted(agentLabel, expression, exception.getMessage()),
                AiAgentErrorType.SCHEDULE_EXPRESSION_INVALID);
        }
    }
}
