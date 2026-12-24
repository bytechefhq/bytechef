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

import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.platform.user.event.UserDeletingEvent;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Removes the workspace bindings of the API keys a user owns when the user is deleted. Runs first, because the bindings
 * reference the API keys that another listener deletes.
 *
 * @author Ivica Cardic
 */
@Component
public class WorkspaceApiKeyUserDeletionListener {

    private final WorkspaceApiKeyService workspaceApiKeyService;

    @SuppressFBWarnings("EI")
    public WorkspaceApiKeyUserDeletionListener(WorkspaceApiKeyService workspaceApiKeyService) {
        this.workspaceApiKeyService = workspaceApiKeyService;
    }

    @EventListener
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public void onUserDeleting(UserDeletingEvent userDeletingEvent) {
        workspaceApiKeyService.deleteUserWorkspaceApiKeys(userDeletingEvent.userId());
    }
}
