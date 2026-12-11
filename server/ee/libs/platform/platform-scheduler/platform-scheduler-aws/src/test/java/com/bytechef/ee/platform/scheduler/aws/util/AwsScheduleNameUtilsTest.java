/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.scheduler.aws.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AwsScheduleNameUtilsTest {

    private static final String WORKFLOW_EXECUTION_ID =
        "cHVibGljOjA6MTA1MDoxMTExMTExMS0xMTExLTExMTEtMTExMS0xMTExMTExMTExMTE6dHJpZ2dlcl8x";

    @Test
    void testGetScheduleNameKeepsTheNamesOfSchedulesAlreadyCreatedInAws() {
        assertEquals(
            "ScheduleTrigger_b96fbed6d55703fdcfd8221ad900322c",
            AwsScheduleNameUtils.getScheduleName("ScheduleTrigger", WORKFLOW_EXECUTION_ID));
        assertEquals(
            "PollingTrigger_b96fbed6d55703fdcfd8221ad900322c",
            AwsScheduleNameUtils.getScheduleName("PollingTrigger", WORKFLOW_EXECUTION_ID));
        assertEquals(
            "DynamicWebhookTriggerRefresh_b96fbed6d55703fdcfd8221ad900322c",
            AwsScheduleNameUtils.getScheduleName("DynamicWebhookTriggerRefresh", WORKFLOW_EXECUTION_ID));
    }

    @Test
    void testGetLegacyScheduleNameMatchesTheNameUsedBeforeHashing() {
        assertEquals(
            "ScheduleTriggercHVibGljOjA6MTA1",
            AwsScheduleNameUtils.getLegacyScheduleName("ScheduleTrigger", WORKFLOW_EXECUTION_ID));
    }
}
