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

    private static final String DOMAIN_SUFFIXES =
        "com|net|org|io|dev|app|ai|co|cloud|tech|xyz|info|biz|eu|uk|us|de|at|ch|fr|es|it|nl|be|pl|pt|se|no|dk|fi|ie|" +
            "hr|rs|si|ba|cz|sk|hu|ro|bg|gr|ua|ca|au|nz|in|jp|cn|kr|sg|br|mx|za|il|ae|tr|local|internal|corp|lan|" +
            "intranet";

    private static final String IPV4_ADDRESS = "(?:\\d{1,3}\\.){3}\\d{1,3}";

    private static final String IPV6_END = "(?!:?\\w)(?:%[\\w.-]{1,40})?";

    private static final String IPV6_GROUPS = "[0-9a-f]{1,4}(?::[0-9a-f]{1,4}){0,6}";

    private static final String IPV6_TAIL =
        "(?:(?:[0-9a-f]{1,4}:){0,6}" + IPV4_ADDRESS + "|" + IPV6_GROUPS + ")";

    private static final Pattern MENTION_PATTERN = Pattern.compile("(?<!\\w)@(?=\\w)");

    private static final int MAX_TEXT_LENGTH = 5000;

    private static final Map<Pattern, String> REPLACEMENTS = new LinkedHashMap<>();

    static {
        REPLACEMENTS.put(
            Pattern.compile("(?s)-----BEGIN [A-Z ]{1,60}-----.*?(?:-----END [A-Z ]{1,60}-----|\\z)"),
            "[secret removed]");
        REPLACEMENTS.put(Pattern.compile("(?i)\\b[a-z][a-z0-9+.-]{0,20}://[^\\s<>\"'`]+"), "[url removed]");
        REPLACEMENTS.put(Pattern.compile("(?i)\\bwww\\.[^\\s<>\"'`]+"), "[url removed]");
        REPLACEMENTS.put(
            Pattern.compile("[\\p{L}\\p{N}._%+'-]{1,64}@[\\p{L}\\p{N}._-]{1,255}"), "[email removed]");
        REPLACEMENTS.put(Pattern.compile("eyJ[\\w-]+\\.[\\w.-]+"), "[secret removed]");
        REPLACEMENTS.put(
            Pattern.compile("(?i)\\bbearer\\h{1,5}(?!token|auth)[\\w.~+/=-]{8,}"), "[secret removed]");
        REPLACEMENTS.put(
            Pattern.compile("(?i)\\bbasic\\h{1,5}(?=[\\w.~+/-]{0,500}[\\d=])[\\w.~+/=-]{8,}"), "[secret removed]");
        REPLACEMENTS.put(
            Pattern.compile(
                "(?i)[\\w-]{0,40}(?:password|passwd|passphrase|pwd|secret|token|(?:api|private|access)[ _-]?key|" +
                    "authorization|credential|cookie|\\bpass\\b)[\\w-]{0,40}[\"']?\\h{0,5}[:=][^\\r\\n]+"),
            "[secret removed]");
        REPLACEMENTS.put(
            Pattern.compile(
                "(?i)\\b(?:password|passphrase|pwd|secret|token|key)\\h{1,5}(?:is|was)\\h{1,5}" +
                    "(?!(?:not|missing|invalid|required|expired|wrong|empty|null|rejected|an?|the)\\b)[^\\s,;]+"),
            "[secret removed]");
        REPLACEMENTS.put(
            Pattern.compile("(?i)\\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\b"),
            "[id removed]");
        REPLACEMENTS.put(
            Pattern.compile(
                "\\b(?:(?:sk|pk|rk|gh[oprsu]|github_pat|glpat|hf|xox[a-z]|xapp|SG)[_.-][\\w.-]{6,}|" +
                    "(?:AKIA|ASIA|AIza)[\\w-]{10,})"),
            "[secret removed]");
        REPLACEMENTS.put(Pattern.compile("[\\w-]{20,}\\.[\\w-]{4,}\\.[\\w-]{20,}"), "[secret removed]");
        REPLACEMENTS.put(
            Pattern.compile(
                "(?:/(?:Users|home)/|(?i:[a-z]:\\\\Users\\\\))" +
                    "(?:[^/\\\\\\r\\n\"'`]{1,40}[/\\\\][^\\s\"'`]*|[^\\s\"'`]+)"),
            "[path removed]");
        REPLACEMENTS.put(
            Pattern.compile(
                "(?<![\\w/+=-])(?!\\w{1,100}/v\\d)(?=[\\w/+=-]{0,200}\\d)(?=[\\w/+=-]{0,200}[a-z])" +
                    "(?=[\\w/+=-]{0,200}[A-Z])[\\w/+=-]{32,}"),
            "[secret removed]");
        REPLACEMENTS.put(
            Pattern.compile(
                "(?<![\\w+=-])(?!\\w{1,100}(?:Exception|Error)\\b)(?=[\\w+=-]{0,200}\\d)" +
                    "(?=[\\w+=-]{0,200}[A-Za-z])[\\w+=-]{20,}"),
            "[secret removed]");
        REPLACEMENTS.put(
            Pattern.compile(
                "(?i)(?<!\\w)(?:" + IPV6_GROUPS + "::" + IPV6_TAIL + "?|::" + IPV6_TAIL + ")" + IPV6_END),
            "[address removed]");
        REPLACEMENTS.put(
            Pattern.compile(
                "(?i)(?<!\\w)(?:[0-9a-f]{1,4}:){3,7}(?:" + IPV4_ADDRESS + "|[0-9a-f]{1,4})" + IPV6_END),
            "[address removed]");
        REPLACEMENTS.put(
            Pattern.compile("(?<![\\w.])(?:\\d{1,3}\\.){3}\\d{1,3}(?![\\w.]*\\d)(?::\\d{1,5})?"),
            "[address removed]");
        REPLACEMENTS.put(
            Pattern.compile(
                "(?i)(?<![\\p{L}\\p{N}_.-])(?:[\\p{L}\\p{N}_-]{1,63}\\.){1,8}(?:" + DOMAIN_SUFFIXES +
                    ")(?!\\.?[\\p{L}\\p{N}_-])(?::\\d{1,5})?(?:/[^\\s<>\"'`]*|(?!/))"),
            "[host removed]");
        REPLACEMENTS.put(
            Pattern.compile(
                "(?i)(?<![\\w.-])(?![\\w.-]{1,253}\\.(?:java|kt|js|jsx|ts|tsx|py|rb|json|ya?ml):)" +
                    "[a-z][\\w.-]{1,253}:\\d{2,5}\\b(?:/[^\\s<>\"'`]*|(?!/))"),
            "[host removed]");
        REPLACEMENTS.put(
            Pattern.compile(
                "(?i)(?<=(?:workflow|project|connection|customer|workspace|user|account|deployment|execution|job)" +
                    "[\\h_#:=-]{1,3})\\d{3,}\\b"),
            "[id removed]");
        REPLACEMENTS.put(Pattern.compile("(?i)(?<=id[\"']?[\\h#:=]{1,3}[\"']?)\\d{2,}\\b"), "[id removed]");
        REPLACEMENTS.put(
            Pattern.compile("(?<!\\w)(?!\\d{4}-\\d{2}-\\d{2}\\b)\\+?\\d(?:[ ().-]?\\d){8,}(?!\\w)"),
            "[number removed]");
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
