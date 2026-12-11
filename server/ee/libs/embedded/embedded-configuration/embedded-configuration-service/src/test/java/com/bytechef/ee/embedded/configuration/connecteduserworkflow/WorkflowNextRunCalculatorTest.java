/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowNextRunCalculatorTest {

    private static final Instant NOW = Instant.parse("2026-12-02T10:30:00Z");

    @Test
    void testCronHonorsTimezone() {
        Workflow workflow =
            workflow("schedule/v1/cron", "{\"expression\":\"0 9 * * *\",\"timezone\":\"Europe/Zagreb\"}");

        assertThat(WorkflowNextRunCalculator.calculate(workflow, NOW)).isEqualTo(Instant.parse("2026-12-03T08:00:00Z"));
    }

    @Test
    void testCronAcceptsQuestionMarkField() {
        Workflow workflow = workflow("schedule/v1/cron", "{\"expression\":\"15 11 ? * *\",\"timezone\":\"UTC\"}");

        assertThat(WorkflowNextRunCalculator.calculate(workflow, NOW)).isEqualTo(Instant.parse("2026-12-02T11:15:00Z"));
    }

    @Test
    void testEveryDayUsesSelectedDays() {
        Workflow workflow = workflow(
            "schedule/v1/everyDay", "{\"hour\":9,\"minute\":0,\"dayOfWeek\":[2],\"timezone\":\"UTC\"}");

        assertThat(WorkflowNextRunCalculator.calculate(workflow, NOW)).isEqualTo(Instant.parse("2026-12-07T09:00:00Z"));
    }

    @Test
    void testEveryDayWithAllDaysRunsTomorrow() {
        Workflow workflow = workflow(
            "schedule/v1/everyDay", "{\"hour\":9,\"minute\":0,\"dayOfWeek\":[1,2,3,4,5,6,7],\"timezone\":\"UTC\"}");

        assertThat(WorkflowNextRunCalculator.calculate(workflow, NOW)).isEqualTo(Instant.parse("2026-12-03T09:00:00Z"));
    }

    @Test
    void testEveryWeekHonorsTimezone() {
        Workflow workflow = workflow(
            "schedule/v1/everyWeek", "{\"hour\":9,\"minute\":0,\"dayOfWeek\":6,\"timezone\":\"Europe/Zagreb\"}");

        assertThat(WorkflowNextRunCalculator.calculate(workflow, NOW)).isEqualTo(Instant.parse("2026-12-04T08:00:00Z"));
    }

    @Test
    void testEveryMonthRunsOnDayOfMonth() {
        Workflow workflow = workflow(
            "schedule/v1/everyMonth", "{\"hour\":8,\"minute\":15,\"dayOfMonth\":15,\"timezone\":\"UTC\"}");

        assertThat(WorkflowNextRunCalculator.calculate(workflow, NOW)).isEqualTo(Instant.parse("2026-12-15T08:15:00Z"));
    }

    @Test
    void testIntervalInMinutes() {
        Workflow workflow = workflow("schedule/v1/interval", "{\"interval\":15,\"timeUnit\":1,\"timezone\":\"UTC\"}");

        assertThat(WorkflowNextRunCalculator.calculate(workflow, NOW)).isEqualTo(Instant.parse("2026-12-02T10:45:00Z"));
    }

    @Test
    void testIntervalInHours() {
        Workflow workflow = workflow("schedule/v1/interval", "{\"interval\":2,\"timeUnit\":2,\"timezone\":\"UTC\"}");

        assertThat(WorkflowNextRunCalculator.calculate(workflow, NOW)).isEqualTo(Instant.parse("2026-12-02T12:00:00Z"));
    }

    @Test
    void testIntervalInDays() {
        Workflow workflow = workflow("schedule/v1/interval", "{\"interval\":5,\"timeUnit\":3,\"timezone\":\"UTC\"}");

        assertThat(WorkflowNextRunCalculator.calculate(workflow, NOW)).isEqualTo(Instant.parse("2026-12-06T00:00:00Z"));
    }

    @Test
    void testIntervalInMonths() {
        Workflow workflow = workflow("schedule/v1/interval", "{\"interval\":3,\"timeUnit\":4,\"timezone\":\"UTC\"}");

        assertThat(WorkflowNextRunCalculator.calculate(workflow, NOW)).isEqualTo(Instant.parse("2027-01-01T00:00:00Z"));
    }

    @Test
    void testManualTriggerHasNoNextRun() {
        assertThat(WorkflowNextRunCalculator.calculate(workflow("manual/v1/manual", "{}"), NOW)).isNull();
    }

    @Test
    void testUnknownTimezoneHasNoNextRun() {
        Workflow workflow =
            workflow("schedule/v1/cron", "{\"expression\":\"0 9 * * *\",\"timezone\":\"Nowhere/Land\"}");

        assertThat(WorkflowNextRunCalculator.calculate(workflow, NOW)).isNull();
    }

    private static Workflow workflow(String type, String parameters) {
        return new Workflow(
            "{\"label\":\"Digest\",\"triggers\":[{\"name\":\"trigger_1\",\"type\":\"" + type +
                "\",\"parameters\":" + parameters + "}],\"tasks\":[]}",
            Workflow.Format.JSON);
    }
}
