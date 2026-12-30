/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.rest;

import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.exception.AppErrorStatuses;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.security.util.SecurityUtils;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.util.DisconnectedClientHelper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
abstract class AbstractByteChefAppApiController {

    private static final String FAILED_MESSAGE = "The call failed";
    private static final List<SimpleGrantedAuthority> GRANTED_AUTHORITIES = List.of(
        new SimpleGrantedAuthority("ROLE_APP"));

    private static final Logger log = LoggerFactory.getLogger(AbstractByteChefAppApiController.class);

    @ExceptionHandler
    ResponseEntity<ProblemDetail> handleAccessDeniedException(AccessDeniedException exception) {
        return toAccessDeniedResponse();
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail>
        handleAppCallLimitExceededException(AppCallLimitExceededException exception) {

        HttpHeaders httpHeaders = new HttpHeaders();

        httpHeaders.set(HttpHeaders.RETRY_AFTER, String.valueOf(exception.getRetryAfterSeconds()));

        return toAppErrorResponse(exception, httpHeaders);
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> handleConfigurationException(ConfigurationException exception) {
        if (!App.class.equals(exception.getEntityClass())) {
            return handleException(exception);
        }

        return toAppErrorResponse(exception, new HttpHeaders());
    }

    @ExceptionHandler
    @Nullable
    ResponseEntity<ProblemDetail> handleException(Exception exception) {
        if (DisconnectedClientHelper.isClientDisconnectedException(exception)) {
            log.debug("The browser of an app run by ByteChef is gone", exception);

            return null;
        }

        log.error("A call of an app run by ByteChef failed", exception);

        return toResponse(
            ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, FAILED_MESSAGE), new HttpHeaders());
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> handleMethodArgumentTypeMismatchException(
        MethodArgumentTypeMismatchException exception) {

        return toAccessDeniedResponse();
    }

    static <T> T runAs(AppPrincipal appPrincipal, Supplier<T> supplier) {
        return SecurityUtils.runAs(
            UsernamePasswordAuthenticationToken.authenticated(appPrincipal, null, GRANTED_AUTHORITIES), supplier);
    }

    static ResponseEntity<ProblemDetail> toResponse(ProblemDetail problemDetail, HttpHeaders httpHeaders) {
        return ResponseEntity.status(problemDetail.getStatus())
            .headers(httpHeaders)
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problemDetail);
    }

    private static ResponseEntity<ProblemDetail> toAccessDeniedResponse() {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Access denied");

        problemDetail.setProperty("errorCode", "ACCESS_DENIED");

        return toResponse(problemDetail, new HttpHeaders());
    }

    private static ResponseEntity<ProblemDetail> toAppErrorResponse(
        ConfigurationException exception, HttpHeaders httpHeaders) {

        int errorKey = exception.getErrorKey();

        HttpStatus httpStatus = errorKey == AppErrorType.APP_DISABLED.getErrorKey()
            ? HttpStatus.CONFLICT : AppErrorStatuses.toHttpStatus(errorKey);
        String detail = exception.getMessage();

        if (httpStatus == HttpStatus.INTERNAL_SERVER_ERROR) {
            log.error("A call of an app run by ByteChef failed", exception);

            detail = FAILED_MESSAGE;
        }

        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(httpStatus, detail);

        problemDetail.setProperty("errorCode", AppErrorType.nameOf(errorKey));
        problemDetail.setProperty("errorKey", errorKey);

        return toResponse(problemDetail, httpHeaders);
    }
}
