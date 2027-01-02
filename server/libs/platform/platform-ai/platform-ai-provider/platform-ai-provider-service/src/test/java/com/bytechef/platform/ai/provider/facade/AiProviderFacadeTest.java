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

package com.bytechef.platform.ai.provider.facade;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.ai.llm.Provider;
import com.bytechef.platform.ai.provider.ollama.OllamaModelClient;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.domain.Property.Scope;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.connection.aiprovider.AiProviderConnectionSource;
import com.bytechef.platform.credential.store.CredentialStoreType;
import com.bytechef.platform.credential.store.exception.CredentialNotFoundException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
@SuppressWarnings("unchecked")
class AiProviderFacadeTest {

    private static final long ENVIRONMENT = 1;

    private final PropertyService propertyService = mock(PropertyService.class);

    private final AiProviderFacade aiProviderFacade = new AiProviderFacadeImpl(
        mock(AiProviderConnectionSource.class), mock(ComponentDefinitionService.class), mock(ObjectProvider.class),
        mock(OllamaModelClient.class), propertyService, new ApplicationProperties());

    @BeforeEach
    void beforeEach() {
        Property property = new Property();

        property.setEnabled(true);
        property.setKey(Provider.OPEN_AI.getKey());
        property.setValue(Map.of());

        when(propertyService.getProperties(List.of(Provider.OPEN_AI.getKey()), Scope.PLATFORM, null, ENVIRONMENT))
            .thenReturn(List.of(property));

        CredentialNotFoundException credentialNotFoundException = new CredentialNotFoundException(
            CredentialStoreType.HASHICORP_VAULT, "missing-ref");

        when(propertyService.fetchProperty(Provider.OPEN_AI.getKey(), Scope.PLATFORM, null, ENVIRONMENT))
            .thenThrow(credentialNotFoundException);
        when(propertyService.getProperty(Provider.OPEN_AI.getKey(), Scope.PLATFORM, null, ENVIRONMENT))
            .thenThrow(credentialNotFoundException);
    }

    @Test
    void testUpdateAiProviderSavesANewApiKeyWhenTheSecretIsMissing() {
        aiProviderFacade.updateAiProvider(Provider.OPEN_AI.getId(), "new-key", null, (int) ENVIRONMENT);

        verify(propertyService).save(
            Provider.OPEN_AI.getKey(), Map.of("apiKey", "new-key"), Scope.PLATFORM, null, ENVIRONMENT);
    }

    @Test
    void testUpdateAiProviderWithoutAnApiKeyFailsWhenTheSecretIsMissing() {
        assertThatThrownBy(
            () -> aiProviderFacade.updateAiProvider(
                Provider.OPEN_AI.getId(), null, "https://example.com", (int) ENVIRONMENT))
                    .isInstanceOf(CredentialNotFoundException.class);

        verify(propertyService, never()).save(any(), any(), any(), any(), any());
    }

    @Test
    void testUpdateAiProviderWithoutAnyValueClearsAProviderWhoseSecretIsMissing() {
        aiProviderFacade.updateAiProvider(Provider.OPEN_AI.getId(), "", null, (int) ENVIRONMENT);

        verify(propertyService).delete(Provider.OPEN_AI.getKey(), Scope.PLATFORM, null, ENVIRONMENT);
    }

    @Test
    void testDeleteAiProviderWorksWhenTheSecretIsMissing() {
        aiProviderFacade.deleteAiProvider(Provider.OPEN_AI.getId(), (int) ENVIRONMENT);

        verify(propertyService).delete(Provider.OPEN_AI.getKey(), Scope.PLATFORM, null, ENVIRONMENT);
    }
}
