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

package com.bytechef.platform.user.web.rest.exception;

import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import com.bytechef.web.rest.error.AbstractResponseEntityExceptionHandler;
import java.util.Set;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;

/**
 * @author Ivica Cardic
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AccountResponseEntityExceptionHandler extends AbstractResponseEntityExceptionHandler {

    private static final Set<Integer> BAD_REQUEST_ERROR_KEYS = Set.of(
        AccountErrorType.EMAIL_CHANGE_NOT_FOUND.getErrorKey(),
        AccountErrorType.EMAIL_MANAGED_BY_IDENTITY_PROVIDER.getErrorKey(),
        AccountErrorType.INVALID_PASSWORD.getErrorKey(), AccountErrorType.INVALID_TOTP_CODE.getErrorKey(),
        AccountErrorType.ORGANIZATION_ALREADY_EXISTS.getErrorKey(),
        AccountErrorType.PROVIDER_UNLINK_NOT_ALLOWED.getErrorKey(), AccountErrorType.SIGN_UP_DISABLED.getErrorKey());

    @ExceptionHandler(AccountResourceException.class)
    public ResponseEntity<Object> handleAccountResourceException(
        final AccountResourceException exception, final WebRequest request) {

        HttpStatus status = getStatus(exception);

        return ResponseEntity
            .status(status)
            .body(createProblemDetail(exception, status, null, request));
    }

    private static HttpStatus getStatus(AccountResourceException exception) {
        if (exception.getErrorKey() == AccountErrorType.TOTP_LOCKED.getErrorKey()) {
            return HttpStatus.TOO_MANY_REQUESTS;
        }

        return BAD_REQUEST_ERROR_KEYS.contains(exception.getErrorKey())
            ? HttpStatus.BAD_REQUEST : HttpStatus.INTERNAL_SERVER_ERROR;
    }
}
