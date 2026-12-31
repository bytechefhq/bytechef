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

package com.bytechef.platform.ai.skill.util;

import static com.bytechef.platform.ai.skill.SkillArchiveConstants.MAX_ZIP_ENTRIES;
import static com.bytechef.platform.ai.skill.SkillArchiveConstants.MAX_ZIP_ENTRY_SIZE;

import com.bytechef.platform.ai.skill.dto.AiSkillVersionFileDTO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.Assert;
import org.yaml.snakeyaml.DumperOptions.ScalarStyle;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;

/**
 * @author Ivica Cardic
 */
public final class AiSkillArchive {

    public static final String SKILL_MD_FILENAME = "SKILL.md";

    private static final int BUFFER_SIZE = 8192;
    private static final long MAX_LISTED_SIZE = 20L * MAX_ZIP_ENTRY_SIZE;
    private static final Pattern FRONTMATTER_BLOCK_PATTERN = Pattern.compile(
        "^---\r?\n([\\s\\S]*?)\r?\n---\r?\n([\\s\\S]*)$");

    private static final Logger log = LoggerFactory.getLogger(AiSkillArchive.class);

    private AiSkillArchive() {
    }

    public static List<AiSkillVersionFileDTO> getFiles(byte[] zipBytes) {
        List<AiSkillVersionFileDTO> files = new ArrayList<>();

        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry zipEntry;
            int entryCount = 0;
            long remainingSize = MAX_LISTED_SIZE;

            while ((zipEntry = zipInputStream.getNextEntry()) != null) {
                if (++entryCount > MAX_ZIP_ENTRIES) {
                    throw new IllegalArgumentException(
                        "Skill archive exceeds maximum allowed number of entries (" + MAX_ZIP_ENTRIES + ")");
                }

                String entryName = zipEntry.getName();

                if (!zipEntry.isDirectory() && !entryName.contains("..") && !entryName.startsWith("/")) {
                    ListedFile listedFile = readFile(zipInputStream, entryName, remainingSize);

                    files.add(listedFile.file());

                    remainingSize -= listedFile.size();
                }
            }
        } catch (IOException ioException) {
            throw new UncheckedIOException("Failed to list skill files", ioException);
        }

        return files;
    }

    public static String getFileContent(byte[] zipBytes, String path) {
        validatePath(path);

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

    public static List<String> getFilePaths(byte[] zipBytes) {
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

    public static String escapeYamlValue(String value) {
        return value.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r");
    }

    @Nullable
    public static Map<String, String> parseFrontmatter(String content) {
        Matcher frontmatterMatcher = FRONTMATTER_BLOCK_PATTERN.matcher(content);

        if (!frontmatterMatcher.find()) {
            return null;
        }

        return parseFrontmatterFields(frontmatterMatcher.group(1)
            .trim());
    }

    public static Map<String, byte[]> readEntries(byte[] zipBytes) {
        Map<String, byte[]> entries = new LinkedHashMap<>();

        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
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
            throw new UncheckedIOException("Failed to read the skill archive", ioException);
        }

        return entries;
    }

    public static void syncSkillMdFrontmatter(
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

    public static void validateEntrySize(String path, byte[] contentBytes) {
        if (contentBytes.length > MAX_ZIP_ENTRY_SIZE) {
            throw new IllegalArgumentException("File content exceeds maximum allowed size: " + path);
        }
    }

    public static void validatePath(String path) {
        Assert.hasText(path, "File path must not be blank");

        if (path.contains("..") || path.startsWith("/")) {
            throw new IllegalArgumentException(
                "Path must not contain path traversal sequences or be absolute: " + path);
        }
    }

    public static byte[] writeEntries(Map<String, byte[]> entries) {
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
            throw new UncheckedIOException("Failed to write the skill archive", ioException);
        }
    }

    private static MessageDigest getMessageDigest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException noSuchAlgorithmException) {
            throw new IllegalStateException("SHA-256 is not available", noSuchAlgorithmException);
        }
    }

    private static ListedFile readFile(ZipInputStream zipInputStream, String path, long maxSize) throws IOException {
        MessageDigest messageDigest = getMessageDigest();
        byte[] buffer = new byte[BUFFER_SIZE];
        boolean binary = false;
        long length = 0;
        int count;

        while ((count = zipInputStream.read(buffer)) >= 0) {
            length += count;

            if (length > maxSize) {
                throw new IllegalArgumentException("Skill archive exceeds maximum allowed size");
            }

            messageDigest.update(buffer, 0, count);

            for (int index = 0; index < count && !binary; index++) {
                binary = buffer[index] == 0;
            }
        }

        HexFormat hexFormat = HexFormat.of();

        AiSkillVersionFileDTO aiSkillVersionFileDTO = new AiSkillVersionFileDTO(
            path, hexFormat.formatHex(messageDigest.digest()), binary || length > MAX_ZIP_ENTRY_SIZE);

        return new ListedFile(aiSkillVersionFileDTO, length);
    }

    private static String applyFrontmatterFields(String content, String name, @Nullable String description) {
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

    @Nullable
    private static String findShallowestEntryName(Map<String, byte[]> entries, Predicate<String> filenamePredicate) {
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

    @Nullable
    private static String findSkillMdEntryName(Map<String, byte[]> entries) {
        String skillMdEntryName = findShallowestEntryName(entries, SKILL_MD_FILENAME::equals);

        if (skillMdEntryName == null) {
            skillMdEntryName = findShallowestEntryName(entries, SKILL_MD_FILENAME::equalsIgnoreCase);
        }

        return skillMdEntryName;
    }

    private static boolean isContinuationLine(String line) {
        return line.isBlank() || Character.isWhitespace(line.charAt(0));
    }

    private static boolean isKeyLine(String line, String key) {
        int colonIndex = line.indexOf(':');

        if (colonIndex <= 0 || Character.isWhitespace(line.charAt(0))) {
            return false;
        }

        String lineKey = line.substring(0, colonIndex);

        return key.equals(lineKey.strip());
    }

    private static Map<String, String> parseFrontmatterFields(String frontmatterBlock) {
        try {
            Yaml yaml = new Yaml();

            if (yaml.compose(new StringReader(frontmatterBlock)) instanceof MappingNode mappingNode) {
                return toFrontmatterFields(mappingNode);
            }
        } catch (YAMLException yamlException) {
            if (log.isDebugEnabled()) {
                log.debug("The frontmatter is not valid YAML, reading it line by line", yamlException);
            }
        }

        return parseFrontmatterLines(frontmatterBlock);
    }

    private static Map<String, String> parseFrontmatterLines(String frontmatterBlock) {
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

    private static String replaceOrAppendKey(String block, String key, String value) {
        List<String> lines = new ArrayList<>(block.lines()
            .toList());

        int start = 0;

        while (start < lines.size() && !isKeyLine(lines.get(start), key)) {
            start++;
        }

        if (start == lines.size()) {
            return value.isEmpty() ? block : block + "\n" + toFrontmatterLine(key, value);
        }

        int end = start + 1;

        while (end < lines.size() && isContinuationLine(lines.get(end))) {
            end++;
        }

        List<String> keyLines = lines.subList(start, end);

        Map<String, String> currentFields = parseFrontmatterFields(String.join("\n", keyLines));

        if (value.equals(currentFields.get(key))) {
            return block;
        }

        keyLines.clear();

        lines.add(start, toFrontmatterLine(key, value));

        return String.join("\n", lines);
    }

    private static Map<String, String> toFrontmatterFields(MappingNode mappingNode) {
        Map<String, String> frontmatter = new HashMap<>();

        for (NodeTuple nodeTuple : mappingNode.getValue()) {
            if (nodeTuple.getKeyNode() instanceof ScalarNode keyNode &&
                nodeTuple.getValueNode() instanceof ScalarNode valueNode) {

                String value = valueNode.getValue();
                ScalarStyle scalarStyle = valueNode.getScalarStyle();

                if (scalarStyle == ScalarStyle.FOLDED || scalarStyle == ScalarStyle.LITERAL) {
                    value = value.strip();
                }

                frontmatter.put(keyNode.getValue(), value);
            }
        }

        return frontmatter;
    }

    private static String toFrontmatterLine(String key, String value) {
        return key + ": \"" + escapeYamlValue(value) + "\"";
    }

    private record ListedFile(AiSkillVersionFileDTO file, long size) {
    }
}
