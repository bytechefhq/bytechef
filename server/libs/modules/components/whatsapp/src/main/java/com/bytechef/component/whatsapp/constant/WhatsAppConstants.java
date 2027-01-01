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

package com.bytechef.component.whatsapp.constant;

import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.definition.ComponentDsl.ModifiableObjectProperty;

/**
 * @author Luka Ljubić
 */
public class WhatsAppConstants {

    public static final String AGENT_CHANNEL_NAME = "whatsapp";

    public static final String APP_SECRET = "appSecret";
    public static final String BODY = "body";
    public static final String BODY_PARAMETERS = "bodyParameters";
    public static final String BUSINESS_ACCOUNT_ID = "businessAccountId";
    public static final String CONTACTS = "contacts";
    public static final String DEFAULT_TEMPLATE_LANGUAGE = "en_US";
    public static final String FALLBACK_TEMPLATE_LANGUAGE = "fallbackTemplateLanguage";
    public static final String FALLBACK_TEMPLATE_NAME = "fallbackTemplateName";
    public static final String ID = "id";
    public static final String INPUT = "input";
    public static final String MESSAGING_PRODUCT = "messaging_product";
    public static final String MESSAGES = "messages";
    public static final String PHONE_NUMBER_ID = "phoneNumberId";
    public static final String RECEIVE_USER = "to";
    public static final String RECIPIENT = "recipient";
    public static final String RECIPIENT_TYPE = "recipient_type";
    public static final String SENDER_NUMBER = "senderNumber";
    public static final String SYSTEM_USER_ACCESS_TOKEN = "systemUserAccessToken";
    public static final String TEMPLATE_LANGUAGE = "templateLanguage";
    public static final String TEMPLATE_NAME = "templateName";
    public static final String TEXT = "text";
    public static final String TYPE = "type";
    public static final String TYPING_INDICATOR = "typingIndicator";

    public static final String WHATS_APP = "whatsApp";

    public static final ModifiableObjectProperty SEND_MESSAGE_OUTPUT_PROPERTY = object()
        .properties(
            string(MESSAGING_PRODUCT)
                .description("Messaging service used for the request."),
            array(CONTACTS)
                .description("Recipients of the message.")
                .items(
                    object()
                        .properties(
                            string(INPUT)
                                .description("Phone number or user ID the message was sent to."),
                            string("wa_id")
                                .description("WhatsApp ID of the recipient."),
                            string("user_id")
                                .description("User ID of a recipient whose phone number WhatsApp hides."))),
            array(MESSAGES)
                .description("Messages accepted by WhatsApp.")
                .items(
                    object()
                        .properties(
                            string(ID)
                                .description("ID of the message."))));

    private WhatsAppConstants() {
    }
}
