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

package com.bytechef.component.ai.typesafe.util;

import static com.bytechef.component.ai.typesafe.constant.TypeSafeConstants.BASE_URL;
import static com.bytechef.component.ai.typesafe.constant.TypeSafeConstants.CONCURRENCY;
import static com.bytechef.component.ai.typesafe.constant.TypeSafeConstants.DEFAULT_BASE_URL;
import static com.bytechef.component.ai.typesafe.constant.TypeSafeConstants.DEFAULT_CONCURRENCY;
import static com.bytechef.component.ai.typesafe.constant.TypeSafeConstants.JEV_LATEST;
import static com.bytechef.component.ai.typesafe.constant.TypeSafeConstants.MODEL;
import static com.bytechef.component.definition.Authorization.TOKEN;

import com.bytechef.component.definition.Parameters;
import java.time.Duration;
import org.springframework.ai.decision.DecisionModel;
import org.springframework.ai.systemone.SystemOneDecisionModel;
import org.springframework.ai.systemone.api.SystemOneClient;

/**
 * @author Ivica Cardic
 */
public final class TypeSafeClientUtils {

    /**
     * The wait for all the passages of a run together. A single call is already limited by the client's own timeout and
     * retries, so this only has to be long enough not to cut off a run with many passages and a low concurrency.
     */
    public static final Duration SCREENING_TIMEOUT = Duration.ofHours(1);

    private TypeSafeClientUtils() {
    }

    public static DecisionModel createDecisionModel(Parameters inputParameters, Parameters connectionParameters) {
        SystemOneClient systemOneClient = createSystemOneClient(inputParameters, connectionParameters);

        return SystemOneDecisionModel.builder(systemOneClient)
            .build();
    }

    public static int getConcurrency(Parameters inputParameters) {
        return inputParameters.getInteger(CONCURRENCY, DEFAULT_CONCURRENCY);
    }

    static SystemOneClient createSystemOneClient(Parameters inputParameters, Parameters connectionParameters) {
        return SystemOneClient.builder()
            .apiKey(connectionParameters.getRequiredString(TOKEN))
            .baseUrl(connectionParameters.getString(BASE_URL, DEFAULT_BASE_URL))
            .defaultModel(inputParameters.getString(MODEL, JEV_LATEST))
            .build();
    }
}
