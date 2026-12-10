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

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
final class ScalarOperandParser {

    private ScalarOperandParser() {
    }

    static Boolean parseBoolean(@Nullable Object operand, String operandName) {
        if (operand instanceof Boolean booleanOperand) {
            return booleanOperand;
        }

        if (operand instanceof String text) {
            String trimmedText = text.trim();

            if (trimmedText.equalsIgnoreCase("true")) {
                return Boolean.TRUE;
            }

            if (trimmedText.equalsIgnoreCase("false")) {
                return Boolean.FALSE;
            }
        }

        throw new IllegalArgumentException("Condition operand " + operandName + " is not a boolean: " + operand);
    }

    static BigDecimal parseNumber(@Nullable Object operand, String operandName) {
        if (operand instanceof BigDecimal bigDecimal) {
            return bigDecimal;
        }

        if (operand instanceof Number || operand instanceof String) {
            String text = String.valueOf(operand);

            try {
                return new BigDecimal(text.trim());
            } catch (NumberFormatException numberFormatException) {
                throw new IllegalArgumentException(
                    "Condition operand " + operandName + " is not a number: " + operand, numberFormatException);
            }
        }

        throw new IllegalArgumentException("Condition operand " + operandName + " is not a number: " + operand);
    }
}
