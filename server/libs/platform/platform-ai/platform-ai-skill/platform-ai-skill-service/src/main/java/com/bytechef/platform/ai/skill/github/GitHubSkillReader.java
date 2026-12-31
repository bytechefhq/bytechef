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

import static com.bytechef.platform.ai.skill.util.AiSkillArchive.SKILL_MD_FILENAME;

import com.bytechef.component.definition.Context.Http.Response;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.ai.skill.exception.AiSkillErrorType;
import com.bytechef.platform.ai.skill.github.GitHubSkillFolder.GitHubFile;
import com.bytechef.platform.ai.skill.github.facade.GitHubConnectionFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class GitHubSkillReader {

    public static final int MAX_FILES = 200;
    public static final int MAX_SIZE = 10 * 1024 * 1024;

    private static final String COMMIT_TYPE = "commit";
    private static final String SYMBOLIC_LINK_MODE = "120000";
    private static final String TREE_TYPE = "tree";

    private final GitHubConnectionFacade gitHubConnectionFacade;
    private final GitHubPublicClient gitHubPublicClient;

    @SuppressFBWarnings("EI")
    public GitHubSkillReader(GitHubConnectionFacade gitHubConnectionFacade, GitHubPublicClient gitHubPublicClient) {
        this.gitHubConnectionFacade = gitHubConnectionFacade;
        this.gitHubPublicClient = gitHubPublicClient;
    }

    static ConfigurationException unreachable(Exception exception) {
        return new ConfigurationException(
            "GitHub could not be reached. Try again later.", exception, AiSkillErrorType.IMPORT_SKILL);
    }

    public String getDefaultBranch(GitHubLocation gitHubLocation, @Nullable Long connectionId) {
        Map<?, ?> repository = getMap(gitHubLocation.toApiPath(), Map.of(), connectionId);

        return getString(repository, "default_branch");
    }

    public String getCommitSha(GitHubLocation gitHubLocation, String branch, @Nullable Long connectionId) {
        Map<?, ?> commit = getMap(
            gitHubLocation.toApiPath() + "/commits/" + branch, Map.of("per_page", "1"), connectionId);

        return getString(commit, "sha");
    }

    public byte[] getFile(
        GitHubLocation gitHubLocation, String commitSha, GitHubFile gitHubFile, @Nullable Long connectionId) {

        byte[] bytes;

        if (connectionId == null) {
            GitHubResponse gitHubResponse = gitHubPublicClient.getFile(
                gitHubLocation, commitSha, gitHubFile.repositoryPath());

            checkStatus(gitHubResponse, false);

            bytes = (byte[]) gitHubResponse.body();
        } else {
            Map<?, ?> blob = getMap(
                gitHubLocation.toApiPath() + "/git/blobs/" + gitHubFile.sha(), Map.of(), connectionId);

            Base64.Decoder decoder = Base64.getMimeDecoder();

            bytes = decoder.decode(getString(blob, "content"));
        }

        if (bytes == null || bytes.length != gitHubFile.size()) {
            throw new ConfigurationException(
                "The file \"%s\" could not be read completely".formatted(gitHubFile.repositoryPath()),
                AiSkillErrorType.IMPORT_SKILL);
        }

        return bytes;
    }

    public Map<String, byte[]> getFiles(
        GitHubLocation gitHubLocation, String commitSha, GitHubSkillFolder gitHubSkillFolder,
        @Nullable Long connectionId) {

        if (gitHubSkillFolder.problem() != null) {
            throw new ConfigurationException(
                "The skill in \"%s\" cannot be imported. %s".formatted(
                    gitHubSkillFolder.path(), gitHubSkillFolder.problem()),
                AiSkillErrorType.IMPORT_SKILL);
        }

        Map<String, byte[]> files = new LinkedHashMap<>();

        for (GitHubFile gitHubFile : gitHubSkillFolder.files()) {
            files.put(gitHubFile.path(), getFile(gitHubLocation, commitSha, gitHubFile, connectionId));
        }

        return files;
    }

    public List<GitHubSkillFolder> getSkillFolders(
        GitHubLocation gitHubLocation, String commitSha, @Nullable Long connectionId) {

        Map<?, ?> tree = getMap(
            gitHubLocation.toApiPath() + "/git/trees/" + commitSha, Map.of("recursive", "1"), connectionId);

        if (Boolean.TRUE.equals(tree.get("truncated"))) {
            throw new ConfigurationException(
                "The repository has too many files to read. Move the skills to a smaller repository.",
                AiSkillErrorType.IMPORT_SKILL);
        }

        List<TreeEntry> treeEntries = toTreeEntries(tree);
        List<GitHubSkillFolder> gitHubSkillFolders = new ArrayList<>();

        for (String folderPath : getSkillFolderPaths(treeEntries, gitHubLocation.path())) {
            gitHubSkillFolders.add(toSkillFolder(folderPath, commitSha, treeEntries));
        }

        return gitHubSkillFolders;
    }

    private static void checkStatus(GitHubResponse gitHubResponse, boolean connected) {
        int statusCode = gitHubResponse.statusCode();

        if (statusCode == 200) {
            return;
        }

        String message = switch (statusCode) {
            case 401 -> "GitHub did not accept the connection. Sign in to GitHub again.";
            case 403, 429 -> connected
                ? "GitHub refused the request. The connection has no access, or its request limit is used up."
                : "GitHub allows only a few requests without a connection. Choose a GitHub connection or try again " +
                    "in an hour.";
            case 404, 409, 422 -> connected
                ? "The repository, branch or commit was not found, or the connection has no access to it."
                : "The repository, branch or commit was not found. A private repository needs a GitHub connection.";
            default -> "GitHub answered with status " + statusCode + ". Try again later.";
        };

        throw new ConfigurationException(message, AiSkillErrorType.IMPORT_SKILL);
    }

    private static @Nullable String findProblem(List<TreeEntry> folderEntries, List<GitHubFile> files, long size) {
        for (TreeEntry treeEntry : folderEntries) {
            if (SYMBOLIC_LINK_MODE.equals(treeEntry.mode())) {
                return "It contains a symbolic link: " + treeEntry.path();
            }

            if (COMMIT_TYPE.equals(treeEntry.type())) {
                return "It contains a Git submodule: " + treeEntry.path();
            }

            if (isUnsafePath(treeEntry.path())) {
                return "It contains a file with an unsafe path: " + treeEntry.path();
            }
        }

        if (files.size() > MAX_FILES) {
            return "It has more than %s files.".formatted(MAX_FILES);
        }

        if (size > MAX_SIZE) {
            return "It is larger than %s MB.".formatted(MAX_SIZE / 1024 / 1024);
        }

        return null;
    }

    private Map<?, ?> getMap(String path, Map<String, String> queryParameters, @Nullable Long connectionId) {
        GitHubResponse gitHubResponse = connectionId == null
            ? gitHubPublicClient.get(path, queryParameters)
            : toGitHubResponse(gitHubConnectionFacade.get(connectionId, path, queryParameters));

        checkStatus(gitHubResponse, connectionId != null);

        if (gitHubResponse.body() instanceof Map<?, ?> map) {
            return map;
        }

        throw new IllegalStateException("Unexpected response from GitHub for " + path);
    }

    private static List<String> getSkillFolderPaths(List<TreeEntry> treeEntries, String basePath) {
        List<String> folderPaths = treeEntries.stream()
            .filter(TreeEntry::isFile)
            .map(TreeEntry::path)
            .filter(path -> path.equals(SKILL_MD_FILENAME) || path.endsWith("/" + SKILL_MD_FILENAME))
            .map(path -> path.equals(SKILL_MD_FILENAME) ? ""
                : path.substring(0, path.length() - SKILL_MD_FILENAME.length() - 1))
            .filter(path -> isInFolder(path, basePath) || path.equals(basePath))
            .sorted(
                Comparator.comparingInt(String::length)
                    .thenComparing(Comparator.naturalOrder()))
            .toList();

        List<String> outermostFolderPaths = new ArrayList<>();

        for (String folderPath : folderPaths) {
            boolean nested = outermostFolderPaths.stream()
                .anyMatch(outermostFolderPath -> isInFolder(folderPath, outermostFolderPath));

            if (!nested) {
                outermostFolderPaths.add(folderPath);
            }
        }

        outermostFolderPaths.sort(Comparator.naturalOrder());

        return outermostFolderPaths;
    }

    private static String getString(Map<?, ?> map, String key) {
        if (map.get(key) instanceof String string) {
            return string;
        }

        throw new IllegalStateException("GitHub did not return \"" + key + "\"");
    }

    private static boolean isInFolder(String path, String folderPath) {
        return folderPath.isEmpty() || path.startsWith(folderPath + "/");
    }

    private static boolean isUnsafePath(String path) {
        return path.contains("..") || path.startsWith("/") || path.contains("\\") || path.chars()
            .anyMatch(Character::isISOControl);
    }

    private static GitHubResponse toGitHubResponse(Response response) {
        return new GitHubResponse(response.getStatusCode(), response.getBody());
    }

    private static GitHubSkillFolder toSkillFolder(
        String folderPath, String commitSha, List<TreeEntry> treeEntries) {

        List<TreeEntry> folderEntries = treeEntries.stream()
            .filter(treeEntry -> isInFolder(treeEntry.path(), folderPath))
            .toList();

        int prefixLength = folderPath.isEmpty() ? 0 : folderPath.length() + 1;

        List<GitHubFile> files = folderEntries.stream()
            .filter(TreeEntry::isFile)
            .map(
                treeEntry -> new GitHubFile(
                    treeEntry.path()
                        .substring(prefixLength),
                    treeEntry.path(), treeEntry.sha(), treeEntry.size()))
            .toList();

        long size = files.stream()
            .mapToLong(GitHubFile::size)
            .sum();

        String treeSha = treeEntries.stream()
            .filter(treeEntry -> TREE_TYPE.equals(treeEntry.type()) && folderPath.equals(treeEntry.path()))
            .map(TreeEntry::sha)
            .findFirst()
            .orElse(commitSha);

        return new GitHubSkillFolder(folderPath, treeSha, files, size, findProblem(folderEntries, files, size));
    }

    private static List<TreeEntry> toTreeEntries(Map<?, ?> tree) {
        List<TreeEntry> treeEntries = new ArrayList<>();

        if (tree.get("tree") instanceof List<?> items) {
            for (Object item : items) {
                if (item instanceof Map<?, ?> map) {
                    long size = map.get("size") instanceof Number number ? number.longValue() : 0;

                    treeEntries.add(
                        new TreeEntry(
                            getString(map, "path"), getString(map, "mode"), getString(map, "type"),
                            getString(map, "sha"), size));
                }
            }
        }

        return treeEntries;
    }

    private record TreeEntry(String path, String mode, String type, String sha, long size) {

        private boolean isFile() {
            return "blob".equals(type) && !SYMBOLIC_LINK_MODE.equals(mode);
        }
    }
}
