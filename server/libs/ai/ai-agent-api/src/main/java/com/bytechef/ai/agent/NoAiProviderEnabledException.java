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

/**
 * @author Ivica Cardic
 */
public class NoAiProviderEnabledException extends ChatModelUnavailableException {

    public NoAiProviderEnabledException(long environmentId) {
        super(getMessage(environmentId), ChatModelErrorType.NO_AI_PROVIDER_ENABLED);
    }

    public NoAiProviderEnabledException(long environmentId, Throwable cause) {
        super(getMessage(environmentId), cause, ChatModelErrorType.NO_AI_PROVIDER_ENABLED);
    }

    private static String getMessage(long environmentId) {
        return ("No AI provider is enabled in environment %d. Ask an administrator to enable an AI provider with a "
            + "chat model.").formatted(environmentId);
    }
}
