/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.util;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.apache.commons.lang3.Validate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppProxyMethods {

    private static final Set<String> PROXY_METHODS = Set.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD");

    private AppProxyMethods() {
    }

    public static List<String> normalize(boolean proxyEnabled, List<String> proxyAllowedMethods) {
        List<String> methods = proxyAllowedMethods.stream()
            .map(method -> method.toUpperCase(Locale.ROOT))
            .distinct()
            .toList();

        for (String method : methods) {
            Validate.isTrue(PROXY_METHODS.contains(method), "Unsupported proxy method: %s", method);
        }

        return proxyEnabled ? methods : List.of();
    }
}
