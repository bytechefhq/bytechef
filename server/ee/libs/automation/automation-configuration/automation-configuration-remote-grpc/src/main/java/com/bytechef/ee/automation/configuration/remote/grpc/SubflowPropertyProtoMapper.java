/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.grpc;

import static com.bytechef.platform.workflow.task.dispatcher.definition.PropertyFactory.JSON_SCHEMA_PROPERTY_FACTORY;

import com.bytechef.definition.BaseProperty;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.RemoteSubflowProperty;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.SubflowPropertyResult;
import com.bytechef.ee.remote.grpc.JsonBytes;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.ObjectMapper;

/**
 * Maps the schema of a called workflow's inputs or output, a property built from a JSON schema, to its proto message
 * and back. Only the types that a JSON schema knows can occur in it.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class SubflowPropertyProtoMapper {

    private final JsonBytes jsonBytes;

    public SubflowPropertyProtoMapper(ObjectMapper objectMapper) {
        this.jsonBytes = new JsonBytes(objectMapper);
    }

    public BaseProperty.@Nullable BaseValueProperty<?> toProperty(SubflowPropertyResult subflowPropertyResult) {
        return subflowPropertyResult.hasProperty() ? toProperty(subflowPropertyResult.getProperty()) : null;
    }

    public SubflowPropertyResult toResult(BaseProperty.@Nullable BaseValueProperty<?> property) {
        SubflowPropertyResult.Builder builder = SubflowPropertyResult.newBuilder();

        if (property != null) {
            builder.setProperty(toProto(property));
        }

        return builder.build();
    }

    private BaseProperty.BaseValueProperty<?> toProperty(RemoteSubflowProperty remoteSubflowProperty) {
        String type = remoteSubflowProperty.getType();

        BaseProperty.BaseValueProperty<?> property = JSON_SCHEMA_PROPERTY_FACTORY.create(
            remoteSubflowProperty.hasName() ? remoteSubflowProperty.getName() : null, type);

        JSON_SCHEMA_PROPERTY_FACTORY.setRequired(property, remoteSubflowProperty.getRequired());

        List<BaseProperty.BaseValueProperty<?>> children = new ArrayList<>();

        for (RemoteSubflowProperty child : remoteSubflowProperty.getChildrenList()) {
            children.add(toProperty(child));
        }

        if (!children.isEmpty()) {
            JSON_SCHEMA_PROPERTY_FACTORY.addChildren(property, children);
        }

        Object defaultValue = toDefaultValue(remoteSubflowProperty);

        if (defaultValue != null) {
            JSON_SCHEMA_PROPERTY_FACTORY.setDefaultValue(property, defaultValue);
        }

        return property;
    }

    private @Nullable Object toDefaultValue(RemoteSubflowProperty remoteSubflowProperty) {
        if (!remoteSubflowProperty.hasDefaultValue()) {
            return null;
        }

        Object defaultValue = jsonBytes.read(remoteSubflowProperty.getDefaultValue());

        if (defaultValue instanceof Number number) {
            return switch (remoteSubflowProperty.getType()) {
                case "integer" -> number.longValue();
                case "number" -> number.doubleValue();
                default -> number;
            };
        }

        return defaultValue;
    }

    private RemoteSubflowProperty toProto(BaseProperty.BaseValueProperty<?> property) {
        RemoteSubflowProperty.Builder builder = RemoteSubflowProperty.newBuilder()
            .setRequired(property.getRequired())
            .setType(toType(property));

        String name = property.getName();

        if (name != null) {
            builder.setName(name);
        }

        property.getDefaultValue()
            .ifPresent(defaultValue -> builder.setDefaultValue(jsonBytes.write(defaultValue)));

        if (property instanceof BaseProperty.BaseArrayProperty<?> ||
            property instanceof BaseProperty.BaseObjectProperty<?>) {

            for (BaseProperty.BaseValueProperty<?> child : JSON_SCHEMA_PROPERTY_FACTORY.getChildren(property)) {
                builder.addChildren(toProto(child));
            }
        }

        return builder.build();
    }

    private static String toType(BaseProperty.BaseValueProperty<?> property) {
        return switch (property) {
            case BaseProperty.BaseArrayProperty<?> _ -> "array";
            case BaseProperty.BaseBooleanProperty _ -> "boolean";
            case BaseProperty.BaseIntegerProperty _ -> "integer";
            case BaseProperty.BaseNumberProperty _ -> "number";
            case BaseProperty.BaseObjectProperty<?> _ -> "object";
            case BaseProperty.BaseStringProperty _ -> "string";
            default -> throw new IllegalArgumentException("Unsupported property: " + property.getClass());
        };
    }
}
