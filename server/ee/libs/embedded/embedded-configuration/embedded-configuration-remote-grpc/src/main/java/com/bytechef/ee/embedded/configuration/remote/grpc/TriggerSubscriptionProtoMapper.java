/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.remote.grpc;

import com.bytechef.ee.embedded.configuration.domain.TriggerSubscription;
import com.bytechef.ee.embedded.configuration.domain.TriggerSubscriptionErrorCode;
import com.bytechef.ee.embedded.configuration.domain.TriggerSubscriptionStatus;
import com.bytechef.ee.embedded.configuration.dto.ComponentTriggerDTO;
import com.bytechef.ee.embedded.configuration.dto.TriggerSubscriptionDTO;
import com.bytechef.ee.embedded.configuration.exception.TriggerSubscriptionEnableException;
import com.bytechef.ee.embedded.configuration.exception.TriggerSubscriptionErrorType;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.RemoteComponentTrigger;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.RemoteTriggerSubscription;
import com.bytechef.ee.embedded.configuration.remote.grpc.proto.TriggerSubscriptionFailure;
import com.bytechef.ee.remote.grpc.JsonBytes;
import com.bytechef.exception.ConfigurationException;
import com.google.protobuf.ByteString;
import com.google.protobuf.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class TriggerSubscriptionProtoMapper {

    private final JsonBytes jsonBytes;

    public TriggerSubscriptionProtoMapper(ObjectMapper objectMapper) {
        this.jsonBytes = new JsonBytes(objectMapper);
    }

    public ComponentTriggerDTO toComponentTrigger(RemoteComponentTrigger remoteComponentTrigger) {
        return new ComponentTriggerDTO(
            remoteComponentTrigger.getName(), remoteComponentTrigger.getTitle(),
            remoteComponentTrigger.hasDescription() ? remoteComponentTrigger.getDescription() : null,
            remoteComponentTrigger.getType(), remoteComponentTrigger.getInputSchema(),
            remoteComponentTrigger.hasOutputSchema() ? remoteComponentTrigger.getOutputSchema() : null,
            remoteComponentTrigger.getHasDynamicOutput());
    }

    public RuntimeException toException(TriggerSubscriptionFailure failure, Throwable cause) {
        if (failure.hasErrorCode()) {
            return new TriggerSubscriptionEnableException(
                failure.hasTriggerSubscriptionId() ? failure.getTriggerSubscriptionId() : null,
                TriggerSubscriptionErrorCode.valueOf(failure.getErrorCode()), failure.getMessage(), cause);
        }

        return new ConfigurationException(failure.getMessage(), getErrorType(failure.getErrorKey()));
    }

    /**
     * Returns the failure for the exceptions the REST API maps to its own answers, and empty for every other exception.
     */
    public Optional<TriggerSubscriptionFailure> toFailure(RuntimeException exception) {
        if (exception instanceof TriggerSubscriptionEnableException triggerSubscriptionEnableException) {
            TriggerSubscriptionErrorCode errorCode = triggerSubscriptionEnableException.getErrorCode();

            TriggerSubscriptionFailure.Builder builder = TriggerSubscriptionFailure.newBuilder()
                .setErrorCode(errorCode.name())
                .setMessage(getMessage(exception));

            Long triggerSubscriptionId = triggerSubscriptionEnableException.getTriggerSubscriptionId();

            if (triggerSubscriptionId != null) {
                builder.setTriggerSubscriptionId(triggerSubscriptionId);
            }

            return Optional.of(builder.build());
        }

        if (exception instanceof ConfigurationException configurationException &&
            configurationException.getEntityClass() == TriggerSubscription.class) {

            return Optional.of(
                TriggerSubscriptionFailure.newBuilder()
                    .setErrorKey(configurationException.getErrorKey())
                    .setMessage(getMessage(exception))
                    .build());
        }

        return Optional.empty();
    }

    public ByteString toInputBytes(Map<String, ?> input) {
        return jsonBytes.write(input);
    }

    public Map<String, ?> toInput(ByteString inputBytes) {
        Map<String, Object> input = jsonBytes.readMap(inputBytes);

        return input == null ? Map.of() : input;
    }

    public RemoteComponentTrigger toRemoteComponentTrigger(ComponentTriggerDTO componentTriggerDTO) {
        RemoteComponentTrigger.Builder builder = RemoteComponentTrigger.newBuilder()
            .setHasDynamicOutput(componentTriggerDTO.hasDynamicOutput())
            .setInputSchema(componentTriggerDTO.inputSchema())
            .setName(componentTriggerDTO.name())
            .setTitle(componentTriggerDTO.title())
            .setType(componentTriggerDTO.type());

        if (componentTriggerDTO.description() != null) {
            builder.setDescription(componentTriggerDTO.description());
        }

        if (componentTriggerDTO.outputSchema() != null) {
            builder.setOutputSchema(componentTriggerDTO.outputSchema());
        }

        return builder.build();
    }

    public RemoteTriggerSubscription toRemoteTriggerSubscription(TriggerSubscriptionDTO triggerSubscriptionDTO) {
        TriggerSubscriptionStatus status = triggerSubscriptionDTO.status();

        RemoteTriggerSubscription.Builder builder = RemoteTriggerSubscription.newBuilder()
            .setComponentName(triggerSubscriptionDTO.componentName())
            .setComponentVersion(triggerSubscriptionDTO.componentVersion())
            .setCreatedDate(toTimestamp(triggerSubscriptionDTO.createdDate()))
            .setId(triggerSubscriptionDTO.id())
            .setInput(toInputBytes(triggerSubscriptionDTO.input()))
            .setLastModifiedDate(toTimestamp(triggerSubscriptionDTO.lastModifiedDate()))
            .setStatus(status.name())
            .setTriggerName(triggerSubscriptionDTO.triggerName());

        TriggerSubscriptionErrorCode errorCode = triggerSubscriptionDTO.errorCode();

        if (errorCode != null) {
            builder.setErrorCode(errorCode.name());
        }

        Instant lastEventDate = triggerSubscriptionDTO.lastEventDate();

        if (lastEventDate != null) {
            builder.setLastEventDate(toTimestamp(lastEventDate));
        }

        if (triggerSubscriptionDTO.name() != null) {
            builder.setName(triggerSubscriptionDTO.name());
        }

        if (triggerSubscriptionDTO.externalId() != null) {
            builder.setExternalId(triggerSubscriptionDTO.externalId());
        }

        if (triggerSubscriptionDTO.webhookUrl() != null) {
            builder.setWebhookUrl(triggerSubscriptionDTO.webhookUrl());
        }

        if (triggerSubscriptionDTO.errorMessage() != null) {
            builder.setErrorMessage(triggerSubscriptionDTO.errorMessage());
        }

        if (triggerSubscriptionDTO.staticWebhookUrl() != null) {
            builder.setStaticWebhookUrl(triggerSubscriptionDTO.staticWebhookUrl());
        }

        if (triggerSubscriptionDTO.lastDeliveryStatus() != null) {
            builder.setLastDeliveryStatus(triggerSubscriptionDTO.lastDeliveryStatus());
        }

        if (triggerSubscriptionDTO.lastDeliveryError() != null) {
            builder.setLastDeliveryError(triggerSubscriptionDTO.lastDeliveryError());
        }

        return builder.build();
    }

    public TriggerSubscriptionDTO toTriggerSubscription(RemoteTriggerSubscription remoteTriggerSubscription) {
        return new TriggerSubscriptionDTO(
            remoteTriggerSubscription.getId(), remoteTriggerSubscription.getComponentName(),
            remoteTriggerSubscription.getComponentVersion(), remoteTriggerSubscription.getTriggerName(),
            remoteTriggerSubscription.hasName() ? remoteTriggerSubscription.getName() : null,
            remoteTriggerSubscription.hasExternalId() ? remoteTriggerSubscription.getExternalId() : null,
            toInput(remoteTriggerSubscription.getInput()),
            remoteTriggerSubscription.hasWebhookUrl() ? remoteTriggerSubscription.getWebhookUrl() : null,
            TriggerSubscriptionStatus.valueOf(remoteTriggerSubscription.getStatus()),
            remoteTriggerSubscription.hasErrorCode()
                ? TriggerSubscriptionErrorCode.valueOf(remoteTriggerSubscription.getErrorCode()) : null,
            remoteTriggerSubscription.hasErrorMessage() ? remoteTriggerSubscription.getErrorMessage() : null,
            remoteTriggerSubscription.hasStaticWebhookUrl() ? remoteTriggerSubscription.getStaticWebhookUrl() : null,
            remoteTriggerSubscription.hasLastEventDate()
                ? toInstant(remoteTriggerSubscription.getLastEventDate()) : null,
            remoteTriggerSubscription.hasLastDeliveryStatus()
                ? remoteTriggerSubscription.getLastDeliveryStatus() : null,
            remoteTriggerSubscription.hasLastDeliveryError()
                ? remoteTriggerSubscription.getLastDeliveryError() : null,
            toInstant(remoteTriggerSubscription.getCreatedDate()),
            toInstant(remoteTriggerSubscription.getLastModifiedDate()));
    }

    private static TriggerSubscriptionErrorType getErrorType(int errorKey) {
        return Stream
            .of(
                TriggerSubscriptionErrorType.NO_TRIGGER, TriggerSubscriptionErrorType.TRIGGER_SUBSCRIPTION_NOT_FOUND,
                TriggerSubscriptionErrorType.USER_INPUT_ERROR)
            .filter(errorType -> errorType.getErrorKey() == errorKey)
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("Unknown trigger subscription error key " + errorKey));
    }

    private static String getMessage(RuntimeException exception) {
        String message = exception.getMessage();

        return message == null ? "" : message;
    }

    private static Instant toInstant(Timestamp timestamp) {
        return Instant.ofEpochSecond(timestamp.getSeconds(), timestamp.getNanos());
    }

    private static Timestamp toTimestamp(Instant instant) {
        return Timestamp.newBuilder()
            .setSeconds(instant.getEpochSecond())
            .setNanos(instant.getNano())
            .build();
    }
}
