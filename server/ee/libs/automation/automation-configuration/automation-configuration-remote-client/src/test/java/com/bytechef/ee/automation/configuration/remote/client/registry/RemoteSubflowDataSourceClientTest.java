/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.registry;

import static com.bytechef.platform.workflow.task.dispatcher.definition.PropertyFactory.JSON_SCHEMA_PROPERTY_FACTORY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.definition.BaseProperty;
import com.bytechef.ee.automation.configuration.remote.grpc.SubflowDataSourceRemoteServiceGrpcServer;
import com.bytechef.ee.automation.configuration.remote.grpc.SubflowPropertyProtoMapper;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.domain.SubflowEntry;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteSubflowDataSourceClientTest {

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .build();

    private final SubflowDataSource subflowDataSource = mock(SubflowDataSource.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteSubflowDataSourceClient remoteSubflowDataSourceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new SubflowDataSourceRemoteServiceGrpcServer(subflowDataSource,
                new SubflowPropertyProtoMapper(OBJECT_MAPPER)),
            List.of(), List.of());

        remoteSubflowDataSourceClient = new RemoteSubflowDataSourceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()), OBJECT_MAPPER);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testGetSubWorkflowInputSchemaKeepsNestedPropertiesAndDefaults() {
        BaseProperty.BaseValueProperty<?> count = JSON_SCHEMA_PROPERTY_FACTORY.create("count", "integer");

        JSON_SCHEMA_PROPERTY_FACTORY.setDefaultValue(count, 5L);
        JSON_SCHEMA_PROPERTY_FACTORY.setRequired(count, true);

        BaseProperty.BaseValueProperty<?> names = JSON_SCHEMA_PROPERTY_FACTORY.create("names", "array");

        JSON_SCHEMA_PROPERTY_FACTORY.addChildren(
            names, List.of(JSON_SCHEMA_PROPERTY_FACTORY.create(null, "string")));

        BaseProperty.BaseValueProperty<?> inputs = JSON_SCHEMA_PROPERTY_FACTORY.create(null, "object");

        JSON_SCHEMA_PROPERTY_FACTORY.addChildren(inputs, List.of(count, names));

        when(subflowDataSource.getSubWorkflowInputSchema("workflow-uuid")).thenAnswer(invocation -> inputs);

        assertThat(remoteSubflowDataSourceClient.getSubWorkflowInputSchema("workflow-uuid"))
            .usingRecursiveComparison()
            .isEqualTo(inputs);
    }

    @Test
    void testMissingSchemaStaysMissing() {
        assertThat(remoteSubflowDataSourceClient.getSubWorkflowOutputSchema("workflow-uuid")).isNull();
    }

    @Test
    void testGetSubWorkflows() {
        SubflowEntry subflowEntry = new SubflowEntry("workflow-uuid", "Send invoice");

        when(subflowDataSource.getSubWorkflows(PlatformType.AUTOMATION, "newWorkflowCall", null))
            .thenReturn(List.of(subflowEntry));

        assertThat(
            remoteSubflowDataSourceClient.getSubWorkflows(PlatformType.AUTOMATION, "newWorkflowCall", null))
                .containsExactly(subflowEntry);
    }
}
