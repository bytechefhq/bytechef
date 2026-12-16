/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.remote.client.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.bytechef.ee.remote.client.DefaultRestClient;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.constant.PlatformType;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.core.ParameterizedTypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteActionDefinitionFacadeClientTest {

    private final DefaultRestClient defaultRestClient = mock(DefaultRestClient.class);
    private final JsonMapper jsonMapper = new JsonMapper();

    private final RemoteActionDefinitionFacadeClient remoteActionDefinitionFacadeClient =
        new RemoteActionDefinitionFacadeClient(defaultRestClient, mock(DiscoveryClient.class), jsonMapper);

    @Test
    void testExecutePerformSendsTheAiUsageContextApartFromTheJobPrincipal() {
        AiUsageContext aiUsageContext = AiUsageContext.builder(AiUsageSource.OTHER)
            .connectedUserId(8L)
            .jobPrincipalId(4L)
            .platformType(PlatformType.EMBEDDED)
            .build();

        AiUsageContextHolder.runWith(aiUsageContext, this::executePerform);

        JsonNode requestJsonNode = captureRequest();

        JsonNode aiUsageContextJsonNode = requestJsonNode.get("aiUsageContext");

        assertThat(jsonMapper.treeToValue(aiUsageContextJsonNode, AiUsageContext.class)).isEqualTo(aiUsageContext);
        assertThat(requestJsonNode.hasNonNull("jobPrincipalId")).isFalse();
        assertThat(requestJsonNode.hasNonNull("type")).isFalse();
    }

    @Test
    void testExecutePerformWithoutAnAiUsageContext() {
        executePerform();

        JsonNode requestJsonNode = captureRequest();

        assertThat(requestJsonNode.hasNonNull("aiUsageContext")).isFalse();
    }

    private JsonNode captureRequest() {
        ArgumentCaptor<Object> requestArgumentCaptor = ArgumentCaptor.forClass(Object.class);

        verify(defaultRestClient).post(
            any(), requestArgumentCaptor.capture(), any(ParameterizedTypeReference.class));

        return jsonMapper.valueToTree(requestArgumentCaptor.getValue());
    }

    private void executePerform() {
        remoteActionDefinitionFacadeClient.executePerform(
            "openAi", 1, "ask", null, null, null, null, null, Map.of(), Map.of(), Map.of(), 2L, null, false, null, null,
            null);
    }
}
