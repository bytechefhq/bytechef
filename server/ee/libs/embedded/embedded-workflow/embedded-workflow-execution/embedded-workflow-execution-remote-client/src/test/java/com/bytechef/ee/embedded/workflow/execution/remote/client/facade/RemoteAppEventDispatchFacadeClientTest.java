/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution.remote.client.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchRequestDTO;
import com.bytechef.ee.embedded.workflow.execution.dto.AppEventDispatchResultDTO;
import com.bytechef.ee.embedded.workflow.execution.facade.AppEventDispatchFacade;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.AppEventDispatchProtoMapper;
import com.bytechef.ee.embedded.workflow.execution.remote.grpc.AppEventDispatchRemoteServiceGrpcServer;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.GrpcRemoteExceptionHandler;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.ee.remote.grpc.interceptor.TenantContextClientInterceptor;
import com.bytechef.ee.remote.grpc.interceptor.TenantContextServerInterceptor;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.tenant.TenantContext;
import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ClientInterceptors;
import io.grpc.Deadline;
import io.grpc.MethodDescriptor;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.io.IOException;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.grpc.server.exception.GrpcExceptionHandlerInterceptor;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class RemoteAppEventDispatchFacadeClientTest {

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .build();
    private static final String PAYLOAD_JSON = """
        {"orderId":17,"customerId":9007199254740993,"reference":123456789012345678901234567890,"total":10.50,\
        "whole":1.0,"small":1e-7,"note":null,"paid":true,"options":{},"tags":[],\
        "items":[{"sku":"b","count":2,"discount":null},"text",3,null]}""";

    private final AppEventDispatchFacade appEventDispatchFacade = mock(AppEventDispatchFacade.class);

    private InProcessGrpc inProcessGrpc;

    @BeforeEach
    void beforeEach() throws IOException {
        inProcessGrpc = new InProcessGrpc(
            new AppEventDispatchRemoteServiceGrpcServer(
                appEventDispatchFacade, new AppEventDispatchProtoMapper(OBJECT_MAPPER)),
            List.of(
                new TenantContextServerInterceptor(),
                new GrpcExceptionHandlerInterceptor(new GrpcRemoteExceptionHandler())),
            List.of(new TenantContextClientInterceptor()));
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();

        TenantContext.resetCurrentTenantId();
    }

    @Test
    void testDispatchSendsRequest() {
        WorkflowExecutionId integrationWorkflowExecutionId = WorkflowExecutionId.of(
            PlatformType.EMBEDDED, 3, "uuid-1", "trigger_1");
        WorkflowExecutionId automationWorkflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 4, "uuid-2", "trigger_2");

        Object payload = OBJECT_MAPPER.readValue(PAYLOAD_JSON, Object.class);

        AppEventDispatchRequestDTO appEventDispatchRequestDTO = dispatchAndCapture(
            new AppEventDispatchRequestDTO(
                1, 2, "key-1", payload, List.of(integrationWorkflowExecutionId, automationWorkflowExecutionId)));

        assertThat(appEventDispatchRequestDTO)
            .usingRecursiveComparison()
            .isEqualTo(
                new AppEventDispatchRequestDTO(
                    1, 2, "key-1", payload, List.of(integrationWorkflowExecutionId, automationWorkflowExecutionId)));
    }

    @Test
    void testDispatchKeepsPayloadTypesAndText() {
        Object payload = OBJECT_MAPPER.readValue(PAYLOAD_JSON, Object.class);

        AppEventDispatchRequestDTO appEventDispatchRequestDTO = dispatchAndCapture(createRequest(payload));

        assertThat(appEventDispatchRequestDTO.payload()).isEqualTo(payload)
            .isInstanceOfSatisfying(Map.class, map -> {
                assertThat(map.get("orderId")).isEqualTo(17);
                assertThat(map.get("customerId")).isEqualTo(9007199254740993L);
                assertThat(map.get("reference")).isEqualTo(new BigInteger("123456789012345678901234567890"));
                assertThat(map.get("total")).isEqualTo(10.5);
                assertThat(map.get("whole")).isEqualTo(1.0);
                assertThat(map.containsKey("note")).isTrue();
                assertThat(map.get("options")).isEqualTo(Map.of());
                assertThat(map.get("items")).isInstanceOf(List.class);
            });
        assertThat(OBJECT_MAPPER.writeValueAsString(appEventDispatchRequestDTO.payload()))
            .isEqualTo(OBJECT_MAPPER.writeValueAsString(payload));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "[{\"orderId\":1},{\"orderId\":2}]", "\"\"", "\"text\"", "17", "1.0", "true", "{}", "[]"
    })
    void testDispatchKeepsPayloadOfAnyJsonType(String payloadJson) {
        Object payload = OBJECT_MAPPER.readValue(payloadJson, Object.class);

        AppEventDispatchRequestDTO appEventDispatchRequestDTO = dispatchAndCapture(createRequest(payload));

        assertThat(appEventDispatchRequestDTO.payload()).isEqualTo(payload);
    }

    @Test
    void testDispatchReturnsFailedWorkflowExecutionIds() {
        WorkflowExecutionId failedWorkflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, 4, "uuid-2", "trigger_2");

        when(appEventDispatchFacade.dispatch(any()))
            .thenReturn(new AppEventDispatchResultDTO(false, List.of(failedWorkflowExecutionId)));

        AppEventDispatchResultDTO appEventDispatchResultDTO =
            createClient(inProcessGrpc.channel()).dispatch(createRequest(Map.of()));

        assertThat(appEventDispatchResultDTO)
            .usingRecursiveComparison()
            .isEqualTo(new AppEventDispatchResultDTO(false, List.of(failedWorkflowExecutionId)));
    }

    @Test
    void testDispatchReturnsPayloadConflict() {
        when(appEventDispatchFacade.dispatch(any())).thenReturn(new AppEventDispatchResultDTO(true, List.of()));

        assertThat(createClient(inProcessGrpc.channel()).dispatch(createRequest(Map.of())))
            .isEqualTo(new AppEventDispatchResultDTO(true, List.of()));
    }

    @Test
    void testDispatchRunsForTenantOfCaller() {
        AtomicReference<String> tenantIdReference = new AtomicReference<>();

        when(appEventDispatchFacade.dispatch(any())).thenAnswer(invocationOnMock -> {
            tenantIdReference.set(TenantContext.getCurrentTenantId());

            return new AppEventDispatchResultDTO(false, List.of());
        });

        TenantContext.setCurrentTenantId("000042");

        createClient(inProcessGrpc.channel()).dispatch(createRequest(Map.of()));

        assertThat(tenantIdReference.get()).isEqualTo("000042");
    }

    @Test
    void testDispatchThrowsWhenServerFails() {
        when(appEventDispatchFacade.dispatch(any())).thenThrow(new IllegalStateException("database is down"));

        assertDispatchFails(createClient(inProcessGrpc.channel()), Status.Code.INTERNAL);
    }

    @Test
    void testDispatchThrowsWhenServerIsUnavailable() {
        RemoteAppEventDispatchFacadeClient remoteAppEventDispatchFacadeClient = createClient(inProcessGrpc.channel());

        inProcessGrpc.close();

        assertDispatchFails(remoteAppEventDispatchFacadeClient, Status.Code.UNAVAILABLE);
    }

    @Test
    void testDispatchWaitsTwoMinutesAtMost() {
        AtomicReference<Deadline> deadlineReference = new AtomicReference<>();

        when(appEventDispatchFacade.dispatch(any())).thenReturn(new AppEventDispatchResultDTO(false, List.of()));

        Channel channel = ClientInterceptors.intercept(
            inProcessGrpc.channel(), new DeadlineRecordingClientInterceptor(deadlineReference));

        createClient(channel).dispatch(createRequest(Map.of()));

        Deadline deadline = deadlineReference.get();

        assertThat(deadline).isNotNull();
        assertThat(deadline.timeRemaining(TimeUnit.SECONDS)).isBetween(90L, 120L);
    }

    private static void assertDispatchFails(
        RemoteAppEventDispatchFacadeClient remoteAppEventDispatchFacadeClient, Status.Code code) {

        assertThatThrownBy(() -> remoteAppEventDispatchFacadeClient.dispatch(createRequest(Map.of())))
            .isInstanceOfSatisfying(StatusRuntimeException.class, statusRuntimeException -> {
                Status status = statusRuntimeException.getStatus();

                assertThat(status.getCode()).isEqualTo(code);
            });
    }

    private RemoteAppEventDispatchFacadeClient createClient(Channel channel) {
        return new RemoteAppEventDispatchFacadeClient(new FixedGrpcChannels(channel), OBJECT_MAPPER);
    }

    private static AppEventDispatchRequestDTO createRequest(Object payload) {
        return new AppEventDispatchRequestDTO(1, 2, "key-1", payload, List.of());
    }

    private AppEventDispatchRequestDTO dispatchAndCapture(AppEventDispatchRequestDTO appEventDispatchRequestDTO) {
        when(appEventDispatchFacade.dispatch(any())).thenReturn(new AppEventDispatchResultDTO(false, List.of()));

        createClient(inProcessGrpc.channel()).dispatch(appEventDispatchRequestDTO);

        ArgumentCaptor<AppEventDispatchRequestDTO> argumentCaptor = ArgumentCaptor.forClass(
            AppEventDispatchRequestDTO.class);

        verify(appEventDispatchFacade).dispatch(argumentCaptor.capture());

        return argumentCaptor.getValue();
    }

    private record DeadlineRecordingClientInterceptor(AtomicReference<Deadline> deadlineReference)
        implements ClientInterceptor {

        @Override
        public <T, R> ClientCall<T, R> interceptCall(
            MethodDescriptor<T, R> methodDescriptor, CallOptions callOptions, Channel channel) {

            deadlineReference.set(callOptions.getDeadline());

            return channel.newCall(methodDescriptor, callOptions);
        }
    }
}
