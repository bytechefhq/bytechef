/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.webhook.public_.web.rest;

import com.bytechef.platform.component.trigger.WebhookRequest;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class CredentialHeaderUtils {

    private static final Set<String> CREDENTIAL_HEADER_NAMES = Set.of(
        "api-key", "authorization", "cookie", "proxy-authorization", "x-api-key");

    private CredentialHeaderUtils() {
    }

    static WebhookRequest removeCredentialHeaders(WebhookRequest webhookRequest) {
        Map<String, List<String>> requestHeaders = webhookRequest.headers();
        Map<String, List<String>> headers = new HashMap<>();

        for (Map.Entry<String, List<String>> entry : requestHeaders.entrySet()) {
            String headerName = entry.getKey();

            if (!CREDENTIAL_HEADER_NAMES.contains(headerName.toLowerCase(Locale.ROOT))) {
                headers.put(headerName, entry.getValue());
            }
        }

        return new WebhookRequest(
            headers, webhookRequest.parameters(), webhookRequest.body(), webhookRequest.method(),
            webhookRequest.validated());
    }
}
