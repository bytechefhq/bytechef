/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.util.AppBindingKeys;
import com.bytechef.exception.ConfigurationException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ByteChefAppPlanProblems {

    private ByteChefAppPlanProblems() {
    }

    static void add(List<String> problems, String label, Exception exception) {
        problems.add(label + ": " + exception.getMessage());
    }

    static boolean checkKey(
        String kind, String label, @Nullable String key, Set<String> keys, Set<String> hiddenKeys,
        List<String> problems) {

        if (keys.contains(key)) {
            problems.add("%s: the key is planned more than once".formatted(label));

            return false;
        }

        Set<String> keysWithKey = new HashSet<>(keys);

        keysWithKey.add(key);

        try {
            AppNeedNormalizer.checkKeys(kind, keysWithKey);
        } catch (ConfigurationException configurationException) {
            add(problems, label, configurationException);

            return false;
        }

        keys.add(key);

        String flatKey = AppBindingKeys.toFlatKey(key);

        for (String hiddenKey : hiddenKeys) {
            if (flatKey.equals(AppBindingKeys.toFlatKey(hiddenKey))) {
                problems.add(
                    ("%s: the app already uses the key '%s' for something the plan does not show, because nothing is "
                        + "chosen for it in the preview. Use another key, or ask the person to choose it on the page "
                        + "of the app").formatted(label, hiddenKey));

                return false;
            }
        }

        return true;
    }

    static String getLabel(String kind, int index, @Nullable String key) {
        return StringUtils.isBlank(key) ? kind + " " + (index + 1) : kind + " '" + key + "'";
    }
}
