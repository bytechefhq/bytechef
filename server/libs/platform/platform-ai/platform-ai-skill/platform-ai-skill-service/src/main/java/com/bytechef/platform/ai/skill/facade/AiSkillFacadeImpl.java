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

import static com.bytechef.platform.ai.skill.SkillArchiveConstants.MAX_ZIP_ENTRIES;
import static com.bytechef.platform.ai.skill.SkillArchiveConstants.MAX_ZIP_ENTRY_SIZE;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.file.storage.AiSkillFileStorage;
import com.bytechef.platform.ai.skill.service.AiSkillService;
import com.bytechef.platform.ai.skill.service.AiSkillVersionService;
import com.bytechef.platform.ai.skill.util.AiSkillContentHash;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.Assert;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
@SuppressFBWarnings(
    value = "REDOS",
    justification = "SKILL_NAME_PATTERN uses fixed separators between character classes — runs in linear time")
class AiSkillFacadeImpl implements AiSkillFacade {

    private static final int MAX_SKILL_FILE_SIZE = 10 * 1024 * 1024;
    private static final int MAX_SKILL_NAME_LENGTH = 64;
    private static final int MAX_SKILL_DESCRIPTION_LENGTH = 1024;
    private static final Pattern SKILL_NAME_PATTERN = Pattern.compile("^[a-zA-Z0-9]+([- ][a-zA-Z0-9]+)*$");
    private static final Pattern FRONTMATTER_BLOCK_PATTERN = Pattern.compile("^---\n([\\s\\S]*?)\n---\n([\\s\\S]*)$");
    private static final String SKILL_MD_FILENAME = "SKILL.md";

    private static final Logger log = LoggerFactory.getLogger(AiSkillFacadeImpl.class);

    private final AiSkillFileStorage aiSkillFileStorage;
    private final AiSkillService aiSkillService;
    private final AiSkillVersionService aiSkillVersionService;
    private final ObjectProvider<JobService> jobServiceProvider;
    private final TagService tagService;

    @SuppressFBWarnings("EI")
    AiSkillFacadeImpl(
        AiSkillFileStorage aiSkillFileStorage, AiSkillService aiSkillService,
        AiSkillVersionService aiSkillVersionService, ObjectProvider<JobService> jobServiceProvider,
        TagService tagService) {

        this.aiSkillFileStorage = aiSkillFileStorage;
        this.aiSkillService = aiSkillService;
        this.aiSkillVersionService = aiSkillVersionService;
        this.jobServiceProvider = jobServiceProvider;
        this.tagService = tagService;
    }

    @Override
    public AiSkill createAiSkill(String name, @Nullable String description, String filename, byte[] bytes) {
        Assert.hasText(name, "Skill name must not be blank");
        Assert.hasText(filename, "Filename must not be blank");

        if (bytes.length > MAX_SKILL_FILE_SIZE) {
            throw new IllegalArgumentException(
                "Skill file exceeds maximum allowed size of " + (MAX_SKILL_FILE_SIZE / 1024 / 1024) + " MB");
        }

        validateZipArchive(bytes);

        String skillName = name;
        String skillDescription = description;

        Map<String, String> frontmatter = extractFrontmatter(bytes);

        if (frontmatter != null) {
            String frontmatterName = frontmatter.get("name");

            if (frontmatterName != null && !frontmatterName.isBlank()) {
                skillName = frontmatterName;
            }

            String frontmatterDescription = frontmatter.get("description");

            if (frontmatterDescription != null && !frontmatterDescription.isBlank()) {
                skillDescription = frontmatterDescription;
            }
        }

        validateSkillName(skillName);
        validateSkillDescription(skillDescription);

        skillName = generateUniqueName(skillName);

        String storageFilename = toSkillFilename(filename);

        FileEntry fileEntry = storeSkillFile(storageFilename, bytes);

        AiSkill aiSkill = new AiSkill();

        aiSkill.setName(skillName);
        aiSkill.setDescription(skillDescription);
        aiSkill.setSkillFile(fileEntry);

        AiSkill createdAiSkill = saveNewAiSkill(aiSkill);

        aiSkillVersionService.createVersion(
            createdAiSkill, fileEntry,
            AiSkillContentHash.of(createdAiSkill.getName(), createdAiSkill.getDescription(), bytes), null);

        return createdAiSkill;
    }

    @Override
    public AiSkill createAiSkillFromInstructions(
        String name, @Nullable String description, String instructions,
        @Nullable Map<String, String> additionalFiles) {

        Assert.hasText(name, "Skill name must not be blank");
        Assert.hasText(instructions, "Instructions must not be blank");

        validateAdditionalFilePaths(additionalFiles);

        String skillName = name;
        String skillDescription = description;

        Map<String, String> frontmatter = parseFrontmatter(instructions);

        if (frontmatter != null) {
            String frontmatterName = frontmatter.get("name");

            if (frontmatterName != null && !frontmatterName.isBlank()) {
                skillName = frontmatterName;
            }

            String frontmatterDescription = frontmatter.get("description");

            if (frontmatterDescription != null && !frontmatterDescription.isBlank()) {
                skillDescription = frontmatterDescription;
            }
        }

        String body = stripLeadingFrontmatter(instructions);

        Map<String, String> resolvedAdditionalFiles =
            additionalFiles != null ? additionalFiles : Collections.emptyMap();

        byte[] zipBytes = createSkillZip(skillName, skillDescription, body, resolvedAdditionalFiles);

        return createAiSkill(skillName, skillDescription, skillName + ".skill", zipBytes);
    }

    @Override
    public AiSkill createAiSkillFromInstructions(String name, @Nullable String description, String instructions) {
        return createAiSkillFromInstructions(name, description, instructions, null);
    }

    @Override
    public void deleteAiSkill(long id) {
        AiSkill aiSkill = lockExistingAiSkill(id);

        Set<FileEntry> fileEntries = new LinkedHashSet<>();

        fileEntries.add(aiSkill.getSkillFile());

        for (AiSkillVersion aiSkillVersion : aiSkillVersionService.getVersions(id)) {
            fileEntries.add(aiSkillVersion.getSkillFile());
        }

        log.debug("Deleting agent skill id={}, name='{}', fileEntries={}", id, aiSkill.getName(), fileEntries);

        aiSkillService.deleteAiSkill(id);

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                for (FileEntry fileEntry : fileEntries) {
                    try {
                        aiSkillFileStorage.deleteAiSkillFile(fileEntry);
                    } catch (RuntimeException exception) {
                        log.error("Failed to delete skill file after DB commit, fileEntry={}", fileEntry, exception);
                    }
                }
            }
        });
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public byte[] getAiSkillDownload(long id) {
        return getSkillZipBytes(id);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public AiSkillVersionDownload getAiSkillVersionDownload(long id, AiSkillVersionSelector selector) {
        String workflowId = selector.workflowId();
        Long jobId = selector.jobId();

        if (workflowId == null && jobId != null) {
            workflowId = getJobWorkflowId(id, jobId);
        }

        AiSkillVersion aiSkillVersion = aiSkillVersionService.getAiSkillVersion(
            id, workflowId, selector.pinnedVersion());

        byte[] bytes = aiSkillFileStorage.readAiSkillFileBytes(aiSkillVersion.getSkillFile());

        return new AiSkillVersionDownload(
            aiSkillVersion.getName(), aiSkillVersion.getDescription(), aiSkillVersion.getVersion(), bytes);
    }

    @Override
    @Transactional(readOnly = true)
    public AiSkill getAiSkill(long id) {
        return aiSkillService.getAiSkill(id);
    }

    @Override
    @Transactional(readOnly = true)
    public AiSkillDownload getAiSkillWithDownload(long id) {
        AiSkill aiSkill = aiSkillService.getAiSkill(id);

        byte[] bytes = aiSkillFileStorage.readAiSkillFileBytes(aiSkill.getSkillFile());

        return new AiSkillDownload(aiSkill, bytes);
    }

    @Override
    @Transactional(readOnly = true)
    public String getAiSkillFileContent(long id, String path) {
        Assert.hasText(path, "File path must not be blank");

        if (path.contains("..") || path.startsWith("/")) {
            throw new IllegalArgumentException(
                "Path must not contain path traversal sequences or be absolute: " + path);
        }

        byte[] zipBytes = getSkillZipBytes(id);

        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry zipEntry;
            int entryCount = 0;

            while ((zipEntry = zipInputStream.getNextEntry()) != null) {
                if (++entryCount > MAX_ZIP_ENTRIES) {
                    throw new IllegalArgumentException(
                        "Skill archive exceeds maximum allowed number of entries (" + MAX_ZIP_ENTRIES + ")");
                }

                String name = zipEntry.getName();

                if (name.equals(path) ||
                    (SKILL_MD_FILENAME.equalsIgnoreCase(path) && SKILL_MD_FILENAME.equalsIgnoreCase(name))) {
                    byte[] entryBytes = zipInputStream.readNBytes(MAX_ZIP_ENTRY_SIZE + 1);

                    if (entryBytes.length > MAX_ZIP_ENTRY_SIZE) {
                        throw new IllegalArgumentException("File exceeds maximum allowed size: " + path);
                    }

                    return new String(entryBytes, StandardCharsets.UTF_8);
                }
            }
        } catch (IOException ioException) {
            throw new UncheckedIOException("Failed to read skill file: " + path, ioException);
        }

        throw new IllegalArgumentException("File not found in skill archive: " + path);
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getAiSkillFilePaths(long id) {
        byte[] zipBytes = getSkillZipBytes(id);

        List<String> paths = new ArrayList<>();

        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry zipEntry;
            int entryCount = 0;

            while ((zipEntry = zipInputStream.getNextEntry()) != null) {
                if (++entryCount > MAX_ZIP_ENTRIES) {
                    throw new IllegalArgumentException(
                        "Skill archive exceeds maximum allowed number of entries (" + MAX_ZIP_ENTRIES + ")");
                }

                String entryName = zipEntry.getName();

                if (!zipEntry.isDirectory() && !entryName.contains("..") && !entryName.startsWith("/")) {
                    paths.add(entryName);
                }
            }
        } catch (IOException ioException) {
            throw new UncheckedIOException("Failed to list skill files", ioException);
        }

        return paths;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiSkill> getAiSkills() {
        return aiSkillService.getAiSkills();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Tag> getTags(List<Long> tagIds) {
        if (tagIds.isEmpty()) {
            return List.of();
        }

        return tagService.getTags(tagIds);
    }

    @Override
    public AiSkill updateAiSkillTags(long id, List<Tag> tags) {
        lockExistingAiSkill(id);

        List<Tag> tagsToCreate = tags.stream()
            .filter(tag -> tag.getId() == null)
            .toList();

        List<Tag> resolvedTags = new ArrayList<>(tags);

        if (!tagsToCreate.isEmpty()) {
            List<Tag> savedTags = tagService.save(tagsToCreate);

            int savedTagIndex = 0;

            for (int index = 0; index < resolvedTags.size(); index++) {
                Tag tag = resolvedTags.get(index);

                if (tag.getId() == null) {
                    resolvedTags.set(index, savedTags.get(savedTagIndex++));
                }
            }
        }

        return aiSkillService.updateAiSkillTags(
            id,
            resolvedTags.stream()
                .map(Tag::getId)
                .distinct()
                .toList());
    }

    @Override
    public AiSkill updateAiSkillContent(long id, @Nullable String path, String content) {
        Assert.hasText(content, "Content must not be blank");

        byte[] contentBytes = content.getBytes(StandardCharsets.UTF_8);

        if (contentBytes.length > MAX_ZIP_ENTRY_SIZE) {
            throw new IllegalArgumentException(
                "Skill file content exceeds maximum allowed size of " + (MAX_ZIP_ENTRY_SIZE / 1024 / 1024) + " MB");
        }

        String targetPath = (path != null && !path.isBlank()) ? path : SKILL_MD_FILENAME;

        if (targetPath.contains("..") || targetPath.startsWith("/")) {
            throw new IllegalArgumentException(
                "Path must not contain path traversal sequences or be absolute: " + targetPath);
        }

        if (SKILL_MD_FILENAME.equalsIgnoreCase(targetPath)) {
            validateSkillMdFrontmatter(content);
        }

        return changeAiSkill(
            id, (aiSkill, entries) -> entries.put(resolveEntryName(entries, targetPath), contentBytes));
    }

    @Override
    public AiSkill createAdditionalFilesInSkill(long id, Map<String, String> additionalFiles) {
        Assert.notEmpty(additionalFiles, "additionalFiles must not be null or empty");

        validateAdditionalFilePaths(additionalFiles);

        Map<String, byte[]> contents = toContentBytes(additionalFiles);

        return changeAiSkill(id, (aiSkill, entries) -> putEntries(entries, contents));
    }

    @Override
    public AiSkill removeFileInSkill(long id, String path) {
        Assert.hasText(path, "File path must not be blank");

        if (path.contains("..") || path.startsWith("/")) {
            throw new IllegalArgumentException(
                "Path must not contain path traversal sequences or be absolute: " + path);
        }

        if (SKILL_MD_FILENAME.equalsIgnoreCase(path)) {
            throw new IllegalArgumentException("SKILL.md cannot be removed from a skill archive");
        }

        return changeAiSkill(id, (aiSkill, entries) -> {
            if (entries.remove(path) == null) {
                throw new IllegalArgumentException("File not found in skill archive: " + path);
            }
        });
    }

    @Override
    public AiSkill updateAiSkill(long id, String name, @Nullable String description) {
        Assert.hasText(name, "Skill name must not be blank");

        return updateAiSkill(id, name, description, Map.of());
    }

    @Override
    public AiSkill updateAiSkill(
        long id, @Nullable String name, @Nullable String description, Map<String, String> files) {

        Assert.notNull(files, "files must not be null");

        if (name != null) {
            validateSkillName(name);
        }

        validateSkillDescription(description);
        validateAdditionalFilePaths(files);

        for (Map.Entry<String, String> entry : files.entrySet()) {
            Assert.hasText(entry.getValue(), "Content must not be blank");

            if (SKILL_MD_FILENAME.equalsIgnoreCase(entry.getKey())) {
                validateSkillMdFrontmatter(entry.getValue());
            }
        }

        Map<String, byte[]> contents = toContentBytes(files);

        return changeAiSkill(id, (aiSkill, entries) -> {
            putEntries(entries, contents);

            if (name == null && description == null) {
                return;
            }

            if (name != null) {
                aiSkill.setName(name);
            }

            aiSkill.setDescription(description);

            syncSkillMdFrontmatter(entries, aiSkill.getName(), description);
        });
    }

    @SuppressFBWarnings(
        value = "UNSAFE_HASH_EQUALS",
        justification = "The content hash detects unchanged saves and is not a secret")
    private AiSkill changeAiSkill(long id, BiConsumer<AiSkill, Map<String, byte[]>> changeConsumer) {
        AiSkill aiSkill = lockExistingAiSkill(id);

        byte[] latestZipBytes = aiSkillFileStorage.readAiSkillFileBytes(aiSkill.getSkillFile());

        String latestContentHash = getLatestContentHash(aiSkill, latestZipBytes);

        Map<String, byte[]> entries = readZipEntries(latestZipBytes);

        changeConsumer.accept(aiSkill, entries);

        if (entries.size() > MAX_ZIP_ENTRIES) {
            throw new IllegalArgumentException(
                "Skill archive exceeds maximum allowed number of entries (" + MAX_ZIP_ENTRIES + ")");
        }

        byte[] zipBytes = writeZipEntries(entries);

        if (zipBytes.length > MAX_SKILL_FILE_SIZE) {
            throw new IllegalArgumentException(
                "Updated skill archive exceeds maximum allowed size of "
                    + (MAX_SKILL_FILE_SIZE / 1024 / 1024) + " MB");
        }

        String contentHash = AiSkillContentHash.of(aiSkill.getName(), aiSkill.getDescription(), zipBytes);

        if (contentHash.equals(latestContentHash)) {
            return aiSkillService.getAiSkill(id);
        }

        FileEntry skillFile = storeSkillFile(toSkillFilename(aiSkill.getName()), zipBytes);

        AiSkill updatedAiSkill = saveExistingAiSkill(
            id, aiSkill.getName(), aiSkill.getDescription(), skillFile);

        aiSkillVersionService.createVersion(updatedAiSkill, skillFile, contentHash, null);

        return updatedAiSkill;
    }

    private String getJobWorkflowId(long aiSkillId, long jobId) {
        String message = "Cannot determine the workflow of job " + jobId + ", so the version of skill " + aiSkillId +
            " is unknown";

        JobService jobService = jobServiceProvider.getIfUnique();

        if (jobService == null) {
            throw new IllegalStateException(message);
        }

        String workflowId;

        try {
            Job job = jobService.getJob(jobId);

            workflowId = job.getWorkflowId();
        } catch (RuntimeException exception) {
            throw new IllegalStateException(message, exception);
        }

        if (workflowId == null) {
            throw new IllegalStateException(message);
        }

        return workflowId;
    }

    private String getLatestContentHash(AiSkill aiSkill, byte[] latestZipBytes) {
        return aiSkillVersionService.fetchLatestVersion(aiSkill.getId())
            .map(AiSkillVersion::getContentHash)
            .orElseGet(() -> AiSkillContentHash.of(aiSkill.getName(), aiSkill.getDescription(), latestZipBytes));
    }

    private AiSkill lockExistingAiSkill(long id) {
        AiSkill aiSkill = aiSkillVersionService.lockAiSkill(id);

        if (aiSkill.isDeleted()) {
            throw new IllegalArgumentException("AiSkill not found with id: " + id);
        }

        return aiSkill;
    }

    private AiSkill saveExistingAiSkill(
        long id, String name, @Nullable String description, FileEntry skillFile) {

        try {
            return aiSkillService.updateAiSkill(id, name, description, skillFile);
        } catch (DataIntegrityViolationException dataIntegrityViolationException) {
            if (!isUniqueNameViolation(dataIntegrityViolationException)) {
                throw dataIntegrityViolationException;
            }

            throw new IllegalArgumentException(
                "A skill with the name '" + name + "' already exists", dataIntegrityViolationException);
        }
    }

    private AiSkill saveNewAiSkill(AiSkill aiSkill) {
        try {
            return aiSkillService.createAiSkill(aiSkill);
        } catch (DataIntegrityViolationException dataIntegrityViolationException) {
            if (!isUniqueNameViolation(dataIntegrityViolationException)) {
                throw dataIntegrityViolationException;
            }

            log.debug(
                "Unique name conflict during save for '{}', retrying with new suffix",
                aiSkill.getName());

            aiSkill.setName(generateUniqueName(aiSkill.getName()));

            return aiSkillService.createAiSkill(aiSkill);
        }
    }

    private FileEntry storeSkillFile(String filename, byte[] zipBytes) {
        FileEntry fileEntry = aiSkillFileStorage.storeAiSkillFile(filename, zipBytes);

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    try {
                        aiSkillFileStorage.deleteAiSkillFile(fileEntry);
                    } catch (RuntimeException exception) {
                        log.error(
                            "Failed to clean up skill file after rollback, fileEntry={}", fileEntry, exception);
                    }
                }
            }
        });

        return fileEntry;
    }

    private void syncSkillMdFrontmatter(
        Map<String, byte[]> entries, String name, @Nullable String description) {

        String skillMdEntryName = findSkillMdEntryName(entries);

        if (skillMdEntryName == null) {
            return;
        }

        byte[] currentBytes = entries.get(skillMdEntryName);

        validateEntrySize(skillMdEntryName, currentBytes);

        String updatedContent = applyFrontmatterFields(
            new String(currentBytes, StandardCharsets.UTF_8), name, description);

        byte[] updatedBytes = updatedContent.getBytes(StandardCharsets.UTF_8);

        validateEntrySize(skillMdEntryName, updatedBytes);

        entries.put(skillMdEntryName, updatedBytes);
    }

    @Nullable
    private String findSkillMdEntryName(Map<String, byte[]> entries) {
        String skillMdEntryName = findShallowestEntryName(entries, SKILL_MD_FILENAME::equals);

        if (skillMdEntryName == null) {
            skillMdEntryName = findShallowestEntryName(entries, SKILL_MD_FILENAME::equalsIgnoreCase);
        }

        return skillMdEntryName;
    }

    @Nullable
    private String findShallowestEntryName(Map<String, byte[]> entries, Predicate<String> filenamePredicate) {
        String shallowestEntryName = null;

        for (String entryName : entries.keySet()) {
            String filename = entryName.substring(entryName.lastIndexOf('/') + 1);

            if (filenamePredicate.test(filename) &&
                (shallowestEntryName == null || entryName.length() < shallowestEntryName.length())) {

                shallowestEntryName = entryName;
            }
        }

        return shallowestEntryName;
    }

    private void putEntries(Map<String, byte[]> entries, Map<String, byte[]> contents) {
        for (Map.Entry<String, byte[]> entry : contents.entrySet()) {
            entries.put(resolveEntryName(entries, entry.getKey()), entry.getValue());
        }
    }

    private Map<String, byte[]> toContentBytes(Map<String, String> files) {
        Map<String, byte[]> contents = new LinkedHashMap<>();

        for (Map.Entry<String, String> entry : files.entrySet()) {
            String content = entry.getValue();

            byte[] contentBytes = content.getBytes(StandardCharsets.UTF_8);

            validateEntrySize(entry.getKey(), contentBytes);

            contents.put(entry.getKey(), contentBytes);
        }

        return contents;
    }

    private void validateEntrySize(String path, byte[] contentBytes) {
        if (contentBytes.length > MAX_ZIP_ENTRY_SIZE) {
            throw new IllegalArgumentException("File content exceeds maximum allowed size: " + path);
        }
    }

    private String applyFrontmatterFields(String content, String name, @Nullable String description) {
        String resolvedDescription = description != null ? description : "";

        Matcher frontmatterMatcher = FRONTMATTER_BLOCK_PATTERN.matcher(content);

        if (!frontmatterMatcher.find()) {
            return "---\n" + toFrontmatterLine("name", name) + "\n" +
                toFrontmatterLine("description", resolvedDescription) + "\n---\n\n" + content;
        }

        String frontmatterBlock = frontmatterMatcher.group(1);
        String body = frontmatterMatcher.group(2);

        String updatedBlock = replaceOrAppendKey(frontmatterBlock, "name", name);

        updatedBlock = replaceOrAppendKey(updatedBlock, "description", resolvedDescription);

        if (updatedBlock.equals(frontmatterBlock)) {
            return content;
        }

        return "---\n" + updatedBlock + "\n---\n\n" + body.stripLeading();
    }

    private String replaceOrAppendKey(String block, String key, String value) {
        Pattern keyPattern = Pattern.compile("^\\s*" + Pattern.quote(key) + "\\s*:.*$", Pattern.MULTILINE);
        Matcher matcher = keyPattern.matcher(block);

        if (matcher.find()) {
            Map<String, String> currentFields = parseFrontmatterFields(matcher.group());

            if (value.equals(currentFields.get(key))) {
                return block;
            }

            return matcher.replaceFirst(Matcher.quoteReplacement(toFrontmatterLine(key, value)));
        }

        if (value.isEmpty()) {
            return block;
        }

        return block + "\n" + toFrontmatterLine(key, value);
    }

    private String toFrontmatterLine(String key, String value) {
        return key + ": \"" + escapeYamlValue(value) + "\"";
    }

    private String resolveEntryName(Map<String, byte[]> entries, String targetPath) {
        if (!SKILL_MD_FILENAME.equalsIgnoreCase(targetPath)) {
            return targetPath;
        }

        for (String entryName : entries.keySet()) {
            if (SKILL_MD_FILENAME.equalsIgnoreCase(entryName)) {
                return entryName;
            }
        }

        return targetPath;
    }

    private Map<String, byte[]> readZipEntries(byte[] existingZipBytes) {
        Map<String, byte[]> entries = new LinkedHashMap<>();

        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(existingZipBytes))) {
            ZipEntry zipEntry;
            int entryCount = 0;

            while ((zipEntry = zipInputStream.getNextEntry()) != null) {
                if (++entryCount > MAX_ZIP_ENTRIES) {
                    throw new IllegalArgumentException(
                        "Skill archive exceeds maximum allowed number of entries (" + MAX_ZIP_ENTRIES + ")");
                }

                if (!zipEntry.isDirectory()) {
                    entries.put(zipEntry.getName(), zipInputStream.readNBytes(MAX_ZIP_ENTRY_SIZE + 1));
                }
            }
        } catch (IOException ioException) {
            throw new UncheckedIOException("Failed to read existing skill archive", ioException);
        }

        return entries;
    }

    private byte[] writeZipEntries(Map<String, byte[]> entries) {
        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {

            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zipOutputStream.putNextEntry(new ZipEntry(entry.getKey()));
                zipOutputStream.write(entry.getValue());
                zipOutputStream.closeEntry();
            }

            zipOutputStream.finish();

            return byteArrayOutputStream.toByteArray();
        } catch (IOException ioException) {
            throw new UncheckedIOException("Failed to write updated skill archive", ioException);
        }
    }

    private boolean isUniqueNameViolation(DataIntegrityViolationException exception) {
        Throwable cause = exception.getMostSpecificCause();

        if (cause instanceof java.sql.SQLException sqlException) {
            // PostgreSQL unique violation = 23505; H2 also uses 23505
            return "23505".equals(sqlException.getSQLState());
        }

        String message = exception.getMessage();

        return message != null && message.contains("agent_skill_name");
    }

    private String generateUniqueName(String name) {
        if (!aiSkillService.existsByName(name)) {
            return name;
        }

        for (int suffix = 2; suffix <= 100; suffix++) {
            String candidateName = name + "-" + suffix;

            if (!aiSkillService.existsByName(candidateName)) {
                return candidateName;
            }
        }

        log.warn("Exhausted 100 suffix attempts for skill name '{}', falling back to timestamp", name);

        return name + "-" + System.currentTimeMillis();
    }

    private void validateSkillName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Skill name must not be blank");
        }

        if (name.length() > MAX_SKILL_NAME_LENGTH) {
            throw new IllegalArgumentException(
                "Skill name must be at most " + MAX_SKILL_NAME_LENGTH + " characters: '" + name + "'");
        }

        if (!SKILL_NAME_PATTERN.matcher(name)
            .matches()) {

            throw new IllegalArgumentException(
                "Skill name must contain only letters, digits, single hyphens, or single spaces — " +
                    "no leading, trailing, or consecutive separators (got '" + name + "')");
        }
    }

    private void validateSkillDescription(@Nullable String description) {
        if (description != null && description.length() > MAX_SKILL_DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException(
                "Skill description must be at most " + MAX_SKILL_DESCRIPTION_LENGTH + " characters");
        }
    }

    private void validateSkillMdFrontmatter(String content) {
        Map<String, String> frontmatter = parseFrontmatter(content);

        if (frontmatter == null) {
            throw new IllegalArgumentException(
                "SKILL.md must start with a YAML frontmatter block delimited by --- lines");
        }

        String name = frontmatter.get("name");

        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("SKILL.md frontmatter must include a 'name' field");
        }

        validateSkillName(name);

        String description = frontmatter.get("description");

        if (description != null) {
            validateSkillDescription(description);
        }
    }

    @Nullable
    private Map<String, String> parseFrontmatter(String content) {
        Matcher frontmatterMatcher = FRONTMATTER_BLOCK_PATTERN.matcher(content);

        if (!frontmatterMatcher.find()) {
            return null;
        }

        return parseFrontmatterFields(frontmatterMatcher.group(1)
            .trim());
    }

    private Map<String, String> parseFrontmatterFields(String frontmatterBlock) {
        Map<String, String> frontmatter = new HashMap<>();

        for (String line : frontmatterBlock.split("\n")) {
            int colonIndex = line.indexOf(':');

            if (colonIndex > 0) {
                String key = line.substring(0, colonIndex)
                    .trim();
                String value = line.substring(colonIndex + 1)
                    .trim();

                if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                    value = value.substring(1, value.length() - 1)
                        .replace("\\\"", "\"")
                        .replace("\\n", "\n")
                        .replace("\\r", "\r")
                        .replace("\\\\", "\\");
                }

                frontmatter.put(key, value);
            }
        }

        return frontmatter;
    }

    private String stripLeadingFrontmatter(String content) {
        if (!content.startsWith("---\n")) {
            return content;
        }

        int closingDelimStart = content.indexOf("\n---\n", 4);

        if (closingDelimStart < 0) {
            return content;
        }

        return content.substring(closingDelimStart + "\n---\n".length())
            .stripLeading();
    }

    @Nullable
    private Map<String, String> extractFrontmatter(byte[] zipBytes) {
        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry zipEntry;
            int entryCount = 0;

            while ((zipEntry = zipInputStream.getNextEntry()) != null) {
                if (++entryCount > MAX_ZIP_ENTRIES) {
                    throw new IllegalArgumentException(
                        "Skill archive exceeds maximum allowed number of entries (" + MAX_ZIP_ENTRIES + ")");
                }

                if (zipEntry.getName()
                    .equalsIgnoreCase("SKILL.md")) {

                    byte[] entryBytes = zipInputStream.readNBytes(MAX_ZIP_ENTRY_SIZE + 1);

                    if (entryBytes.length > MAX_ZIP_ENTRY_SIZE) {
                        log.warn("SKILL.md exceeds maximum allowed size, skipping frontmatter extraction");

                        return null;
                    }

                    String content = new String(entryBytes, StandardCharsets.UTF_8);

                    Map<String, String> frontmatter = parseFrontmatter(content);

                    if (frontmatter == null) {
                        log.warn(
                            "SKILL.md has no valid YAML frontmatter block (must be delimited by --- on their own lines), "
                                + "using provided name/description");
                    }

                    return frontmatter;
                }
            }
        } catch (IOException ioException) {
            throw new UncheckedIOException(
                "Failed to read the uploaded skill archive. The file may be corrupt.", ioException);
        }

        log.debug("No SKILL.md found in skill archive, using provided name/description");

        return null;
    }

    private byte[] createSkillZip(
        String name, @Nullable String description, String instructions,
        Map<String, String> additionalFiles) {

        String skillMdContent = "---\n" +
            "name: \"" + escapeYamlValue(name) + "\"\n" +
            "description: \"" + escapeYamlValue(description != null ? description : "") + "\"\n" +
            "---\n\n" +
            instructions;

        try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {

            zipOutputStream.putNextEntry(new ZipEntry("SKILL.md"));
            zipOutputStream.write(skillMdContent.getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();

            for (Map.Entry<String, String> entry : additionalFiles.entrySet()) {
                zipOutputStream.putNextEntry(new ZipEntry(entry.getKey()));
                zipOutputStream.write(entry.getValue()
                    .getBytes(StandardCharsets.UTF_8));
                zipOutputStream.closeEntry();
            }

            zipOutputStream.finish();

            return byteArrayOutputStream.toByteArray();
        } catch (IOException ioException) {
            throw new UncheckedIOException("Failed to create skill zip", ioException);
        }
    }

    private void validateAdditionalFilePaths(@Nullable Map<String, String> additionalFiles) {
        if (additionalFiles == null) {
            return;
        }

        for (String path : additionalFiles.keySet()) {
            if (path == null || path.isBlank()) {
                throw new IllegalArgumentException("Additional file path must not be blank");
            }

            if (path.contains("..") || path.startsWith("/")) {
                throw new IllegalArgumentException(
                    "Additional file path must not contain path traversal sequences or be absolute: " + path);
            }
        }
    }

    private byte[] getSkillZipBytes(long id) {
        AiSkill aiSkill = aiSkillService.getAiSkill(id);

        return aiSkillFileStorage.readAiSkillFileBytes(aiSkill.getSkillFile());
    }

    private String escapeYamlValue(String value) {
        return value.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r");
    }

    private String toSkillFilename(String filename) {
        if (filename.endsWith(".zip")) {
            return filename.substring(0, filename.length() - 4) + ".skill";
        }

        if (filename.endsWith(".skill")) {
            return filename;
        }

        return filename + ".skill";
    }

    private void validateZipArchive(byte[] bytes) {
        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            if (zipInputStream.getNextEntry() == null) {
                throw new IllegalArgumentException(
                    "The uploaded file is not a valid zip archive or contains no entries");
            }
        } catch (IOException ioException) {
            throw new IllegalArgumentException(
                "The uploaded file is not a valid zip archive", ioException);
        }
    }
}
