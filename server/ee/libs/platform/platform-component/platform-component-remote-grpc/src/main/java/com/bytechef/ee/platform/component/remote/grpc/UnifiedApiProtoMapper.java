/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.remote.grpc;

import com.bytechef.component.definition.UnifiedApiDefinition.ModelType;
import com.bytechef.component.definition.UnifiedApiDefinition.UnifiedApiCategory;
import com.bytechef.component.definition.unified.accounting.AccountingModelType;
import com.bytechef.component.definition.unified.ats.AtsModelType;
import com.bytechef.component.definition.unified.base.model.UnifiedInputModel;
import com.bytechef.component.definition.unified.base.model.UnifiedOutputModel;
import com.bytechef.component.definition.unified.crm.CrmModelType;
import com.bytechef.component.definition.unified.eccomerce.ECommerceModelType;
import com.bytechef.component.definition.unified.filestorage.FileStorageModelType;
import com.bytechef.component.definition.unified.hris.HrisModelType;
import com.bytechef.component.definition.unified.marketingautomation.MarketingAutomationModelType;
import com.bytechef.component.definition.unified.ticketing.TicketingModelType;
import com.bytechef.ee.platform.component.remote.grpc.proto.RemoteUnifiedApiPage;
import com.bytechef.ee.platform.component.remote.grpc.proto.RemoteUnifiedModel;
import com.bytechef.ee.remote.grpc.JsonBytes;
import com.bytechef.platform.component.domain.UnifiedApiPage;
import com.fasterxml.jackson.annotation.JsonAutoDetect.Visibility;
import com.google.protobuf.ByteString;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.ObjectMapper;

/**
 * Maps the unified API models. They are written by their fields, because their getters do not expose every field.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
public class UnifiedApiProtoMapper {

    private static final String MODEL_PACKAGE_PREFIX = "com.bytechef.component.definition.unified.";

    private final JsonBytes jsonBytes;
    private final ObjectMapper modelObjectMapper;

    public UnifiedApiProtoMapper(ObjectMapper objectMapper) {
        this.jsonBytes = new JsonBytes(objectMapper);
        this.modelObjectMapper = objectMapper.rebuild()
            .changeDefaultVisibility(visibilityChecker -> visibilityChecker
                .withFieldVisibility(Visibility.ANY)
                .withGetterVisibility(Visibility.NONE)
                .withIsGetterVisibility(Visibility.NONE))
            .build();
    }

    public ByteString toBytes(Map<String, ?> cursorParameters) {
        return jsonBytes.write(cursorParameters);
    }

    public Map<String, ?> toCursorParameters(ByteString cursorParameters) {
        Map<String, ?> map = jsonBytes.readMap(cursorParameters);

        return map == null ? Map.of() : map;
    }

    public static ModelType toModelType(UnifiedApiCategory category, String modelType) {
        return switch (category) {
            case ACCOUNTING -> AccountingModelType.valueOf(modelType);
            case ATS -> AtsModelType.valueOf(modelType);
            case CRM -> CrmModelType.valueOf(modelType);
            case E_COMMERCE -> ECommerceModelType.valueOf(modelType);
            case FILE_STORAGE -> FileStorageModelType.valueOf(modelType);
            case HRIS -> HrisModelType.valueOf(modelType);
            case MARKETING_AUTOMATION -> MarketingAutomationModelType.valueOf(modelType);
            case TICKETING -> TicketingModelType.valueOf(modelType);
        };
    }

    public static String toModelTypeName(ModelType modelType) {
        if (modelType instanceof Enum<?> modelTypeEnum) {
            return modelTypeEnum.name();
        }

        throw new IllegalArgumentException("Unknown unified API model type: " + modelType);
    }

    public RemoteUnifiedApiPage toProto(UnifiedApiPage unifiedApiPage) {
        RemoteUnifiedApiPage.Builder builder = RemoteUnifiedApiPage.newBuilder()
            .setCursorParameters(jsonBytes.write(unifiedApiPage.cursorParameters()));

        for (UnifiedOutputModel unifiedOutputModel : unifiedApiPage.content()) {
            builder.addContent(toProto(unifiedOutputModel));
        }

        return builder.build();
    }

    public RemoteUnifiedModel toProto(@Nullable UnifiedInputModel unifiedModel) {
        if (unifiedModel == null) {
            return RemoteUnifiedModel.getDefaultInstance();
        }

        Class<?> unifiedModelClass = unifiedModel.getClass();

        return RemoteUnifiedModel.newBuilder()
            .setType(unifiedModelClass.getName())
            .setValue(ByteString.copyFrom(modelObjectMapper.writeValueAsBytes(unifiedModel)))
            .build();
    }

    public UnifiedApiPage toUnifiedApiPage(RemoteUnifiedApiPage remoteUnifiedApiPage) {
        List<UnifiedOutputModel> content = new ArrayList<>();

        for (RemoteUnifiedModel remoteUnifiedModel : remoteUnifiedApiPage.getContentList()) {
            content.add(toUnifiedModel(remoteUnifiedModel, UnifiedOutputModel.class));
        }

        return new UnifiedApiPage(content, jsonBytes.readMap(remoteUnifiedApiPage.getCursorParameters()));
    }

    public <T extends UnifiedInputModel> @Nullable T toUnifiedModel(
        RemoteUnifiedModel remoteUnifiedModel, Class<T> unifiedModelType) {

        String type = remoteUnifiedModel.getType();

        if (type.isEmpty()) {
            return null;
        }

        if (!type.startsWith(MODEL_PACKAGE_PREFIX)) {
            throw new IllegalArgumentException("Unknown unified API model: " + type);
        }

        Class<? extends T> unifiedModelClass;

        try {
            unifiedModelClass = Class.forName(type)
                .asSubclass(unifiedModelType);
        } catch (ClassNotFoundException | ClassCastException exception) {
            throw new IllegalArgumentException("Unknown unified API model: " + type, exception);
        }

        byte[] value = remoteUnifiedModel.getValue()
            .toByteArray();

        return modelObjectMapper.readValue(value, unifiedModelClass);
    }
}
