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

package com.bytechef.automation.datasync.tool;

import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireDataSyncId;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireInput;
import static com.bytechef.automation.datasync.tool.DataSyncToolUtils.requireText;

import com.bytechef.automation.datasync.domain.DataSync.TriggerType;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.platform.scheduler.TriggerScheduler;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
class SetDataSyncTriggerToolCallback
    extends AbstractDataSyncToolCallback<SetDataSyncTriggerToolCallback.SetDataSyncTriggerInput> {

    static final String TOOL_NAME = "setDataSyncTrigger";

    private static final String DESCRIPTION = """
        Set when a Data Sync runs. MANUAL runs it only on demand. SCHEDULE needs expression, a five-field Quartz
        cron expression: minute hour day-of-month month day-of-week. Exactly one of the two day fields must be ?,
        and days of the week must be names, never numbers: "0 9 ? * MON-FRI" for weekdays at 9:00, "0 2 * * ?" for
        every day at 2:00. timezone is an optional IANA timezone (default UTC); ask the user for it when a time of
        day matters. The change takes effect after the project is published and deployed: an existing deployment
        keeps the old schedule until the user picks the new version with Change Project Version in its menu.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "dataSyncId": {"type": "integer", "description": "Data Sync id from listDataSyncs"},
                    "triggerType": {"type": "string", "enum": ["MANUAL", "SCHEDULE"], "description": "How the Data Sync is started"},
                    "expression": {"type": "string", "description": "Five-field Quartz cron expression with day names, required for SCHEDULE"},
                    "timezone": {"type": "string", "description": "IANA timezone such as Europe/Zagreb, default UTC"}
                },
                "required": ["dataSyncId", "triggerType"]
            }""";

    private static final Pattern DAY_OF_WEEK_NUMBER = Pattern.compile("(^|[,-])\\d");
    private static final String DEFAULT_TIMEZONE = "UTC";

    private final DataSyncFacade dataSyncFacade;
    private final TriggerScheduler triggerScheduler;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    SetDataSyncTriggerToolCallback(DataSyncFacade dataSyncFacade, TriggerScheduler triggerScheduler) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, SetDataSyncTriggerInput.class);

        this.dataSyncFacade = dataSyncFacade;
        this.triggerScheduler = triggerScheduler;
    }

    @Override
    protected Object execute(SetDataSyncTriggerInput input, @Nullable ToolContext toolContext) {
        long dataSyncId = requireDataSyncId(input.dataSyncId(), dataSyncFacade, toolContext);
        TriggerType triggerType = requireInput(input.triggerType(), "triggerType");

        Map<String, String> triggerParameters = triggerType == TriggerType.SCHEDULE
            ? toScheduleParameters(input) : Map.of();

        dataSyncFacade.updateDataSyncTrigger(dataSyncId, triggerType, triggerParameters);

        return Map.of(
            "dataSyncId", dataSyncId, "triggerType", triggerType, "triggerParameters", triggerParameters);
    }

    private Map<String, String> toScheduleParameters(SetDataSyncTriggerInput input) {
        String expression = StringUtils.normalizeSpace(requireText(input.expression(), "expression"));

        DataSyncCronExpressionUtils.validate(expression);

        String dayOfWeek = StringUtils.substringAfterLast(expression, " ");

        Matcher matcher = DAY_OF_WEEK_NUMBER.matcher(dayOfWeek);

        if (matcher.find()) {
            throw new IllegalArgumentException(
                "Write the days of the week in '" + expression + "' as names, for example MON-FRI. Numbers are " +
                    "refused because the scheduler counts from 1 = Sunday.");
        }

        String timezone = StringUtils.defaultIfBlank(input.timezone(), DEFAULT_TIMEZONE);

        triggerScheduler.validateScheduleTrigger("0 " + expression, timezone);

        return Map.of("expression", expression, "timezone", timezone);
    }

    record SetDataSyncTriggerInput(
        @Nullable Long dataSyncId, @Nullable TriggerType triggerType, @Nullable String expression,
        @Nullable String timezone) {
    }
}
