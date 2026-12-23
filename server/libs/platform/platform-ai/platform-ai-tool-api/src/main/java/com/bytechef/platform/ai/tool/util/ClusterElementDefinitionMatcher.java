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

package com.bytechef.platform.ai.tool.util;

import com.bytechef.platform.component.domain.ClusterElementDefinition;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class ClusterElementDefinitionMatcher {

    private static final int COMPONENT_NAME_WEIGHT = 3;
    private static final int ELEMENT_NAME_WEIGHT = 2;
    private static final int DESCRIPTION_WEIGHT = 1;

    private static final int ENOUGH_MATCHED_WORDS = 3;
    private static final int MIN_STEM_LENGTH = 4;

    private static final Pattern NAME_PART_BOUNDARY = Pattern.compile(
        "(?<=[\\p{Ll}\\p{N}])(?=\\p{Lu})|(?<=\\p{Lu})(?=\\p{Lu}\\p{Ll})|(?<=\\p{L})(?=\\p{N})|(?<=\\p{N})(?=\\p{L})|" +
            "(?<=\\p{Ll})(?=sql$)");
    private static final Set<String> STOP_WORDS = Set.of(
        "a", "an", "and", "as", "at", "by", "for", "from", "in", "into", "is", "it", "my", "of", "on", "or", "that",
        "the", "this", "to", "with");
    private static final Map<String, String> SYNONYMS = Map.ofEntries(
        Map.entry("arithmetic", "math"), Map.entry("calculat", "math"), Map.entry("calculation", "math"),
        Map.entry("calculator", "math"), Map.entry("fetch", "get"), Map.entry("mail", "email"),
        Map.entry("postgr", "postgresql"), Map.entry("read", "get"), Map.entry("remov", "delet"),
        Map.entry("retriev", "get"),
        Map.entry("spreadsheet", "sheet"), Map.entry("worksheet", "sheet"));
    private static final Pattern WORD_SEPARATOR = Pattern.compile("[^\\p{L}\\p{N}]+");

    private ClusterElementDefinitionMatcher() {
    }

    public static boolean hasSearchWord(String query) {
        Set<String> queryWords = toQueryWords(query);

        return !queryWords.isEmpty();
    }

    public static List<ClusterElementDefinition> match(
        List<ClusterElementDefinition> clusterElementDefinitions, @Nullable String query) {

        Set<String> queryWords = toQueryWords(query);

        List<ClusterElementDefinition> latestDefinitions = toLatestVersions(clusterElementDefinitions);

        if (queryWords.isEmpty()) {
            return latestDefinitions;
        }

        List<IndexedDefinition> indexedDefinitions = latestDefinitions.stream()
            .map(ClusterElementDefinitionMatcher::toIndexedDefinition)
            .toList();

        Map<String, Double> rarities = toRarities(queryWords, indexedDefinitions);

        List<ScoredDefinition> scoredDefinitions = indexedDefinitions.stream()
            .map(indexedDefinition -> toScoredDefinition(indexedDefinition, queryWords, rarities))
            .filter(Objects::nonNull)
            .sorted(Comparator.comparingDouble(ScoredDefinition::score)
                .reversed())
            .toList();

        if (scoredDefinitions.isEmpty()) {
            return List.of();
        }

        ScoredDefinition bestDefinition = scoredDefinitions.getFirst();

        double minScore = bestDefinition.score() / 2;

        return scoredDefinitions.stream()
            .filter(scoredDefinition -> scoredDefinition.score() >= minScore)
            .map(ScoredDefinition::clusterElementDefinition)
            .toList();
    }

    private static List<ClusterElementDefinition> toLatestVersions(
        List<ClusterElementDefinition> clusterElementDefinitions) {

        Map<String, Integer> latestVersions = new HashMap<>();

        for (ClusterElementDefinition clusterElementDefinition : clusterElementDefinitions) {
            latestVersions.merge(
                clusterElementDefinition.getComponentName(), clusterElementDefinition.getComponentVersion(), Math::max);
        }

        return clusterElementDefinitions.stream()
            .filter(clusterElementDefinition -> clusterElementDefinition.getComponentVersion() == latestVersions.get(
                clusterElementDefinition.getComponentName()))
            .toList();
    }

    private static Set<String> toQueryWords(@Nullable String query) {
        Set<String> queryWords = new LinkedHashSet<>();

        if (query == null) {
            return queryWords;
        }

        String lowerCaseQuery = query.toLowerCase(Locale.ROOT);

        String expandedQuery = lowerCaseQuery.replace("gmail", "google mail");

        for (String word : WORD_SEPARATOR.split(expandedQuery)) {
            if (word.length() > 1 && !STOP_WORDS.contains(word)) {
                queryWords.add(toSearchWord(word));
            }
        }

        return queryWords;
    }

    private static IndexedDefinition toIndexedDefinition(ClusterElementDefinition clusterElementDefinition) {
        String componentName = clusterElementDefinition.getComponentName();

        return new IndexedDefinition(
            clusterElementDefinition, toWords(componentName), toNameParts(componentName),
            toWords(
                clusterElementDefinition.getName() + " " + Objects.toString(clusterElementDefinition.getTitle(), "")),
            toWords(Objects.toString(clusterElementDefinition.getDescription(), "")));
    }

    private static Set<String> toWords(String text) {
        Set<String> words = toNameParts(text);

        for (String word : WORD_SEPARATOR.split(text.toLowerCase(Locale.ROOT))) {
            words.add(toSearchWord(word));
        }

        return words;
    }

    private static Set<String> toNameParts(String text) {
        Set<String> nameParts = new HashSet<>();

        for (String word : WORD_SEPARATOR.split(text)) {
            for (String namePart : NAME_PART_BOUNDARY.split(word)) {
                nameParts.add(toSearchWord(namePart.toLowerCase(Locale.ROOT)));
            }
        }

        return nameParts;
    }

    private static String toSearchWord(String word) {
        String stem = toStem(word);

        return SYNONYMS.getOrDefault(stem, stem);
    }

    private static String toStem(String word) {
        String stem = word;

        if (stem.length() > MIN_STEM_LENGTH && stem.endsWith("ies")) {
            return stem.substring(0, stem.length() - 3) + "y";
        }

        if (stem.length() >= MIN_STEM_LENGTH && stem.endsWith("s") && !stem.endsWith("ss")) {
            stem = stem.substring(0, stem.length() - 1);
        }

        if (stem.endsWith("ing") && stem.length() - 3 >= MIN_STEM_LENGTH) {
            stem = stem.substring(0, stem.length() - 3);
        } else if (stem.endsWith("ed") && stem.length() - 2 >= MIN_STEM_LENGTH) {
            stem = stem.substring(0, stem.length() - 2);
        }

        if (stem.endsWith("e") && stem.length() > MIN_STEM_LENGTH) {
            stem = stem.substring(0, stem.length() - 1);
        }

        return stem;
    }

    private static Map<String, Double> toRarities(Set<String> queryWords, List<IndexedDefinition> indexedDefinitions) {
        Map<String, Double> rarities = new HashMap<>();

        for (String queryWord : queryWords) {
            long matchingDefinitionCount = indexedDefinitions.stream()
                .filter(indexedDefinition -> indexedDefinition.weight(queryWord) > 0)
                .count();

            rarities.put(queryWord,
                Math.log1p((double) indexedDefinitions.size() / Math.max(1, matchingDefinitionCount)));
        }

        return rarities;
    }

    private static @Nullable ScoredDefinition toScoredDefinition(
        IndexedDefinition indexedDefinition, Set<String> queryWords, Map<String, Double> rarities) {

        double matchedRarity = 0;
        int matchedWordCount = 0;
        double score = 0;
        double totalRarity = 0;

        for (String queryWord : queryWords) {
            double rarity = rarities.get(queryWord);
            int weight = indexedDefinition.weight(queryWord);

            totalRarity += rarity;

            if (weight > 0) {
                matchedRarity += rarity;
                matchedWordCount++;
                score += weight * rarity;
            }
        }

        boolean relevant = matchedRarity >= totalRarity / 2 || matchedWordCount >= ENOUGH_MATCHED_WORDS ||
            indexedDefinition.isComponentNamedIn(queryWords);

        return relevant ? new ScoredDefinition(indexedDefinition.clusterElementDefinition(), score) : null;
    }

    private record IndexedDefinition(
        ClusterElementDefinition clusterElementDefinition, Set<String> componentWords, Set<String> componentNameParts,
        Set<String> elementWords, Set<String> descriptionWords) {

        boolean isComponentNamedIn(Set<String> queryWords) {
            String componentName = clusterElementDefinition.getComponentName();

            return queryWords.contains(toSearchWord(componentName.toLowerCase(Locale.ROOT))) ||
                queryWords.containsAll(componentNameParts);
        }

        int weight(String queryWord) {
            if (componentWords.contains(queryWord)) {
                return COMPONENT_NAME_WEIGHT;
            }

            if (elementWords.contains(queryWord)) {
                return ELEMENT_NAME_WEIGHT;
            }

            return descriptionWords.contains(queryWord) ? DESCRIPTION_WEIGHT : 0;
        }
    }

    private record ScoredDefinition(ClusterElementDefinition clusterElementDefinition, double score) {
    }
}
