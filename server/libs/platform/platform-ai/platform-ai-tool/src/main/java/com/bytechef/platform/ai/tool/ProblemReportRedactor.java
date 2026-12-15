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

package com.bytechef.platform.ai.tool;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
final class ProblemReportRedactor {

    private static final Pattern MENTION_PATTERN = Pattern.compile("(?<!\\w)@(?=\\w)");

    private static final int MAX_TEXT_LENGTH = 5000;

    private static final Map<Pattern, String> REPLACEMENTS = new LinkedHashMap<>();

    static {
        REPLACEMENTS.put(
            Pattern.compile("(?s)-----BEGIN [A-Z ]+-----.*?(?:-----END [A-Z ]+-----|\\z)"), "[secret removed]");
        REPLACEMENTS.put(Pattern.compile("(?i)\\b[a-z][a-z0-9+.-]{0,20}://[^\\s<>\"'`]+"), "[url removed]");
        REPLACEMENTS.put(Pattern.compile("(?i)\\bwww\\.[^\\s<>\"'`]+"), "[url removed]");
        REPLACEMENTS.put(
            Pattern.compile("(?i)[\\w.%+-]{1,64}@[\\w.-]+"), "[email removed]");
        REPLACEMENTS.put(Pattern.compile("eyJ[\\w-]+\\.[\\w.-]+"), "[secret removed]");
        REPLACEMENTS.put(Pattern.compile("(?i)\\b(?:bearer|basic)\\s+(?=\\S*\\d)[\\w.~+/=-]{8,}"), "[secret removed]");
        REPLACEMENTS.put(
            Pattern.compile(
                "(?i)[\\w-]{0,40}(?:password|passwd|secret|token|api[_-]?key|authorization|credentials?)" +
                    "[\\w-]{0,40}[\"']?\\s*[:=]\\s*(?:(?:bearer|basic|token)\\s+)?(?:\"[^\"]*\"|'[^']*'|[^\\s,;]+)"),
            "[secret removed]");
        REPLACEMENTS.put(
            Pattern.compile("(?i)\\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\b"),
            "[id removed]");
        REPLACEMENTS.put(
            Pattern.compile("\\b(?:sk|pk|rk|ghp|gho|ghs|xoxb|xoxp|xapp|AKIA|AIza)[_-]?[\\w-]{10,}"),
            "[secret removed]");
        REPLACEMENTS.put(
            Pattern.compile("(?<![\\w+=-])(?=[\\w+=-]*\\d)(?=[\\w+=-]*[A-Za-z])[\\w+=-]{20,}"),
            "[secret removed]");
        REPLACEMENTS.put(
            Pattern.compile("(?:/(?:Users|home)/|(?i:[a-z]:\\\\Users\\\\))[^\\s\"'`]+"), "[path removed]");
        REPLACEMENTS.put(
            Pattern.compile("(?<![\\w.])(?:\\d{1,3}\\.){3}\\d{1,3}(?![\\w.]*\\d)"), "[address removed]");
        REPLACEMENTS.put(Pattern.compile("(?<!\\w)\\+?\\d(?:[ ().-]?\\d){8,}(?!\\w)"), "[number removed]");
    }

    private ProblemReportRedactor() {
    }

    static String redact(@Nullable String text) {
        String redactedText = StringUtils.truncate(StringUtils.trimToEmpty(text), MAX_TEXT_LENGTH);

        for (Map.Entry<Pattern, String> entry : REPLACEMENTS.entrySet()) {
            Pattern pattern = entry.getKey();

            Matcher matcher = pattern.matcher(redactedText);

            redactedText = matcher.replaceAll(Matcher.quoteReplacement(entry.getValue()));
        }

        Matcher matcher = MENTION_PATTERN.matcher(redactedText);

        return matcher.replaceAll("");
    }
}
