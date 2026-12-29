/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.webhook.executor;

import com.bytechef.component.definition.TriggerDefinition.WebhookDeliveryId;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.component.trigger.WebhookRequest.WebhookBodyImpl;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
final class WebhookDeliveryIdResolver {

    private static final int MAX_LENGTH = 255;

    private WebhookDeliveryIdResolver() {
    }

    static Optional<String> resolve(
        WebhookDeliveryId webhookDeliveryId, WebhookRequest webhookRequest,
        Supplier<Map<String, ?>> triggerParametersSupplier) {

        Object value = switch (webhookDeliveryId.source()) {
            case BODY_PROPERTY -> getBodyProperty(webhookRequest, webhookDeliveryId.name());
            case HEADER -> getHeader(webhookRequest, webhookDeliveryId.name());
            case HEADER_NAMED_BY -> getNamedHeader(
                webhookRequest, webhookDeliveryId.name(), triggerParametersSupplier);
        };

        return toDeliveryId(value);
    }

    private static @Nullable Object getBodyProperty(WebhookRequest webhookRequest, String name) {
        WebhookBodyImpl body = webhookRequest.body();

        if (body != null && body.getContent() instanceof Map<?, ?> content) {
            return content.get(name);
        }

        return null;
    }

    private static @Nullable String getHeader(WebhookRequest webhookRequest, String name) {
        Map<String, List<String>> headers = webhookRequest.headers();

        for (Map.Entry<String, List<String>> header : headers.entrySet()) {
            String headerName = header.getKey();

            if (headerName.equalsIgnoreCase(name)) {
                List<String> values = header.getValue();

                return values.isEmpty() ? null : values.getFirst();
            }
        }

        return null;
    }

    private static @Nullable String getNamedHeader(
        WebhookRequest webhookRequest, String propertyName,
        Supplier<Map<String, ?>> triggerParametersSupplier) {

        Map<String, ?> triggerParameters = triggerParametersSupplier.get();

        if (triggerParameters.get(propertyName) instanceof String headerName && !headerName.isBlank()) {
            return getHeader(webhookRequest, headerName.trim());
        }

        return null;
    }

    private static Optional<String> toDeliveryId(@Nullable Object value) {
        boolean textOrWholeNumber = value instanceof String || value instanceof Integer || value instanceof Long ||
            value instanceof BigInteger;

        if (!textOrWholeNumber) {
            return Optional.empty();
        }

        String text = String.valueOf(value);

        String deliveryId = text.trim();

        if (deliveryId.isEmpty() || deliveryId.length() > MAX_LENGTH) {
            return Optional.empty();
        }

        boolean controlCharacterPresent = deliveryId.chars()
            .anyMatch(Character::isISOControl);

        if (controlCharacterPresent) {
            return Optional.empty();
        }

        return Optional.of(deliveryId);
    }
}
