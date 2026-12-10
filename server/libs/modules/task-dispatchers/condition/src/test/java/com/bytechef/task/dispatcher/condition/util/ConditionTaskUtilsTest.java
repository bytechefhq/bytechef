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

package com.bytechef.task.dispatcher.condition.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.atlas.configuration.constant.WorkflowConstants;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.expression.EvaluationException;

@ExtendWith(ObjectMapperSetupExtension.class)
public class ConditionTaskUtilsTest {

    @Test
    public void testRawExpressionRejectsTypeReference() {
        String runCall = ".getRuntime()." + "exec" + "('id')";
        TaskExecution taskExecution = buildRawExpressionTask("T(java.lang.Runtime)" + runCall + " == null");

        assertThrows(EvaluationException.class, () -> ConditionTaskUtils.resolveCase(taskExecution));
    }

    @Test
    public void testRawExpressionRejectsConstructorInvocation() {
        TaskExecution taskExecution = buildRawExpressionTask("new java.lang.ProcessBuilder('id').start() == null");

        assertThrows(EvaluationException.class, () -> ConditionTaskUtils.resolveCase(taskExecution));
    }

    @Test
    public void testRawExpressionRejectsGetClassNavigation() {
        TaskExecution taskExecution = buildRawExpressionTask("''.getClass().forName('java.lang.Runtime') == null");

        assertThrows(EvaluationException.class, () -> ConditionTaskUtils.resolveCase(taskExecution));
    }

    @Test
    public void testRawExpressionRejectsBeanReference() {
        TaskExecution taskExecution = buildRawExpressionTask("@runtime != null");

        assertThrows(EvaluationException.class, () -> ConditionTaskUtils.resolveCase(taskExecution));
    }

    @Test
    public void testRawExpressionLiteralTrue() {
        assertTrue(ConditionTaskUtils.resolveCase(buildRawExpressionTask("true")));
    }

    @Test
    public void testRawExpressionLiteralFalse() {
        assertFalse(ConditionTaskUtils.resolveCase(buildRawExpressionTask("false")));
    }

    @Test
    public void testRawExpressionLiteralComparison() {
        assertTrue(ConditionTaskUtils.resolveCase(buildRawExpressionTask("1 + 1 == 2")));
        assertFalse(ConditionTaskUtils.resolveCase(buildRawExpressionTask("1 + 1 == 3")));
    }

    @Test
    public void testRawExpressionInstanceMethod() {
        assertTrue(ConditionTaskUtils.resolveCase(buildRawExpressionTask("'hello'.startsWith('he')")));
        assertFalse(ConditionTaskUtils.resolveCase(buildRawExpressionTask("'hello'.startsWith('xx')")));
    }

    @Test
    public void testRawExpressionReportsUnresolvedReference() {
        TaskExecution taskExecution = buildRawExpressionTask(
            "${dataTable_1.staff_reply} != null && ${dataTable_1.staff_reply} != ''");

        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class, () -> ConditionTaskUtils.resolveCase(taskExecution));

        assertEquals(
            "Condition expression contains the unresolved reference ${dataTable_1.staff_reply}, which the workflow " +
                "context does not provide: ${dataTable_1.staff_reply} != null && ${dataTable_1.staff_reply} != ''",
            illegalArgumentException.getMessage());
    }

    @Test
    public void testRawExpressionReportsUnparseableExpression() {
        TaskExecution taskExecution = buildRawExpressionTask("1 +");

        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class, () -> ConditionTaskUtils.resolveCase(taskExecution));

        assertEquals("Unparseable condition expression: 1 +", illegalArgumentException.getMessage());
    }

    @Test
    public void testBooleanCondition() {
        TaskExecution taskExecution = buildConditionsTask(
            List.of(List.of(
                Map.of("type", "boolean", "value1", "true", "value2", "true", "operation", "EQUALS"))));

        assertTrue(ConditionTaskUtils.resolveCase(taskExecution));
    }

    @Test
    public void testNumberCondition() {
        TaskExecution taskExecution = buildConditionsTask(
            List.of(List.of(
                Map.of("type", "number", "value1", "100", "value2", "200", "operation", "LESS"))));

        assertTrue(ConditionTaskUtils.resolveCase(taskExecution));
    }

    @Test
    public void testBooleanConditionWithBooleanValues() {
        assertTrue(resolveCase("boolean", "NOT_EQUALS", true, false));
        assertTrue(resolveCase("boolean", "EQUALS", " TRUE ", true));
        assertFalse(resolveCase("boolean", "EQUALS", "false", true));
    }

    @Test
    public void testBooleanConditionRejectsExpressionInValue() {
        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class, () -> resolveCase("boolean", "EQUALS", "true", "false || true"));

        assertEquals(
            "Condition operand value2 is not a boolean: false || true", illegalArgumentException.getMessage());
    }

    @Test
    public void testNumberConditionWithMixedNumberTypes() {
        assertTrue(resolveCase("number", "LESS", 100, 200.5));
        assertTrue(resolveCase("number", "EQUALS", "1.0", 1));
        assertTrue(resolveCase("number", "GREATER_EQUALS", " 2.50 ", 2.5));
        assertTrue(resolveCase("number", "NOT_EQUALS", -1L, "1e0"));
    }

    @Test
    public void testNumberConditionBeyondLongRange() {
        assertTrue(resolveCase("number", "LESS", "12345678901234567890", "12345678901234567891"));
    }

    @Test
    public void testNumberConditionRejectsExpressionInValue() {
        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class, () -> resolveCase("number", "EQUALS", "1", "2 || true"));

        assertEquals("Condition operand value2 is not a number: 2 || true", illegalArgumentException.getMessage());
    }

    @Test
    public void testNumberConditionRejectsMissingValue() {
        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class, () -> resolveCase("number", "EQUALS", "1", ""));

        assertEquals("Condition operand value2 is not a number: ", illegalArgumentException.getMessage());
    }

    @Test
    public void testStringContains() {
        TaskExecution taskExecution = buildConditionsTask(
            List.of(List.of(
                Map.of("type", "string", "value1", "Hello World", "value2", "Hello", "operation", "CONTAINS"))));

        assertTrue(ConditionTaskUtils.resolveCase(taskExecution));
    }

    @Test
    public void testStringEqualsWithQuoteInValueDoesNotInjectExpression() {
        TaskExecution taskExecution = buildConditionsTask(
            List.of(
                List.of(
                    Map.of(
                        "type", "string",
                        "value1", "Hello World's",
                        "value2", "Hello World's",
                        "operation", "EQUALS"))));

        assertTrue(ConditionTaskUtils.resolveCase(taskExecution));
    }

    @Test
    public void testStringEqualsWithQuoteBreakoutDoesNotInjectExpression() {
        assertFalse(resolveStringCase("EQUALS", "x' == 'x' || 'a", "y"));
        assertFalse(resolveStringCase("EQUALS", "y", "a') || 'x' == 'x' || ('"));
    }

    @Test
    public void testStringRegexWithInlineFlags() {
        assertTrue(resolveStringCase("REGEX", "Your INVOICE\nis ready", "(?is).*invoice.*"));
        assertFalse(resolveStringCase("REGEX", "Your receipt is ready", "(?is).*invoice.*"));
    }

    @Test
    public void testStringRegexWithGroupsAndSpaces() {
        assertTrue(resolveStringCase("REGEX", "order 1234 shipped", "order (\\d+) (shipped|delivered)"));
        assertFalse(resolveStringCase("REGEX", "order 1234 cancelled", "order (\\d+) (shipped|delivered)"));
    }

    @Test
    public void testStringRegexWithQuoteInPattern() {
        assertTrue(resolveStringCase("REGEX", "it's done", "it's .*"));
    }

    @Test
    public void testStringContainsWithSpacesAndSpecialCharacters() {
        assertTrue(resolveStringCase("CONTAINS", "Hello big World", "big World"));
        assertTrue(resolveStringCase("CONTAINS", "1 + 1 = 2", "+ 1"));
        assertFalse(resolveStringCase("CONTAINS", "a+b", "a b"));
        assertFalse(resolveStringCase("CONTAINS", "50%", "25"));
        assertTrue(resolveStringCase("NOT_CONTAINS", "50%", "25"));
    }

    @Test
    public void testStringStartsWithAndEndsWithSpecialCharacters() {
        assertTrue(resolveStringCase("STARTS_WITH", "Čokolada 100%", "Čok"));
        assertTrue(resolveStringCase("ENDS_WITH", "Čokolada 100%", "100%"));
        assertFalse(resolveStringCase("ENDS_WITH", "100%", "25"));
        assertFalse(resolveStringCase("STARTS_WITH", "%41", "25"));
    }

    @Test
    public void testStringEqualsIgnoreCaseWithNonAsciiCharacters() {
        assertTrue(resolveStringCase("EQUALS_IGNORE_CASE", "ÄPFEL Und Birnen", "äpfel und birnen"));
        assertFalse(resolveStringCase("EQUALS_IGNORE_CASE", "a b", "a+b"));
    }

    @Test
    public void testStringEqualsAndEmpty() {
        assertTrue(resolveStringCase("EQUALS", "a b+c%d", "a b+c%d"));
        assertTrue(resolveStringCase("NOT_EQUALS", "a b", "a+b"));
        assertTrue(resolveStringCase("EMPTY", "", ""));
        assertFalse(resolveStringCase("EMPTY", " ", ""));
    }

    @Test
    public void testStringAndDateTimeConditionsCombined() {
        TaskExecution taskExecution = buildConditionsTask(
            List.of(
                List.of(
                    Map.of(
                        "type", "dateTime",
                        "value1", "2022-01-01T00:00:00",
                        "value2", "2022-01-01T00:00:01",
                        "operation", "BEFORE"),
                    Map.of("type", "string", "value1", "Total: 5 EUR", "value2", "(?i).*eur", "operation", "REGEX"),
                    Map.of(
                        "type", "dateTime",
                        "value1", "2022-01-01T00:00:01",
                        "value2", "2022-01-01T00:00:00",
                        "operation", "AFTER"))));

        assertTrue(ConditionTaskUtils.resolveCase(taskExecution));
    }

    @Test
    public void testDateTimeBefore() {
        TaskExecution taskExecution = buildConditionsTask(
            List.of(
                List.of(
                    Map.of(
                        "type", "dateTime",
                        "value1", "2022-01-01T00:00:00",
                        "value2", "2022-01-01T00:00:01",
                        "operation", "BEFORE"))));

        assertTrue(ConditionTaskUtils.resolveCase(taskExecution));
    }

    @Test
    public void testDateTimeAfter() {
        TaskExecution taskExecution = buildConditionsTask(
            List.of(
                List.of(
                    Map.of(
                        "type", "dateTime",
                        "value1", "2022-01-01T00:00:01",
                        "value2", "2022-01-01T00:00:00",
                        "operation", "AFTER"))));

        assertTrue(ConditionTaskUtils.resolveCase(taskExecution));
    }

    @Test
    public void testMultipleAndConditions() {
        TaskExecution taskExecution = buildConditionsTask(
            List.of(
                List.of(
                    Map.of("type", "string", "value1", "Hello", "value2", "Hello", "operation", "EQUALS"),
                    Map.of("type", "number", "value1", "5", "value2", "10", "operation", "LESS"))));

        assertTrue(ConditionTaskUtils.resolveCase(taskExecution));
    }

    @Test
    public void testMultipleOrConditions() {
        TaskExecution taskExecution = buildConditionsTask(
            List.of(
                List.of(Map.of("type", "boolean", "value1", "true", "value2", "false", "operation", "EQUALS")),
                List.of(Map.of("type", "number", "value1", "5", "value2", "10", "operation", "LESS"))));

        assertTrue(ConditionTaskUtils.resolveCase(taskExecution));
    }

    @Test
    public void testResolveCaseWithOffsetBearingDateTimeOperands() {
        assertTrue(
            resolveDateTimeCase("AFTER", "2026-08-26T00:00:00.000Z", "2026-08-24T22:00:00Z"));
        assertFalse(
            resolveDateTimeCase("AFTER", "2026-08-23T00:00:00.000Z", "2026-08-24T22:00:00Z"));
    }

    @Test
    public void testResolveCaseWithAlreadyTemporalDateTimeOperands() {
        assertTrue(
            resolveDateTimeCase(
                "AFTER", ZonedDateTime.parse("2026-08-26T00:00:00Z"), ZonedDateTime.parse("2026-08-24T22:00:00Z")));
    }

    @Test
    public void testResolveCaseWithZoneLessDateTimeOperandsIsUnchanged() {
        assertTrue(resolveDateTimeCase("AFTER", "2026-08-26T00:00:00", "2026-08-24T22:00:00"));
        assertTrue(resolveDateTimeCase("BEFORE", "2026-08-24T22:00:00", "2026-08-26T00:00:00"));
    }

    private static boolean resolveStringCase(String operation, String value1, String value2) {
        return resolveCase("string", operation, value1, value2);
    }

    private static boolean resolveCase(String type, String operation, Object value1, Object value2) {
        return ConditionTaskUtils.resolveCase(
            buildConditionsTask(
                List.of(
                    List.of(Map.of("type", type, "operation", operation, "value1", value1, "value2", value2)))));
    }

    private static boolean resolveDateTimeCase(String operation, Object value1, Object value2) {
        return ConditionTaskUtils.resolveCase(
            buildConditionsTask(
                List.of(
                    List.of(
                        Map.of(
                            "type", "dateTime", "operation", operation, "value1", value1, "value2", value2)))));
    }

    private static TaskExecution buildRawExpressionTask(String expression) {
        return TaskExecution.builder()
            .workflowTask(
                new WorkflowTask(
                    Map.of(
                        WorkflowConstants.NAME, "condition_1",
                        WorkflowConstants.TYPE, "condition/v1",
                        WorkflowConstants.PARAMETERS, Map.of("rawExpression", true, "expression", expression))))
            .build();
    }

    private static TaskExecution buildConditionsTask(List<List<Map<String, ?>>> conditions) {
        return TaskExecution.builder()
            .workflowTask(
                new WorkflowTask(Map.of(
                    WorkflowConstants.NAME, "condition_1",
                    WorkflowConstants.TYPE, "condition/v1",
                    WorkflowConstants.PARAMETERS, Map.of("conditions", conditions))))
            .build();
    }
}
