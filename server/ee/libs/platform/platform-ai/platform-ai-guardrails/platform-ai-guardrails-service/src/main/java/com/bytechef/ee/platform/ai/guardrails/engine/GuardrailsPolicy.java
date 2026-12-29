/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import com.bytechef.ee.platform.ai.guardrails.domain.BlockingMode;
import com.bytechef.platform.ai.sensitivedata.SensitiveKind;
import java.util.List;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record GuardrailsPolicy(
    Set<SensitiveKind> redactedKinds, boolean scanResponses, List<String> blockedTerms, BlockingMode blockingMode) {

    public GuardrailsPolicy {
        redactedKinds = Set.copyOf(redactedKinds);
        blockedTerms = List.copyOf(blockedTerms);
    }

    public boolean isEmpty() {
        return !isModelGuarded() && blockedTerms.isEmpty();
    }

    boolean isModelGuarded() {
        return scanResponses || !redactedKinds.isEmpty();
    }

    Set<SensitiveKind> getScannedReplyKinds() {
        return redactedKinds.isEmpty() ? Set.of(SensitiveKind.values()) : redactedKinds;
    }
}
