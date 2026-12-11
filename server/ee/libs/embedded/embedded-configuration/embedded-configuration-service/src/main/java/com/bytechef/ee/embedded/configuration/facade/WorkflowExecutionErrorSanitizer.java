/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.error.ExecutionError;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class WorkflowExecutionErrorSanitizer {

    private static final Pattern CLASS_NAME_PATTERN = Pattern.compile(
        "(?<![\\w.$])(?:java|javax|jakarta|org|com|io|net|sun|kotlin)(?:\\.[\\w$]+){2,}");
    private static final String FALLBACK_REASON = "the run did not finish";
    private static final int MAX_REASON_LENGTH = 300;
    private static final int MAX_SCANNED_LENGTH = 2000;
    private static final Pattern JWT_PATTERN = Pattern.compile("eyJ[\\w-]+\\.[\\w-]+\\.[\\w-]+");
    private static final Pattern SECRET_PATTERN = Pattern.compile(
        "(?i)(?<![A-Za-z0-9])(?:\\\\*[\"'])?[A-Za-z0-9_-]{0,40}?" +
            "(?:password|passwd|secret|token|api[_-]?key|authorization|bearer|credentials?)" +
            "[A-Za-z0-9_-]{0,40}(?:\\\\*[\"'])?(?:\\s*[:=]\\s*|\\s+(?:is\\s+)?)(?:(?:Bearer|Basic|Token)\\s+)?" +
            "(?:\\\\+\"[^\"]{0,500}?\\\\+\"|\"[^\"]{0,500}\"|'[^']{0,500}'|\\S+)");
    private static final Pattern USER_INFO_PATTERN = Pattern.compile(
        "[A-Za-z][A-Za-z0-9+.-]*://[^\\s/@:]+:[^\\s/@]+@");
    private static final Pattern WHITESPACE_PATTERN = Pattern.compile("\\s+");

    private WorkflowExecutionErrorSanitizer() {
    }

    static @Nullable ExecutionError findError(
        TaskExecutionService taskExecutionService, long jobId, @Nullable ExecutionError jobError) {

        Optional<TaskExecution> taskExecutionOptional = taskExecutionService.fetchLastFailedJobTaskExecution(jobId);

        if (taskExecutionOptional.isPresent()) {
            TaskExecution taskExecution = taskExecutionOptional.get();

            ExecutionError executionError = taskExecution.getError();

            if (executionError != null && StringUtils.isNotBlank(executionError.getMessage())) {
                return executionError;
            }
        }

        return jobError;
    }

    static String getReason(@Nullable ExecutionError executionError) {
        String message = executionError == null ? null : executionError.getMessage();

        if (StringUtils.isBlank(message)) {
            return FALLBACK_REASON;
        }

        String reason = StringUtils.left(message, MAX_SCANNED_LENGTH);

        reason = removeAll(USER_INFO_PATTERN, reason);
        reason = removeAll(JWT_PATTERN, reason);
        reason = removeAll(SECRET_PATTERN, reason);
        reason = removeAll(CLASS_NAME_PATTERN, reason);

        Matcher whitespaceMatcher = WHITESPACE_PATTERN.matcher(reason);

        reason = whitespaceMatcher.replaceAll(" ");

        reason = reason.strip();

        if (reason.isEmpty()) {
            return FALLBACK_REASON;
        }

        return StringUtils.abbreviate(reason, MAX_REASON_LENGTH);
    }

    private static String removeAll(Pattern pattern, String value) {
        Matcher matcher = pattern.matcher(value);

        return matcher.replaceAll("");
    }
}
