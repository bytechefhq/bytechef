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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.context.request.WebRequest;

/**
 * @author Ivica Cardic
 */
class AccountResponseEntityExceptionHandlerTest {

    private final AccountResponseEntityExceptionHandler accountResponseEntityExceptionHandler =
        new AccountResponseEntityExceptionHandler();

    @ParameterizedTest
    @MethodSource("errorTypeStatuses")
    void testHandleAccountResourceException(AccountErrorType accountErrorType, HttpStatus expectedStatus) {
        ResponseEntity<Object> responseEntity = accountResponseEntityExceptionHandler.handleAccountResourceException(
            new AccountResourceException("message", accountErrorType), mock(WebRequest.class));

        assertThat(responseEntity.getStatusCode()).isEqualTo(expectedStatus);
    }

    static Stream<Arguments> errorTypeStatuses() {
        return Stream.of(
            Arguments.of(AccountErrorType.USER_NOT_FOUND, HttpStatus.INTERNAL_SERVER_ERROR),
            Arguments.of(AccountErrorType.ORGANIZATION_ALREADY_EXISTS, HttpStatus.BAD_REQUEST),
            Arguments.of(AccountErrorType.SIGN_UP_DISABLED, HttpStatus.BAD_REQUEST),
            Arguments.of(AccountErrorType.PROVIDER_UNLINK_NOT_ALLOWED, HttpStatus.BAD_REQUEST),
            Arguments.of(AccountErrorType.INVALID_TOTP_CODE, HttpStatus.BAD_REQUEST),
            Arguments.of(AccountErrorType.INVALID_PASSWORD, HttpStatus.BAD_REQUEST),
            Arguments.of(AccountErrorType.EMAIL_MANAGED_BY_IDENTITY_PROVIDER, HttpStatus.BAD_REQUEST),
            Arguments.of(AccountErrorType.QR_CODE_GENERATION_FAILED, HttpStatus.INTERNAL_SERVER_ERROR),
            Arguments.of(AccountErrorType.TOTP_LOCKED, HttpStatus.TOO_MANY_REQUESTS));
    }
}
