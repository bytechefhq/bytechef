/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.remote.grpc;

import com.bytechef.ee.remote.grpc.JsonBytes;
import com.bytechef.platform.ai.usage.AiUsageEvent;
import com.google.protobuf.ByteString;
import java.util.Objects;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AiUsageProtoMapper {

    private static final TypeReference<AiUsageEvent> AI_USAGE_EVENT_TYPE_REFERENCE = new TypeReference<>() {};

    private final JsonBytes jsonBytes;

    public AiUsageProtoMapper(ObjectMapper objectMapper) {
        this.jsonBytes = new JsonBytes(objectMapper);
    }

    public AiUsageEvent toAiUsageEvent(ByteString bytes) {
        return Objects.requireNonNull(jsonBytes.read(bytes, AI_USAGE_EVENT_TYPE_REFERENCE));
    }

    public ByteString toBytes(AiUsageEvent aiUsageEvent) {
        return jsonBytes.write(aiUsageEvent);
    }
}
