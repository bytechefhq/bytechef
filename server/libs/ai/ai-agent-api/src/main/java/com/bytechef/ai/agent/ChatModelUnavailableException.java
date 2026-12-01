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

import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ErrorType;

/**
 * @author Ivica Cardic
 */
public class ChatModelUnavailableException extends ConfigurationException {

    public ChatModelUnavailableException(String message) {
        this(message, ChatModelErrorType.CHAT_MODEL_UNAVAILABLE);
    }

    public ChatModelUnavailableException(String message, Throwable cause) {
        this(message, cause, ChatModelErrorType.CHAT_MODEL_UNAVAILABLE);
    }

    protected ChatModelUnavailableException(String message, ErrorType errorType) {
        super(message, errorType);
    }

    protected ChatModelUnavailableException(String message, Throwable cause, ErrorType errorType) {
        super(message, cause, errorType);
    }

    public static ChatModelUnavailableException noProviderEnabled(long environmentId) {
        return new NoAiProviderEnabledException(environmentId);
    }

    public static ChatModelUnavailableException noProviderEnabled(long environmentId, Throwable cause) {
        return new NoAiProviderEnabledException(environmentId, cause);
    }
}
