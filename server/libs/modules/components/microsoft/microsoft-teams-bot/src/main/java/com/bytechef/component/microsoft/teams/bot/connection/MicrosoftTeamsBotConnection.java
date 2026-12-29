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

package com.bytechef.component.microsoft.teams.bot.connection;

import static com.bytechef.component.definition.Authorization.AUTHORIZATION;
import static com.bytechef.component.definition.Authorization.BEARER;
import static com.bytechef.component.definition.Authorization.CLIENT_ID;
import static com.bytechef.component.definition.Authorization.CLIENT_SECRET;
import static com.bytechef.component.definition.ComponentDsl.authorization;
import static com.bytechef.component.definition.ComponentDsl.connection;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.microsoft.teams.bot.constant.MicrosoftTeamsBotConstants.TENANT_ID;

import com.bytechef.component.definition.Authorization.ApplyResponse;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.ComponentDsl.ModifiableConnectionDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.botframework.BotFrameworkTokens;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public class MicrosoftTeamsBotConnection {

    private static final String SCOPE = "https://api.botframework.com/.default";

    public static final ModifiableConnectionDefinition CONNECTION_DEFINITION = connection()
        .authorizations(
            authorization(AuthorizationType.OAUTH2_CLIENT_CREDENTIALS)
                .title("Azure Bot")
                .properties(
                    string(TENANT_ID)
                        .label("Tenant ID")
                        .description("The App Tenant ID of your Azure Bot.")
                        .required(true),
                    string(CLIENT_ID)
                        .label("App ID")
                        .description("The Microsoft App ID of your Azure Bot.")
                        .required(true),
                    string(CLIENT_SECRET)
                        .label("Client Secret")
                        .description("The value of a client secret of your Azure Bot's app.")
                        .required(true))
                .tokenUrl(
                    (connectionParameters, context) -> BotFrameworkTokens.getTokenUrl(
                        connectionParameters.getRequiredString(TENANT_ID)))
                .scopes((connectionParameters, context) -> Map.of(SCOPE, true))
                .apply(
                    (connectionParameters, context) -> apply(connectionParameters, BotFrameworkTokens.getInstance())))
        .help("", "https://docs.bytechef.io/reference/components/microsoft-teams-bot_v1#connection-setup")
        .version(1);

    private MicrosoftTeamsBotConnection() {
    }

    static ApplyResponse apply(Parameters connectionParameters, BotFrameworkTokens botFrameworkTokens) {
        String accessToken = botFrameworkTokens.getToken(
            connectionParameters.getRequiredString(TENANT_ID), connectionParameters.getRequiredString(CLIENT_ID),
            connectionParameters.getRequiredString(CLIENT_SECRET));

        return ApplyResponse.ofHeaders(Map.of(AUTHORIZATION, List.of(BEARER + " " + accessToken)));
    }
}
