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

package com.bytechef.automation.configuration.event;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.WorkspaceApiKey;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.platform.user.event.UserDeletingEvent;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class WorkspaceApiKeyUserDeletionListenerTest {

    private final WorkspaceApiKeyService workspaceApiKeyService = mock(WorkspaceApiKeyService.class);

    private final WorkspaceApiKeyUserDeletionListener workspaceApiKeyUserDeletionListener =
        new WorkspaceApiKeyUserDeletionListener(workspaceApiKeyService);

    @Test
    void testOnUserDeletingDeletesEachBindingThroughTheAuditedMethod() {
        when(workspaceApiKeyService.getUserWorkspaceApiKeys(7L)).thenReturn(List.of(new WorkspaceApiKey(5L, 1L)));

        workspaceApiKeyUserDeletionListener.onUserDeleting(new UserDeletingEvent(7L));

        verify(workspaceApiKeyService).deleteWorkspaceApiKey(5L);
    }
}
