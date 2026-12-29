/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.guardrails.engine;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.ai.sensitivedata.SensitiveKind;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class GuardrailsPolicyTest {

    @Test
    void testUnionWithAPolicyThatAddsNothingEqualsTheFirstPolicy() {
        GuardrailsPolicy guardrailsPolicy = new GuardrailsPolicy(
            Set.of(SensitiveKind.PII), true, List.of("falcon", "eagle"), List.of("cat"));

        assertThat(guardrailsPolicy.union(new GuardrailsPolicy(Set.of(), false, List.of("eagle"), List.of())))
            .isEqualTo(guardrailsPolicy);
        assertThat(guardrailsPolicy.union(guardrailsPolicy)).isEqualTo(guardrailsPolicy);
    }

    @Test
    void testUnionKeepsScanningEveryKindThatOnePolicyScans() {
        GuardrailsPolicy scanningPolicy = new GuardrailsPolicy(Set.of(), true, List.of(), List.of());
        GuardrailsPolicy redactingPolicy = new GuardrailsPolicy(
            Set.of(SensitiveKind.PII), false, List.of(), List.of());

        GuardrailsPolicy guardrailsPolicy = redactingPolicy.union(scanningPolicy);

        assertThat(guardrailsPolicy.redactedKinds()).containsExactly(SensitiveKind.PII);
        assertThat(guardrailsPolicy.scanResponses()).isTrue();
        assertThat(guardrailsPolicy.scannedReplyKinds()).containsExactlyInAnyOrder(SensitiveKind.values());
        assertThat(guardrailsPolicy.isSecretMasked()).isTrue();
    }

    @Test
    void testUnionScansTheKindsThatTheOtherPolicyRedacts() {
        GuardrailsPolicy piiPolicy = new GuardrailsPolicy(Set.of(SensitiveKind.PII), true, List.of(), List.of());
        GuardrailsPolicy secretPolicy = new GuardrailsPolicy(
            Set.of(SensitiveKind.SECRET), false, List.of("falcon"), List.of());

        GuardrailsPolicy guardrailsPolicy = piiPolicy.union(secretPolicy);

        assertThat(guardrailsPolicy.scannedReplyKinds()).containsExactlyInAnyOrder(SensitiveKind.values());
        assertThat(guardrailsPolicy.blockedTerms()).containsExactly("falcon");
    }
}
