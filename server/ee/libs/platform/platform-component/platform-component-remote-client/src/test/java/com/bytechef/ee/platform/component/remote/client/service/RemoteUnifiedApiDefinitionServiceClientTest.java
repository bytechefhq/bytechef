/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.remote.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.UnifiedApiDefinition.UnifiedApiCategory;
import com.bytechef.component.definition.unified.accounting.AccountingModelType;
import com.bytechef.component.definition.unified.base.model.UnifiedInputModel;
import com.bytechef.component.definition.unified.crm.CrmModelType;
import com.bytechef.component.definition.unified.crm.model.AccountUnifiedInputModel;
import com.bytechef.component.definition.unified.crm.model.AccountUnifiedOutputModel;
import com.bytechef.component.definition.unified.crm.model.common.LifecycleStage;
import com.bytechef.ee.platform.component.remote.grpc.ComponentProtoMapper;
import com.bytechef.ee.platform.component.remote.grpc.UnifiedApiDefinitionRemoteServiceGrpcServer;
import com.bytechef.ee.platform.component.remote.grpc.UnifiedApiProtoMapper;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.domain.UnifiedApiPage;
import com.bytechef.platform.component.service.UnifiedApiDefinitionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.cloud.client.discovery.simple.InstanceProperties;
import org.springframework.cloud.client.discovery.simple.SimpleDiscoveryClient;
import org.springframework.cloud.client.discovery.simple.SimpleDiscoveryProperties;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class RemoteUnifiedApiDefinitionServiceClientTest {

    private static final ComponentConnection COMPONENT_CONNECTION = new ComponentConnection(
        "crmTest", 1, 7L, Map.of("token", "secret"), AuthorizationType.BEARER_TOKEN);
    private static final OffsetDateTime CREATED_DATE = OffsetDateTime.of(2026, 1, 2, 3, 4, 5, 0, ZoneOffset.UTC);

    private final UnifiedApiDefinitionService unifiedApiDefinitionService = mock(UnifiedApiDefinitionService.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteUnifiedApiDefinitionServiceClient remoteUnifiedApiDefinitionServiceClient;

    @BeforeEach
    void beforeEach() throws IOException {
        JsonMapper jsonMapper = new JsonMapper();

        inProcessGrpc = new InProcessGrpc(
            new UnifiedApiDefinitionRemoteServiceGrpcServer(
                unifiedApiDefinitionService, new ComponentProtoMapper(jsonMapper),
                new UnifiedApiProtoMapper(jsonMapper)),
            List.of(), List.of());

        remoteUnifiedApiDefinitionServiceClient = new RemoteUnifiedApiDefinitionServiceClient(
            new FixedGrpcChannels(inProcessGrpc.channel()), createDiscoveryClient(), jsonMapper);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testExecuteCreate() {
        AccountUnifiedInputModel accountUnifiedInputModel = new AccountUnifiedInputModel(
            "Acme", "Rockets", "Aerospace", 12, LifecycleStage.CUSTOMER, CREATED_DATE, "https://acme.example.com", "3",
            List.of(), List.of(), List.of(), Map.of("tier", "gold"));

        ArgumentCaptor<ComponentConnection> componentConnectionArgumentCaptor =
            ArgumentCaptor.forClass(ComponentConnection.class);
        ArgumentCaptor<UnifiedInputModel> unifiedInputModelArgumentCaptor =
            ArgumentCaptor.forClass(UnifiedInputModel.class);

        when(unifiedApiDefinitionService.executeCreate(any(), any(), any(), any())).thenReturn("42");

        assertThat(
            remoteUnifiedApiDefinitionServiceClient.executeCreate(
                UnifiedApiCategory.CRM, CrmModelType.ACCOUNT, accountUnifiedInputModel, COMPONENT_CONNECTION))
                    .isEqualTo("42");

        verify(unifiedApiDefinitionService).executeCreate(
            eq(UnifiedApiCategory.CRM), eq(CrmModelType.ACCOUNT), unifiedInputModelArgumentCaptor.capture(),
            componentConnectionArgumentCaptor.capture());

        assertThat(unifiedInputModelArgumentCaptor.getValue())
            .isInstanceOf(AccountUnifiedInputModel.class)
            .usingRecursiveComparison()
            .isEqualTo(accountUnifiedInputModel);
        assertThat(componentConnectionArgumentCaptor.getValue())
            .usingRecursiveComparison()
            .isEqualTo(COMPONENT_CONNECTION);
    }

    @Test
    void testExecuteDelete() {
        remoteUnifiedApiDefinitionServiceClient.executeDelete(
            UnifiedApiCategory.ACCOUNTING, AccountingModelType.ACCOUNT, "42", COMPONENT_CONNECTION);

        verify(unifiedApiDefinitionService).executeDelete(
            eq(UnifiedApiCategory.ACCOUNTING), eq(AccountingModelType.ACCOUNT), eq("42"), any());
    }

    @Test
    void testExecuteGet() {
        AccountUnifiedOutputModel accountUnifiedOutputModel = createAccountUnifiedOutputModel();

        when(unifiedApiDefinitionService.executeGet(
            eq(UnifiedApiCategory.CRM), eq(CrmModelType.ACCOUNT), eq("42"), any()))
                .thenReturn(accountUnifiedOutputModel);

        assertThat(
            remoteUnifiedApiDefinitionServiceClient.executeGet(
                UnifiedApiCategory.CRM, CrmModelType.ACCOUNT, "42", COMPONENT_CONNECTION))
                    .isEqualTo(accountUnifiedOutputModel);
        assertThat(
            remoteUnifiedApiDefinitionServiceClient.executeGet(
                UnifiedApiCategory.CRM, CrmModelType.ACCOUNT, "43", COMPONENT_CONNECTION))
                    .isNull();
    }

    @Test
    void testExecuteGetPage() {
        AccountUnifiedOutputModel accountUnifiedOutputModel = createAccountUnifiedOutputModel();

        when(unifiedApiDefinitionService.executeGetPage(
            eq(UnifiedApiCategory.CRM), eq(CrmModelType.ACCOUNT), eq(Map.of("after", "1")), any()))
                .thenReturn(new UnifiedApiPage(List.of(accountUnifiedOutputModel), Map.of("after", "2")));
        when(unifiedApiDefinitionService.executeGetPage(
            eq(UnifiedApiCategory.CRM), eq(CrmModelType.ACCOUNT), eq(Map.of()), any()))
                .thenReturn(new UnifiedApiPage(List.of(), null));

        assertThat(
            remoteUnifiedApiDefinitionServiceClient.executeGetPage(
                UnifiedApiCategory.CRM, CrmModelType.ACCOUNT, Map.of("after", "1"), COMPONENT_CONNECTION))
                    .isEqualTo(new UnifiedApiPage(List.of(accountUnifiedOutputModel), Map.of("after", "2")));
        assertThat(
            remoteUnifiedApiDefinitionServiceClient.executeGetPage(
                UnifiedApiCategory.CRM, CrmModelType.ACCOUNT, Map.of(), COMPONENT_CONNECTION))
                    .isEqualTo(new UnifiedApiPage(List.of(), null));
    }

    @Test
    void testExecuteUpdate() {
        AccountUnifiedOutputModel accountUnifiedOutputModel = createAccountUnifiedOutputModel();

        remoteUnifiedApiDefinitionServiceClient.executeUpdate(
            UnifiedApiCategory.CRM, CrmModelType.ACCOUNT, "42", accountUnifiedOutputModel, COMPONENT_CONNECTION);

        verify(unifiedApiDefinitionService).executeUpdate(
            eq(UnifiedApiCategory.CRM), eq(CrmModelType.ACCOUNT), eq("42"), eq(accountUnifiedOutputModel), any());
    }

    private static AccountUnifiedOutputModel createAccountUnifiedOutputModel() {
        return new AccountUnifiedOutputModel(
            "Acme", "Rockets", "Aerospace", 12, LifecycleStage.LEAD, CREATED_DATE, "https://acme.example.com", "3",
            List.of(), List.of(), List.of(), Map.of("tier", "gold"), "42", "remote-42", Map.of("raw", "value"),
            CREATED_DATE, CREATED_DATE);
    }

    private static SimpleDiscoveryClient createDiscoveryClient() {
        InstanceProperties instanceProperties = new InstanceProperties();

        instanceProperties.setHost("worker-1");
        instanceProperties.setInstanceId("worker-1");
        instanceProperties.setMetadata(Map.of("components", "[{\"name\":\"crmTest\"}]", "grpc-port", "9090"));
        instanceProperties.setPort(8080);
        instanceProperties.setServiceId("worker-app");

        SimpleDiscoveryProperties simpleDiscoveryProperties = new SimpleDiscoveryProperties();

        simpleDiscoveryProperties.setInstances(Map.of("worker-app", List.of(instanceProperties)));

        return new SimpleDiscoveryClient(simpleDiscoveryProperties);
    }
}
