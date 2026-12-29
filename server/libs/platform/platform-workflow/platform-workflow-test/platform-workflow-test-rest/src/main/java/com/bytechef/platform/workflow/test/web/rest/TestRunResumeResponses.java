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

package com.bytechef.platform.workflow.test.web.rest;

import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

/**
 * @author Ivica Cardic
 */
final class TestRunResumeResponses {

    private static final String INVALID_APPROVAL_INPUT_ERROR_CODE = "INVALID_APPROVAL_INPUT";
    private static final String OWNER_REQUIRED_ERROR_CODE = "TEST_RUN_OWNER_REQUIRED";
    private static final String OWNER_REQUIRED_MESSAGE = "Only the person who started this test run can answer it.";

    private TestRunResumeResponses() {
    }

    static ResponseEntity<ProblemDetail> invalidApprovalInput(ApprovalInputException approvalInputException) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, approvalInputException.getMessage());

        problemDetail.setProperty("errorCode", INVALID_APPROVAL_INPUT_ERROR_CODE);
        problemDetail.setProperty("errors", approvalInputException.getErrors());

        return ResponseEntity.badRequest()
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problemDetail);
    }

    static ResponseEntity<ProblemDetail> ownerRequired() {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, OWNER_REQUIRED_MESSAGE);

        problemDetail.setProperty("errorCode", OWNER_REQUIRED_ERROR_CODE);
        problemDetail.setTitle("Test run owner required");

        return ResponseEntity.status(HttpStatus.FORBIDDEN)
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problemDetail);
    }
}
