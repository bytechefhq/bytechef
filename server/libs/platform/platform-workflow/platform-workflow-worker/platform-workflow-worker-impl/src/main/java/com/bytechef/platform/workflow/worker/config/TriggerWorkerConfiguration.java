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

package com.bytechef.platform.workflow.worker.config;

import static com.bytechef.commons.util.MemoizationUtils.memoize;

import com.bytechef.atlas.worker.annotation.ConditionalOnWorker;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.platform.file.storage.TriggerFileStorage;
import com.bytechef.platform.workflow.worker.TriggerWorker;
import com.bytechef.platform.workflow.worker.executor.TriggerWorkerExecutor;
import com.bytechef.platform.workflow.worker.trigger.handler.DynamicTriggerHandlerProvider;
import com.bytechef.platform.workflow.worker.trigger.handler.TriggerHandler;
import com.bytechef.platform.workflow.worker.trigger.handler.TriggerHandlerProvider;
import com.bytechef.platform.workflow.worker.trigger.handler.TriggerHandlerRegistry;
import com.bytechef.platform.workflow.worker.trigger.handler.TriggerHandlerResolver;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnWorker
public class TriggerWorkerConfiguration {

    @Bean
    TriggerHandlerRegistry triggerHandlerRegistry(
        Map<String, TriggerHandler> triggerHandlerMap,
        @Autowired(required = false) TriggerHandlerProvider triggerHandlerProvider,
        @Autowired(required = false) List<DynamicTriggerHandlerProvider> dynamicTriggerHandlerProviders) {

        return new TriggerHandlerRegistryImpl(
            memoize(() -> MapUtils.concat(triggerHandlerMap, getTriggerHandlerMap(triggerHandlerProvider))),
            dynamicTriggerHandlerProviders == null ? List.of() : dynamicTriggerHandlerProviders);
    }

    @Bean
    TriggerHandlerResolver triggerHandlerResolver(TriggerHandlerRegistry triggerHandlerRegistry) {
        return new TriggerHandlerResolver(triggerHandlerRegistry);
    }

    @Bean
    TriggerWorker triggerWorker(
        ApplicationEventPublisher eventPublisher, TriggerFileStorage triggerFileStorage,
        TriggerWorkerExecutor triggerWorkerExecutor, TriggerHandlerResolver triggerHandlerResolver) {

        return new TriggerWorker(
            eventPublisher, triggerFileStorage, triggerHandlerResolver, triggerWorkerExecutor);
    }

    private static Map<String, TriggerHandler> getTriggerHandlerMap(TriggerHandlerProvider triggerHandlerProvider) {
        if (triggerHandlerProvider == null) {
            return Map.of();
        }

        Map<String, TriggerHandler> triggerHandlerMap = triggerHandlerProvider.getTriggerHandlerMap();

        return triggerHandlerMap == null ? Map.of() : triggerHandlerMap;
    }

    private record TriggerHandlerRegistryImpl(
        Supplier<Map<String, TriggerHandler>> triggerHandlerMapSupplier,
        List<DynamicTriggerHandlerProvider> dynamicTriggerHandlerProviders) implements TriggerHandlerRegistry {

        @Override
        public TriggerHandler getTriggerHandler(String type) {
            Map<String, TriggerHandler> triggerHandlerMap = triggerHandlerMapSupplier.get();

            TriggerHandler triggerHandler = triggerHandlerMap.get(type);

            if (triggerHandler != null) {
                return triggerHandler;
            }

            return dynamicTriggerHandlerProviders.stream()
                .map(dynamicTriggerHandlerProvider -> dynamicTriggerHandlerProvider.getTriggerHandler(type))
                .filter(Objects::nonNull)
                .findFirst()
                .orElseThrow(
                    () -> new IllegalArgumentException("No trigger handler found for type %s".formatted(type)));
        }
    }
}
