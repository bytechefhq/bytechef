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

package com.bytechef.platform.webhook.exception;

import com.bytechef.exception.AbstractErrorType;

/**
 * @author Ivica Cardic
 */
public class WebhookErrorType extends AbstractErrorType {

    public static final WebhookErrorType SUSPENDING_TASK_IN_SYNC_EXECUTION = new WebhookErrorType(100);

    public static final WebhookErrorType TRIGGER_NOT_CALLABLE = new WebhookErrorType(101);

    private WebhookErrorType(int errorKey) {
        super(WebhookErrorType.class, errorKey);
    }
}
