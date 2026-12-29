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

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AiSkillContentHashTest {

    @Test
    void testOfIgnoresTimestampsAndEntryOrder() throws IOException {
        byte[] firstZipBytes = createZipBytes(
            1_000_000_000_000L, List.of(new ZipFile("SKILL.md", "Do things."), new ZipFile("a.txt", "A")));
        byte[] secondZipBytes = createZipBytes(
            1_500_000_000_000L, List.of(new ZipFile("a.txt", "A"), new ZipFile("SKILL.md", "Do things.")));

        assertThat(firstZipBytes).isNotEqualTo(secondZipBytes);
        assertThat(AiSkillContentHash.of("name", "description", firstZipBytes))
            .matches("[0-9a-f]{64}")
            .isEqualTo(AiSkillContentHash.of("name", "description", secondZipBytes));
    }

    @Test
    void testOfIgnoresDirectoryEntries() throws IOException {
        byte[] zipBytes = createZipBytes(0, List.of(new ZipFile("docs/a.txt", "A")));
        byte[] zipBytesWithDirectory = createZipBytes(
            0, List.of(new ZipFile("docs/", ""), new ZipFile("docs/a.txt", "A")));

        assertThat(AiSkillContentHash.of("name", null, zipBytes))
            .isEqualTo(AiSkillContentHash.of("name", null, zipBytesWithDirectory));
    }

    @Test
    void testOfChangesWhenACharacterMovesBetweenNameAndDescription() throws IOException {
        byte[] zipBytes = createZipBytes(0, List.of(new ZipFile("SKILL.md", "Do things.")));

        assertThat(AiSkillContentHash.of("name", "description", zipBytes))
            .isNotEqualTo(AiSkillContentHash.of("named", "escription", zipBytes));
    }

    @Test
    void testOfChangesWhenACharacterMovesBetweenPathAndContent() throws IOException {
        byte[] firstZipBytes = createZipBytes(0, List.of(new ZipFile("ab", "c")));
        byte[] secondZipBytes = createZipBytes(0, List.of(new ZipFile("a", "bc")));

        assertThat(AiSkillContentHash.of("name", null, firstZipBytes))
            .isNotEqualTo(AiSkillContentHash.of("name", null, secondZipBytes));
    }

    @Test
    void testOfTreatsAMissingDescriptionAsEmpty() throws IOException {
        byte[] zipBytes = createZipBytes(0, List.of(new ZipFile("SKILL.md", "Do things.")));

        assertThat(AiSkillContentHash.of("name", null, zipBytes))
            .isEqualTo(AiSkillContentHash.of("name", "", zipBytes));
    }

    private static byte[] createZipBytes(long time, List<ZipFile> zipFiles) throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        try (ZipOutputStream zipOutputStream = new ZipOutputStream(byteArrayOutputStream)) {
            for (ZipFile zipFile : zipFiles) {
                ZipEntry zipEntry = new ZipEntry(zipFile.path());

                zipEntry.setTime(time);

                String content = zipFile.content();

                zipOutputStream.putNextEntry(zipEntry);
                zipOutputStream.write(content.getBytes(StandardCharsets.UTF_8));
                zipOutputStream.closeEntry();
            }
        }

        return byteArrayOutputStream.toByteArray();
    }

    private record ZipFile(String path, String content) {
    }
}
