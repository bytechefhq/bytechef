/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import com.bytechef.platform.ai.sensitivedata.SensitiveKind;
import java.util.List;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record GuardrailsPolicy(
    Set<SensitiveKind> redactedKinds, boolean scanResponses, List<String> blockedTerms, List<String> maskedTerms) {

    public GuardrailsPolicy {
        redactedKinds = Set.copyOf(redactedKinds);
        blockedTerms = List.copyOf(blockedTerms);
        maskedTerms = List.copyOf(maskedTerms);
    }

    public boolean isEmpty() {
        return !isModelGuarded() && blockedTerms.isEmpty() && maskedTerms.isEmpty();
    }

    boolean isModelGuarded() {
        return scanResponses || !redactedKinds.isEmpty();
    }

    boolean isSecretMasked() {
        return redactedKinds.contains(SensitiveKind.SECRET) || (scanResponses && redactedKinds.isEmpty());
    }

    Set<SensitiveKind> getScannedReplyKinds() {
        return redactedKinds.isEmpty() ? Set.of(SensitiveKind.values()) : redactedKinds;
    }
}
