/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ToolApprovalSecretsTest {

    private static final String LABEL = "[REDACTED_SECRET_1_0a1b2c3d]";
    private static final String OTHER_LABEL = "[REDACTED_SECRET_2_0a1b2c3d]";
    private static final String SECRET = "AKIAIOSFODNN7EXAMPLE";

    @Test
    void testTextOfAnApprovalWithoutASecretIsUnchanged() {
        AiHubToolApproval aiHubToolApproval = new AiHubToolApproval();

        aiHubToolApproval.setArguments("{\"name\":\"" + SECRET + "\"}");

        assertThat(ToolApprovalSecrets.hide(aiHubToolApproval, "Saved " + SECRET)).isEqualTo("Saved " + SECRET);
    }

    @Test
    void testSecretInsideANestedDefinitionIsHiddenInEveryEscapedForm() {
        String privateKey = "-----BEGIN KEY-----\nabc\"def\n-----END KEY-----";

        AiHubToolApproval aiHubToolApproval = createApproval(
            toNestedArguments(privateKey), toNestedArguments(LABEL));

        String jsonResult = JsonUtils.write(Map.of("definition", JsonUtils.write(Map.of("key", privateKey))));

        assertThat(ToolApprovalSecrets.hide(aiHubToolApproval, "Refused " + privateKey))
            .isEqualTo("Refused [REDACTED_SECRET]");
        assertThat(ToolApprovalSecrets.hide(aiHubToolApproval, jsonResult)).doesNotContain("abc")
            .contains("[REDACTED_SECRET]");
    }

    @Test
    void testRepeatedAndSeveralSecretsAreHidden() {
        AiHubToolApproval aiHubToolApproval = createApproval(
            "{\"first\":\"" + SECRET + "\",\"again\":\"x " + SECRET + "\",\"second\":\"hunter2-secret\"}",
            "{\"first\":\"" + LABEL + "\",\"again\":\"x " + LABEL + "\",\"second\":\"" + OTHER_LABEL + "\"}");

        assertThat(ToolApprovalSecrets.hide(aiHubToolApproval, SECRET + " and hunter2-secret"))
            .isEqualTo("[REDACTED_SECRET] and [REDACTED_SECRET]");
    }

    @Test
    void testSecretsWithoutTextBetweenThemAreHiddenTogether() {
        AiHubToolApproval aiHubToolApproval = createApproval(
            "{\"text\":\"" + SECRET + "hunter2-secret\",\"name\":\"job\"}",
            "{\"text\":\"" + LABEL + OTHER_LABEL + "\",\"name\":\"job\"}");

        assertThat(ToolApprovalSecrets.hide(aiHubToolApproval, "Saved " + SECRET + "hunter2-secret"))
            .isEqualTo("Saved [REDACTED_SECRET]");
    }

    @Test
    void testTextIsWithheldWhenTheSecretsCannotBeToldApart() {
        AiHubToolApproval aiHubToolApproval = createApproval(
            "{\"text\":\"one two three\"}", "{\"text\":\"" + LABEL + " " + OTHER_LABEL + "\"}");

        assertThat(ToolApprovalSecrets.hide(aiHubToolApproval, "Saved one")).isEqualTo(
            ToolApprovalSecrets.WITHHELD_TEXT);
        assertThat(
            ToolApprovalSecrets.hide(
                createApproval("{\"other\":1}", "{\"text\":\"" + LABEL + "\"}"), "Saved one"))
                    .isEqualTo(ToolApprovalSecrets.WITHHELD_TEXT);
    }

    private static AiHubToolApproval createApproval(String arguments, String labelledArguments) {
        AiHubToolApproval aiHubToolApproval = new AiHubToolApproval();

        aiHubToolApproval.setArguments(arguments);
        aiHubToolApproval.setLabelledArguments(labelledArguments);

        return aiHubToolApproval;
    }

    private static String toNestedArguments(String key) {
        return JsonUtils.write(Map.of("definition", JsonUtils.write(Map.of("key", key))));
    }
}
