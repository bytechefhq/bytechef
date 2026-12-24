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

package com.bytechef.platform.workflow.execution.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.workflow.execution.exception.ApprovalFormAccessException;
import com.bytechef.platform.workflow.execution.exception.ApprovalFormAccessException.Reason;
import com.bytechef.platform.workflow.execution.facade.ApprovalFormFacade;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.web.rest.model.ApprovalFormModel;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.convert.ConversionService;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.RememberMeAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Ivica Cardic
 */
@RestController("com.bytechef.platform.workflow.execution.web.rest.ApprovalFormApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.platform:}/internal")
@ConditionalOnCoordinator
public class ApprovalFormApiController implements ApprovalFormApi {

    private static final Logger log = LoggerFactory.getLogger(ApprovalFormApiController.class);

    private static final String NOT_YET_PAUSED_TEXT =
        "This request is still open, but the run has not paused for it yet.";

    private static final String SIGN_IN_REQUIRED_TEXT = "Sign in to see and answer this request.";

    private static final String SIGN_IN_REQUIRED_TITLE = "Sign-in required";

    private final ApprovalFormFacade approvalFormFacade;
    private final ConversionService conversionService;
    private final JobResumeFacade jobResumeFacade;

    @SuppressFBWarnings("EI")
    public ApprovalFormApiController(
        ApprovalFormFacade approvalFormFacade, ConversionService conversionService,
        JobResumeFacade jobResumeFacade) {

        this.approvalFormFacade = approvalFormFacade;
        this.conversionService = conversionService;
        this.jobResumeFacade = jobResumeFacade;
    }

    @Override
    public ResponseEntity<ApprovalFormModel> getApprovalForm(String id) {
        String accountEmail = fetchSignedInAccount()
            .map(SignedInAccount::email)
            .orElse(null);

        Optional<Map<String, ?>> approvalFormOptional;
        boolean notYetPaused;

        try {
            approvalFormOptional = approvalFormFacade.fetchApprovalForm(id, accountEmail);

            notYetPaused = approvalFormOptional.isEmpty() && approvalFormFacade.isNotYetPaused(id, accountEmail);
        } catch (ApprovalFormAccessException exception) {
            throw exception.getReason() == Reason.UNAUTHORIZED ? createSignInRequiredException()
                : createProblemException(
                    HttpStatus.FORBIDDEN, JobResumeFacade.NOT_ALLOWED_TITLE, JobResumeFacade.NOT_ALLOWED_TEXT);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid id: " + id, exception);
        } catch (RuntimeException exception) {
            log.error("Unable to load the approval form", exception);

            throw new ResponseStatusException(
                HttpStatus.INTERNAL_SERVER_ERROR, "Unable to load the approval form.", exception);
        }

        if (notYetPaused) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, NOT_YET_PAUSED_TEXT);
        }

        Map<String, ?> approvalForm = approvalFormOptional.orElseThrow(
            () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Approval form is no longer available."));

        return ResponseEntity.ok(conversionService.convert(approvalForm, ApprovalFormModel.class));
    }

    @Override
    public ResponseEntity<Void> submitApprovalFormResponse(String id, Map<String, Object> requestBody) {
        SignedInAccount signedInAccount = fetchSignedInAccount()
            .orElseThrow(ApprovalFormApiController::createSignInRequiredException);

        JobResumeOutcome outcome = resumeRestrictedJob(id, requestBody, signedInAccount);

        return switch (outcome) {
            case OK -> createResponse(HttpStatus.NO_CONTENT);
            case INVALID_ID, STREAMING_NOT_ALLOWED -> createResponse(HttpStatus.BAD_REQUEST);
            case GONE -> createResponse(HttpStatus.GONE);
            case JOB_FAILED -> createResponse(HttpStatus.UNPROCESSABLE_CONTENT);
            case NOT_YET_SUSPENDED -> createResponse(HttpStatus.CONFLICT);
            case NOT_ALLOWED -> throw createProblemException(
                HttpStatus.FORBIDDEN, JobResumeFacade.NOT_ALLOWED_TITLE, JobResumeFacade.NOT_ALLOWED_TEXT);
            case REVIEWER_REQUIRED -> throw createProblemException(
                HttpStatus.FORBIDDEN, JobResumeFacade.REVIEWER_REQUIRED_TITLE, JobResumeFacade.REVIEWER_REQUIRED_TEXT);
        };
    }

    private JobResumeOutcome resumeRestrictedJob(
        String id, Map<String, Object> data, SignedInAccount signedInAccount) {

        try {
            return jobResumeFacade.resumeRestrictedJob(
                id, data, Responder.byteChef(signedInAccount.email(), signedInAccount.login()));
        } catch (ApprovalInputException exception) {
            ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, exception.getMessage());

            problemDetail.setProperty("errors", exception.getErrors());

            throw new ErrorResponseException(HttpStatus.BAD_REQUEST, problemDetail, exception);
        } catch (RuntimeException exception) {
            if (isOptimisticLockingFailure(exception)) {
                log.debug("A concurrent request resumed the job first", exception);

                return JobResumeOutcome.GONE;
            }

            log.error("Unable to submit the response", exception);

            throw new ResponseStatusException(
                HttpStatus.INTERNAL_SERVER_ERROR, "Unable to submit the response.", exception);
        }
    }

    private Optional<SignedInAccount> fetchSignedInAccount() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        return fetchAccountLogin(securityContext.getAuthentication())
            .map(login -> new SignedInAccount(login, getEmail(login)));
    }

    private String getEmail(String login) {
        return approvalFormFacade.fetchAccountEmail(login)
            .orElse("");
    }

    private static Optional<String> fetchAccountLogin(@Nullable Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }

        if (authentication instanceof UsernamePasswordAuthenticationToken ||
            authentication instanceof RememberMeAuthenticationToken) {

            return SecurityUtils.fetchCurrentUserLogin();
        }

        if (authentication instanceof OAuth2AuthenticationToken) {
            return Optional.ofNullable(authentication.getName());
        }

        return Optional.empty();
    }

    private static boolean isOptimisticLockingFailure(Throwable throwable) {
        for (Throwable cause = throwable; cause != null; cause = cause.getCause()) {
            if (cause instanceof OptimisticLockingFailureException) {
                return true;
            }
        }

        return false;
    }

    private static ErrorResponseException createSignInRequiredException() {
        return createProblemException(HttpStatus.UNAUTHORIZED, SIGN_IN_REQUIRED_TITLE, SIGN_IN_REQUIRED_TEXT);
    }

    private static ErrorResponseException createProblemException(HttpStatus httpStatus, String title, String detail) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(httpStatus, detail);

        problemDetail.setTitle(title);

        return new ErrorResponseException(httpStatus, problemDetail, null);
    }

    private static ResponseEntity<Void> createResponse(HttpStatus httpStatus) {
        return ResponseEntity.status(httpStatus)
            .build();
    }

    private record SignedInAccount(String login, String email) {
    }
}
