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

package com.bytechef.component.assetfile.util;

import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * @author Ivica Cardic
 */
public final class AssetFileNameMatcher {

    static final int MAX_PATTERN_LENGTH = 1000;

    private static final Duration DEFAULT_TIME_BUDGET = Duration.ofSeconds(1);

    private final long deadlineNanos;
    private final Mode mode;
    private final String lowerCaseValue;
    private final Pattern pattern;

    private AssetFileNameMatcher(Mode mode, String value, Duration timeBudget) {
        this.mode = mode;
        this.lowerCaseValue = value.toLowerCase(Locale.ROOT);
        this.pattern = compilePattern(mode, value);
        this.deadlineNanos = System.nanoTime() + timeBudget.toNanos();
    }

    public static AssetFileNameMatcher of(Mode mode, String value) {
        return of(mode, value, DEFAULT_TIME_BUDGET);
    }

    static AssetFileNameMatcher of(Mode mode, String value, Duration timeBudget) {
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(value, "value");

        if (value.length() > MAX_PATTERN_LENGTH) {
            throw new IllegalArgumentException(
                "The name filter is %d characters long; the maximum is %d".formatted(
                    value.length(), MAX_PATTERN_LENGTH));
        }

        return new AssetFileNameMatcher(mode, value, timeBudget);
    }

    public boolean matches(String name) {
        if (name == null) {
            return false;
        }

        String lowerCaseName = name.toLowerCase(Locale.ROOT);

        return switch (mode) {
            case CONTAINS -> lowerCaseName.contains(lowerCaseValue);
            case STARTS_WITH -> lowerCaseName.startsWith(lowerCaseValue);
            case ENDS_WITH -> lowerCaseName.endsWith(lowerCaseValue);
            case EQUALS -> lowerCaseName.equals(lowerCaseValue);
            case GLOB -> matchesPattern(name, true);
            case REGEX -> matchesPattern(name, false);
        };
    }

    private boolean matchesPattern(String name, boolean wholeName) {
        Matcher matcher = pattern.matcher(new DeadlineCharSequence(name, deadlineNanos));

        try {
            return wholeName ? matcher.matches() : matcher.find();
        } catch (TimeBudgetExceededException exception) {
            throw new IllegalArgumentException(
                "The name filter took too long to evaluate; use a simpler pattern", exception);
        }
    }

    private static Pattern compilePattern(Mode mode, String value) {
        int flags = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

        if (mode == Mode.GLOB) {
            return Pattern.compile(globToRegex(value), flags);
        }

        if (mode == Mode.REGEX) {
            try {
                return Pattern.compile(value, flags);
            } catch (PatternSyntaxException exception) {
                throw new IllegalArgumentException(
                    "The name filter is not a valid regular expression: " + exception.getDescription(), exception);
            }
        }

        return null;
    }

    static String globToRegex(String glob) {
        StringBuilder sb = new StringBuilder();
        StringBuilder literal = new StringBuilder();

        for (int index = 0; index < glob.length(); index++) {
            char character = glob.charAt(index);

            if (character == '*' || character == '?') {
                appendQuoted(sb, literal);

                sb.append(character == '*' ? ".*" : ".");
            } else {
                literal.append(character);
            }
        }

        appendQuoted(sb, literal);

        return sb.toString();
    }

    private static void appendQuoted(StringBuilder sb, StringBuilder literal) {
        if (literal.isEmpty()) {
            return;
        }

        sb.append(Pattern.quote(literal.toString()));

        literal.setLength(0);
    }

    public enum Mode {
        CONTAINS, STARTS_WITH, ENDS_WITH, EQUALS, GLOB, REGEX
    }

    private record DeadlineCharSequence(CharSequence delegate, long deadlineNanos) implements CharSequence {

        @Override
        public char charAt(int index) {
            if (System.nanoTime() > deadlineNanos) {
                throw new TimeBudgetExceededException();
            }

            return delegate.charAt(index);
        }

        @Override
        public int length() {
            return delegate.length();
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return new DeadlineCharSequence(delegate.subSequence(start, end), deadlineNanos);
        }

        @Override
        public String toString() {
            return delegate.toString();
        }
    }

    private static final class TimeBudgetExceededException extends RuntimeException {

        private TimeBudgetExceededException() {
            super(null, null, false, false);
        }
    }
}
