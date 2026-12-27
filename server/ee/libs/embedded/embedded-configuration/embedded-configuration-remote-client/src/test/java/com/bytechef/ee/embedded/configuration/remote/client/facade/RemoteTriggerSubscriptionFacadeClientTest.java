/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.client.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.configuration.domain.TriggerSubscription;
import com.bytechef.ee.embedded.configuration.domain.TriggerSubscriptionErrorCode;
import com.bytechef.ee.embedded.configuration.domain.TriggerSubscriptionStatus;
import com.bytechef.ee.embedded.configuration.dto.ComponentTriggerDTO;
import com.bytechef.ee.embedded.configuration.dto.TriggerSubscriptionDTO;
import com.bytechef.ee.embedded.configuration.exception.TriggerSubscriptionEnableException;
import com.bytechef.ee.embedded.configuration.exception.TriggerSubscriptionErrorType;
import com.bytechef.ee.embedded.configuration.facade.TriggerSubscriptionFacade;
import com.bytechef.ee.embedded.configuration.remote.grpc.TriggerSubscriptionFacadeRemoteServiceGrpcServer;
import com.bytechef.ee.embedded.configuration.remote.grpc.TriggerSubscriptionProtoMapper;
import com.bytechef.ee.remote.grpc.FixedGrpcChannels;
import com.bytechef.ee.remote.grpc.InProcessGrpc;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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
class RemoteTriggerSubscriptionFacadeClientTest {

    private final TriggerSubscriptionFacade triggerSubscriptionFacade = mock(TriggerSubscriptionFacade.class);

    private InProcessGrpc inProcessGrpc;
    private RemoteTriggerSubscriptionFacadeClient remoteTriggerSubscriptionFacadeClient;

    @BeforeEach
    void beforeEach() throws IOException {
        ObjectMapper objectMapper = JsonMapper.builder()
            .build();

        inProcessGrpc = new InProcessGrpc(
            new TriggerSubscriptionFacadeRemoteServiceGrpcServer(
                triggerSubscriptionFacade, new TriggerSubscriptionProtoMapper(objectMapper)),
            List.of(), List.of());

        remoteTriggerSubscriptionFacadeClient = new RemoteTriggerSubscriptionFacadeClient(
            new FixedGrpcChannels(inProcessGrpc.channel()), objectMapper);
    }

    @AfterEach
    void afterEach() {
        inProcessGrpc.close();
    }

    @Test
    void testCreateTriggerSubscription() {
        Map<String, Object> input = Map.of("channels", List.of("a", "b"), "limit", 5);
        TriggerSubscriptionDTO triggerSubscriptionDTO = createTriggerSubscriptionDTO(true);

        when(
            triggerSubscriptionFacade.createTriggerSubscription(
                "user", "slack", 1, "newMessage", input, "name", null, "https://example.com", 7L, Environment.STAGING))
                    .thenReturn(triggerSubscriptionDTO);

        assertThat(
            remoteTriggerSubscriptionFacadeClient.createTriggerSubscription(
                "user", "slack", 1, "newMessage", input, "name", null, "https://example.com", 7L, Environment.STAGING))
                    .isEqualTo(triggerSubscriptionDTO);
    }

    @Test
    void testCreateTriggerSubscriptionEnableFailure() {
        when(
            triggerSubscriptionFacade.createTriggerSubscription(
                "user", "slack", 1, "newMessage", Map.of(), null, null, null, null, Environment.PRODUCTION))
                    .thenThrow(
                        new TriggerSubscriptionEnableException(
                            9L, TriggerSubscriptionErrorCode.API_ERROR, "Provider refused", new RuntimeException()));

        assertThatThrownBy(
            () -> remoteTriggerSubscriptionFacadeClient.createTriggerSubscription(
                "user", "slack", 1, "newMessage", Map.of(), null, null, null, null, Environment.PRODUCTION))
                    .isInstanceOf(TriggerSubscriptionEnableException.class)
                    .hasMessage("Provider refused")
                    .hasFieldOrPropertyWithValue("errorCode", TriggerSubscriptionErrorCode.API_ERROR)
                    .hasFieldOrPropertyWithValue("triggerSubscriptionId", 9L);
    }

    @Test
    void testDeleteTriggerSubscriptionNotFound() {
        doThrow(new ConfigurationException("No such one", TriggerSubscriptionErrorType.TRIGGER_SUBSCRIPTION_NOT_FOUND))
            .when(triggerSubscriptionFacade)
            .deleteTriggerSubscription("user", 3L, Environment.PRODUCTION);

        assertThatThrownBy(
            () -> remoteTriggerSubscriptionFacadeClient.deleteTriggerSubscription("user", 3L, Environment.PRODUCTION))
                .isInstanceOf(ConfigurationException.class)
                .hasMessage("No such one")
                .hasFieldOrPropertyWithValue("entityClass", TriggerSubscription.class)
                .hasFieldOrPropertyWithValue(
                    "errorKey", TriggerSubscriptionErrorType.TRIGGER_SUBSCRIPTION_NOT_FOUND.getErrorKey());
    }

    @Test
    void testEnableTriggerSubscription() {
        remoteTriggerSubscriptionFacadeClient.enableTriggerSubscription("user", 3L, true, Environment.DEVELOPMENT);

        verify(triggerSubscriptionFacade).enableTriggerSubscription("user", 3L, true, Environment.DEVELOPMENT);
    }

    @Test
    void testGetComponentTriggers() {
        List<ComponentTriggerDTO> componentTriggerDTOs = List.of(
            new ComponentTriggerDTO("newMessage", "New Message", null, "POLLING", "{}", null, true),
            new ComponentTriggerDTO("newUser", "New User", "A user", "STATIC_WEBHOOK", "{}", "{}", false));

        when(triggerSubscriptionFacade.getComponentTriggers("user", "slack", 1)).thenReturn(componentTriggerDTOs);

        assertThat(remoteTriggerSubscriptionFacadeClient.getComponentTriggers("user", "slack", 1))
            .isEqualTo(componentTriggerDTOs);
    }

    @Test
    void testGetTriggerSubscriptions() {
        List<TriggerSubscriptionDTO> triggerSubscriptionDTOs = List.of(
            createTriggerSubscriptionDTO(true), createTriggerSubscriptionDTO(false));

        when(triggerSubscriptionFacade.getTriggerSubscriptions("user", Environment.PRODUCTION))
            .thenReturn(triggerSubscriptionDTOs);

        assertThat(remoteTriggerSubscriptionFacadeClient.getTriggerSubscriptions("user", Environment.PRODUCTION))
            .isEqualTo(triggerSubscriptionDTOs);
    }

    @Test
    void testUpdateTriggerSubscription() {
        TriggerSubscriptionDTO triggerSubscriptionDTO = createTriggerSubscriptionDTO(false);

        when(
            triggerSubscriptionFacade.updateTriggerSubscription(
                "user", 3L, Map.of("a", "b"), null, "ext", null, Environment.PRODUCTION))
                    .thenReturn(triggerSubscriptionDTO);

        assertThat(
            remoteTriggerSubscriptionFacadeClient.updateTriggerSubscription(
                "user", 3L, Map.of("a", "b"), null, "ext", null, Environment.PRODUCTION))
                    .isEqualTo(triggerSubscriptionDTO);
    }

    private static TriggerSubscriptionDTO createTriggerSubscriptionDTO(boolean full) {
        Instant instant = Instant.parse("2025-01-02T03:04:05.123456Z");

        return new TriggerSubscriptionDTO(
            3L, "slack", 1, "newMessage", full ? "name" : null, full ? "ext" : null, Map.of("limit", 5),
            full ? "https://example.com" : null,
            full ? TriggerSubscriptionStatus.CONNECTION_ERROR : TriggerSubscriptionStatus.ENABLED,
            full ? TriggerSubscriptionErrorCode.OAUTH_REFRESH : null, full ? "error" : null,
            full ? "https://example.com/hook" : null, full ? instant : null, full ? "SUCCESS" : null,
            full ? "none" : null, instant, instant);
    }
}
