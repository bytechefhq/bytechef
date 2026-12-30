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

import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.user.event.UserDeletingEvent;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class ApiKeyUserDeletionListener {

    private final ApiKeyService apiKeyService;

    @SuppressFBWarnings("EI")
    public ApiKeyUserDeletionListener(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @EventListener
    public void onUserDeleting(UserDeletingEvent userDeletingEvent) {
        for (ApiKey apiKey : apiKeyService.getUserApiKeys(userDeletingEvent.userId())) {
            if (apiKey.getType() == PlatformType.EMBEDDED) {
                continue;
            }

            apiKeyService.delete(apiKey.getId());
        }
    }
}
