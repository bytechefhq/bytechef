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

package com.bytechef.platform.security.listener;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.user.event.UserDeletingEvent;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ApiKeyUserDeletionListenerTest {

    private final ApiKeyService apiKeyService = mock(ApiKeyService.class);

    private final ApiKeyUserDeletionListener apiKeyUserDeletionListener = new ApiKeyUserDeletionListener(apiKeyService);

    @Test
    void testOnUserDeletingDeletesAdminAndAutomationKeysThroughTheAuditedMethod() {
        ApiKey adminApiKey = mockApiKey(5L, null);
        ApiKey automationApiKey = mockApiKey(6L, PlatformType.AUTOMATION);

        when(apiKeyService.getUserApiKeys(7L)).thenReturn(List.of(adminApiKey, automationApiKey));

        apiKeyUserDeletionListener.onUserDeleting(new UserDeletingEvent(7L));

        verify(apiKeyService).delete(5L);
        verify(apiKeyService).delete(6L);
    }

    @Test
    void testOnUserDeletingKeepsEmbeddedKeys() {
        ApiKey embeddedApiKey = mockApiKey(5L, PlatformType.EMBEDDED);

        when(apiKeyService.getUserApiKeys(7L)).thenReturn(List.of(embeddedApiKey));

        apiKeyUserDeletionListener.onUserDeleting(new UserDeletingEvent(7L));

        verify(apiKeyService, never()).delete(anyLong());
    }

    private static ApiKey mockApiKey(long id, PlatformType type) {
        ApiKey apiKey = mock(ApiKey.class);

        when(apiKey.getId()).thenReturn(id);
        when(apiKey.getType()).thenReturn(type);

        return apiKey;
    }

    @Test
    void testOnUserDeletingKeepsTheSharedEmbeddedKeys() {
        ApiKey embeddedApiKey = mock(ApiKey.class);
        ApiKey automationApiKey = mock(ApiKey.class);

        when(embeddedApiKey.getType()).thenReturn(PlatformType.EMBEDDED);
        when(automationApiKey.getId()).thenReturn(6L);
        when(automationApiKey.getType()).thenReturn(PlatformType.AUTOMATION);
        when(apiKeyService.getUserApiKeys(7L)).thenReturn(List.of(embeddedApiKey, automationApiKey));

        apiKeyUserDeletionListener.onUserDeleting(new UserDeletingEvent(7L));

        verify(apiKeyService).delete(6L);
        verify(apiKeyService, times(1)).delete(anyLong());
    }
}
