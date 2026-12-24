/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowDTO;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class WorkflowSummaryRenderer {

    private static final String APPROVAL_TOOL_GATE_NAME = "approvalToolGate";
    private static final String APPROVAL_TYPE_PREFIX = "approval/";
    private static final String CLUSTER_ELEMENTS = "clusterElements";
    private static final String DAY_OF_MONTH = "dayOfMonth";
    private static final String DAY_OF_WEEK = "dayOfWeek";
    private static final String EXPRESSION = "expression";
    private static final String HOUR = "hour";
    private static final String INTERVAL = "interval";
    private static final String LABEL = "label";
    private static final String MANUAL_TYPE_PREFIX = "manual/";
    private static final String MINUTE = "minute";
    private static final String NAME = "name";
    private static final String SCHEDULE_TYPE_PREFIX = "schedule/";
    private static final String TIME_UNIT = "timeUnit";
    private static final String TIMEZONE = "timezone";
    private static final String TOOLS = "tools";
    private static final String TYPE = "type";

    private WorkflowSummaryRenderer() {
    }

    public static String render(
        Workflow workflow, String finalStepType, List<String> missingConnectionComponents, List<String> omitted,
        Set<String> connectionComponentNames, ConnectedUserWorkflowDTO.Status status) {

        return render(
            workflow, finalStepType, missingConnectionComponents, true, omitted, connectionComponentNames, status);
    }

    public static String render(
        Workflow workflow, String finalStepType, List<String> missingConnectionComponents,
        boolean connectionsChecked, List<String> omitted, Set<String> connectionComponentNames,
        ConnectedUserWorkflowDTO.Status status) {

        List<String> lines = new ArrayList<>();

        String label = workflow.getLabel();

        String name = StringUtils.isBlank(label) ? "The workflow" : label;

        lines.add(name + describeStatus(status));
        lines.add("Trigger: " + describeTriggers(workflow));

        List<WorkflowTask> workflowTasks = workflow.getTasks();

        if (!workflowTasks.isEmpty()) {
            lines.add("Steps:");

            for (int index = 0; index < workflowTasks.size(); index++) {
                lines.add((index + 1) + ". " + getTitle(workflowTasks.get(index)));
            }
        }

        lines.add(describeFinalStep(workflow, finalStepType));

        Set<String> approvalSteps = getApprovalSteps(workflow);

        if (!approvalSteps.isEmpty()) {
            lines.add("Waits for your approval: " + String.join(", ", approvalSteps) + ".");
        }

        Set<String> ungatedSteps = getUngatedConnectedSteps(workflow, connectionComponentNames);

        if (!ungatedSteps.isEmpty()) {
            lines.add("Runs without approval: " + String.join(", ", ungatedSteps) + ".");
        }

        if (!connectionsChecked) {
            lines.add("Could not check which apps it needs connected. Check the connections before turning it on.");
        } else if (!missingConnectionComponents.isEmpty()) {
            lines.add("Connect " + String.join(", ", missingConnectionComponents) + " before turning it on.");
        }

        if (!omitted.isEmpty()) {
            lines.add("Left out because there is no connector: " + String.join(", ", omitted) + ".");
        }

        lines.add(describeNextStep(status));

        return String.join("\n", lines);
    }

    private static void collectApprovalGateTools(@Nullable Object clusterElements, Set<String> approvalSteps) {
        if (clusterElements instanceof Collection<?> clusterElementCollection) {
            for (Object clusterElement : clusterElementCollection) {
                collectApprovalGateTools(clusterElement, approvalSteps);
            }

            return;
        }

        if (!(clusterElements instanceof Map<?, ?> clusterElementMap)) {
            return;
        }

        if (!(clusterElementMap.get(TYPE) instanceof String type)) {
            for (Object value : clusterElementMap.values()) {
                collectApprovalGateTools(value, approvalSteps);
            }

            return;
        }

        if (isApprovalGateType(type)) {
            if (clusterElementMap.get(CLUSTER_ELEMENTS) instanceof Map<?, ?> gateClusterElements) {
                collectGatedTools(gateClusterElements.get(TOOLS), approvalSteps);
            }

            return;
        }

        collectApprovalGateTools(clusterElementMap.get(CLUSTER_ELEMENTS), approvalSteps);
    }

    private static void collectUngatedTools(
        @Nullable Object clusterElements, Set<String> connectionComponentNames, boolean tools,
        Set<String> ungatedSteps) {

        if (clusterElements instanceof Collection<?> clusterElementCollection) {
            for (Object clusterElement : clusterElementCollection) {
                collectUngatedTools(clusterElement, connectionComponentNames, tools, ungatedSteps);
            }

            return;
        }

        if (!(clusterElements instanceof Map<?, ?> clusterElementMap)) {
            return;
        }

        if (!(clusterElementMap.get(TYPE) instanceof String type)) {
            for (Map.Entry<?, ?> entry : clusterElementMap.entrySet()) {
                collectUngatedTools(
                    entry.getValue(), connectionComponentNames, TOOLS.equals(entry.getKey()), ungatedSteps);
            }

            return;
        }

        if (isApprovalGateType(type)) {
            return;
        }

        if (tools && connectionComponentNames.contains(getComponentName(type))) {
            ungatedSteps.add(getTitle(clusterElementMap));
        }

        collectUngatedTools(clusterElementMap.get(CLUSTER_ELEMENTS), connectionComponentNames, false, ungatedSteps);
    }

    private static void collectGatedTools(@Nullable Object clusterElements, Set<String> approvalSteps) {
        if (clusterElements instanceof Collection<?> clusterElementCollection) {
            for (Object clusterElement : clusterElementCollection) {
                collectGatedTools(clusterElement, approvalSteps);
            }

            return;
        }

        if (!(clusterElements instanceof Map<?, ?> clusterElementMap)) {
            return;
        }

        if (clusterElementMap.get(TYPE) instanceof String) {
            approvalSteps.add(getTitle(clusterElementMap));

            return;
        }

        for (Object value : clusterElementMap.values()) {
            collectGatedTools(value, approvalSteps);
        }
    }

    private static String describeFinalStep(Workflow workflow, String finalStepType) {
        List<WorkflowTask> workflowTasks = workflow.getTasks();

        if (!workflowTasks.isEmpty()) {
            WorkflowTask lastWorkflowTask = workflowTasks.getLast();

            if (Objects.equals(lastWorkflowTask.getType(), finalStepType)) {
                return "Each run ends with the \"" + getTitle(lastWorkflowTask) + "\" step.";
            }
        }

        return "Each run ends without sending its result.";
    }

    private static String describeNextStep(ConnectedUserWorkflowDTO.Status status) {
        return switch (status) {
            case ACTIVE -> "Say \"run it now\" to test it.";
            case PAUSED -> "Say \"run it now\" to test it, or \"turn it on\" to start it.";
        };
    }

    private static String describeStatus(ConnectedUserWorkflowDTO.Status status) {
        return switch (status) {
            case ACTIVE -> " is updated. It is on and runs this version.";
            case PAUSED -> " is ready. It is not turned on yet.";
        };
    }

    private static String describeSchedule(String triggerName, Map<String, ?> parameters) {
        String time = formatTime(parameters.get(HOUR), parameters.get(MINUTE));
        String timezone = parameters.get(TIMEZONE) == null ? "" : " (" + parameters.get(TIMEZONE) + ")";

        return switch (triggerName) {
            case "everyDay" -> "Every " + formatDaysOfWeek(parameters.get(DAY_OF_WEEK)) + " at " + time + timezone;
            case "everyWeek" -> "Every " + formatDayOfWeek(parameters.get(DAY_OF_WEEK)) + " at " + time + timezone;
            case "everyMonth" -> "Every month on day " + parameters.get(DAY_OF_MONTH) + " at " + time + timezone;
            case "interval" -> "Every " + parameters.get(INTERVAL) + " " +
                formatTimeUnit(parameters.get(TIME_UNIT)) + timezone;
            case "cron" -> "On the schedule " + parameters.get(EXPRESSION) + timezone;
            default -> "On a schedule" + timezone;
        };
    }

    private static String describeTrigger(WorkflowTrigger workflowTrigger) {
        String type = workflowTrigger.getType();

        if (type == null || type.startsWith(MANUAL_TYPE_PREFIX)) {
            return "Runs when you start it.";
        }

        if (type.startsWith(SCHEDULE_TYPE_PREFIX)) {
            String[] typeParts = type.split("/");

            return describeSchedule(typeParts[typeParts.length - 1], workflowTrigger.getParameters()) + ".";
        }

        String label = workflowTrigger.getLabel();

        return "Runs on " + (StringUtils.isBlank(label) ? type : label) + ".";
    }

    private static String describeTriggers(Workflow workflow) {
        List<WorkflowTrigger> workflowTriggers = WorkflowTrigger.of(workflow);

        if (workflowTriggers.isEmpty()) {
            return "Runs when you start it.";
        }

        List<String> descriptions = new ArrayList<>();

        for (WorkflowTrigger workflowTrigger : workflowTriggers) {
            descriptions.add(describeTrigger(workflowTrigger));
        }

        return String.join(" ", descriptions);
    }

    private static String formatDayOfWeek(@Nullable Object value) {
        if (!(value instanceof Number number)) {
            return "week";
        }

        int dayNumber = number.intValue();

        if (dayNumber < 1 || dayNumber > 7) {
            return "week";
        }

        DayOfWeek dayOfWeek = dayNumber == 1 ? DayOfWeek.SUNDAY : DayOfWeek.of(dayNumber - 1);

        return dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH);
    }

    private static String formatDaysOfWeek(@Nullable Object value) {
        if (!(value instanceof Collection<?> days) || days.isEmpty() || days.size() == 7) {
            return "day";
        }

        List<String> dayNames = new ArrayList<>();

        for (Object day : days) {
            dayNames.add(formatDayOfWeek(day));
        }

        return String.join(", ", dayNames);
    }

    private static String formatTime(@Nullable Object hour, @Nullable Object minute) {
        int hourValue = hour instanceof Number hourNumber ? hourNumber.intValue() : 0;
        int minuteValue = minute instanceof Number minuteNumber ? minuteNumber.intValue() : 0;

        return "%02d:%02d".formatted(hourValue, minuteValue);
    }

    private static String formatTimeUnit(@Nullable Object value) {
        int timeUnit = value instanceof Number number ? number.intValue() : 0;

        return switch (timeUnit) {
            case 1 -> "minutes";
            case 2 -> "hours";
            case 3 -> "days";
            case 4 -> "months";
            default -> "units";
        };
    }

    private static String getComponentName(String type) {
        int separatorIndex = type.indexOf('/');

        return separatorIndex < 0 ? type : type.substring(0, separatorIndex);
    }

    private static Set<String> getUngatedConnectedSteps(Workflow workflow, Set<String> connectionComponentNames) {
        Set<String> ungatedSteps = new LinkedHashSet<>();
        Set<String> ungatedTools = new LinkedHashSet<>();

        for (WorkflowTask workflowTask : workflow.getTasks(true)) {
            String type = workflowTask.getType();

            if (type != null && !type.startsWith(APPROVAL_TYPE_PREFIX) &&
                connectionComponentNames.contains(getComponentName(type))) {

                ungatedSteps.add(getTitle(workflowTask));
            }

            Map<String, ?> extensions = workflowTask.getExtensions();

            collectUngatedTools(extensions.get(CLUSTER_ELEMENTS), connectionComponentNames, false, ungatedTools);
        }

        ungatedSteps.addAll(ungatedTools);

        return ungatedSteps;
    }

    private static Set<String> getApprovalSteps(Workflow workflow) {
        Set<String> approvalSteps = new LinkedHashSet<>();

        for (WorkflowTask workflowTask : workflow.getTasks(true)) {
            String type = workflowTask.getType();

            if (type != null && type.startsWith(APPROVAL_TYPE_PREFIX)) {
                approvalSteps.add(getTitle(workflowTask));
            }

            Map<String, ?> extensions = workflowTask.getExtensions();

            collectApprovalGateTools(extensions.get(CLUSTER_ELEMENTS), approvalSteps);
        }

        return approvalSteps;
    }

    private static String getTitle(Map<?, ?> clusterElement) {
        Object label = clusterElement.get(LABEL);

        if (label instanceof String labelString && !labelString.isBlank()) {
            return labelString;
        }

        return String.valueOf(clusterElement.get(NAME));
    }

    private static String getTitle(WorkflowTask workflowTask) {
        String label = workflowTask.getLabel();

        return StringUtils.isBlank(label) ? workflowTask.getName() : label;
    }

    private static boolean isApprovalGateType(String type) {
        String[] typeParts = type.split("/");

        return typeParts.length == 3 && APPROVAL_TOOL_GATE_NAME.equals(typeParts[2]);
    }
}
