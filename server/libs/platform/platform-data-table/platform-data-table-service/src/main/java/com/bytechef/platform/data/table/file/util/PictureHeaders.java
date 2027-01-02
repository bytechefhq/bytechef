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

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * @author Ivica Cardic
 */
public final class PictureHeaders {

    private static final long MAX_PIXELS = 16_000_000;
    private static final int MAX_SIZE_BYTES = 5 * 1024 * 1024;

    private static final byte[] JPEG_FIRST_BYTES = {
        (byte) 0xFF, (byte) 0xD8
    };
    private static final int JPEG_ARITHMETIC_CONDITIONING_MARKER = 0xCC;
    private static final int JPEG_BASELINE_FRAME_MARKER = 0xC0;
    private static final int JPEG_FILL_BYTE = 0xFF;
    private static final int JPEG_HUFFMAN_TABLE_MARKER = 0xC4;
    private static final int JPEG_MIN_FRAME_LENGTH = 11;
    private static final int JPEG_MIN_SCAN_LENGTH = 8;
    private static final int JPEG_PROGRESSIVE_FRAME_MARKER = 0xC2;
    private static final int JPEG_QUANTIZATION_TABLE_MARKER = 0xDB;
    private static final int JPEG_SCAN_MARKER = 0xDA;

    private static final byte[] PNG_HEADER_CHUNK_TYPE = toBytes("IHDR");
    private static final int PNG_HEADER_CHUNK_SIZE = 13;
    private static final int PNG_HEADER_LENGTH = 33;
    private static final byte[] PNG_FIRST_BYTES = {
        (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'
    };

    private static final byte[] RIFF_FIRST_BYTES = toBytes("RIFF");
    private static final int WEBP_CHUNK_DATA_OFFSET = 20;
    private static final int WEBP_EXTENDED_SIZE = 10;
    private static final int WEBP_LOSSLESS_SIZE = 5;
    private static final int WEBP_LOSSY_SIZE = 10;
    private static final byte[] WEBP_EXTENDED_TYPE = toBytes("VP8X");
    private static final byte[] WEBP_LOSSLESS_TYPE = toBytes("VP8L");
    private static final byte[] WEBP_LOSSY_START_CODE = {
        (byte) 0x9D, 0x01, 0x2A
    };
    private static final byte[] WEBP_LOSSY_TYPE = toBytes("VP8 ");
    private static final byte[] WEBP_FORMAT = toBytes("WEBP");

    private PictureHeaders() {
    }

    public static boolean isPicture(byte[] content) {
        if (content.length > MAX_SIZE_BYTES) {
            return false;
        }

        return isPng(content) || isJpeg(content) || isWebp(content);
    }

    private static boolean hasBytes(byte[] content, int offset, byte[] expectedBytes) {
        int endOffset = offset + expectedBytes.length;

        return endOffset <= content.length &&
            Arrays.equals(content, offset, endOffset, expectedBytes, 0, expectedBytes.length);
    }

    private static boolean isAllowedSize(long width, long height) {
        return width > 0 && height > 0 && width <= MAX_PIXELS / height;
    }

    private static boolean isJpeg(byte[] content) {
        if (!hasBytes(content, 0, JPEG_FIRST_BYTES)) {
            return false;
        }

        ByteBuffer byteBuffer = ByteBuffer.wrap(content);
        boolean frameRead = false;
        int offset = JPEG_FIRST_BYTES.length;

        while (offset + 4 <= content.length && Byte.toUnsignedInt(content[offset]) == JPEG_FILL_BYTE) {
            int marker = Byte.toUnsignedInt(content[offset + 1]);

            if (marker == JPEG_FILL_BYTE) {
                offset++;

                continue;
            }

            int segmentLength = Short.toUnsignedInt(byteBuffer.getShort(offset + 2));

            if (marker == JPEG_SCAN_MARKER) {
                return frameRead && segmentLength >= JPEG_MIN_SCAN_LENGTH &&
                    offset + 2 + segmentLength <= content.length;
            }

            if (marker >= JPEG_BASELINE_FRAME_MARKER && marker <= JPEG_PROGRESSIVE_FRAME_MARKER) {
                if (frameRead || segmentLength < JPEG_MIN_FRAME_LENGTH ||
                    offset + 2 + segmentLength > content.length ||
                    !isAllowedSize(
                        Short.toUnsignedInt(byteBuffer.getShort(offset + 7)),
                        Short.toUnsignedInt(byteBuffer.getShort(offset + 5)))) {

                    return false;
                }

                frameRead = true;
            } else if (segmentLength < 2 || !isJpegSegmentBeforeScan(marker)) {
                return false;
            }

            offset += 2 + segmentLength;
        }

        return false;
    }

    private static boolean isJpegSegmentBeforeScan(int marker) {
        return marker == JPEG_HUFFMAN_TABLE_MARKER || marker == JPEG_ARITHMETIC_CONDITIONING_MARKER ||
            marker >= JPEG_QUANTIZATION_TABLE_MARKER;
    }

    private static boolean isPng(byte[] content) {
        if (content.length < PNG_HEADER_LENGTH || !hasBytes(content, 0, PNG_FIRST_BYTES) ||
            !hasBytes(content, 12, PNG_HEADER_CHUNK_TYPE)) {

            return false;
        }

        ByteBuffer byteBuffer = ByteBuffer.wrap(content);

        return byteBuffer.getInt(8) == PNG_HEADER_CHUNK_SIZE &&
            isAllowedSize(byteBuffer.getInt(16), byteBuffer.getInt(20));
    }

    private static boolean isWebp(byte[] content) {
        if (content.length < WEBP_CHUNK_DATA_OFFSET || !hasBytes(content, 0, RIFF_FIRST_BYTES) ||
            !hasBytes(content, 8, WEBP_FORMAT)) {

            return false;
        }

        ByteBuffer byteBuffer = ByteBuffer.wrap(content);

        byteBuffer.order(ByteOrder.LITTLE_ENDIAN);

        long chunkSize = Integer.toUnsignedLong(byteBuffer.getInt(16));
        int availableSize = content.length - WEBP_CHUNK_DATA_OFFSET;

        if (hasBytes(content, 12, WEBP_LOSSY_TYPE)) {
            return chunkSize >= WEBP_LOSSY_SIZE && availableSize >= WEBP_LOSSY_SIZE &&
                hasBytes(content, 23, WEBP_LOSSY_START_CODE) &&
                isAllowedSize(byteBuffer.getShort(26) & 0x3FFF, byteBuffer.getShort(28) & 0x3FFF);
        }

        if (hasBytes(content, 12, WEBP_LOSSLESS_TYPE)) {
            if (chunkSize < WEBP_LOSSLESS_SIZE || availableSize < WEBP_LOSSLESS_SIZE || content[20] != 0x2F) {
                return false;
            }

            int size = byteBuffer.getInt(21);

            return isAllowedSize((size & 0x3FFF) + 1, (size >> 14 & 0x3FFF) + 1);
        }

        return hasBytes(content, 12, WEBP_EXTENDED_TYPE) && chunkSize == WEBP_EXTENDED_SIZE &&
            availableSize >= WEBP_EXTENDED_SIZE &&
            isAllowedSize(readThreeBytes(byteBuffer, 24) + 1, readThreeBytes(byteBuffer, 27) + 1);
    }

    private static int readThreeBytes(ByteBuffer byteBuffer, int offset) {
        return Short.toUnsignedInt(byteBuffer.getShort(offset)) | Byte.toUnsignedInt(byteBuffer.get(offset + 2)) << 16;
    }

    private static byte[] toBytes(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }
}
