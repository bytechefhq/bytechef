import {MAXIMUM_SHOWN_PIXELS} from '../shared/pictureSize';

export interface PictureHeaderI {
    height: number;
    orientation: number;
    type: 'image/jpeg' | 'image/png' | 'image/webp';
    width: number;
}

export const MAXIMUM_SHOWN_BYTES = 5 * 1024 * 1024;

const HEIC_BRANDS = ['heic', 'heim', 'heis', 'heix', 'hevc', 'hevm', 'hevs', 'hevx', 'mif1', 'msf1'];
const MAXIMUM_BRANDS_END = 256;
const REFUSED_BRANDS = ['avif', 'avis', 'crx '];
const REFUSED_FIRST_BYTES = ['GIF87a', 'GIF89a', 'II*\0', 'MM\0*'];

const JPEG_ARITHMETIC_CONDITIONING_MARKER = 0xcc;
const JPEG_BASELINE_FRAME_MARKER = 0xc0;
const JPEG_FILL_BYTE = 0xff;
const JPEG_FIRST_BYTES = '\xff\xd8';
const JPEG_HUFFMAN_TABLE_MARKER = 0xc4;
const JPEG_METADATA_MARKER = 0xe1;
const JPEG_MINIMUM_FRAME_LENGTH = 11;
const JPEG_MINIMUM_SCAN_LENGTH = 8;
const JPEG_PROGRESSIVE_FRAME_MARKER = 0xc2;
const JPEG_QUANTIZATION_TABLE_MARKER = 0xdb;
const JPEG_SCAN_MARKER = 0xda;

const EXIF_ENTRY_LENGTH = 12;
const EXIF_FIRST_BYTES = 'Exif\0\0';
const EXIF_ORIENTATION_TAG = 0x0112;
const EXIF_SHORT_TYPE = 3;
const FIRST_SIDEWAYS_ORIENTATION = 5;
const LAST_ORIENTATION = 8;
const UPRIGHT_ORIENTATION = 1;

const PNG_FIRST_BYTES = '\x89PNG\r\n\x1a\n';
const PNG_HEADER_CHUNK_SIZE = 13;
const PNG_HEADER_LENGTH = 33;

const WEBP_CHUNK_DATA_OFFSET = 20;
const WEBP_EXTENDED_SIZE = 10;
const WEBP_LOSSLESS_SIZE = 5;
const WEBP_LOSSY_SIZE = 10;

export function isShownPicture({height, width}: PictureHeaderI, size: number): boolean {
    return size <= MAXIMUM_SHOWN_BYTES && width * height <= MAXIMUM_SHOWN_PIXELS;
}

export function readPictureHeader(bytes: Uint8Array): PictureHeaderI | 'heic' | 'refused' | undefined {
    const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);

    if (hasText(view, 0, PNG_FIRST_BYTES)) {
        return withPixels(readPng(view));
    }

    if (hasText(view, 0, JPEG_FIRST_BYTES)) {
        return withPixels(readJpeg(view));
    }

    if (hasText(view, 0, 'RIFF') && hasText(view, 8, 'WEBP')) {
        return withPixels(readWebp(view));
    }

    if (REFUSED_FIRST_BYTES.some((firstBytes) => hasText(view, 0, firstBytes))) {
        return 'refused';
    }

    return readBrands(view);
}

function hasText(view: DataView, offset: number, text: string) {
    return offset + text.length <= view.byteLength && readText(view, offset, text.length) === text;
}

function isJpegSegmentBeforeScan(marker: number) {
    return (
        marker === JPEG_HUFFMAN_TABLE_MARKER ||
        marker === JPEG_ARITHMETIC_CONDITIONING_MARKER ||
        marker >= JPEG_QUANTIZATION_TABLE_MARKER
    );
}

function readBrands(view: DataView) {
    if (view.byteLength < 12 || !hasText(view, 4, 'ftyp')) {
        return undefined;
    }

    const brands = [readText(view, 8, 4)];

    const brandsEnd = Math.min(view.getUint32(0), view.byteLength, MAXIMUM_BRANDS_END);

    for (let offset = 16; offset + 4 <= brandsEnd; offset += 4) {
        brands.push(readText(view, offset, 4));
    }

    if (brands.some((brand) => REFUSED_BRANDS.includes(brand))) {
        return 'refused';
    }

    return brands.some((brand) => HEIC_BRANDS.includes(brand)) ? 'heic' : undefined;
}

function readJpeg(view: DataView): PictureHeaderI | undefined {
    let frameSize: {height: number; width: number} | undefined;
    let offset = JPEG_FIRST_BYTES.length;
    let orientation: number | undefined;

    while (offset + 4 <= view.byteLength && view.getUint8(offset) === JPEG_FILL_BYTE) {
        const marker = view.getUint8(offset + 1);

        if (marker === JPEG_FILL_BYTE) {
            offset++;

            continue;
        }

        const segmentLength = view.getUint16(offset + 2);

        const segmentEnd = offset + 2 + segmentLength;

        if (marker === JPEG_SCAN_MARKER) {
            return frameSize && segmentLength >= JPEG_MINIMUM_SCAN_LENGTH && segmentEnd <= view.byteLength
                ? toUprightJpeg(frameSize.width, frameSize.height, orientation)
                : undefined;
        }

        if (marker >= JPEG_BASELINE_FRAME_MARKER && marker <= JPEG_PROGRESSIVE_FRAME_MARKER) {
            if (frameSize || segmentLength < JPEG_MINIMUM_FRAME_LENGTH || segmentEnd > view.byteLength) {
                return undefined;
            }

            frameSize = {height: view.getUint16(offset + 5), width: view.getUint16(offset + 7)};
        } else if (segmentLength < 2 || !isJpegSegmentBeforeScan(marker)) {
            return undefined;
        }

        if (marker === JPEG_METADATA_MARKER && segmentEnd <= view.byteLength) {
            orientation ??= readOrientation(new DataView(view.buffer, view.byteOffset + offset + 4, segmentLength - 2));
        }

        offset = segmentEnd;
    }

    return undefined;
}

function readOrientation(segmentView: DataView): number | undefined {
    const headerOffset = EXIF_FIRST_BYTES.length;

    if (!hasText(segmentView, 0, EXIF_FIRST_BYTES)) {
        return undefined;
    }

    const isLittleEndian = hasText(segmentView, headerOffset, 'II*\0');

    if ((!isLittleEndian && !hasText(segmentView, headerOffset, 'MM\0*')) || segmentView.byteLength < 14) {
        return UPRIGHT_ORIENTATION;
    }

    const directoryOffset = headerOffset + segmentView.getUint32(headerOffset + 4, isLittleEndian);

    if (directoryOffset + 2 > segmentView.byteLength) {
        return UPRIGHT_ORIENTATION;
    }

    const entryCount = segmentView.getUint16(directoryOffset, isLittleEndian);

    for (let index = 0; index < entryCount; index++) {
        const entryOffset = directoryOffset + 2 + index * EXIF_ENTRY_LENGTH;

        if (entryOffset + EXIF_ENTRY_LENGTH > segmentView.byteLength) {
            return UPRIGHT_ORIENTATION;
        }

        if (segmentView.getUint16(entryOffset, isLittleEndian) === EXIF_ORIENTATION_TAG) {
            const orientation = segmentView.getUint16(entryOffset + 8, isLittleEndian);

            const isValid =
                segmentView.getUint16(entryOffset + 2, isLittleEndian) === EXIF_SHORT_TYPE &&
                segmentView.getUint32(entryOffset + 4, isLittleEndian) === 1 &&
                orientation >= UPRIGHT_ORIENTATION &&
                orientation <= LAST_ORIENTATION;

            return isValid ? orientation : UPRIGHT_ORIENTATION;
        }
    }

    return UPRIGHT_ORIENTATION;
}

function readPng(view: DataView): PictureHeaderI | undefined {
    if (
        view.byteLength < PNG_HEADER_LENGTH ||
        view.getUint32(8) !== PNG_HEADER_CHUNK_SIZE ||
        !hasText(view, 12, 'IHDR')
    ) {
        return undefined;
    }

    return {
        height: view.getUint32(20),
        orientation: UPRIGHT_ORIENTATION,
        type: 'image/png',
        width: view.getUint32(16),
    };
}

function readText(view: DataView, offset: number, length: number) {
    return String.fromCharCode(...new Uint8Array(view.buffer, view.byteOffset + offset, length));
}

function readThreeBytes(view: DataView, offset: number) {
    return view.getUint16(offset, true) | (view.getUint8(offset + 2) << 16);
}

function readWebp(view: DataView): PictureHeaderI | undefined {
    if (view.byteLength < WEBP_CHUNK_DATA_OFFSET) {
        return undefined;
    }

    const chunkSize = view.getUint32(16, true);

    const usableSize = Math.min(chunkSize, view.byteLength - WEBP_CHUNK_DATA_OFFSET);

    if (hasText(view, 12, 'VP8 ')) {
        return usableSize >= WEBP_LOSSY_SIZE && hasText(view, 23, '\x9d\x01\x2a')
            ? toWebp(view.getUint16(26, true) & 0x3fff, view.getUint16(28, true) & 0x3fff)
            : undefined;
    }

    if (hasText(view, 12, 'VP8L')) {
        if (usableSize < WEBP_LOSSLESS_SIZE || view.getUint8(20) !== 0x2f) {
            return undefined;
        }

        const size = view.getUint32(21, true);

        return toWebp((size & 0x3fff) + 1, ((size >> 14) & 0x3fff) + 1);
    }

    return hasText(view, 12, 'VP8X') && chunkSize === WEBP_EXTENDED_SIZE && usableSize === WEBP_EXTENDED_SIZE
        ? toWebp(readThreeBytes(view, 24) + 1, readThreeBytes(view, 27) + 1)
        : undefined;
}

function toUprightJpeg(width: number, height: number, orientation = UPRIGHT_ORIENTATION): PictureHeaderI {
    const isSideways = orientation >= FIRST_SIDEWAYS_ORIENTATION;

    return {
        height: isSideways ? width : height,
        orientation,
        type: 'image/jpeg',
        width: isSideways ? height : width,
    };
}

function toWebp(width: number, height: number): PictureHeaderI {
    return {height, orientation: UPRIGHT_ORIENTATION, type: 'image/webp', width};
}

function withPixels(header: PictureHeaderI | undefined) {
    return header && header.width > 0 && header.height > 0 ? header : 'refused';
}
