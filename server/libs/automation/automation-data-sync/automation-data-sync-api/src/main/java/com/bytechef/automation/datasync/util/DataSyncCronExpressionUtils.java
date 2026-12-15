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

package com.bytechef.automation.datasync.util;

import java.text.ParseException;
import java.util.Date;
import org.apache.commons.lang3.StringUtils;
import org.quartz.CronExpression;

/**
 * @author Ivica Cardic
 */
public final class DataSyncCronExpressionUtils {

    private static final int FIELD_COUNT = 5;

    private DataSyncCronExpressionUtils() {
    }

    public static void validate(String expression) {
        String[] fields = StringUtils.split(expression);

        if (fields.length != FIELD_COUNT) {
            throw new IllegalArgumentException(
                "The cron expression '" + expression + "' must have five fields (minute hour day-of-month month " +
                    "day-of-week), for example \"0 9 ? * MON-FRI\"");
        }

        CronExpression cronExpression;

        try {
            cronExpression = new CronExpression("0 " + expression);
        } catch (ParseException exception) {
            throw new IllegalArgumentException(
                "The cron expression '" + expression + "' is not valid: " + exception.getMessage() +
                    " Exactly one of day-of-month and day-of-week must be ?, for example \"0 9 ? * MON-FRI\" or " +
                    "\"0 9 * * ?\"",
                exception);
        }

        if (cronExpression.getNextValidTimeAfter(new Date()) == null) {
            throw new IllegalArgumentException("The cron expression '" + expression + "' never runs");
        }
    }
}
