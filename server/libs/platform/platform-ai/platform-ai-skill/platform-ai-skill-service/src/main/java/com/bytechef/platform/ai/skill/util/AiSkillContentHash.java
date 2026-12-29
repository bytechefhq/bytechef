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

import static com.bytechef.platform.ai.skill.SkillArchiveConstants.MAX_ZIP_ENTRY_SIZE;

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

    private AiSkillContentHash() {
    }

    public static String of(String name, @Nullable String description, byte[] zipBytes) {
        MessageDigest messageDigest = getMessageDigest();

        update(messageDigest, name);
        update(messageDigest, description == null ? "" : description);

        for (Map.Entry<String, byte[]> entry : readSortedEntries(zipBytes).entrySet()) {
            update(messageDigest, entry.getKey());
            update(messageDigest, entry.getValue());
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

    private static Map<String, byte[]> readSortedEntries(byte[] zipBytes) {
        Map<String, byte[]> entries = new TreeMap<>();

        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry zipEntry;

            while ((zipEntry = zipInputStream.getNextEntry()) != null) {
                if (!zipEntry.isDirectory()) {
                    entries.put(zipEntry.getName(), zipInputStream.readNBytes(MAX_ZIP_ENTRY_SIZE + 1));
                }
            }
        } catch (IOException ioException) {
            throw new UncheckedIOException("Failed to read the skill archive. The file may be corrupt.", ioException);
        }

        return entries;
    }

    private static void update(MessageDigest messageDigest, String value) {
        update(messageDigest, value.getBytes(StandardCharsets.UTF_8));
    }

    private static void update(MessageDigest messageDigest, byte[] bytes) {
        ByteBuffer lengthByteBuffer = ByteBuffer.allocate(Integer.BYTES);

        lengthByteBuffer.putInt(bytes.length);

        messageDigest.update(lengthByteBuffer.array());
        messageDigest.update(bytes);
    }
}
