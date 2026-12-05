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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.workflow.worker.trigger.handler.DynamicTriggerHandlerProvider;
import com.bytechef.platform.workflow.worker.trigger.handler.TriggerHandler;
import com.bytechef.platform.workflow.worker.trigger.handler.TriggerHandlerProvider;
import com.bytechef.platform.workflow.worker.trigger.handler.TriggerHandlerRegistry;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class TriggerWorkerConfigurationTest {

    private static final String DYNAMIC_TYPE = "customComponent/v1/newEvent";
    private static final String KNOWN_TYPE = "builtInComponent/v1/newEvent";

    private final TriggerWorkerConfiguration triggerWorkerConfiguration = new TriggerWorkerConfiguration();

    @Test
    void testGetTriggerHandlerReturnsHandlerFromMap() {
        TriggerHandler knownTriggerHandler = mock(TriggerHandler.class);
        DynamicTriggerHandlerProvider dynamicTriggerHandlerProvider = mock(DynamicTriggerHandlerProvider.class);

        TriggerHandlerRegistry triggerHandlerRegistry = triggerWorkerConfiguration.triggerHandlerRegistry(
            Map.of(KNOWN_TYPE, knownTriggerHandler), null, List.of(dynamicTriggerHandlerProvider));

        assertThat(triggerHandlerRegistry.getTriggerHandler(KNOWN_TYPE)).isSameAs(knownTriggerHandler);

        verify(dynamicTriggerHandlerProvider, never()).getTriggerHandler(KNOWN_TYPE);
    }

    @Test
    void testGetTriggerHandlerReturnsHandlerFromProvider() {
        TriggerHandler providedTriggerHandler = mock(TriggerHandler.class);
        TriggerHandlerProvider triggerHandlerProvider = mock(TriggerHandlerProvider.class);

        when(triggerHandlerProvider.getTriggerHandlerMap())
            .thenReturn(Map.of(KNOWN_TYPE, providedTriggerHandler));

        TriggerHandlerRegistry triggerHandlerRegistry = triggerWorkerConfiguration.triggerHandlerRegistry(
            Map.of(), triggerHandlerProvider, null);

        assertThat(triggerHandlerRegistry.getTriggerHandler(KNOWN_TYPE)).isSameAs(providedTriggerHandler);
    }

    @Test
    void testGetTriggerHandlerFallsBackToDynamicProvider() {
        TriggerHandler dynamicTriggerHandler = mock(TriggerHandler.class);
        DynamicTriggerHandlerProvider emptyDynamicTriggerHandlerProvider = mock(DynamicTriggerHandlerProvider.class);
        DynamicTriggerHandlerProvider dynamicTriggerHandlerProvider = mock(DynamicTriggerHandlerProvider.class);
        TriggerHandlerProvider triggerHandlerProvider = mock(TriggerHandlerProvider.class);

        when(triggerHandlerProvider.getTriggerHandlerMap())
            .thenReturn(Map.of(KNOWN_TYPE, mock(TriggerHandler.class)));
        when(dynamicTriggerHandlerProvider.getTriggerHandler(DYNAMIC_TYPE))
            .thenReturn(dynamicTriggerHandler);

        TriggerHandlerRegistry triggerHandlerRegistry = triggerWorkerConfiguration.triggerHandlerRegistry(
            Map.of(), triggerHandlerProvider,
            List.of(emptyDynamicTriggerHandlerProvider, dynamicTriggerHandlerProvider));

        assertThat(triggerHandlerRegistry.getTriggerHandler(DYNAMIC_TYPE)).isSameAs(dynamicTriggerHandler);

        verify(emptyDynamicTriggerHandlerProvider).getTriggerHandler(DYNAMIC_TYPE);
    }

    @Test
    void testGetTriggerHandlerThrowsWhenNoProviderResolvesType() {
        TriggerHandlerRegistry triggerHandlerRegistry = triggerWorkerConfiguration.triggerHandlerRegistry(
            Map.of(), null, List.of(mock(DynamicTriggerHandlerProvider.class)));

        assertThatThrownBy(() -> triggerHandlerRegistry.getTriggerHandler(DYNAMIC_TYPE))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining(DYNAMIC_TYPE);
    }
}
