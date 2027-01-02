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

package com.bytechef.platform.ai.skill.facade;

import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.domain.AiSkillSource;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.dto.AiSkillImportCandidateDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillImportPreviewDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillUpdateDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillUpdateFileDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillUpdateFileDTO.ChangeType;
import com.bytechef.platform.ai.skill.exception.AiSkillErrorType;
import com.bytechef.platform.ai.skill.facade.AiSkillSourceWriter.SkillContent;
import com.bytechef.platform.ai.skill.github.GitHubLocation;
import com.bytechef.platform.ai.skill.github.GitHubSkillFolder;
import com.bytechef.platform.ai.skill.github.GitHubSkillFolder.GitHubFile;
import com.bytechef.platform.ai.skill.github.GitHubSkillReader;
import com.bytechef.platform.ai.skill.service.AiSkillSourceService;
import com.bytechef.platform.ai.skill.service.AiSkillVersionService;
import com.bytechef.platform.ai.skill.util.AiSkillArchive;
import com.bytechef.platform.ai.skill.util.AiSkillMetadataValidator;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AiSkillImportFacadeImpl implements AiSkillImportFacade {

    private static final int MAX_CANDIDATES = 100;
    private static final int MAX_IMPORTED_FILES = 500;
    private static final int MAX_IMPORTED_SIZE = 50 * 1024 * 1024;
    private static final int MAX_IMPORTED_SKILLS = 20;

    private final AiSkillFacade aiSkillFacade;
    private final AiSkillSourceService aiSkillSourceService;
    private final AiSkillSourceWriter aiSkillSourceWriter;
    private final AiSkillVersionService aiSkillVersionService;
    private final GitHubSkillReader gitHubSkillReader;

    AiSkillImportFacadeImpl(
        AiSkillFacade aiSkillFacade, AiSkillSourceService aiSkillSourceService,
        AiSkillSourceWriter aiSkillSourceWriter, AiSkillVersionService aiSkillVersionService,
        GitHubSkillReader gitHubSkillReader) {

        this.aiSkillFacade = aiSkillFacade;
        this.aiSkillSourceService = aiSkillSourceService;
        this.aiSkillSourceWriter = aiSkillSourceWriter;
        this.aiSkillVersionService = aiSkillVersionService;
        this.gitHubSkillReader = gitHubSkillReader;
    }

    @Override
    public AiSkill acceptAiSkillUpdate(long id, String commitSha, int version) {
        GitHubLocation.validateCommitSha(commitSha);

        AiSkillSource aiSkillSource = getSource(id);

        SkillContent skillContent = readSkillContent(
            toLocation(aiSkillSource), commitSha, aiSkillSource.getPath(), aiSkillSource.getConnectionId());

        return aiSkillSourceWriter.updateSkill(id, commitSha, version, skillContent);
    }

    @Override
    public AiSkillSource checkAiSkillUpdate(long id) {
        AiSkillSource aiSkillSource = getSource(id);

        GitHubLocation gitHubLocation = toLocation(aiSkillSource);
        Long connectionId = aiSkillSource.getConnectionId();

        String commitSha = gitHubSkillReader.getCommitSha(gitHubLocation, aiSkillSource.getBranch(), connectionId);

        GitHubSkillFolder gitHubSkillFolder = getSkillFolder(
            gitHubLocation, commitSha, aiSkillSource.getPath(), connectionId);

        return aiSkillSourceWriter.markChecked(id, gitHubSkillFolder.treeSha());
    }

    @Override
    public void deleteAiSkillSource(long id) {
        aiSkillSourceService.deleteAiSkillSource(id);
    }

    @Override
    public Optional<AiSkillSource> fetchAiSkillSource(long id) {
        return aiSkillSourceService.fetchAiSkillSource(id);
    }

    @Override
    public List<AiSkillSource> getAiSkillSources() {
        return aiSkillSourceService.getAiSkillSources();
    }

    @Override
    public AiSkillUpdateDTO getAiSkillUpdate(long id) {
        AiSkillSource aiSkillSource = getSource(id);

        GitHubLocation gitHubLocation = toLocation(aiSkillSource);
        Long connectionId = aiSkillSource.getConnectionId();

        String commitSha = gitHubSkillReader.getCommitSha(gitHubLocation, aiSkillSource.getBranch(), connectionId);

        SkillContent repositoryContent = readSkillContent(
            gitHubLocation, commitSha, aiSkillSource.getPath(), connectionId);

        aiSkillSourceWriter.markChecked(id, repositoryContent.treeSha());

        int latestVersion = aiSkillVersionService.fetchLatestVersion(id)
            .map(AiSkillVersion::getVersion)
            .orElseThrow();

        Map<String, byte[]> currentFiles = AiSkillArchive.readEntries(aiSkillFacade.getAiSkillDownload(id));
        SkillContent skillContent = aiSkillSourceWriter.prepareContent(
            aiSkillFacade.getAiSkill(id), repositoryContent);

        return new AiSkillUpdateDTO(
            commitSha, latestVersion, skillContent.name(), skillContent.description(),
            latestVersion != aiSkillSource.getAiSkillVersion(), getChangedFiles(currentFiles, skillContent.files()));
    }

    @Override
    public List<AiSkill> importAiSkills(ImportRequest importRequest) {
        GitHubLocation.validateCommitSha(importRequest.commitSha());

        List<String> paths = importRequest.paths()
            .stream()
            .distinct()
            .toList();

        if (paths.isEmpty() || paths.size() > MAX_IMPORTED_SKILLS) {
            throw new ConfigurationException(
                "Choose between 1 and %s skills".formatted(MAX_IMPORTED_SKILLS), AiSkillErrorType.IMPORT_SKILL);
        }

        GitHubLocation gitHubLocation = new GitHubLocation(
            importRequest.repositoryOwner(), importRequest.repositoryName(), importRequest.branch(), "");

        List<GitHubSkillFolder> gitHubSkillFolders = gitHubSkillReader.getSkillFolders(
            gitHubLocation, importRequest.commitSha(), importRequest.connectionId());

        List<GitHubSkillFolder> importedSkillFolders = new ArrayList<>();

        for (String path : paths) {
            GitHubSkillFolder gitHubSkillFolder = findSkillFolder(gitHubSkillFolders, path)
                .orElseGet(
                    () -> getSkillFolder(
                        gitHubLocation, importRequest.commitSha(), path, importRequest.connectionId()));

            importedSkillFolders.add(gitHubSkillFolder);
        }

        checkImportLimits(importedSkillFolders);

        List<SkillContent> skillContents = importedSkillFolders.stream()
            .map(
                gitHubSkillFolder -> readSkillContent(
                    gitHubLocation, importRequest.commitSha(), gitHubSkillFolder, importRequest.connectionId()))
            .toList();

        return aiSkillSourceWriter.importSkills(importRequest, skillContents);
    }

    @Override
    public AiSkillImportPreviewDTO previewAiSkillImport(
        String repository, @Nullable String branch, @Nullable String path, @Nullable Long connectionId) {

        GitHubLocation gitHubLocation = GitHubLocation.of(repository, branch, path);

        String resolvedBranch = gitHubLocation.branch() == null
            ? gitHubSkillReader.getDefaultBranch(gitHubLocation, connectionId) : gitHubLocation.branch();

        String commitSha = gitHubSkillReader.getCommitSha(gitHubLocation, resolvedBranch, connectionId);

        List<GitHubSkillFolder> gitHubSkillFolders = gitHubSkillReader.getSkillFolders(
            gitHubLocation, commitSha, connectionId);

        if (gitHubSkillFolders.isEmpty()) {
            throw new ConfigurationException(
                "No folder with a SKILL.md file was found", AiSkillErrorType.IMPORT_SKILL);
        }

        if (gitHubSkillFolders.size() > MAX_CANDIDATES) {
            throw new ConfigurationException(
                "More than %s skills were found. Enter a folder to narrow the search.".formatted(MAX_CANDIDATES),
                AiSkillErrorType.IMPORT_SKILL);
        }

        List<AiSkillImportCandidateDTO> candidates = gitHubSkillFolders.stream()
            .map(gitHubSkillFolder -> toCandidate(gitHubLocation, commitSha, gitHubSkillFolder, connectionId))
            .toList();

        return new AiSkillImportPreviewDTO(
            gitHubLocation.owner(), gitHubLocation.name(), resolvedBranch, commitSha, candidates);
    }

    private static void checkImportLimits(List<GitHubSkillFolder> gitHubSkillFolders) {
        int fileCount = 0;
        long size = 0;

        for (GitHubSkillFolder gitHubSkillFolder : gitHubSkillFolders) {
            List<GitHubFile> files = gitHubSkillFolder.files();

            fileCount += files.size();
            size += gitHubSkillFolder.size();
        }

        if (fileCount > MAX_IMPORTED_FILES || size > MAX_IMPORTED_SIZE) {
            throw new ConfigurationException(
                "One import can have up to %s files and %s MB. Choose fewer skills.".formatted(
                    MAX_IMPORTED_FILES, MAX_IMPORTED_SIZE / 1024 / 1024),
                AiSkillErrorType.IMPORT_SKILL);
        }
    }

    private static @Nullable String findProblem(SkillMetadata skillMetadata) {
        try {
            AiSkillMetadataValidator.validateName(skillMetadata.name());
            AiSkillMetadataValidator.validateDescription(skillMetadata.description());

            return null;
        } catch (IllegalArgumentException illegalArgumentException) {
            return illegalArgumentException.getMessage();
        }
    }

    private static Optional<GitHubSkillFolder> findSkillFolder(
        List<GitHubSkillFolder> gitHubSkillFolders, String path) {

        return gitHubSkillFolders.stream()
            .filter(gitHubSkillFolder -> path.equals(gitHubSkillFolder.path()))
            .findFirst();
    }

    private static List<AiSkillUpdateFileDTO> getChangedFiles(
        Map<String, byte[]> currentFiles, Map<String, byte[]> newFiles) {

        TreeSet<String> paths = new TreeSet<>(currentFiles.keySet());

        paths.addAll(newFiles.keySet());

        List<AiSkillUpdateFileDTO> files = new ArrayList<>();

        for (String path : paths) {
            byte[] currentBytes = currentFiles.get(path);
            byte[] newBytes = newFiles.get(path);

            if (!Arrays.equals(currentBytes, newBytes)) {
                boolean binary = isBinary(currentBytes) || isBinary(newBytes);

                files.add(
                    new AiSkillUpdateFileDTO(
                        path, getChangeType(currentBytes, newBytes), binary, toText(currentBytes, binary),
                        toText(newBytes, binary)));
            }
        }

        return files;
    }

    private static ChangeType getChangeType(byte @Nullable [] currentBytes, byte @Nullable [] newBytes) {
        if (currentBytes == null) {
            return ChangeType.ADDED;
        }

        return newBytes == null ? ChangeType.REMOVED : ChangeType.CHANGED;
    }

    private static int getScriptCount(List<GitHubFile> files) {
        return (int) files.stream()
            .map(GitHubFile::path)
            .filter(path -> path.startsWith("scripts/") || path.contains("/scripts/"))
            .filter(path -> path.endsWith(".js") || path.endsWith(".py"))
            .count();
    }

    private GitHubSkillFolder getSkillFolder(
        GitHubLocation gitHubLocation, String commitSha, String path, @Nullable Long connectionId) {

        GitHubLocation skillLocation = new GitHubLocation(
            gitHubLocation.owner(), gitHubLocation.name(), gitHubLocation.branch(), path);

        return findSkillFolder(gitHubSkillReader.getSkillFolders(skillLocation, commitSha, connectionId), path)
            .orElseThrow(
                () -> new ConfigurationException(
                    "The folder \"%s\" no longer has a SKILL.md file in the repository".formatted(path),
                    AiSkillErrorType.IMPORT_SKILL));
    }

    private AiSkillSource getSource(long id) {
        return aiSkillSourceService.fetchAiSkillSource(id)
            .orElseThrow(
                () -> new ConfigurationException(
                    "The skill is not linked to a repository", AiSkillErrorType.IMPORT_SKILL));
    }

    private static boolean isBinary(byte @Nullable [] bytes) {
        if (bytes == null) {
            return false;
        }

        for (byte value : bytes) {
            if (value == 0) {
                return true;
            }
        }

        return false;
    }

    private SkillContent readSkillContent(
        GitHubLocation gitHubLocation, String commitSha, GitHubSkillFolder gitHubSkillFolder,
        @Nullable Long connectionId) {

        Map<String, byte[]> files = gitHubSkillReader.getFiles(
            gitHubLocation, commitSha, gitHubSkillFolder, connectionId);

        SkillMetadata skillMetadata = toMetadata(
            gitHubLocation, gitHubSkillFolder.path(), files.get(AiSkillArchive.SKILL_MD_FILENAME));

        AiSkillMetadataValidator.validateName(skillMetadata.name());
        AiSkillMetadataValidator.validateDescription(skillMetadata.description());

        return new SkillContent(
            gitHubSkillFolder.path(), gitHubSkillFolder.treeSha(), skillMetadata.name(), skillMetadata.description(),
            files);
    }

    private SkillContent readSkillContent(
        GitHubLocation gitHubLocation, String commitSha, String path, @Nullable Long connectionId) {

        GitHubSkillFolder gitHubSkillFolder = getSkillFolder(gitHubLocation, commitSha, path, connectionId);

        return readSkillContent(gitHubLocation, commitSha, gitHubSkillFolder, connectionId);
    }

    private AiSkillImportCandidateDTO toCandidate(
        GitHubLocation gitHubLocation, String commitSha, GitHubSkillFolder gitHubSkillFolder,
        @Nullable Long connectionId) {

        List<GitHubFile> files = gitHubSkillFolder.files();
        String problem = gitHubSkillFolder.problem();
        SkillMetadata skillMetadata = toMetadata(gitHubLocation, gitHubSkillFolder.path(), null);

        if (problem == null) {
            GitHubFile skillMdFile = files.stream()
                .filter(file -> AiSkillArchive.SKILL_MD_FILENAME.equals(file.path()))
                .findFirst()
                .orElseThrow();

            skillMetadata = toMetadata(
                gitHubLocation, gitHubSkillFolder.path(),
                gitHubSkillReader.getFile(gitHubLocation, commitSha, skillMdFile, connectionId));

            problem = findProblem(skillMetadata);
        }

        return new AiSkillImportCandidateDTO(
            gitHubSkillFolder.path(), skillMetadata.name(), skillMetadata.description(), files.size(),
            getScriptCount(files), gitHubSkillFolder.size(), problem);
    }

    private static GitHubLocation toLocation(AiSkillSource aiSkillSource) {
        return new GitHubLocation(
            aiSkillSource.getRepositoryOwner(), aiSkillSource.getRepositoryName(), aiSkillSource.getBranch(),
            aiSkillSource.getPath());
    }

    private static SkillMetadata toMetadata(
        GitHubLocation gitHubLocation, String path, byte @Nullable [] skillMdBytes) {

        String defaultName = path.isEmpty() ? gitHubLocation.name() : path.substring(path.lastIndexOf('/') + 1);

        if (skillMdBytes == null) {
            return new SkillMetadata(defaultName, null);
        }

        Map<String, String> frontmatter = AiSkillArchive.parseFrontmatter(
            new String(skillMdBytes, StandardCharsets.UTF_8));

        if (frontmatter == null) {
            return new SkillMetadata(defaultName, null);
        }

        return new SkillMetadata(
            StringUtils.defaultIfBlank(frontmatter.get("name"), defaultName),
            StringUtils.trimToNull(frontmatter.get("description")));
    }

    private static @Nullable String toText(byte @Nullable [] bytes, boolean binary) {
        return bytes == null || binary ? null : new String(bytes, StandardCharsets.UTF_8);
    }

    private record SkillMetadata(String name, @Nullable String description) {
    }
}
