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

package com.bytechef.component.whatsapp.connection;

import static com.bytechef.component.definition.Authorization.AUTHORIZATION;
import static com.bytechef.component.definition.Authorization.ApplyResponse.ofHeaders;
import static com.bytechef.component.definition.Authorization.BEARER;
import static com.bytechef.component.definition.ComponentDsl.authorization;
import static com.bytechef.component.definition.ComponentDsl.connection;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.APP_SECRET;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.BUSINESS_ACCOUNT_ID;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.PHONE_NUMBER_ID;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.SYSTEM_USER_ACCESS_TOKEN;

import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.ComponentDsl.ModifiableConnectionDefinition;
import java.util.List;
import java.util.Map;

/**
 * @author Luka Ljubic
 */
public class WhatsAppConnection {

    public static final ModifiableConnectionDefinition CONNECTION_DEFINITION = connection()
        .baseUri((connectionParameters, context) -> "https://graph.facebook.com/v25.0")
        .authorizations(
            authorization(AuthorizationType.CUSTOM)
                .title("WhatsApp Custom Authorization")
                .properties(
                    string(SYSTEM_USER_ACCESS_TOKEN)
                        .label("System user access token")
                        .required(true),
                    string(PHONE_NUMBER_ID)
                        .label("Phone number ID")
                        .required(true),
                    string(APP_SECRET)
                        .label("App secret")
                        .description(
                            "The Meta app's secret. The Message Received trigger needs it to verify that incoming " +
                                "messages come from Meta. When set, people can also approve requests with the Approve and "
                                +
                                "Discard buttons, and answer an agent's question in WhatsApp. Leave empty to send " +
                                "only links to the hosted form.")
                        .required(false),
                    string(BUSINESS_ACCOUNT_ID)
                        .label("WhatsApp Business Account ID")
                        .description(
                            "Needed to choose and list message templates, and to subscribe the Meta app to incoming " +
                                "messages when a trigger is enabled.")
                        .required(false))
                .apply((connectionParameters, context) -> ofHeaders(
                    Map.of(
                        AUTHORIZATION,
                        List.of(BEARER + " " + connectionParameters.getString(SYSTEM_USER_ACCESS_TOKEN))))));

    private WhatsAppConnection() {
    }
}
