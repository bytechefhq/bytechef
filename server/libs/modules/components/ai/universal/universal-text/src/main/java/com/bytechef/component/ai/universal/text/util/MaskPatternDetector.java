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

package com.bytechef.component.ai.universal.text.util;

import com.bytechef.platform.ai.sensitivedata.MatchDeadline;
import com.bytechef.platform.ai.sensitivedata.SensitiveDataDetector;
import com.bytechef.platform.ai.sensitivedata.SensitiveKind;
import com.bytechef.platform.ai.sensitivedata.SensitiveSpan;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;

/**
 * @author Ivica Cardic
 */
public final class MaskPatternDetector implements SensitiveDataDetector {

    private static final String CUSTOM_CATEGORY = "CUSTOM";
    private static final String KEYWORD_CATEGORY = "KEYWORD";
    private static final Pattern KEYWORD_WHITESPACE_PATTERN = Pattern.compile("[\\s\\u00A0]+");

    private final String name;
    private final String category;
    private final List<Pattern> patterns;

    private MaskPatternDetector(String name, String category, List<Pattern> patterns) {
        this.name = name;
        this.category = category;
        this.patterns = List.copyOf(patterns);
    }

    public static MaskPatternDetector ofKeywords(List<String> keywords) {
        List<Pattern> patterns = new ArrayList<>(keywords.size());

        for (String keyword : keywords) {
            if (keyword == null || keyword.isBlank()) {
                continue;
            }

            String keywordRegex = KEYWORD_WHITESPACE_PATTERN.splitAsStream(keyword)
                .filter(part -> !part.isEmpty())
                .map(Pattern::quote)
                .collect(Collectors.joining(KEYWORD_WHITESPACE_PATTERN.pattern()));

            patterns.add(Pattern.compile(keywordRegex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
        }

        return new MaskPatternDetector("mask-keywords", KEYWORD_CATEGORY, patterns);
    }

    public static MaskPatternDetector ofCustomPatterns(List<String> customPatterns) {
        List<Pattern> patterns = new ArrayList<>(customPatterns.size());

        for (String customPattern : customPatterns) {
            if (customPattern == null || customPattern.isBlank()) {
                continue;
            }

            try {
                patterns.add(Pattern.compile(customPattern));
            } catch (PatternSyntaxException patternSyntaxException) {
                throw new IllegalArgumentException(
                    "Custom pattern is not a valid regular expression: " + customPattern, patternSyntaxException);
            }
        }

        return new MaskPatternDetector("mask-custom-patterns", CUSTOM_CATEGORY, patterns);
    }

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
        List<SensitiveSpan> spans = new ArrayList<>();

        for (Pattern pattern : patterns) {
            Matcher matcher = pattern.matcher(deadline.bound(text));

            while (matcher.find()) {
                if (matcher.end() > matcher.start()) {
                    spans.add(SensitiveSpan.of(SensitiveKind.PII, category, matcher.start(), matcher.end()));
                }
            }
        }

        return spans;
    }
}
