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

package com.bytechef.platform.ai.llm;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public enum ReasoningEffort {

    OFF, LOW, MEDIUM, HIGH, EXTRA, MAX;

    private static final int MAX_REPORTED_UNKNOWN_VALUES = 100;

    private static final Logger log = LoggerFactory.getLogger(ReasoningEffort.class);

    private static final Set<String> REPORTED_UNKNOWN_VALUES = ConcurrentHashMap.newKeySet();

    private static final List<ReasoningEffort> BASIC_LEVELS = List.of(LOW, MEDIUM, HIGH);

    private static final Map<Provider, List<ReasoningEffort>> PROVIDER_LEVELS = Map.ofEntries(
        Map.entry(Provider.ANTHROPIC, List.of(LOW, MEDIUM, HIGH, EXTRA, MAX)),
        Map.entry(Provider.AZURE_OPEN_AI, List.of(LOW, MEDIUM, HIGH, EXTRA)),
        Map.entry(Provider.GROK, BASIC_LEVELS),
        Map.entry(Provider.GROQ, BASIC_LEVELS),
        Map.entry(Provider.NVIDIA, BASIC_LEVELS),
        Map.entry(Provider.OLLAMA, BASIC_LEVELS),
        Map.entry(Provider.OPEN_AI, List.of(LOW, MEDIUM, HIGH, EXTRA)),
        Map.entry(Provider.PERPLEXITY, BASIC_LEVELS),
        Map.entry(Provider.VERTEX_GEMINI, BASIC_LEVELS));

    public static Optional<ReasoningEffort> fetch(@Nullable String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }

        String trimmedValue = value.trim();

        String name = trimmedValue.toUpperCase(Locale.ROOT);

        for (ReasoningEffort reasoningEffort : values()) {
            String reasoningEffortName = reasoningEffort.name();

            if (reasoningEffortName.equals(name)) {
                return Optional.of(reasoningEffort);
            }
        }

        return Optional.empty();
    }

    public static @Nullable ReasoningEffort parse(@Nullable Object value) {
        if (value instanceof ReasoningEffort reasoningEffort) {
            return reasoningEffort;
        }

        if (!(value instanceof String text) || text.isBlank()) {
            return null;
        }

        Optional<ReasoningEffort> reasoningEffortOptional = fetch(text);

        if (reasoningEffortOptional.isEmpty() && REPORTED_UNKNOWN_VALUES.size() < MAX_REPORTED_UNKNOWN_VALUES
            && REPORTED_UNKNOWN_VALUES.add(text)) {

            log.warn("Ignoring unknown reasoning effort '{}'", text);
        }

        return reasoningEffortOptional.orElse(null);
    }

    public static List<ReasoningEffort> levels(Provider provider) {
        return PROVIDER_LEVELS.getOrDefault(provider, List.of());
    }

    public ReasoningEffort clamp(Provider provider) {
        List<ReasoningEffort> levels = levels(provider);

        if (this == OFF || levels.isEmpty()) {
            return OFF;
        }

        if (levels.contains(this)) {
            return this;
        }

        return levels.getLast();
    }

    public @Nullable String toWireValue(Provider provider) {
        List<ReasoningEffort> levels = levels(provider);

        if (this == OFF || !levels.contains(this)) {
            return null;
        }

        if (this == EXTRA) {
            return "xhigh";
        }

        return name().toLowerCase(Locale.ROOT);
    }
}
