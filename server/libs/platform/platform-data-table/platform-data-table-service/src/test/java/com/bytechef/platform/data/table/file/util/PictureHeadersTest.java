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

package com.bytechef.platform.data.table.file.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class PictureHeadersTest {

    private static final int MAX_SIZE_BYTES = 5 * 1024 * 1024;

    @ParameterizedTest(name = "{0}")
    @MethodSource("pictures")
    void testPicturesAreRecognized(String name, byte[] content, int headerLength) {
        assertThat(PictureHeaders.isPicture(content)).isTrue();
        assertThat(PictureHeaders.isPicture(Arrays.copyOf(content, headerLength))).isTrue();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("pictures")
    void testAHeaderCutOffAtAnyByteIsNoPicture(String name, byte[] content, int headerLength) {
        for (int length = 0; length < headerLength; length++) {
            assertThat(PictureHeaders.isPicture(Arrays.copyOf(content, length)))
                .as("%d bytes", length)
                .isFalse();
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("pictures")
    void testAHeaderWithAnyOtherByteThrowsNothing(String name, byte[] content, int headerLength) {
        int answerCount = 0;

        for (int index = 0; index < headerLength; index++) {
            byte[] changedContent = content.clone();

            for (int value = 0; value < 256; value++) {
                changedContent[index] = (byte) value;

                PictureHeaders.isPicture(changedContent);

                answerCount++;
            }
        }

        assertThat(answerCount).isEqualTo(headerLength * 256);
    }

    @Test
    void testTheProgressiveJpegIsProgressive() {
        byte[] content = PictureTestFiles.createProgressiveJpeg(3, 2);

        assertThat(findFrame(content, 0xC2)).isPositive();
        assertThat(findFrame(content, 0xC0)).isEqualTo(-1);
    }

    @Test
    void testAJpegWithFillBytesIsAPicture() {
        byte[] content = PictureTestFiles.createJpeg(3, 2);

        ByteBuffer byteBuffer = ByteBuffer.allocate(content.length + 3);

        byteBuffer.put(content, 0, 2);
        byteBuffer.put(new byte[] {
            (byte) 0xFF, (byte) 0xFF, (byte) 0xFF
        });
        byteBuffer.put(content, 2, content.length - 2);

        assertThat(PictureHeaders.isPicture(byteBuffer.array())).isTrue();
    }

    @Test
    void testAJpegWithTwoFrameHeadersIsNoPicture() {
        byte[] content = PictureTestFiles.createJpeg(3, 2);
        byte[] hugeContent = content.clone();

        setJpegSize(hugeContent, 12_000, 12_000);

        assertThat(PictureHeaders.isPicture(insertFrame(hugeContent, content, findFrame(content, 0xC0)))).isFalse();
        assertThat(PictureHeaders.isPicture(insertFrame(content, hugeContent, findFrame(content, 0xDA)))).isFalse();
        assertThat(PictureHeaders.isPicture(insertFrame(content, content, findFrame(content, 0xDA)))).isFalse();
    }

    @Test
    void testAJpegWithoutAFrameHeaderBeforeItsScanIsNoPicture() {
        byte[] content = PictureTestFiles.createJpeg(3, 2);

        int frameOffset = findFrame(content, 0xC0);

        content[frameOffset + 1] = (byte) 0xFE;

        assertThat(PictureHeaders.isPicture(content)).isFalse();
    }

    @Test
    void testASecondPictureAfterTheFirstOneIsAllowed() {
        byte[] content = PictureTestFiles.createJpeg(3, 2);

        ByteBuffer byteBuffer = ByteBuffer.allocate(content.length * 2);

        byteBuffer.put(content);
        byteBuffer.put(content);

        assertThat(PictureHeaders.isPicture(byteBuffer.array())).isTrue();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("largestPictures")
    void testSixteenMillionPixelsAreTheLimit(String name, byte[] content, byte[] contentWithOneRowMore) {
        assertThat(PictureHeaders.isPicture(content)).isTrue();
        assertThat(PictureHeaders.isPicture(contentWithOneRowMore)).isFalse();
    }

    @Test
    void testAHugePictureIsRefusedWithoutMemoryForIt() {
        byte[] png = PictureTestFiles.createPng(3, 2);
        byte[] negativePng = png.clone();
        byte[] jpeg = PictureTestFiles.createJpeg(3, 2);

        setPngSize(png, 100_000, 100_000);
        setPngSize(negativePng, -1, -1);
        setJpegSize(jpeg, 65_535, 65_535);

        byte[] webp = PictureTestFiles.createWebpExtended(100_000, 100_000);

        PictureHeaders.isPicture(png);

        ThreadMXBean threadMXBean = (ThreadMXBean) ManagementFactory.getThreadMXBean();

        long allocatedBytes = threadMXBean.getCurrentThreadAllocatedBytes();

        boolean picture = PictureHeaders.isPicture(png) || PictureHeaders.isPicture(negativePng) ||
            PictureHeaders.isPicture(jpeg) || PictureHeaders.isPicture(webp);

        allocatedBytes = threadMXBean.getCurrentThreadAllocatedBytes() - allocatedBytes;

        assertThat(picture).isFalse();
        assertThat(allocatedBytes).isLessThan(1024 * 1024);
    }

    @Test
    void testAPictureWithoutPixelsIsNone() {
        byte[] pngWithoutWidth = PictureTestFiles.createPng(3, 2);
        byte[] pngWithoutHeight = PictureTestFiles.createPng(3, 2);
        byte[] jpegWithoutHeight = PictureTestFiles.createJpeg(3, 2);

        setPngSize(pngWithoutWidth, 0, 2);
        setPngSize(pngWithoutHeight, 3, 0);
        setJpegSize(jpegWithoutHeight, 3, 0);

        assertThat(PictureHeaders.isPicture(pngWithoutWidth)).isFalse();
        assertThat(PictureHeaders.isPicture(pngWithoutHeight)).isFalse();
        assertThat(PictureHeaders.isPicture(jpegWithoutHeight)).isFalse();
        assertThat(PictureHeaders.isPicture(PictureTestFiles.createWebpLossy(0, 2))).isFalse();
    }

    @Test
    void testFiveMegabytesAreTheLimit() {
        byte[] content = PictureTestFiles.createPng(3, 2);

        assertThat(PictureHeaders.isPicture(Arrays.copyOf(content, MAX_SIZE_BYTES))).isTrue();
        assertThat(PictureHeaders.isPicture(Arrays.copyOf(content, MAX_SIZE_BYTES + 1))).isFalse();
    }

    @Test
    void testAGifIsNoPicture() {
        assertThat(PictureHeaders.isPicture(PictureTestFiles.createGif())).isFalse();
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "", "<html><body><script>alert(1)</script></body></html>",
            "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"3\" height=\"2\"></svg>",
            "RIFF1234WAVEfmt 1234567890123456"
        })
    void testOtherContentIsNoPicture(String content) {
        assertThat(PictureHeaders.isPicture(content.getBytes(StandardCharsets.UTF_8))).isFalse();
    }

    private static int findFrame(byte[] content, int marker) {
        for (int index = 0; index < content.length - 1; index++) {
            if ((content[index] & 0xFF) == 0xFF && (content[index + 1] & 0xFF) == marker) {
                return index;
            }
        }

        return -1;
    }

    private static int getJpegHeaderLength(byte[] content, int startOffset) {
        byte[] remainingContent = Arrays.copyOfRange(content, startOffset, content.length);

        int frameOffset = startOffset + findFrame(remainingContent, 0xDA);

        ByteBuffer byteBuffer = ByteBuffer.wrap(content);

        return frameOffset + 2 + byteBuffer.getShort(frameOffset + 2);
    }

    private static byte[] insertFrame(byte[] content, byte[] frameContent, int offset) {
        int frameOffset = findFrame(frameContent, 0xC0);

        ByteBuffer frameByteBuffer = ByteBuffer.wrap(frameContent);

        int frameLength = 2 + frameByteBuffer.getShort(frameOffset + 2);

        ByteBuffer byteBuffer = ByteBuffer.allocate(content.length + frameLength);

        byteBuffer.put(content, 0, offset);
        byteBuffer.put(frameContent, frameOffset, frameLength);
        byteBuffer.put(content, offset, content.length - offset);

        return byteBuffer.array();
    }

    private static Stream<Arguments> largestPictures() {
        return Stream.of(
            Arguments.of(
                "PNG", PictureTestFiles.createPng(4000, 4000), PictureTestFiles.createPng(4000, 4001)),
            Arguments.of(
                "JPEG", PictureTestFiles.createJpeg(4000, 4000), PictureTestFiles.createJpeg(4000, 4001)),
            Arguments.of(
                "VP8 ", PictureTestFiles.createWebpLossy(4000, 4000), PictureTestFiles.createWebpLossy(4000, 4001)),
            Arguments.of(
                "VP8L", PictureTestFiles.createWebpLossless(4000, 4000),
                PictureTestFiles.createWebpLossless(4000, 4001)),
            Arguments.of(
                "VP8X", PictureTestFiles.createWebpExtended(4000, 4000),
                PictureTestFiles.createWebpExtended(4000, 4001)));
    }

    private static Stream<Arguments> pictures() {
        byte[] jpeg = PictureTestFiles.createJpeg(3, 2);
        byte[] progressiveJpeg = PictureTestFiles.createProgressiveJpeg(3, 2);
        byte[] jpegWithExif = PictureTestFiles.createJpegWithExif(3, 2);

        int exifLength = jpegWithExif.length - jpeg.length;

        return Stream.of(
            Arguments.of("PNG", PictureTestFiles.createPng(3, 2), 33),
            Arguments.of("baseline JPEG", jpeg, getJpegHeaderLength(jpeg, 0)),
            Arguments.of("progressive JPEG", progressiveJpeg, getJpegHeaderLength(progressiveJpeg, 0)),
            Arguments.of(
                "JPEG with EXIF", jpegWithExif, getJpegHeaderLength(jpegWithExif, exifLength + 2)),
            Arguments.of("VP8 ", PictureTestFiles.createWebpLossy(3, 2), 30),
            Arguments.of("VP8L", PictureTestFiles.createWebpLossless(3, 2), 25),
            Arguments.of("VP8X", PictureTestFiles.createWebpExtended(3, 2), 30),
            Arguments.of("VP8  of cwebp", PictureTestFiles.getWebpLossy(), 30),
            Arguments.of("VP8L of cwebp", PictureTestFiles.getWebpLossless(), 25),
            Arguments.of("VP8X of cwebp", PictureTestFiles.getWebpExtended(), 30));
    }

    private static void setJpegSize(byte[] content, int width, int height) {
        ByteBuffer byteBuffer = ByteBuffer.wrap(content);
        int frameOffset = findFrame(content, 0xC0);

        byteBuffer.putShort(frameOffset + 5, (short) height);
        byteBuffer.putShort(frameOffset + 7, (short) width);
    }

    private static void setPngSize(byte[] content, int width, int height) {
        ByteBuffer byteBuffer = ByteBuffer.wrap(content);

        byteBuffer.putInt(16, width);
        byteBuffer.putInt(20, height);
    }
}
