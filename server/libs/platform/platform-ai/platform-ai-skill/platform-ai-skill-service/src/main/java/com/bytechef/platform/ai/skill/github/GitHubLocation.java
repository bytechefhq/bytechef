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

package com.bytechef.platform.ai.skill.github;

import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.ai.skill.exception.AiSkillErrorType;
import com.bytechef.platform.ai.skill.util.AiSkillArchive;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings(
    value = "REDOS",
    justification = "The patterns use fixed separators between character classes and the input length is limited")
public record GitHubLocation(String owner, String name, @Nullable String branch, String path) {

    private static final int MAX_BRANCH_LENGTH = 256;
    private static final int MAX_PATH_LENGTH = 1024;
    private static final int MAX_REPOSITORY_LENGTH = 2048;

    private static final Pattern BRANCH_PATTERN = Pattern.compile("[\\w.+@-]+(/[\\w.+@-]+)*");
    private static final Pattern COMMIT_SHA_PATTERN = Pattern.compile("[0-9a-f]{40}([0-9a-f]{24})?");
    private static final Pattern OWNER_PATTERN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9-]{0,99}");
    private static final Pattern REPOSITORY_NAME_PATTERN = Pattern.compile("[\\w.-]{1,100}");
    private static final Pattern URL_PATTERN = Pattern.compile(
        "(?:https?://)?(?:www\\.)?github\\.com/([^/]+)/([^/?#]+)(?:/tree/([^/?#]+)(?:/([^?#]*))?)?/?(?:[?#].*)?");

    public GitHubLocation {
        if (!isMatch(OWNER_PATTERN, owner) || !isMatch(REPOSITORY_NAME_PATTERN, name) || name.matches("\\.+")) {
            throw invalidRepository();
        }

        if (branch != null &&
            (branch.length() > MAX_BRANCH_LENGTH || !isMatch(BRANCH_PATTERN, branch) || branch.contains(".."))) {
            throw new ConfigurationException(
                "The branch name \"%s\" is not valid".formatted(branch), AiSkillErrorType.IMPORT_SKILL);
        }

        if (path.length() > MAX_PATH_LENGTH) {
            throw new ConfigurationException("The folder is too long", AiSkillErrorType.IMPORT_SKILL);
        }

        if (!path.isEmpty()) {
            AiSkillArchive.validatePath(path);
        }
    }

    public static GitHubLocation of(String repository, @Nullable String branch, @Nullable String path) {
        if (repository.length() > MAX_REPOSITORY_LENGTH) {
            throw invalidRepository();
        }

        String trimmedRepository = repository.strip();
        String owner;
        String name;
        String urlBranch = null;
        String urlPath = null;

        Matcher matcher = URL_PATTERN.matcher(trimmedRepository);

        if (matcher.matches()) {
            owner = matcher.group(1);
            name = matcher.group(2);
            urlBranch = decode(matcher.group(3));
            urlPath = decode(matcher.group(4));
        } else {
            String[] parts = trimmedRepository.split("/", -1);

            if (parts.length != 2) {
                throw invalidRepository();
            }

            owner = parts[0];
            name = parts[1];
        }

        String locationBranch = StringUtils.trimToNull(StringUtils.defaultIfBlank(branch, urlBranch));

        if (urlBranch != null && locationBranch != null) {
            urlPath = removeBranch(urlBranch + "/" + StringUtils.defaultString(urlPath) + "/", locationBranch, urlPath);
        }

        String locationPath = StringUtils.defaultIfBlank(path, StringUtils.defaultString(urlPath));

        return new GitHubLocation(
            owner, StringUtils.removeEnd(name, ".git"), locationBranch,
            StringUtils.strip(locationPath.strip(), "/"));
    }

    public static void validateCommitSha(String commitSha) {
        if (!isMatch(COMMIT_SHA_PATTERN, commitSha)) {
            throw new ConfigurationException("The commit is not valid", AiSkillErrorType.IMPORT_SKILL);
        }
    }

    String toApiPath() {
        return "/repos/" + owner + "/" + name;
    }

    private static @Nullable String decode(@Nullable String value) {
        if (value == null) {
            return null;
        }

        try {
            return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException illegalArgumentException) {
            throw invalidRepository();
        }
    }

    private static ConfigurationException invalidRepository() {
        return new ConfigurationException(
            "Enter a GitHub repository as owner/name or as its https://github.com address",
            AiSkillErrorType.IMPORT_SKILL);
    }

    private static boolean isMatch(Pattern pattern, String value) {
        Matcher matcher = pattern.matcher(value);

        return matcher.matches();
    }

    private static @Nullable String removeBranch(String treePath, String branch, @Nullable String defaultPath) {
        return treePath.startsWith(branch + "/") ? treePath.substring(branch.length() + 1) : defaultPath;
    }
}
