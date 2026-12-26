/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 */
final class AppGitCommits {

    private static final Pattern GIT_COMMIT_SHA_PATTERN = Pattern.compile("[0-9a-f]{40}|[0-9a-f]{64}");

    private AppGitCommits() {
    }

    static String normalize(@Nullable String gitCommitSha) {
        String normalizedGitCommitSha = StringUtils.trimToEmpty(gitCommitSha)
            .toLowerCase(Locale.ROOT);

        Matcher matcher = GIT_COMMIT_SHA_PATTERN.matcher(normalizedGitCommitSha);

        if (!matcher.matches()) {
            throw new ConfigurationException(
                "A commit must be its full hash of 40 or 64 hexadecimal characters", AppErrorType.APP_COMMIT_INVALID);
        }

        return normalizedGitCommitSha;
    }
}
