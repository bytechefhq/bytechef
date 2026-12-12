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

package com.bytechef.component.whatsapp.util;

import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.MESSAGING_PRODUCT;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.PHONE_NUMBER_ID;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.RECEIVE_USER;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.RECIPIENT_TYPE;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.TYPE;

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.messaging.commons.RetryUtils;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Ivica Cardic
 */
public class WhatsAppSendMessageUtils {

    private static final Pattern RATE_LIMIT_PATTERN = getErrorCodePattern("80007|130429|131048|131056");
    private static final Pattern REPLY_WINDOW_PATTERN = getErrorCodePattern("131047");

    private WhatsAppSendMessageUtils() {
    }

    public static boolean isOutsideReplyWindow(ProviderException providerException) {
        return matches(REPLY_WINDOW_PATTERN, providerException);
    }

    public static Map<String, Object> sendMessage(
        String to, String type, Map<String, ?> content, Parameters connectionParameters, Context context) {

        return RetryUtils.executeWithRetry(
            () -> context
                .http(http -> http.post("/" + connectionParameters.getRequiredString(PHONE_NUMBER_ID) + "/messages"))
                .body(
                    Http.Body.of(
                        MESSAGING_PRODUCT, "whatsapp",
                        RECIPIENT_TYPE, "individual",
                        RECEIVE_USER, to,
                        TYPE, type,
                        type, content))
                .configuration(Http.responseType(Http.ResponseType.JSON))
                .execute()
                .getBody(new TypeReference<>() {}),
            providerException -> matches(RATE_LIMIT_PATTERN, providerException));
    }

    private static Pattern getErrorCodePattern(String codes) {
        return Pattern.compile("code\"?\\s*[:=]\\s*(" + codes + ")\\b");
    }

    private static boolean matches(Pattern pattern, ProviderException providerException) {
        String message = providerException.getMessage();

        if (message == null) {
            return false;
        }

        Matcher matcher = pattern.matcher(message);

        return matcher.find();
    }
}
