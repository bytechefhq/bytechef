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

package com.bytechef.platform.user.constant;

import java.util.Set;

/**
 * @author Ivica Cardic
 */
public final class UserConstants {

    public static final String AUTH_PROVIDER_LOCAL = "LOCAL";
    public static final String AUTH_PROVIDER_SAML = "SAML";

    public static final String DEFAULT_LANGUAGE = "en";

    public static final int EMAIL_MAX_LENGTH = 191;

    public static final int IMAGE_URL_MAX_LENGTH = 256;

    public static final int LOGIN_MAX_LENGTH = 50;

    // Regex for acceptable logins
    public static final String LOGIN_REGEX =
        "^(?>[a-zA-Z0-9!$&*+=?^_`{|}~.-]+@[a-zA-Z0-9-]+(?:\\.[a-zA-Z0-9-]+)*)|(?>[_.@A-Za-z0-9-]+)$";

    public static final int NAME_MAX_LENGTH = 50;

    public static final Set<String> SOCIAL_AUTH_PROVIDERS = Set.of("GITHUB", "GOOGLE");

    private UserConstants() {
    }
}
