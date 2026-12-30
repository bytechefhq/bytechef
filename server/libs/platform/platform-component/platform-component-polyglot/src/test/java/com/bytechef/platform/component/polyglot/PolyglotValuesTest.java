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

package com.bytechef.platform.component.polyglot;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.proxy.ProxyObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Timeout(120)
public class PolyglotValuesTest {

    private static final String LANGUAGE_ID = "js";

    @Test
    public void testCopyRoundTripMap() {
        Map<String, Object> input = Map.of("name", "ByteChef", "count", 3);

        Object result = roundTrip(input);

        assertThat(result).isInstanceOf(Map.class);

        @SuppressWarnings("unchecked")
        Map<String, Object> resultMap = (Map<String, Object>) result;

        assertThat(resultMap.get("name")).isEqualTo("ByteChef");
        assertThat(((Number) resultMap.get("count")).intValue()).isEqualTo(3);
    }

    @Test
    public void testToLogMessageKeepsAStringAndWritesAnObjectAsJson() {
        Object messages = PolyglotSandbox.call(LANGUAGE_ID, context -> List.of(
            PolyglotValues.toLogMessage(context.eval(LANGUAGE_ID, "'task ran'")),
            PolyglotValues.toLogMessage(context.eval(LANGUAGE_ID, "({status: 200})")),
            PolyglotValues.toLogMessage(context.eval(LANGUAGE_ID, "[1, 2]")),
            PolyglotValues.toLogMessage(context.eval(LANGUAGE_ID, "42")),
            PolyglotValues.toLogMessage(context.eval(LANGUAGE_ID, "null"))));

        assertThat(messages).isEqualTo(List.of("task ran", "{\"status\":200}", "[1,2]", "42", "null"));
    }

    @Test
    public void testToLogMessageWritesAHostProxyObjectAsJson() {
        String message = PolyglotSandbox.call(
            LANGUAGE_ID, context -> PolyglotValues.toLogMessage(
                context.asValue(ProxyObject.fromMap(Map.of("status", 200)))));

        assertThat(message).isEqualTo("{\"status\":200}");
    }

    @Test
    public void testCopyRoundTripList() {
        List<Object> input = List.of("a", "b", "c");

        Object result = roundTrip(input);

        assertThat(result).isInstanceOf(List.class);

        @SuppressWarnings("unchecked")
        List<Object> resultList = (List<Object>) result;

        assertThat(resultList).containsExactly("a", "b", "c");
    }

    @Test
    public void testCopyRoundTripInstant() {
        Instant input = Instant.parse("2024-01-01T00:00:00Z");

        Object result = roundTrip(input);

        assertThat(result).isInstanceOf(LocalDate.class);
        assertThat(result).isEqualTo(LocalDate.of(2024, 1, 1));
    }

    @Test
    public void testCopyRoundTripByteArray() {
        byte[] input = "hello".getBytes(StandardCharsets.UTF_8);

        Object result = roundTrip(input);

        assertThat(result).isEqualTo(Base64.getEncoder()
            .encodeToString(input));
    }

    @Test
    public void testGuestMapSupportsPythonDictSubscript() {
        assertThat(evalWithGuestMap("python", "def f(value):\n    return value['name']")).isEqualTo("ByteChef");
    }

    @Test
    public void testGuestMapSupportsPythonAttributeAccess() {
        assertThat(evalWithGuestMap("python", "def f(value):\n    return value.name")).isEqualTo("ByteChef");
        assertThat(evalWithGuestMap("python", "def f(value):\n    return value.nested.inner")).isEqualTo("deep");
    }

    @Test
    public void testGuestMapSupportsPythonDictProtocol() {
        assertThat(evalWithGuestMap("python", "def f(value):\n    return dict(value)['name']"))
            .isEqualTo("ByteChef");
        assertThat(evalWithGuestMap("python", "def f(value):\n    return 'name' in value")).isEqualTo(true);
        assertThat(evalWithGuestMap("python", "def f(value):\n    return value.get('name')")).isEqualTo("ByteChef");
        assertThat(evalWithGuestMap("python", "def f(value):\n    return sorted(value.keys())[0]")).isEqualTo("name");
    }

    @Test
    public void testGuestMapSupportsJavaScriptMemberAndIndexAccess() {
        assertThat(evalWithGuestMap("js", "(function (value) { return value.name; })")).isEqualTo("ByteChef");
        assertThat(evalWithGuestMap("js", "(function (value) { return value['name']; })")).isEqualTo("ByteChef");
    }

    @Test
    public void testGuestMapIsNestedPerLanguage() {
        assertThat(evalWithGuestMap("python", "def f(value):\n    return value['nested']['inner']"))
            .isEqualTo("deep");
        assertThat(evalWithGuestMap("js", "(function (value) { return value.nested.inner; })")).isEqualTo("deep");
    }

    @Test
    public void testGuestReadsBigDecimalAsNumberInJavaScript() {
        Object result = evalWithGuestValue(
            "js", "(function (value) { return value.amount * 2; })",
            Map.of("amount", new BigDecimal("12000.000000000")));

        assertThat(((Number) result).doubleValue()).isEqualTo(24000.0);
    }

    @Test
    public void testGuestReadsBigDecimalAsNumberInPython() {
        Object result = evalWithGuestValue(
            "python", "def f(value):\n    return value['amount'] * 2",
            Map.of("amount", new BigDecimal("6500.5")));

        assertThat(((Number) result).doubleValue()).isEqualTo(13001.0);
    }

    @Test
    public void testGuestReadsWholeBigDecimalAsIntegerInPython() {
        Object result = evalWithGuestValue(
            "python", "def f(value):\n    return type(value['amount']).__name__",
            Map.of("amount", new BigDecimal("12000.000000000")));

        assertThat(result).isEqualTo("int");
    }

    @Test
    public void testGuestReadsBigIntegerAsNumberInJavaScript() {
        Object result = evalWithGuestValue(
            "js", "(function (value) { return value.count + 1; })", Map.of("count", BigInteger.valueOf(41)));

        assertThat(((Number) result).longValue()).isEqualTo(42L);
    }

    @Test
    public void testGuestReadsBigDecimalInsideAListInJavaScript() {
        Object result = evalWithGuestValue(
            "js", "(function (value) { return value.rows.reduce((sum, row) => sum + row.amount, 0); })",
            Map.of("rows", List.of(Map.of("amount", new BigDecimal("1.25")), Map.of("amount", new BigDecimal("2.5")))));

        assertThat(((Number) result).doubleValue()).isEqualTo(3.75);
    }

    @Test
    public void testGuestReadsFractionalBigDecimalAsFloatInPython() {
        Object result = evalWithGuestValue(
            "python", "def f(value):\n    return type(value['amount']).__name__",
            Map.of("amount", new BigDecimal("6500.5")));

        assertThat(result).isEqualTo("float");
    }

    @Test
    public void testGuestReadsNegativeBigDecimalsInPython() {
        Object result = evalWithGuestValue(
            "python", "def f(value):\n    return [type(value['whole']).__name__, value['whole'], value['fraction']]",
            Map.of("whole", new BigDecimal("-42.00"), "fraction", new BigDecimal("-12.5")));

        assertThat(result).isEqualTo(List.of("int", -42L, -12.5));
    }

    @Test
    public void testGuestReadsWholeBigDecimalBeyondLongRangeExactlyInPython() {
        Object result = evalWithGuestValue(
            "python", "def f(value):\n    return str(value['amount'] + 1)",
            Map.of("amount", new BigDecimal("12345678901234567890.000")));

        assertThat(result).isEqualTo("12345678901234567891");
    }

    @Test
    public void testGuestReturnsConvertedBigDecimalAsEqualNumber() {
        Object result = evalWithGuestValue(
            "js", "(function (value) { return value.amount; })", Map.of("amount", new BigDecimal("6500.5")));

        assertThat(new BigDecimal(result.toString())).isEqualByComparingTo("6500.5");
    }

    @Test
    public void testGuestReturnsBigDecimalThatADoubleCannotHoldUnchanged() {
        BigDecimal precise = new BigDecimal("12345678901234567.89");

        Object result =
            evalWithGuestValue("js", "(function (value) { return value.amount; })", Map.of("amount", precise));

        assertThat(result).isEqualTo(precise);
    }

    @Test
    public void testGuestReturnsBigDecimalBeyondDoubleRangeUnchanged() {
        BigDecimal tiny = new BigDecimal("1E-400");

        Object result = evalWithGuestValue("js", "(function (value) { return value.amount; })", Map.of("amount", tiny));

        assertThat(result).isEqualTo(tiny);
    }

    @Test
    public void testGuestReadsBigDecimalInsideAnObjectArrayInJavaScript() {
        Object result = evalWithGuestValue(
            "js", "(function (value) { return value.amounts.reduce((sum, amount) => sum + amount, 0); })",
            Map.of("amounts", new Object[] {
                new BigDecimal("1.25"), new BigDecimal("2.5")
            }));

        assertThat(((Number) result).doubleValue()).isEqualTo(3.75);
    }

    @Test
    public void testGuestReadsPrimitiveArrayInJavaScript() {
        Object result = evalWithGuestValue(
            "js", "(function (value) { return value.counts[0] + value.counts[1]; })",
            Map.of("counts", new int[] {
                40, 2
            }));

        assertThat(((Number) result).intValue()).isEqualTo(42);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        js | (function (value) { return value; })
        js | (function (value) { return {...value, last: 1}; })
        python | f = lambda value: value
        python | f = lambda value: {**{key: value[key] for key in value}, "last": 1}""")
    public void testCopyKeepsTheOrderOfTheFields(String languageId, String functionSource) {
        Map<String, Object> fields = new LinkedHashMap<>();

        fields.put("zip", "10000");
        fields.put("name", "John");
        fields.put("address", "Main Street");
        fields.put("email", "john@example.com");
        fields.put("city", "Zagreb");

        Map<?, ?> result = (Map<?, ?>) evalWithGuestValue(languageId, functionSource, fields);

        List<Object> fieldNames = new ArrayList<>(result.keySet());

        fieldNames.remove("last");

        assertThat(fieldNames).isEqualTo(List.of("zip", "name", "address", "email", "city"));
    }

    private static Object evalWithGuestMap(String languageId, String functionSource) {
        return evalWithGuestValue(
            languageId, functionSource, Map.of("name", "ByteChef", "nested", Map.of("inner", "deep")));
    }

    private static Object evalWithGuestValue(String languageId, String functionSource, Object hostValue) {
        return PolyglotSandbox.call(languageId, context -> {
            Value function;

            if ("python".equals(languageId)) {
                context.eval(languageId, functionSource);

                function = context.getBindings(languageId)
                    .getMember("f");
            } else {
                function = context.eval(languageId, functionSource);
            }

            Value value = function.execute(PolyglotValues.copyToGuestValue(hostValue, languageId));

            return PolyglotValues.copyFromPolyglotContext(PolyglotValues.copyToJavaValue(value));
        });
    }

    private static Object roundTrip(Object hostValue) {
        return PolyglotSandbox.call(LANGUAGE_ID, context -> {
            context.getBindings(LANGUAGE_ID)
                .putMember("value", PolyglotValues.copyToGuestValue(hostValue, LANGUAGE_ID));

            Value value = context.eval(LANGUAGE_ID, "value");

            return PolyglotValues.copyFromPolyglotContext(PolyglotValues.copyToJavaValue(value));
        });
    }

}
