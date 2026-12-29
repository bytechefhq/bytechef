/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.domain;

import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record WorkspaceGuardrailsSettings(
    boolean redactPii, boolean redactSecrets, boolean scanResponses, List<String> blockedTerms,
    BlockingMode blockingMode) {

    public static final int MAX_BLOCKED_TERM_LENGTH = 200;
    public static final int MAX_BLOCKED_TERMS = 200;
    public static final String PROPERTY_KEY = "workspace_guardrails";

    public WorkspaceGuardrailsSettings {
        blockedTerms = List.copyOf(blockedTerms);
    }
}
