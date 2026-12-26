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

package com.bytechef.platform.data.table.domain;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class NumberColumnValues {

    private static final int MAX_LENGTH = 1000;
    private static final int MAX_BIT_LENGTH = 3322;
    private static final int PRECISION = 38;
    private static final int SCALE = 9;

    private NumberColumnValues() {
    }

    public static boolean isTooLong(Object rawValue) {
        if (rawValue instanceof BigDecimal decimal) {
            BigInteger unscaledValue = decimal.unscaledValue();

            return unscaledValue.bitLength() > MAX_BIT_LENGTH;
        }

        if (rawValue instanceof BigInteger integer) {
            return integer.bitLength() > MAX_BIT_LENGTH;
        }

        String text = String.valueOf(rawValue);

        return text.length() > MAX_LENGTH;
    }

    public static @Nullable Long toLong(Object rawValue) {
        BigDecimal decimal = toDecimal(rawValue);

        if (decimal == null) {
            return null;
        }

        try {
            return decimal.longValueExact();
        } catch (ArithmeticException arithmeticException) {
            return null;
        }
    }

    public static @Nullable BigDecimal toNumber(Object rawValue) {
        BigDecimal decimal = toDecimal(rawValue);

        if (decimal == null) {
            return null;
        }

        if (decimal.signum() == 0) {
            return BigDecimal.ZERO;
        }

        BigDecimal roundedDecimal = decimal.setScale(SCALE, RoundingMode.HALF_UP);

        return roundedDecimal.precision() > PRECISION ? null : decimal;
    }

    private static @Nullable BigDecimal toDecimal(Object rawValue) {
        if (isTooLong(rawValue)) {
            return null;
        }

        BigDecimal decimal;

        if (rawValue instanceof BigDecimal rawDecimal) {
            decimal = rawDecimal;
        } else {
            String text = String.valueOf(rawValue);

            try {
                decimal = new BigDecimal(text.trim());
            } catch (NumberFormatException numberFormatException) {
                return null;
            }
        }

        return decimal.scale() > MAX_LENGTH || decimal.scale() < -MAX_LENGTH ? null : decimal;
    }
}
