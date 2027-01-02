export const WEBP_EXTENDED =
    'UklGRlwAAABXRUJQVlA4WAoAAAAQAAAAAgAAAQAAQUxQSAcAAAAAPHi0PHi0AFZQOCAuAAAA0AEAnQEqAwACAALATCWIAnQBDrsF7wAA' +
    '/sB58lZLinVlqIb9n+PKbSEW7AAAAA==';
export const WEBP_LOSSLESS = 'UklGRjQAAABXRUJQVlA4TCgAAAAvAkAAAC8gEEhxJIMtECBEiPBfI2fw5j9yIQZjQCBAGSsOOCWi/7G8';
export const WEBP_LOSSY = 'UklGRjoAAABXRUJQVlA4IC4AAADQAQCdASoDAAIAAsBMJYgCdAEOuwXvAAD+wHnyVkuKdjgtmK2zd6X0g5trNfAA';

const JPEG_COMPONENT = [0x01, 0x11, 0x00];
const JPEG_END = [0xff, 0xd9];
const JPEG_START = [0xff, 0xd8];

interface ExifOptionsI {
    entries?: number[][];
    isLittleEndian?: boolean;
    preview?: Uint8Array;
}

export function toBytes(text: string) {
    return new TextEncoder().encode(text);
}

export function fromBase64(text: string) {
    return Uint8Array.from(atob(text), (character) => character.charCodeAt(0));
}

export function join(...parts: ArrayLike<number>[]) {
    const bytes = new Uint8Array(parts.reduce((length, part) => length + part.length, 0));

    let offset = 0;

    for (const part of parts) {
        bytes.set(part, offset);

        offset += part.length;
    }

    return bytes;
}

export function createBrands(majorBrand: string, ...compatibleBrands: string[]) {
    const size = 16 + compatibleBrands.length * 4;

    return join(toFourBytes(size), toBytes(`ftyp${majorBrand}`), [0, 0, 0, 0], toBytes(compatibleBrands.join('')));
}

export function createExif(orientation: number, {entries, isLittleEndian = false, preview}: ExifOptionsI = {}) {
    const toShort = (value: number) => (isLittleEndian ? toTwoBytes(value).reverse() : toTwoBytes(value));
    const toLong = (value: number) => (isLittleEndian ? toFourBytes(value).reverse() : toFourBytes(value));

    const usedEntries = entries ?? [
        [0x010f, 2, 4, 0x41424300],
        [0x0112, 3, 1, isLittleEndian ? orientation : orientation * 0x10000],
    ];

    return createJpegSegment(
        0xe1,
        join(
            toBytes('Exif\0\0'),
            toBytes(isLittleEndian ? 'II' : 'MM'),
            toShort(42),
            toLong(8),
            toShort(usedEntries.length),
            ...usedEntries.map(([tag, type, count, value]) =>
                join(toShort(tag), toShort(type), toLong(count), toLong(value))
            ),
            toLong(0),
            preview ?? []
        )
    );
}

export function createJpeg(width: number, height: number, ...segments: Uint8Array[]) {
    return createJpegWithFrame(0xc0, width, height, segments);
}

export function createJpegWithFrame(marker: number, width: number, height: number, segments: Uint8Array[] = []) {
    return join(
        JPEG_START,
        ...segments,
        createJpegSegment(0xe0, join(toBytes('JFIF\0'), [1, 2, 0, 0, 1, 0, 1, 0, 0])),
        createJpegSegment(0xdb, new Uint8Array(65)),
        createJpegSegment(0xc4, new Uint8Array(29)),
        createJpegSegment(marker, join([8], toTwoBytes(height), toTwoBytes(width), [1], JPEG_COMPONENT)),
        createJpegSegment(0xda, [1, 1, 0, 0, 0x3f, 0]),
        [0x2a, 0x2a],
        JPEG_END
    );
}

export function createJpegSegment(marker: number, content: ArrayLike<number>) {
    return join([0xff, marker], toTwoBytes(content.length + 2), content);
}

export function createPng(width: number, height: number) {
    return join(
        [0x89],
        toBytes('PNG\r\n\x1a\n'),
        toFourBytes(13),
        toBytes('IHDR'),
        toFourBytes(width),
        toFourBytes(height),
        [8, 0, 0, 0, 0],
        [1, 2, 3, 4],
        toFourBytes(0),
        toBytes('IEND'),
        [0xae, 0x42, 0x60, 0x82]
    );
}

export function createWebpExtended(width: number, height: number) {
    return createWebp('VP8X', join([0, 0, 0, 0], toThreeBytes(width - 1), toThreeBytes(height - 1)));
}

export function createWebpLossless(width: number, height: number) {
    return createWebp('VP8L', join([0x2f], toFourBytes((height - 1) * 0x4000 + width - 1).reverse()));
}

export function createWebpLossy(width: number, height: number) {
    return createWebp(
        'VP8 ',
        join([0x10, 0, 0, 0x9d, 0x01, 0x2a], toTwoBytes(width).reverse(), toTwoBytes(height).reverse())
    );
}

function createWebp(chunkType: string, chunk: Uint8Array) {
    const padding = new Uint8Array(chunk.length % 2);

    return join(
        toBytes('RIFF'),
        toFourBytes(12 + chunk.length + padding.length).reverse(),
        toBytes(`WEBP${chunkType}`),
        toFourBytes(chunk.length).reverse(),
        chunk,
        padding
    );
}

function toFourBytes(value: number) {
    return [Math.floor(value / 0x1000000) & 0xff, (value >> 16) & 0xff, (value >> 8) & 0xff, value & 0xff];
}

function toThreeBytes(value: number) {
    return [value & 0xff, (value >> 8) & 0xff, (value >> 16) & 0xff];
}

function toTwoBytes(value: number) {
    return [(value >> 8) & 0xff, value & 0xff];
}
