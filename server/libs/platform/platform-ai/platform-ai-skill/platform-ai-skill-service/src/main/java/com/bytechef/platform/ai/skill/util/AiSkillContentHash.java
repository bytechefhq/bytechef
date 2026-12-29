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

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class AiSkillContentHash {

    private static final int BUFFER_SIZE = 8192;

    private AiSkillContentHash() {
    }

    public static String of(String name, @Nullable String description, byte[] zipBytes) {
        MessageDigest messageDigest = getMessageDigest();

        update(messageDigest, name);
        update(messageDigest, description == null ? "" : description);

        Map<String, EntryDigest> entryDigests = readEntryDigests(zipBytes);

        for (Map.Entry<String, EntryDigest> entry : entryDigests.entrySet()) {
            EntryDigest entryDigest = entry.getValue();

            update(messageDigest, entry.getKey());
            update(messageDigest, toBytes(entryDigest.length()));
            update(messageDigest, entryDigest.digest());
        }

        HexFormat hexFormat = HexFormat.of();

        return hexFormat.formatHex(messageDigest.digest());
    }

    private static MessageDigest getMessageDigest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException noSuchAlgorithmException) {
            throw new IllegalStateException("SHA-256 is not available", noSuchAlgorithmException);
        }
    }

    private static EntryDigest readEntryDigest(
        ZipInputStream zipInputStream, MessageDigest messageDigest, byte[] buffer) throws IOException {

        int length = 0;
        int maxLength = MAX_ZIP_ENTRY_SIZE + 1;

        while (length < maxLength) {
            int count = zipInputStream.read(buffer, 0, Math.min(buffer.length, maxLength - length));

            if (count < 0) {
                break;
            }

            messageDigest.update(buffer, 0, count);

            length += count;
        }

        return new EntryDigest(length, messageDigest.digest());
    }

    private static Map<String, EntryDigest> readEntryDigests(byte[] zipBytes) {
        Map<String, EntryDigest> entryDigests = new TreeMap<>();
        MessageDigest messageDigest = getMessageDigest();
        byte[] buffer = new byte[BUFFER_SIZE];

        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry zipEntry;
            int entryCount = 0;

            while ((zipEntry = zipInputStream.getNextEntry()) != null) {
                if (++entryCount > MAX_ZIP_ENTRIES) {
                    throw new IllegalArgumentException(
                        "Skill archive exceeds maximum allowed number of entries (" + MAX_ZIP_ENTRIES + ")");
                }

                if (!zipEntry.isDirectory()) {
                    entryDigests.put(zipEntry.getName(), readEntryDigest(zipInputStream, messageDigest, buffer));
                }
            }
        } catch (IOException ioException) {
            throw new UncheckedIOException("Failed to read the skill archive. The file may be corrupt.", ioException);
        }

        return entryDigests;
    }

    private static byte[] toBytes(int value) {
        ByteBuffer byteBuffer = ByteBuffer.allocate(Integer.BYTES);

        byteBuffer.putInt(value);

        return byteBuffer.array();
    }

    private static void update(MessageDigest messageDigest, String value) {
        update(messageDigest, value.getBytes(StandardCharsets.UTF_8));
    }

    private static void update(MessageDigest messageDigest, byte[] bytes) {
        messageDigest.update(toBytes(bytes.length));
        messageDigest.update(bytes);
    }

    @SuppressFBWarnings("EI")
    private record EntryDigest(int length, byte[] digest) {
    }
}
