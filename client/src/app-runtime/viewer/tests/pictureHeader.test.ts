import {describe, expect, it} from 'vitest';

import {MAXIMUM_SHOWN_BYTES, type PictureHeaderI, isShownPicture, readPictureHeader} from '../pictureHeader';
import {
    WEBP_EXTENDED,
    WEBP_LOSSLESS,
    WEBP_LOSSY,
    createBrands,
    createExif,
    createJpeg,
    createJpegSegment,
    createJpegWithFrame,
    createPng,
    createWebpExtended,
    createWebpLossless,
    createWebpLossy,
    fromBase64,
    join,
    toBytes,
} from './pictureTestFiles';

const findFrame = (bytes: Uint8Array, marker: number, startOffset = 0) =>
    bytes.findIndex((byte, index) => index >= startOffset && byte === 0xff && bytes[index + 1] === marker);

const getJpegHeaderLength = (bytes: Uint8Array, startOffset = 0) => findFrame(bytes, 0xda, startOffset) + 10;

const isShown = (bytes: Uint8Array, size = bytes.length) => {
    const header = readPictureHeader(bytes);

    return typeof header === 'object' && isShownPicture(header, size);
};

const resize = (bytes: Uint8Array, length: number) => {
    const resizedBytes = new Uint8Array(length);

    resizedBytes.set(bytes.subarray(0, length));

    return resizedBytes;
};

const jpeg = createJpeg(3, 2);
const progressiveJpeg = createJpegWithFrame(0xc2, 3, 2);
const jpegWithPreview = createJpeg(3, 2, createExif(1, {preview: createJpeg(160, 120)}));

const previewEnd = jpegWithPreview.length - jpeg.length;

const pictures: [string, Uint8Array, number, PictureHeaderI['type']][] = [
    ['PNG', createPng(3, 2), 33, 'image/png'],
    ['baseline JPEG', jpeg, getJpegHeaderLength(jpeg), 'image/jpeg'],
    ['progressive JPEG', progressiveJpeg, getJpegHeaderLength(progressiveJpeg), 'image/jpeg'],
    ['JPEG with EXIF', jpegWithPreview, getJpegHeaderLength(jpegWithPreview, previewEnd + 2), 'image/jpeg'],
    ['VP8 ', createWebpLossy(3, 2), 30, 'image/webp'],
    ['VP8L', createWebpLossless(3, 2), 25, 'image/webp'],
    ['VP8X', createWebpExtended(3, 2), 30, 'image/webp'],
    ['VP8  of cwebp', fromBase64(WEBP_LOSSY), 30, 'image/webp'],
    ['VP8L of cwebp', fromBase64(WEBP_LOSSLESS), 25, 'image/webp'],
    ['VP8X of cwebp', fromBase64(WEBP_EXTENDED), 30, 'image/webp'],
];

describe('readPictureHeader', () => {
    it.each(pictures)('reads type and size of a %s', (_, bytes, headerLength, type) => {
        const header = {height: 2, orientation: 1, type, width: 3};

        expect(readPictureHeader(bytes)).toEqual(header);
        expect(readPictureHeader(bytes.slice(0, headerLength))).toEqual(header);
        expect(isShown(bytes)).toBe(true);
    });

    it.each(pictures)('reads a %s that begins in the middle of a buffer', (_, bytes) => {
        const buffer = join([1, 2, 3], bytes);

        expect(readPictureHeader(buffer.subarray(3))).toEqual(readPictureHeader(bytes));
    });

    it.each(pictures)('gives no header for a %s that is cut off at any byte', (_, bytes, headerLength) => {
        for (let length = 0; length < headerLength; length++) {
            expect(readPictureHeader(bytes.slice(0, length))).not.toBeTypeOf('object');
        }
    });

    it('refuses a picture whose header cannot be read instead of taking it for another file', () => {
        const picturesWithoutHeader = [
            createPng(3, 2).slice(0, 20),
            jpegWithPreview.slice(0, 200),
            createWebpExtended(3, 2).slice(0, 22),
            createJpegWithFrame(0xc9, 3, 2),
            createJpegWithFrame(0xfe, 3, 2),
            jpeg.slice(0, 2),
            join(jpeg.slice(0, 2), [0, 0, 0, 0]),
            join(jpeg.slice(0, 2), [0xff, 0xe1, 0, 0]),
        ];

        picturesWithoutHeader.forEach((bytes) => expect(readPictureHeader(bytes)).toBe('refused'));
    });

    it.each(pictures)('throws nothing for a %s with any other byte in its header', (_, bytes, headerLength) => {
        const changedBytes = bytes.slice();

        for (let index = 0; index < headerLength; index++) {
            for (let value = 0; value < 256; value++) {
                changedBytes[index] = value;

                readPictureHeader(changedBytes);
            }

            changedBytes[index] = bytes[index];
        }

        expect(readPictureHeader(changedBytes)).toEqual(readPictureHeader(bytes));
    });

    it('throws nothing for random bytes, also after the first bytes of a known format', () => {
        const beginnings = [
            [],
            [0xff, 0xd8, 0xff, 0xe1],
            createJpeg(3, 2, createExif(6)).slice(0, 30),
            createPng(3, 2).slice(0, 12),
            createWebpLossy(3, 2).slice(0, 16),
            createBrands('mif1', 'heic').slice(4, 12),
        ];

        let seed = 1025;

        const nextByte = () => {
            seed = (Math.imul(seed, 1_103_515_245) + 12_345) & 0x7fffffff;

            return seed >> 16;
        };

        for (let round = 0; round < 6000; round++) {
            const bytes = join(beginnings[round % beginnings.length], Array.from({length: round % 90}, nextByte));

            expect(() => readPictureHeader(bytes)).not.toThrow();
        }
    });

    it.each([
        [1, 3, 2],
        [2, 3, 2],
        [3, 3, 2],
        [4, 3, 2],
        [5, 2, 3],
        [6, 2, 3],
        [7, 2, 3],
        [8, 2, 3],
    ])('gives the upright size of a JPEG with orientation %i', (orientation, width, height) => {
        const header = {height, orientation, type: 'image/jpeg', width};

        expect(readPictureHeader(createJpeg(3, 2, createExif(orientation)))).toEqual(header);
        expect(readPictureHeader(createJpeg(3, 2, createExif(orientation, {isLittleEndian: true})))).toEqual(header);
    });

    it('reads past metadata of several segments with a large preview picture', () => {
        const preview = join(createJpeg(1600, 1200, createExif(3)), new Uint8Array(60_000));

        const bytes = createJpeg(
            4032,
            3024,
            createExif(6, {preview}),
            createJpegSegment(0xe2, new Uint8Array(65_533)),
            createJpegSegment(0xe2, new Uint8Array(65_533))
        );

        expect(readPictureHeader(bytes)).toEqual({height: 4032, orientation: 6, type: 'image/jpeg', width: 3024});
    });

    it('uses the first orientation and passes other metadata of the same segment type', () => {
        const otherMetadata = createJpegSegment(0xe1, toBytes('http://ns.adobe.com/xap/1.0/\0<x/>'));

        expect(readPictureHeader(createJpeg(3, 2, otherMetadata, createExif(8), createExif(1)))).toMatchObject({
            orientation: 8,
        });
    });

    it.each([
        ['an unknown number', createExif(9)],
        ['0', createExif(0)],
        ['a text', createExif(6, {entries: [[0x0112, 2, 1, 0x60000]]})],
        ['two numbers', createExif(6, {entries: [[0x0112, 3, 2, 0x60006]]})],
        ['no entry', createExif(6, {entries: []})],
    ])('takes a JPEG as upright when its orientation is %s', (_, exif) => {
        expect(readPictureHeader(createJpeg(3, 2, exif))).toMatchObject({height: 2, orientation: 1, width: 3});
    });

    it('takes a JPEG as upright when its orientation lies outside of the metadata', () => {
        const farDirectory = createExif(6);
        const manyEntries = createExif(6, {entries: [[0x010f, 2, 4, 0]]});

        farDirectory.set([0xff, 0xff, 0xff, 0xff], 14);
        manyEntries.set([0xff, 0xff], 18);

        expect(readPictureHeader(createJpeg(3, 2, farDirectory))).toMatchObject({orientation: 1});
        expect(readPictureHeader(createJpeg(3, 2, manyEntries, createExif(1)))).toMatchObject({orientation: 1});
    });

    it('reads a JPEG with fill bytes', () => {
        const bytes = join(jpeg.slice(0, 2), [0xff, 0xff, 0xff], jpeg.slice(2));

        expect(readPictureHeader(bytes)).toMatchObject({height: 2, width: 3});
    });

    it('refuses a JPEG with two frame headers', () => {
        const hugeJpeg = createJpeg(12_000, 12_000);

        const frameOffset = findFrame(jpeg, 0xc0);
        const scanOffset = findFrame(jpeg, 0xda);

        const frame = jpeg.slice(frameOffset, frameOffset + 13);
        const hugeFrame = hugeJpeg.slice(frameOffset, frameOffset + 13);

        const jpegsWithTwoFrames = [
            join(hugeJpeg.slice(0, frameOffset), frame, hugeJpeg.slice(frameOffset)),
            join(jpeg.slice(0, scanOffset), hugeFrame, jpeg.slice(scanOffset)),
            join(jpeg.slice(0, scanOffset), frame, jpeg.slice(scanOffset)),
        ];

        jpegsWithTwoFrames.forEach((bytes) => expect(readPictureHeader(bytes)).toBe('refused'));
    });

    it('reads a JPEG that is followed by a second picture', () => {
        expect(readPictureHeader(join(jpeg, createJpeg(12_000, 12_000)))).toMatchObject({height: 2, width: 3});
    });

    it('gives no header for a picture without pixels', () => {
        const picturesWithoutPixels = [createPng(0, 2), createPng(3, 0), createJpeg(3, 0), createWebpLossy(0, 2)];

        picturesWithoutPixels.forEach((bytes) => expect(readPictureHeader(bytes)).not.toBeTypeOf('object'));
    });

    it.each([
        ['heic', createBrands('heic', 'mif1', 'heic')],
        ['heix', createBrands('heix')],
        ['mif1 with heic', createBrands('mif1', 'mif1', 'heic')],
        ['a sequence', createBrands('msf1', 'hevc')],
    ])('knows HEIC with the brand %s', (_, bytes) => {
        expect(readPictureHeader(bytes)).toBe('heic');
    });

    it.each([
        ['GIF87a', toBytes('GIF87a\x03\0\x02\0')],
        ['GIF89a', toBytes('GIF89a\x03\0\x02\0')],
        ['TIFF, little endian', toBytes('II*\0\x08\0\0\0')],
        ['TIFF, big endian', toBytes('MM\0*\0\0\0\x08')],
        ['AVIF', createBrands('avif', 'mif1', 'miaf')],
        ['AVIF with a general brand', createBrands('mif1', 'miaf', 'avif')],
        ['an AVIF sequence', createBrands('avis')],
        ['CR3', createBrands('crx ', 'isom')],
    ])('refuses %s', (_, bytes) => {
        expect(readPictureHeader(bytes)).toBe('refused');
    });

    it.each([
        ['nothing', ''],
        ['a PDF', '%PDF-1.7\n%\u00e2\u00e3'],
        ['an SVG', '<svg xmlns="http://www.w3.org/2000/svg" width="3" height="2"></svg>'],
        ['HTML', '<html><body><script>alert(1)</script></body></html>'],
        ['text', 'IIn this text there is no picture.'],
        ['a sound', 'RIFF1234WAVEfmt 1234567890123456'],
    ])('knows no picture in %s', (_, text) => {
        expect(readPictureHeader(toBytes(text))).toBeUndefined();
    });

    it('knows no picture in a video', () => {
        expect(readPictureHeader(createBrands('isom', 'iso2', 'avc1', 'mp41'))).toBeUndefined();
        expect(readPictureHeader(createBrands('qt  '))).toBeUndefined();
    });
});

describe('isShownPicture', () => {
    it.each([
        ['PNG', createPng(4000, 4000), createPng(4000, 4001)],
        ['JPEG', createJpeg(4000, 4000), createJpeg(4000, 4001)],
        ['VP8 ', createWebpLossy(4000, 4000), createWebpLossy(4000, 4001)],
        ['VP8L', createWebpLossless(4000, 4000), createWebpLossless(4000, 4001)],
        ['VP8X', createWebpExtended(4000, 4000), createWebpExtended(4000, 4001)],
    ])('shows a %s with 16,000,000 pixels and none with one row more', (_, bytes, bytesWithOneRowMore) => {
        expect(isShown(bytes)).toBe(true);
        expect(isShown(bytesWithOneRowMore)).toBe(false);
    });

    it('shows no picture that claims a huge size', () => {
        const hugePictures = [
            createPng(100_000, 100_000),
            createPng(0xffffffff, 0xffffffff),
            createJpeg(65_535, 65_535),
            createWebpExtended(100_000, 100_000),
        ];

        hugePictures.forEach((bytes) => expect(isShown(bytes)).toBe(false));
    });

    it('shows a picture with 5,242,880 bytes and none with one more', () => {
        expect(MAXIMUM_SHOWN_BYTES).toBe(5_242_880);

        const bytes = createPng(3, 2);

        expect(isShown(resize(bytes, MAXIMUM_SHOWN_BYTES))).toBe(true);
        expect(isShown(resize(bytes, MAXIMUM_SHOWN_BYTES + 1))).toBe(false);
    });
});
