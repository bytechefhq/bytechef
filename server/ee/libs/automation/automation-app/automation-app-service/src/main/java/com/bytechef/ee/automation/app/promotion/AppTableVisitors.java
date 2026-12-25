/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion;

import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
record AppTableVisitors(boolean standalone, boolean signInOff) {

    private static final String WHOEVER_THE_APP_LETS_IN = "whoever the app lets in";

    List<String> describeRows(TableNeed need) {
        List<String> sentences = new ArrayList<>();

        if (!standalone) {
            return sentences;
        }

        Set<AppDataTableOperation> operations = need.operations();

        if (need.ownerColumn() == null && !operations.isEmpty()) {
            sentences.add(describeOpenRows(operations));
        }

        if (signInOff && isDependentOnPerson(need)) {
            sentences.add("this table needs sign-in, which is switched off for this app");
        }

        return sentences;
    }

    String describeSearchers(TableNeed need) {
        return standalone && need.ownerColumn() == null ? WHOEVER_THE_APP_LETS_IN : "everyone who can use the app";
    }

    private static String describeOpenRows(Set<AppDataTableOperation> operations) {
        if (operations.equals(Set.of(AppDataTableOperation.CREATE))) {
            return WHOEVER_THE_APP_LETS_IN + " can add rows to this table";
        }

        List<String> verbs = operations.stream()
            .sorted()
            .map(AppTableVisitors::toVerb)
            .toList();

        return "%s can %s these rows".formatted(WHOEVER_THE_APP_LETS_IN, joinVerbs(verbs));
    }

    private static boolean isDependentOnPerson(TableNeed need) {
        Map<String, AppServerSetValue> serverSetValues = need.serverSetValues();

        Collection<AppServerSetValue> values = serverSetValues.values();

        return need.ownerColumn() != null || values.stream()
            .anyMatch(serverSetValue -> serverSetValue.type() == AppServerSetValueType.CALLER_ID);
    }

    private static String joinVerbs(List<String> verbs) {
        int lastIndex = verbs.size() - 1;

        if (lastIndex == 0) {
            return verbs.getFirst();
        }

        return String.join(", ", verbs.subList(0, lastIndex)) + " and " + verbs.get(lastIndex);
    }

    private static String toVerb(AppDataTableOperation operation) {
        return switch (operation) {
            case READ -> "see";
            case CREATE -> "add";
            case UPDATE -> "change";
            case DELETE -> "delete";
        };
    }
}
