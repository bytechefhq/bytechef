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

import static com.bytechef.task.dispatcher.condition.constant.ConditionTaskDispatcherConstants.EXPRESSION;
import static com.bytechef.task.dispatcher.condition.constant.ConditionTaskDispatcherConstants.RAW_EXPRESSION;

import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.task.dispatcher.condition.constant.ConditionTaskDispatcherConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.ParseException;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.SimpleEvaluationContext;
import tools.jackson.core.type.TypeReference;

/**
 * @author Matija Petanjek
 */
public class ConditionTaskUtils {

    private static final ExpressionParser EXPRESSION_PARSER = new SpelExpressionParser();
    private static final Pattern UNRESOLVED_ACCESSOR_PATTERN = Pattern.compile("\\$\\{[^}]*}");
    private static final Map<String, Map<String, String>> CONDITION_TEMPLATES = new HashMap<>();

    static {
        CONDITION_TEMPLATES.put(
            ConditionTaskDispatcherConstants.BOOLEAN,
            Map.ofEntries(
                Map.entry(ConditionTaskDispatcherConstants.Operation.EQUALS.name(), "${value1} == ${value2}"),
                Map.entry(ConditionTaskDispatcherConstants.Operation.NOT_EQUALS.name(), "${value1} != ${value2}")));

        CONDITION_TEMPLATES.put(
            ConditionTaskDispatcherConstants.DATE_TIME,
            Map.ofEntries(
                Map.entry(
                    ConditionTaskDispatcherConstants.Operation.AFTER.name(),
                    "${value1}.isAfter(${value2})"),
                Map.entry(
                    ConditionTaskDispatcherConstants.Operation.BEFORE.name(),
                    "${value1}.isBefore(${value2})")));

        CONDITION_TEMPLATES.put(
            ConditionTaskDispatcherConstants.NUMBER,
            Map.ofEntries(
                Map.entry(ConditionTaskDispatcherConstants.Operation.EQUALS.name(), "${value1} == ${value2}"),
                Map.entry(ConditionTaskDispatcherConstants.Operation.NOT_EQUALS.name(), "${value1} != ${value2}"),
                Map.entry(ConditionTaskDispatcherConstants.Operation.GREATER.name(), "${value1} > ${value2}"),
                Map.entry(ConditionTaskDispatcherConstants.Operation.LESS.name(), "${value1} < ${value2}"),
                Map.entry(ConditionTaskDispatcherConstants.Operation.GREATER_EQUALS.name(), "${value1} >= ${value2}"),
                Map.entry(ConditionTaskDispatcherConstants.Operation.LESS_EQUALS.name(), "${value1} <= ${value2}")));

        CONDITION_TEMPLATES.put(
            ConditionTaskDispatcherConstants.STRING,
            Map.ofEntries(
                Map.entry(ConditionTaskDispatcherConstants.Operation.EQUALS.name(), "${value1}.equals(${value2})"),
                Map.entry(
                    ConditionTaskDispatcherConstants.Operation.EQUALS_IGNORE_CASE.name(),
                    "${value1}.equalsIgnoreCase(${value2})"),
                Map.entry(
                    ConditionTaskDispatcherConstants.Operation.NOT_EQUALS.name(), "!${value1}.equals(${value2})"),
                Map.entry(
                    ConditionTaskDispatcherConstants.Operation.CONTAINS.name(), "${value1}.contains(${value2})"),
                Map.entry(
                    ConditionTaskDispatcherConstants.Operation.NOT_CONTAINS.name(), "!${value1}.contains(${value2})"),
                Map.entry(
                    ConditionTaskDispatcherConstants.Operation.STARTS_WITH.name(), "${value1}.startsWith(${value2})"),
                Map.entry(
                    ConditionTaskDispatcherConstants.Operation.ENDS_WITH.name(), "${value1}.endsWith(${value2})"),
                Map.entry(ConditionTaskDispatcherConstants.Operation.EMPTY.name(), "${value1}.isEmpty()"),
                Map.entry(ConditionTaskDispatcherConstants.Operation.REGEX.name(), "${value1} matches ${value2}")));
    }

    public static boolean resolveCase(TaskExecution conditionTaskExecution) {
        return resolveCase(conditionTaskExecution.getParameters());
    }

    @SuppressFBWarnings({
        "SPEL_INJECTION", "REDOS"
    })
    public static boolean resolveCase(Map<String, ?> parameters) {
        Map<String, Object> variables = new LinkedHashMap<>();
        String expression;

        if (MapUtils.getBoolean(parameters, RAW_EXPRESSION, false)) {
            expression = MapUtils.getString(parameters, EXPRESSION);
        } else {
            List<List<Map<String, ?>>> conditions = MapUtils.getList(
                parameters, ConditionTaskDispatcherConstants.CONDITIONS, new TypeReference<>() {},
                Collections.emptyList());

            List<String> conditionExpressions = new ArrayList<>();

            for (List<Map<String, ?>> andConditions : conditions) {
                conditionExpressions.add(String.join(" && ", getConditionExpressions(andConditions, variables)));
            }

            expression = String.join(" || ", conditionExpressions);
        }

        EvaluationContext evaluationContext = SimpleEvaluationContext.forReadOnlyDataBinding()
            .withInstanceMethods()
            .build();

        variables.forEach(evaluationContext::setVariable);

        Expression parsedExpression;

        try {
            parsedExpression = EXPRESSION_PARSER.parseExpression(expression);
        } catch (ParseException parseException) {
            throw new IllegalArgumentException(getParseErrorMessage(expression), parseException);
        }

        Boolean result = parsedExpression.getValue(evaluationContext, Boolean.class);

        return result != null && result;
    }

    private static String getParseErrorMessage(String expression) {
        Matcher matcher = UNRESOLVED_ACCESSOR_PATTERN.matcher(expression);

        if (matcher.find()) {
            return "Condition expression contains the unresolved reference " + matcher.group() +
                ", which the workflow context does not provide: " + expression;
        }

        return "Unparseable condition expression: " + expression;
    }

    private static List<String> getConditionExpressions(
        List<Map<String, ?>> conditions, Map<String, Object> variables) {

        List<String> conditionExpressions = new ArrayList<>();

        for (Map<String, ?> condition : conditions) {
            String operandType = MapUtils.getRequiredString(condition, "type");

            String conditionTemplate = CONDITION_TEMPLATES
                .get(operandType)
                .get(MapUtils.getRequiredString(condition, ConditionTaskDispatcherConstants.OPERATION));

            String variableName1 = "operand" + variables.size();
            String variableName2 = "operand" + (variables.size() + 1);

            variables.put(
                variableName1, getOperand(condition, operandType, ConditionTaskDispatcherConstants.VALUE_1));
            variables.put(
                variableName2, getOperand(condition, operandType, ConditionTaskDispatcherConstants.VALUE_2));

            conditionExpressions.add(
                conditionTemplate
                    .replace("${value1}", "#" + variableName1)
                    .replace("${value2}", "#" + variableName2));
        }

        return conditionExpressions;
    }

    private static Object getOperand(Map<String, ?> condition, String operandType, String operandName) {
        return switch (operandType) {
            case ConditionTaskDispatcherConstants.BOOLEAN -> ScalarOperandParser.parseBoolean(
                MapUtils.get(condition, operandName), operandName);
            case ConditionTaskDispatcherConstants.DATE_TIME -> DateTimeOperandParser.parse(
                MapUtils.get(condition, operandName), operandName);
            case ConditionTaskDispatcherConstants.NUMBER -> ScalarOperandParser.parseNumber(
                MapUtils.get(condition, operandName), operandName);
            case ConditionTaskDispatcherConstants.STRING -> MapUtils.getString(condition, operandName, "");
            default -> throw new IllegalArgumentException("Unsupported condition operand type: " + operandType);
        };
    }
}
