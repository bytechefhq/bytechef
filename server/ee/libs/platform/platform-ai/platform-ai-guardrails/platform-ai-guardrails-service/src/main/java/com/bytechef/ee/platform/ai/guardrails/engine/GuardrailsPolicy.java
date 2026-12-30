/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import com.bytechef.platform.ai.sensitivedata.SensitiveKind;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record GuardrailsPolicy(
    Set<SensitiveKind> redactedKinds, boolean scanResponses, Set<SensitiveKind> scannedReplyKinds,
    List<String> blockedTerms, List<String> maskedTerms) {

    public GuardrailsPolicy {
        redactedKinds = Set.copyOf(redactedKinds);
        scannedReplyKinds = Set.copyOf(scannedReplyKinds);
        blockedTerms = List.copyOf(blockedTerms);
        maskedTerms = List.copyOf(maskedTerms);
    }

    public GuardrailsPolicy(
        Set<SensitiveKind> redactedKinds, boolean scanResponses, List<String> blockedTerms, List<String> maskedTerms) {

        this(
            redactedKinds, scanResponses,
            redactedKinds.isEmpty() ? Set.of(SensitiveKind.values()) : redactedKinds, blockedTerms, maskedTerms);
    }

    public boolean isEmpty() {
        return !isModelGuarded() && blockedTerms.isEmpty() && maskedTerms.isEmpty();
    }

    boolean isModelGuarded() {
        return scanResponses || !redactedKinds.isEmpty();
    }

    boolean isSecretMasked() {
        return redactedKinds.contains(SensitiveKind.SECRET) ||
            (scanResponses && scannedReplyKinds.contains(SensitiveKind.SECRET));
    }

    GuardrailsPolicy union(GuardrailsPolicy guardrailsPolicy) {
        Set<SensitiveKind> unionRedactedKinds = union(redactedKinds, guardrailsPolicy.redactedKinds);
        List<String> unionBlockedTerms = List.copyOf(union(blockedTerms, guardrailsPolicy.blockedTerms));
        List<String> unionMaskedTerms = List.copyOf(union(maskedTerms, guardrailsPolicy.maskedTerms));

        if (!scanResponses && !guardrailsPolicy.scanResponses) {
            return new GuardrailsPolicy(unionRedactedKinds, false, unionBlockedTerms, unionMaskedTerms);
        }

        Set<SensitiveKind> unionScannedReplyKinds = new HashSet<>(unionRedactedKinds);

        if (scanResponses) {
            unionScannedReplyKinds.addAll(scannedReplyKinds);
        }

        if (guardrailsPolicy.scanResponses) {
            unionScannedReplyKinds.addAll(guardrailsPolicy.scannedReplyKinds);
        }

        return new GuardrailsPolicy(
            unionRedactedKinds, true, unionScannedReplyKinds, unionBlockedTerms, unionMaskedTerms);
    }

    private static <T> Set<T> union(Collection<T> firstCollection, Collection<T> secondCollection) {
        Set<T> union = new LinkedHashSet<>(firstCollection);

        union.addAll(secondCollection);

        return union;
    }
}
