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

import com.bytechef.commons.util.EncodingUtils;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/**
 * @author Ivica Cardic
 */
public final class PictureTestFiles {

    private static final String WEBP_EXTENDED =
        "UklGRlwAAABXRUJQVlA4WAoAAAAQAAAAAgAAAQAAQUxQSAcAAAAAPHi0PHi0AFZQOCAuAAAA0AEAnQEqAwACAALATCWIAnQBDrsF7wAA" +
            "/sB58lZLinVlqIb9n+PKbSEW7AAAAA==";
    private static final String WEBP_LOSSLESS =
        "UklGRjQAAABXRUJQVlA4TCgAAAAvAkAAAC8gEEhxJIMtECBEiPBfI2fw5j9yIQZjQCBAGSsOOCWi/7G8";
    private static final String WEBP_LOSSY =
        "UklGRjoAAABXRUJQVlA4IC4AAADQAQCdASoDAAIAAsBMJYgCdAEOuwXvAAD+wHnyVkuKdjgtmK2zd6X0g5trNfAA";

    private PictureTestFiles() {
    }

    public static byte[] createGif() {
        return write(createImage(3, 2), "gif", false);
    }

    public static byte[] createJpeg(int width, int height) {
        return write(createImage(width, height), "jpeg", false);
    }

    public static byte[] createJpegWithExif(int width, int height) {
        byte[] jpeg = createJpeg(width, height);
        byte[] thumbnail = createJpeg(1, 1);

        ByteBuffer byteBuffer = ByteBuffer.allocate(jpeg.length + thumbnail.length + 10);

        byteBuffer.put(jpeg, 0, 2);
        byteBuffer.putShort((short) 0xFFE1);
        byteBuffer.putShort((short) (thumbnail.length + 8));
        byteBuffer.put("Exif\0\0".getBytes(StandardCharsets.US_ASCII));
        byteBuffer.put(thumbnail);
        byteBuffer.put(jpeg, 2, jpeg.length - 2);

        return byteBuffer.array();
    }

    public static byte[] createPng(int width, int height) {
        return write(createImage(width, height), "png", false);
    }

    public static byte[] createProgressiveJpeg(int width, int height) {
        return write(createImage(width, height), "jpeg", true);
    }

    public static byte[] createWebpExtended(int width, int height) {
        ByteBuffer byteBuffer = createWebp("VP8X", 10);

        byteBuffer.putInt(0);
        putThreeBytes(byteBuffer, width - 1);
        putThreeBytes(byteBuffer, height - 1);

        return byteBuffer.array();
    }

    public static byte[] createWebpLossless(int width, int height) {
        ByteBuffer byteBuffer = createWebp("VP8L", 5);

        byteBuffer.put((byte) 0x2F);
        byteBuffer.putInt((height - 1) << 14 | (width - 1));

        return byteBuffer.array();
    }

    public static byte[] createWebpLossy(int width, int height) {
        ByteBuffer byteBuffer = createWebp("VP8 ", 10);

        putThreeBytes(byteBuffer, 0x10);

        byteBuffer.put(new byte[] {
            (byte) 0x9D, 0x01, 0x2A
        });
        byteBuffer.putShort((short) width);
        byteBuffer.putShort((short) height);

        return byteBuffer.array();
    }

    public static byte[] getWebpExtended() {
        return EncodingUtils.base64Decode(WEBP_EXTENDED);
    }

    public static byte[] getWebpLossless() {
        return EncodingUtils.base64Decode(WEBP_LOSSLESS);
    }

    public static byte[] getWebpLossy() {
        return EncodingUtils.base64Decode(WEBP_LOSSY);
    }

    private static BufferedImage createImage(int width, int height) {
        return new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY);
    }

    private static ByteBuffer createWebp(String chunkType, int chunkSize) {
        ByteBuffer byteBuffer = ByteBuffer.allocate(20 + chunkSize + chunkSize % 2);

        byteBuffer.order(ByteOrder.LITTLE_ENDIAN);
        byteBuffer.put("RIFF".getBytes(StandardCharsets.US_ASCII));
        byteBuffer.putInt(byteBuffer.capacity() - 8);
        byteBuffer.put("WEBP".getBytes(StandardCharsets.US_ASCII));
        byteBuffer.put(chunkType.getBytes(StandardCharsets.US_ASCII));
        byteBuffer.putInt(chunkSize);

        return byteBuffer;
    }

    private static void putThreeBytes(ByteBuffer byteBuffer, int value) {
        byteBuffer.put((byte) value);
        byteBuffer.put((byte) (value >> 8));
        byteBuffer.put((byte) (value >> 16));
    }

    private static byte[] write(BufferedImage bufferedImage, String formatName, boolean progressive) {
        Iterator<ImageWriter> imageWriters = ImageIO.getImageWritersByFormatName(formatName);

        ImageWriter imageWriter = imageWriters.next();

        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        try (ImageOutputStream imageOutputStream = ImageIO.createImageOutputStream(byteArrayOutputStream)) {
            ImageWriteParam imageWriteParam = imageWriter.getDefaultWriteParam();

            if (progressive) {
                imageWriteParam.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
            }

            imageWriter.setOutput(imageOutputStream);
            imageWriter.write(null, new IIOImage(bufferedImage, null, null), imageWriteParam);
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        } finally {
            imageWriter.dispose();
        }

        return byteArrayOutputStream.toByteArray();
    }
}
