/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class CreateApiCollectionToolCallbackTest {

    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    void testRejectsMissingContextPath() throws Exception {
        CreateApiCollectionToolCallback callback = new CreateApiCollectionToolCallback(
            mock(ApiCollectionFacade.class), mock(ProjectFacade.class));

        String result = callback.call(
            "{\"projectId\":\"1\",\"projectVersion\":1,\"environment\":\"DEVELOPMENT\",\"name\":\"x\"}");

        JsonNode node = jsonMapper.readTree(result);

        assertThat(node.has("error")).isTrue();
        assertThat(node.get("error")
            .asText()).contains("contextPath");
    }
}
