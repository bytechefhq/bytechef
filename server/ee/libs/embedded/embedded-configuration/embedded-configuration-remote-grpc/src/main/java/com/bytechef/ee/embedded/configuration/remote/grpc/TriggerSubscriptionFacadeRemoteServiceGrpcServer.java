/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.grpc;

import com.bytechef.ee.embedded.configuration.dto.TriggerSubscriptionDTO;
import com.bytechef.ee.embedded.configuration.facade.TriggerSubscriptionFacade;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.ComponentTriggersRequest;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.CreateTriggerSubscriptionRequest;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.EnableTriggerSubscriptionRequest;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.RemoteComponentTriggers;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.RemoteTriggerSubscriptions;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionFacadeRemoteServiceGrpc;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionFailure;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionRequest;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionResult;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionsRequest;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.UpdateTriggerSubscriptionRequest;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.stub.StreamObserver;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class TriggerSubscriptionFacadeRemoteServiceGrpcServer
    extends TriggerSubscriptionFacadeRemoteServiceGrpc.TriggerSubscriptionFacadeRemoteServiceImplBase {

    private final TriggerSubscriptionFacade triggerSubscriptionFacade;
    private final TriggerSubscriptionProtoMapper triggerSubscriptionProtoMapper;

    @SuppressFBWarnings("EI")
    public TriggerSubscriptionFacadeRemoteServiceGrpcServer(
        TriggerSubscriptionFacade triggerSubscriptionFacade,
        TriggerSubscriptionProtoMapper triggerSubscriptionProtoMapper) {

        this.triggerSubscriptionFacade = triggerSubscriptionFacade;
        this.triggerSubscriptionProtoMapper = triggerSubscriptionProtoMapper;
    }

    @Override
    public void createTriggerSubscription(
        CreateTriggerSubscriptionRequest request, StreamObserver<TriggerSubscriptionResult> responseObserver) {

        respond(
            () -> triggerSubscriptionFacade.createTriggerSubscription(
                request.getExternalUserId(), request.getComponentName(), request.getComponentVersion(),
                request.getTriggerName(), triggerSubscriptionProtoMapper.toInput(request.getInput()),
                request.hasName() ? request.getName() : null,
                request.hasExternalId() ? request.getExternalId() : null,
                request.hasWebhookUrl() ? request.getWebhookUrl() : null,
                request.hasInstanceId() ? request.getInstanceId() : null, getEnvironment(request.getEnvironment())),
            responseObserver);
    }

    @Override
    public void deleteTriggerSubscription(
        TriggerSubscriptionRequest request, StreamObserver<TriggerSubscriptionResult> responseObserver) {

        respond(
            () -> {
                triggerSubscriptionFacade.deleteTriggerSubscription(
                    request.getExternalUserId(), request.getId(), getEnvironment(request.getEnvironment()));

                return null;
            },
            responseObserver);
    }

    @Override
    public void enableTriggerSubscription(
        EnableTriggerSubscriptionRequest request, StreamObserver<TriggerSubscriptionResult> responseObserver) {

        respond(
            () -> {
                triggerSubscriptionFacade.enableTriggerSubscription(
                    request.getExternalUserId(), request.getId(), request.getEnable(),
                    getEnvironment(request.getEnvironment()));

                return null;
            },
            responseObserver);
    }

    @Override
    public void getComponentTriggers(
        ComponentTriggersRequest request, StreamObserver<RemoteComponentTriggers> responseObserver) {

        RemoteComponentTriggers.Builder builder = RemoteComponentTriggers.newBuilder();

        try {
            triggerSubscriptionFacade
                .getComponentTriggers(
                    request.getExternalUserId(), request.getComponentName(), request.getComponentVersion())
                .stream()
                .map(triggerSubscriptionProtoMapper::toRemoteComponentTrigger)
                .forEach(builder::addComponentTriggers);
        } catch (RuntimeException exception) {
            builder.setFailure(getFailure(exception));
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    @Override
    public void getTriggerSubscription(
        TriggerSubscriptionRequest request, StreamObserver<TriggerSubscriptionResult> responseObserver) {

        respond(
            () -> triggerSubscriptionFacade.getTriggerSubscription(
                request.getExternalUserId(), request.getId(), getEnvironment(request.getEnvironment())),
            responseObserver);
    }

    @Override
    public void getTriggerSubscriptions(
        TriggerSubscriptionsRequest request, StreamObserver<RemoteTriggerSubscriptions> responseObserver) {

        RemoteTriggerSubscriptions.Builder builder = RemoteTriggerSubscriptions.newBuilder();

        triggerSubscriptionFacade
            .getTriggerSubscriptions(request.getExternalUserId(), getEnvironment(request.getEnvironment()))
            .stream()
            .map(triggerSubscriptionProtoMapper::toRemoteTriggerSubscription)
            .forEach(builder::addTriggerSubscriptions);

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    @Override
    public void updateTriggerSubscription(
        UpdateTriggerSubscriptionRequest request, StreamObserver<TriggerSubscriptionResult> responseObserver) {

        respond(
            () -> triggerSubscriptionFacade.updateTriggerSubscription(
                request.getExternalUserId(), request.getId(),
                triggerSubscriptionProtoMapper.toInput(request.getInput()),
                request.hasName() ? request.getName() : null,
                request.hasExternalId() ? request.getExternalId() : null,
                request.hasWebhookUrl() ? request.getWebhookUrl() : null, getEnvironment(request.getEnvironment())),
            responseObserver);
    }

    private TriggerSubscriptionFailure getFailure(RuntimeException exception) {
        return triggerSubscriptionProtoMapper.toFailure(exception)
            .orElseThrow(() -> exception);
    }

    private void respond(
        Supplier<@Nullable TriggerSubscriptionDTO> triggerSubscriptionSupplier,
        StreamObserver<TriggerSubscriptionResult> responseObserver) {

        TriggerSubscriptionResult.Builder builder = TriggerSubscriptionResult.newBuilder();

        try {
            TriggerSubscriptionDTO triggerSubscriptionDTO = triggerSubscriptionSupplier.get();

            if (triggerSubscriptionDTO != null) {
                builder.setTriggerSubscription(
                    triggerSubscriptionProtoMapper.toRemoteTriggerSubscription(triggerSubscriptionDTO));
            }
        } catch (RuntimeException exception) {
            builder.setFailure(getFailure(exception));
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    private static Environment getEnvironment(int environment) {
        return Environment.values()[environment];
    }
}
