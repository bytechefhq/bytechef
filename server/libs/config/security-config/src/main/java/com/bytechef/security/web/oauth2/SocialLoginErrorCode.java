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

package com.bytechef.security.web.oauth2;

import com.bytechef.platform.user.exception.AccountErrorType;
import java.util.Arrays;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public enum SocialLoginErrorCode {

    ACCOUNT_ALREADY_LINKED("account_already_linked", AccountErrorType.ACCOUNT_ALREADY_LINKED),
    ACCOUNT_NOT_FOUND("account_not_found", AccountErrorType.ACCOUNT_NOT_FOUND),
    ACCOUNT_NOT_LINKED("account_not_linked", AccountErrorType.ACCOUNT_NOT_LINKED),
    EMAIL_NOT_VERIFIED("email_not_verified", AccountErrorType.EMAIL_NOT_VERIFIED),
    EMAIL_UNAVAILABLE("email_unavailable", null),
    IDENTITY_ALREADY_LINKED("identity_already_linked", AccountErrorType.IDENTITY_ALREADY_LINKED),
    LINK_EXPIRED("link_expired", null),
    LINK_NOT_ALLOWED("link_not_allowed", AccountErrorType.PROVIDER_LINK_NOT_ALLOWED),
    ORGANIZATION_EXISTS("organization_exists", AccountErrorType.ORGANIZATION_ALREADY_EXISTS),
    REGISTRATION_BUSY("registration_busy", AccountErrorType.REGISTRATION_BUSY),
    SIGN_UP_DISABLED("sign_up_disabled", AccountErrorType.SIGN_UP_DISABLED);

    private final @Nullable AccountErrorType accountErrorType;
    private final String code;

    SocialLoginErrorCode(String code, @Nullable AccountErrorType accountErrorType) {
        this.accountErrorType = accountErrorType;
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    static Optional<SocialLoginErrorCode> fetchByCode(String code) {
        return Arrays.stream(values())
            .filter(socialLoginErrorCode -> socialLoginErrorCode.code.equals(code))
            .findFirst();
    }

    static Optional<SocialLoginErrorCode> fetchByErrorKey(int errorKey) {
        return Arrays.stream(values())
            .filter(
                socialLoginErrorCode -> socialLoginErrorCode.accountErrorType != null &&
                    socialLoginErrorCode.accountErrorType.getErrorKey() == errorKey)
            .findFirst();
    }
}
