/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.scheduling.support.CronExpression;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class WorkflowNextRunCalculator {

    private static final String DAY_OF_MONTH = "dayOfMonth";
    private static final String DAY_OF_WEEK = "dayOfWeek";
    private static final String EXPRESSION = "expression";
    private static final String HOUR = "hour";
    private static final String INTERVAL = "interval";
    private static final String MINUTE = "minute";
    private static final String SCHEDULE_TYPE_PREFIX = "schedule/";
    private static final String TIME_UNIT = "timeUnit";
    private static final String TIMEZONE = "timezone";

    private WorkflowNextRunCalculator() {
    }

    public static @Nullable Instant calculate(Workflow workflow, Instant now) {
        Instant earliest = null;

        for (WorkflowTrigger workflowTrigger : WorkflowTrigger.ofEnabled(workflow)) {
            Instant next = calculate(workflowTrigger, now);

            if (next != null && (earliest == null || next.isBefore(earliest))) {
                earliest = next;
            }
        }

        return earliest;
    }

    private static @Nullable Instant calculate(WorkflowTrigger workflowTrigger, Instant now) {
        String type = workflowTrigger.getType();

        if (type == null || !type.startsWith(SCHEDULE_TYPE_PREFIX)) {
            return null;
        }

        String[] typeParts = type.split("/");

        Map<String, ?> parameters = workflowTrigger.getParameters();

        String cron = toCron(typeParts[typeParts.length - 1], parameters);

        ZoneId zoneId = toZoneId(parameters.get(TIMEZONE));

        if (cron == null || zoneId == null || !CronExpression.isValidExpression(cron)) {
            return null;
        }

        CronExpression cronExpression = CronExpression.parse(cron);

        ZonedDateTime next = cronExpression.next(now.atZone(zoneId));

        return next == null ? null : next.toInstant();
    }

    private static @Nullable String toCron(String triggerName, Map<String, ?> parameters) {
        Integer hour = toInteger(parameters.get(HOUR));
        Integer minute = toInteger(parameters.get(MINUTE));

        return switch (triggerName) {
            case "cron" -> parameters.get(EXPRESSION) instanceof String expression ? "0 " + expression : null;
            case "everyDay" -> hour == null || minute == null
                ? null : toDaysOfWeekCron(minute, hour, parameters.get(DAY_OF_WEEK));
            case "everyWeek" -> hour == null || minute == null || parameters.get(DAY_OF_WEEK) == null
                ? null : toDaysOfWeekCron(minute, hour, List.of(parameters.get(DAY_OF_WEEK)));
            case "everyMonth" -> toEveryMonthCron(hour, minute, toInteger(parameters.get(DAY_OF_MONTH)));
            case "interval" ->
                toIntervalCron(toInteger(parameters.get(INTERVAL)), toInteger(parameters.get(TIME_UNIT)));
            default -> null;
        };
    }

    private static @Nullable String toDaysOfWeekCron(int minute, int hour, @Nullable Object daysOfWeek) {
        if (!(daysOfWeek instanceof List<?> days) || days.isEmpty()) {
            return null;
        }

        StringBuilder springDays = new StringBuilder();

        for (Object day : days) {
            Integer scheduleDay = toInteger(day);

            if (scheduleDay == null || scheduleDay < 1 || scheduleDay > 7) {
                return null;
            }

            if (!springDays.isEmpty()) {
                springDays.append(',');
            }

            springDays.append(scheduleDay - 1);
        }

        return "0 %s %s * * %s".formatted(minute, hour, springDays);
    }

    private static @Nullable String toEveryMonthCron(
        @Nullable Integer hour, @Nullable Integer minute, @Nullable Integer dayOfMonth) {

        if (hour == null || minute == null || dayOfMonth == null) {
            return null;
        }

        return "0 %s %s %s * *".formatted(minute, hour, dayOfMonth);
    }

    private static @Nullable String toIntervalCron(@Nullable Integer interval, @Nullable Integer timeUnit) {
        if (interval == null || timeUnit == null || interval < 1) {
            return null;
        }

        return switch (timeUnit) {
            case 1 -> "0 */%s * * * *".formatted(interval);
            case 2 -> "0 0 */%s * * *".formatted(interval);
            case 3 -> "0 0 0 */%s * *".formatted(interval);
            case 4 -> "0 0 0 1 */%s *".formatted(interval);
            default -> null;
        };
    }

    private static @Nullable Integer toInteger(@Nullable Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }

        return null;
    }

    private static @Nullable ZoneId toZoneId(@Nullable Object timezone) {
        if (!(timezone instanceof String timezoneId) || timezoneId.isBlank()) {
            return ZoneId.of("UTC");
        }

        try {
            return ZoneId.of(timezoneId);
        } catch (DateTimeException dateTimeException) {
            return null;
        }
    }
}
