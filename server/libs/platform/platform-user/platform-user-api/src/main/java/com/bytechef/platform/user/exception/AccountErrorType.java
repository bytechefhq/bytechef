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

package com.bytechef.platform.user.exception;

import com.bytechef.exception.AbstractErrorType;
import com.bytechef.platform.user.dto.AdminUserDTO;

/**
 * @author Ivica Cardic
 */
public class AccountErrorType extends AbstractErrorType {

    public static final AccountErrorType USER_NOT_FOUND = new AccountErrorType(100);
    public static final AccountErrorType ORGANIZATION_ALREADY_EXISTS = new AccountErrorType(101);
    public static final AccountErrorType SIGN_UP_DISABLED = new AccountErrorType(102);
    public static final AccountErrorType PROVIDER_UNLINK_NOT_ALLOWED = new AccountErrorType(103);
    public static final AccountErrorType INVALID_TOTP_CODE = new AccountErrorType(104);
    public static final AccountErrorType INVALID_PASSWORD = new AccountErrorType(105);
    public static final AccountErrorType QR_CODE_GENERATION_FAILED = new AccountErrorType(106);
    public static final AccountErrorType TOTP_LOCKED = new AccountErrorType(107);
    public static final AccountErrorType EMAIL_MANAGED_BY_IDENTITY_PROVIDER = new AccountErrorType(108);
    public static final AccountErrorType REGISTRATION_BUSY = new AccountErrorType(109);
    public static final AccountErrorType ACCOUNT_NOT_FOUND = new AccountErrorType(110);
    public static final AccountErrorType EMAIL_NOT_VERIFIED = new AccountErrorType(111);
    public static final AccountErrorType ACCOUNT_NOT_LINKED = new AccountErrorType(112);
    public static final AccountErrorType ACCOUNT_ALREADY_LINKED = new AccountErrorType(113);
    public static final AccountErrorType IDENTITY_ALREADY_LINKED = new AccountErrorType(114);
    public static final AccountErrorType PROVIDER_LINK_NOT_ALLOWED = new AccountErrorType(115);
    public static final AccountErrorType EMAIL_CHANGE_NOT_FOUND = new AccountErrorType(116);
    public static final AccountErrorType EMAIL_CHANGE_MAIL_NOT_SENT = new AccountErrorType(117);

    private AccountErrorType(int errorKey) {
        super(AdminUserDTO.class, errorKey);
    }
}
