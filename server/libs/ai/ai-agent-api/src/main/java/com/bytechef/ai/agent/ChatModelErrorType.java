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

package com.bytechef.ai.agent;

import com.bytechef.exception.AbstractErrorType;

/**
 * @author Ivica Cardic
 */
public class ChatModelErrorType extends AbstractErrorType {

    public static final ChatModelErrorType CHAT_MODEL_UNAVAILABLE = new ChatModelErrorType(100);
    public static final ChatModelErrorType NO_AI_PROVIDER_ENABLED = new ChatModelErrorType(101);
    public static final ChatModelErrorType SELECTED_CHAT_MODEL_UNAVAILABLE = new ChatModelErrorType(102);
    public static final ChatModelErrorType INCOMPLETE_CHAT_MODEL_SELECTION = new ChatModelErrorType(103);

    private ChatModelErrorType(int errorKey) {
        super(ChatModelErrorType.class, errorKey);
    }
}
