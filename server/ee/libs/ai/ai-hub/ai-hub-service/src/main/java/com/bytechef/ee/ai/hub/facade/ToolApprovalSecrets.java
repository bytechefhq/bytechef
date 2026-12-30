/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ToolApprovalSecrets {

    static final String WITHHELD_TEXT = "The output of the tool is not shown because it can contain a secret";

    private static final Pattern LABEL_PATTERN = Pattern.compile("\\[REDACTED_SECRET_\\d+_[0-9a-f]+]");
    private static final int MAX_ESCAPE_DEPTH = 3;
    private static final String REPLACEMENT = "[REDACTED_SECRET]";

    private ToolApprovalSecrets() {
    }

    static @Nullable String hide(AiHubToolApproval aiHubToolApproval, @Nullable String text) {
        String labelledArguments = aiHubToolApproval.getLabelledArguments();

        if (labelledArguments == null || text == null) {
            return text;
        }

        Set<String> secrets = findSecrets(labelledArguments, aiHubToolApproval.getArguments());

        if (secrets.isEmpty()) {
            return WITHHELD_TEXT;
        }

        List<String> sortedSecrets = secrets.stream()
            .sorted(Comparator.comparingInt(String::length)
                .reversed())
            .toList();

        String hiddenText = text;

        for (String secret : sortedSecrets) {
            hiddenText = hiddenText.replace(secret, REPLACEMENT);
        }

        return hiddenText;
    }

    private static void addEscapedForms(Set<String> secrets, String secret) {
        String unescapedSecret = secret;

        for (int depth = 0; depth < MAX_ESCAPE_DEPTH; depth++) {
            secrets.add(unescapedSecret);

            unescapedSecret = unescape(unescapedSecret);
        }

        String escapedSecret = unescapedSecret;

        for (int depth = 0; depth < MAX_ESCAPE_DEPTH; depth++) {
            secrets.add(escapedSecret);

            String quotedSecret = JsonUtils.write(escapedSecret);

            escapedSecret = quotedSecret.substring(1, quotedSecret.length() - 1);
        }
    }

    private static List<String> findValues(Pattern pattern, String arguments) {
        Matcher matcher = pattern.matcher(arguments);

        if (!matcher.matches()) {
            return List.of();
        }

        Map<String, Integer> namedGroups = pattern.namedGroups();

        return namedGroups.keySet()
            .stream()
            .sorted()
            .map(matcher::group)
            .toList();
    }

    private static Set<String> findSecrets(String labelledArguments, String arguments) {
        String normalizedArguments = normalize(arguments);
        String normalizedLabelledArguments = normalize(labelledArguments);

        List<String> values = findValues(toPattern(normalizedLabelledArguments, "+?"), normalizedArguments);

        if (!values.equals(findValues(toPattern(normalizedLabelledArguments, "+"), normalizedArguments))) {
            return Set.of();
        }

        Set<String> secrets = new LinkedHashSet<>();

        for (String value : values) {
            addEscapedForms(secrets, value);
        }

        return secrets;
    }

    private static String normalize(String arguments) {
        return JsonUtils.write(JsonUtils.readTree(arguments));
    }

    private static Pattern toPattern(String labelledArguments, String quantifier) {
        Map<String, String> groupNames = new LinkedHashMap<>();
        Matcher matcher = LABEL_PATTERN.matcher(labelledArguments);
        StringBuilder sb = new StringBuilder();
        int start = 0;
        boolean found = matcher.find();

        while (found) {
            int labelsStart = matcher.start();

            sb.append(Pattern.quote(labelledArguments.substring(start, labelsStart)));

            do {
                start = matcher.end();
                found = matcher.find();
            } while (found && matcher.start() == start);

            String labels = labelledArguments.substring(labelsStart, start);
            String groupName = groupNames.get(labels);

            if (groupName == null) {
                groupName = "secret" + groupNames.size();

                groupNames.put(labels, groupName);

                sb.append("(?<%s>.%s)".formatted(groupName, quantifier));
            } else {
                sb.append("\\k<%s>".formatted(groupName));
            }
        }

        sb.append(Pattern.quote(labelledArguments.substring(start)));

        return Pattern.compile(sb.toString(), Pattern.DOTALL);
    }

    private static String unescape(String secret) {
        try {
            return JsonUtils.read("\"" + secret + "\"", String.class);
        } catch (RuntimeException exception) {
            return secret;
        }
    }
}
