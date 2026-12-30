/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.webhook.public_.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.ee.embedded.webhook.facade.AppEventTriggerFacade;
import com.bytechef.ee.embedded.webhook.public_.web.rest.converter.CaseInsensitiveEnumPropertyEditorSupport;
import com.bytechef.ee.embedded.webhook.public_.web.rest.model.EnvironmentModel;
import com.bytechef.exception.AbstractException;
import com.bytechef.exception.ConflictException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.util.SecurityUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Translates its own exceptions, because webhook-app does not include the global exception handler.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController
@RequestMapping("${openapi.openAPIDefinition.base-path.embedded:}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class AppEventTriggerApiController implements AppEventTriggerApi {

    private static final Logger log = LoggerFactory.getLogger(AppEventTriggerApiController.class);

    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 255;

    private final AppEventTriggerFacade appEventTriggerFacade;

    @SuppressFBWarnings("EI")
    public AppEventTriggerApiController(AppEventTriggerFacade appEventTriggerFacade) {
        this.appEventTriggerFacade = appEventTriggerFacade;
    }

    @Override
    public ResponseEntity<Void> fireAppEvent(
        String externalUserId, String eventName, String idempotencyKey, @Nullable EnvironmentModel xEnvironment,
        @Nullable Object body) {

        SecurityUtils.checkCurrentUserLogin(externalUserId);

        checkIdempotencyKey(idempotencyKey);

        Environment environment = xEnvironment == null
            ? Environment.PRODUCTION : Environment.valueOf(xEnvironment.name());

        List<String> failedWorkflows = appEventTriggerFacade.fireAppEvent(
            externalUserId, environment, eventName, idempotencyKey, body);

        if (!failedWorkflows.isEmpty()) {
            throw createDispatchFailureException(failedWorkflows);
        }

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    @CrossOrigin
    public ResponseEntity<Void> fireFrontendAppEvent(
        String eventName, String idempotencyKey, @Nullable EnvironmentModel xEnvironment, @Nullable Object body) {

        String externalUserId = OptionalUtils.get(SecurityUtils.fetchCurrentUserLogin(), "User not found");

        return fireAppEvent(externalUserId, eventName, idempotencyKey, xEnvironment, body);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolationException() {
        return ResponseEntity.of(createIdempotencyKeyProblemDetail())
            .build();
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ProblemDetail> handleConflictException(ConflictException conflictException) {
        return createProblemResponse(conflictException, HttpStatus.CONFLICT);
    }

    @ExceptionHandler(ErrorResponseException.class)
    public ResponseEntity<ProblemDetail> handleErrorResponseException(ErrorResponseException errorResponseException) {
        return ResponseEntity.of(errorResponseException.getBody())
            .build();
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ProblemDetail> handleIllegalStateException(IllegalStateException illegalStateException) {
        log.error("Failed to fire an app event", illegalStateException);

        return ResponseEntity
            .of(
                ProblemDetail.forStatusAndDetail(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "The app event could not be dispatched. Repeat the request with the same idempotency key."))
            .build();
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFoundException(NotFoundException notFoundException) {
        return createProblemResponse(notFoundException, HttpStatus.NOT_FOUND);
    }

    @InitBinder
    public void initBinder(WebDataBinder dataBinder) {
        dataBinder.registerCustomEditor(EnvironmentModel.class, new CaseInsensitiveEnumPropertyEditorSupport());
    }

    /**
     * Repeats the length limit of the generated interface, because not every app has a bean validator.
     */
    private static void checkIdempotencyKey(String idempotencyKey) {
        if (StringUtils.isBlank(idempotencyKey) || idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new ErrorResponseException(HttpStatus.BAD_REQUEST, createIdempotencyKeyProblemDetail(), null);
        }
    }

    private static ErrorResponseException createDispatchFailureException(List<String> failedWorkflows) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "The app event could not be dispatched to workflows: " + String.join(", ", failedWorkflows));

        problemDetail.setTitle("App event dispatch failed");
        problemDetail.setProperty("failedWorkflows", failedWorkflows);

        return new ErrorResponseException(HttpStatus.INTERNAL_SERVER_ERROR, problemDetail, null);
    }

    /**
     * Also answers a constraint violation, because the key is the only constrained parameter of the generated
     * interface.
     */
    private static ProblemDetail createIdempotencyKeyProblemDetail() {
        return ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST,
            "The Idempotency-Key header must not be blank and must have at most " + MAX_IDEMPOTENCY_KEY_LENGTH +
                " characters");
    }

    private static ResponseEntity<ProblemDetail> createProblemResponse(
        AbstractException abstractException, HttpStatus httpStatus) {

        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(httpStatus, abstractException.getMessage());

        problemDetail.setProperty("errorKey", abstractException.getErrorKey());

        return ResponseEntity.of(problemDetail)
            .build();
    }
}
