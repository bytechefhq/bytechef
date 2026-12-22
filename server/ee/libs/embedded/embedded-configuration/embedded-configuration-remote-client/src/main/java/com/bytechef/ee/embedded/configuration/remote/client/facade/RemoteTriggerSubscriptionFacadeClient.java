/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.client.facade;

import com.bytechef.ee.embedded.configuration.domain.TriggerSubscriptionDisableReason;
import com.bytechef.ee.embedded.configuration.domain.TriggerSubscriptionStatus;
import com.bytechef.ee.embedded.configuration.dto.ComponentTriggerDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserTriggerSubscriptionDTO;
import com.bytechef.ee.embedded.configuration.dto.TriggerSubscriptionDTO;
import com.bytechef.ee.embedded.configuration.dto.TriggerSubscriptionTestEventResultDTO;
import com.bytechef.ee.embedded.configuration.dto.TriggerSubscriptionWebhookSettingsDTO;
import com.bytechef.ee.embedded.configuration.facade.TriggerSubscriptionFacade;
import com.bytechef.ee.embedded.configuration.remote.grpc.TriggerSubscriptionProtoMapper;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.ComponentTriggersRequest;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.CreateTriggerSubscriptionRequest;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.EnableTriggerSubscriptionRequest;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.RemoteComponentTriggers;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.RemoteTriggerSubscriptions;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionFacadeRemoteServiceGrpc;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionFacadeRemoteServiceGrpc.TriggerSubscriptionFacadeRemoteServiceBlockingStub;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionFailure;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionRequest;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionResult;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionsRequest;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.UpdateTriggerSubscriptionRequest;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteTriggerSubscriptionFacadeClient implements TriggerSubscriptionFacade {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final GrpcChannels grpcChannels;
    private final TriggerSubscriptionProtoMapper triggerSubscriptionProtoMapper;

    @SuppressFBWarnings("EI")
    public RemoteTriggerSubscriptionFacadeClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.grpcChannels = grpcChannels;
        this.triggerSubscriptionProtoMapper = new TriggerSubscriptionProtoMapper(objectMapper);
    }

    @Override
    public TriggerSubscriptionDTO createTriggerSubscription(
        String externalUserId, String componentName, int componentVersion, String triggerName, Map<String, ?> input,
        @Nullable String name, @Nullable String externalId, @Nullable String webhookUrl, @Nullable Long instanceId,
        Environment environment) {

        CreateTriggerSubscriptionRequest.Builder builder = CreateTriggerSubscriptionRequest.newBuilder()
            .setComponentName(componentName)
            .setComponentVersion(componentVersion)
            .setEnvironment(environment.ordinal())
            .setExternalUserId(externalUserId)
            .setInput(triggerSubscriptionProtoMapper.toInputBytes(input))
            .setTriggerName(triggerName);

        if (name != null) {
            builder.setName(name);
        }

        if (externalId != null) {
            builder.setExternalId(externalId);
        }

        if (webhookUrl != null) {
            builder.setWebhookUrl(webhookUrl);
        }

        if (instanceId != null) {
            builder.setInstanceId(instanceId);
        }

        TriggerSubscriptionResult triggerSubscriptionResult = getStub().createTriggerSubscription(builder.build());

        return getTriggerSubscription(triggerSubscriptionResult);
    }

    @Override
    public void deleteConnectedUserTriggerSubscriptions(long connectedUserId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteTriggerSubscription(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteTriggerSubscription(String externalUserId, long id, Environment environment) {
        TriggerSubscriptionResult triggerSubscriptionResult = getStub().deleteTriggerSubscription(
            TriggerSubscriptionRequest.newBuilder()
                .setEnvironment(environment.ordinal())
                .setExternalUserId(externalUserId)
                .setId(id)
                .build());

        checkFailure(triggerSubscriptionResult);
    }

    @Override
    public void disableConnectedUserTriggerSubscriptions(
        long connectedUserId, TriggerSubscriptionDisableReason reason) {

        throw new UnsupportedOperationException();
    }

    @Override
    public void enableTriggerSubscription(long id, boolean enable) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void enableTriggerSubscription(String externalUserId, long id, boolean enable, Environment environment) {
        TriggerSubscriptionResult triggerSubscriptionResult = getStub().enableTriggerSubscription(
            EnableTriggerSubscriptionRequest.newBuilder()
                .setEnable(enable)
                .setEnvironment(environment.ordinal())
                .setExternalUserId(externalUserId)
                .setId(id)
                .build());

        checkFailure(triggerSubscriptionResult);
    }

    @Override
    public List<ComponentTriggerDTO> getComponentTriggers(
        String externalUserId, String componentName, int componentVersion) {

        RemoteComponentTriggers remoteComponentTriggers = getStub().getComponentTriggers(
            ComponentTriggersRequest.newBuilder()
                .setComponentName(componentName)
                .setComponentVersion(componentVersion)
                .setExternalUserId(externalUserId)
                .build());

        if (remoteComponentTriggers.hasFailure()) {
            throw toException(remoteComponentTriggers.getFailure());
        }

        return remoteComponentTriggers.getComponentTriggersList()
            .stream()
            .map(triggerSubscriptionProtoMapper::toComponentTrigger)
            .toList();
    }

    @Override
    public List<TriggerSubscriptionDTO> getConnectedUserTriggerSubscriptions(long connectedUserId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public TriggerSubscriptionDTO getTriggerSubscription(String externalUserId, long id, Environment environment) {
        TriggerSubscriptionResult triggerSubscriptionResult = getStub().getTriggerSubscription(
            TriggerSubscriptionRequest.newBuilder()
                .setEnvironment(environment.ordinal())
                .setExternalUserId(externalUserId)
                .setId(id)
                .build());

        return getTriggerSubscription(triggerSubscriptionResult);
    }

    @Override
    public List<String> getTriggerSubscriptionComponentNames(long environmentId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Page<ConnectedUserTriggerSubscriptionDTO> getTriggerSubscriptions(
        long environmentId, @Nullable Long connectedUserId, @Nullable String componentName,
        @Nullable TriggerSubscriptionStatus status, int pageNumber) {

        throw new UnsupportedOperationException();
    }

    @Override
    public List<TriggerSubscriptionDTO> getTriggerSubscriptions(String externalUserId, Environment environment) {
        RemoteTriggerSubscriptions remoteTriggerSubscriptions = getStub().getTriggerSubscriptions(
            TriggerSubscriptionsRequest.newBuilder()
                .setEnvironment(environment.ordinal())
                .setExternalUserId(externalUserId)
                .build());

        return remoteTriggerSubscriptions.getTriggerSubscriptionsList()
            .stream()
            .map(triggerSubscriptionProtoMapper::toTriggerSubscription)
            .toList();
    }

    @Override
    public TriggerSubscriptionWebhookSettingsDTO getWebhookSettings(long environmentId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public TriggerSubscriptionWebhookSettingsDTO rotateSigningSecret(long environmentId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public TriggerSubscriptionTestEventResultDTO sendTestEvent(long environmentId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public TriggerSubscriptionDTO updateTriggerSubscription(
        String externalUserId, long id, Map<String, ?> input, @Nullable String name, @Nullable String externalId,
        @Nullable String webhookUrl, Environment environment) {

        UpdateTriggerSubscriptionRequest.Builder builder = UpdateTriggerSubscriptionRequest.newBuilder()
            .setEnvironment(environment.ordinal())
            .setExternalUserId(externalUserId)
            .setId(id)
            .setInput(triggerSubscriptionProtoMapper.toInputBytes(input));

        if (name != null) {
            builder.setName(name);
        }

        if (externalId != null) {
            builder.setExternalId(externalId);
        }

        if (webhookUrl != null) {
            builder.setWebhookUrl(webhookUrl);
        }

        TriggerSubscriptionResult triggerSubscriptionResult = getStub().updateTriggerSubscription(builder.build());

        return getTriggerSubscription(triggerSubscriptionResult);
    }

    @Override
    public TriggerSubscriptionWebhookSettingsDTO updateWebhookUrl(long environmentId, @Nullable String webhookUrl) {
        throw new UnsupportedOperationException();
    }

    private void checkFailure(TriggerSubscriptionResult triggerSubscriptionResult) {
        if (triggerSubscriptionResult.hasFailure()) {
            throw toException(triggerSubscriptionResult.getFailure());
        }
    }

    private TriggerSubscriptionFacadeRemoteServiceBlockingStub getStub() {
        return TriggerSubscriptionFacadeRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP));
    }

    private TriggerSubscriptionDTO getTriggerSubscription(TriggerSubscriptionResult triggerSubscriptionResult) {
        checkFailure(triggerSubscriptionResult);

        return triggerSubscriptionProtoMapper.toTriggerSubscription(
            triggerSubscriptionResult.getTriggerSubscription());
    }

    private RuntimeException toException(TriggerSubscriptionFailure triggerSubscriptionFailure) {
        return triggerSubscriptionProtoMapper.toException(
            triggerSubscriptionFailure,
            new IllegalStateException(CONFIGURATION_APP + " answered: " + triggerSubscriptionFailure.getMessage()));
    }
}
