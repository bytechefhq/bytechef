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

package com.bytechef.platform.ai.sensitivedata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.ai.sensitivedata.exception.DetectionTimeoutException;
import com.bytechef.platform.ai.sensitivedata.exception.SensitiveDataDetectionException;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * @author Ivica Cardic
 */
class SensitiveDataRedactorStrictTest {

    private static final Set<SensitiveKind> BOTH = EnumSet.allOf(SensitiveKind.class);

    @Test
    void testRedactsLikeTheDefaultModeWhenEveryDetectorRuns() {
        List<SensitiveDataDetector> detectors = List.of(new RegexPiiDetector(), new RegexSecretDetector());
        String text = "mail bob@example.com about AKIAIOSFODNN7EXAMPLE";

        SensitiveDataRedactor strictRedactor = SensitiveDataRedactor.strict(detectors);

        assertThat(strictRedactor.redactWithSpans(text, BOTH, null))
            .isEqualTo(new SensitiveDataRedactor(detectors).redactWithSpans(text, BOTH, null));
        assertThat(strictRedactor.redact(text, BOTH, null))
            .isEqualTo("mail [REDACTED_EMAIL_ADDRESS] about [REDACTED_SECRET]");
    }

    @Test
    void testFailsWhenADetectorThrows() {
        SensitiveDataRedactor redactor = SensitiveDataRedactor.strict(
            List.of(new RegexPiiDetector(), detector("broken", true, (text, deadline) -> {
                throw new IllegalStateException("detector is broken");
            })));

        assertThatThrownBy(() -> redactor.redact("mail bob@example.com", BOTH, null))
            .isInstanceOf(SensitiveDataDetectionException.class)
            .hasMessageContaining("broken")
            .hasCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void testFailsWhenADetectorOverflowsTheStack() {
        SensitiveDataRedactor redactor = SensitiveDataRedactor.strict(
            List.of(detector("deep", true, (text, deadline) -> {
                throw new StackOverflowError();
            })));

        assertThatThrownBy(() -> redactor.redact("text", BOTH, null))
            .isInstanceOf(SensitiveDataDetectionException.class)
            .hasMessageContaining("deep")
            .hasCauseInstanceOf(StackOverflowError.class);
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS)
    void testFailsWhenADetectorRunsOutOfTime() {
        Pattern pattern = Pattern.compile("(x+x+)+y");

        SensitiveDataRedactor redactor = SensitiveDataRedactor.strict(
            List.of(detector("runaway", true, (text, deadline) -> {
                pattern.matcher(deadline.bound(text))
                    .find();

                return List.of();
            })),
            new SensitiveDataRedactor.DetectionBounds(Duration.ofMillis(100), Integer.MAX_VALUE));

        assertThatThrownBy(() -> redactor.redact("x".repeat(1000), BOTH, null))
            .isInstanceOf(SensitiveDataDetectionException.class)
            .hasMessageContaining("runaway")
            .hasCauseInstanceOf(DetectionTimeoutException.class);
    }

    @Test
    void testFailsWhenTheTimeIsUpBeforeADetectorStarts() {
        SensitiveDataRedactor redactor = SensitiveDataRedactor.strict(
            List.of(new RegexPiiDetector()),
            new SensitiveDataRedactor.DetectionBounds(Duration.ZERO, Integer.MAX_VALUE));

        assertThatThrownBy(() -> redactor.redact("mail bob@example.com", BOTH, null))
            .isInstanceOf(SensitiveDataDetectionException.class)
            .hasMessageContaining("regex-pii");
    }

    @Test
    void testFailsWhenTheInputIsTooLongForADetector() {
        SensitiveDataRedactor redactor = SensitiveDataRedactor.strict(
            List.of(detector("model", false, (text, deadline) -> List.of())),
            new SensitiveDataRedactor.DetectionBounds(Duration.ofSeconds(30), 3));

        assertThatThrownBy(() -> redactor.redact("text", BOTH, null))
            .isInstanceOf(SensitiveDataDetectionException.class)
            .hasMessageContaining("model");
    }

    @Test
    void testFailsWhenADetectorReturnsNoResult() {
        SensitiveDataRedactor redactor = SensitiveDataRedactor.strict(
            List.of(detector("empty", true, (text, deadline) -> null)));

        assertThatThrownBy(() -> redactor.redact("text", BOTH, null))
            .isInstanceOf(SensitiveDataDetectionException.class)
            .hasMessageContaining("empty");
    }

    @Test
    void testStreamSafeViewStaysStrict() {
        SensitiveDataRedactor redactor = SensitiveDataRedactor.strict(
            List.of(
                detector("model", false, (text, deadline) -> List.of()),
                detector("broken", true, (text, deadline) -> {
                    throw new IllegalStateException("detector is broken");
                })));

        SensitiveDataRedactor streamSafeRedactor = redactor.streamSafeView();

        assertThatThrownBy(() -> streamSafeRedactor.redact("text", BOTH, null))
            .isInstanceOf(SensitiveDataDetectionException.class);
    }

    @Test
    void testFailureMessageLeavesOutTheText() {
        SensitiveDataRedactor redactor = SensitiveDataRedactor.strict(
            List.of(detector("broken", true, (text, deadline) -> {
                throw new IllegalStateException("detector is broken");
            })));

        assertThatThrownBy(() -> redactor.redact("bob@example.com", BOTH, null))
            .message()
            .doesNotContain("bob@example.com");
    }

    private static SensitiveDataDetector detector(
        String name, boolean streamSafe, BiFunction<String, MatchDeadline, List<SensitiveSpan>> detection) {

        return new SensitiveDataDetector() {

            @Override
            public String name() {
                return name;
            }

            @Override
            public List<SensitiveSpan> detect(String text) {
                return detect(text, MatchDeadline.unbounded());
            }

            @Override
            public List<SensitiveSpan> detect(String text, MatchDeadline deadline) {
                return detection.apply(text, deadline);
            }

            @Override
            public boolean streamSafe() {
                return streamSafe;
            }
        };
    }
}
