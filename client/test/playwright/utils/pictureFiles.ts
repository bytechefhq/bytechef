import {type Locator, type Page} from '@playwright/test';
import {randomBytes} from 'node:crypto';
import {crc32, deflateSync} from 'node:zlib';

export interface JpegI {
    height: number;
    segments: {content: Buffer; marker: number}[];
    width: number;
}

export interface PixelsI {
    colors: number[][];
    height: number;
    width: number;
}

export interface SizeI {
    height: number;
    width: number;
}

export const PLACE_TEXTS = ['Secret camera', 'Secret street 5', 'Secret note'];

const DRAWING_SCAN_MARKER = 0xda;
const EXIF_MARKER = 0xe1;
const COMMENT_MARKER = 0xfe;
const GPS_TAG = 0x8825;
const LATITUDE_VALUES = [45, 48, 53];
const ORIENTATION_TAG = 0x0112;
const PREVIEW_LENGTH = 5000;
const TURNED_RIGHT_ORIENTATION = 6;

const LOSSLESS_CHUNK_START = 12;
const PNG_SIGNATURE = Buffer.from('89504e470d0a1a0a', 'hex');
const WEBP_LOSSLESS = Buffer.from(
    'UklGRjQAAABXRUJQVlA4TCgAAAAvAkAAAC8gEEhxJIMtECBEiPBfI2fw5j9yIQZjQCBAGSsOOCWi/7G8',
    'base64'
);
const WEBP_SIZE = {height: 2, width: 3};

export function createDetailedPng({height, width}: SizeI): Buffer {
    const rows = Array.from({length: height}, () => Buffer.concat([Buffer.alloc(1), randomBytes(width * 3)]));

    return createPng({height, width}, [8, 2, 0, 0, 0], Buffer.concat(rows));
}

export async function createJpeg(page: Page, {height, width}: SizeI): Promise<Buffer> {
    return drawPicture(page, 'image/jpeg', {height, width});
}

export function createMovingWebp(): Buffer {
    const picture = WEBP_LOSSLESS.subarray(LOSSLESS_CHUNK_START);

    const size = Buffer.from([WEBP_SIZE.width - 1, 0, 0, WEBP_SIZE.height - 1, 0, 0]);

    const frame = createWebpChunk('ANMF', [Buffer.alloc(6), size, Buffer.from([100, 0, 0, 0]), picture]);

    const content = Buffer.concat([
        Buffer.from('WEBP'),
        createWebpChunk('VP8X', [Buffer.from([0b0001_0010, 0, 0, 0]), size]),
        createWebpChunk('ANIM', [Buffer.alloc(6)]),
        frame,
        frame,
    ]);

    return Buffer.concat([Buffer.from('RIFF'), toLittleEndian(content.length), content]);
}

export function createPlainPng({height, width}: SizeI): Buffer {
    return createPng({height, width}, [1, 0, 0, 0, 0], Buffer.alloc((Math.ceil(width / 8) + 1) * height));
}

export async function createTransparentPng(page: Page, size: SizeI): Promise<Buffer> {
    return drawPicture(page, 'image/png', size);
}

export function hasPlace({segments}: JpegI): boolean {
    return segments.some(({content, marker}) => {
        const tag = Buffer.from([GPS_TAG >> 8, GPS_TAG & 0xff]);
        const turnedTag = Buffer.from([GPS_TAG & 0xff, GPS_TAG >> 8]);

        return marker === EXIF_MARKER && (content.includes(tag) || content.includes(turnedTag));
    });
}

export function readJpeg(content: Buffer): JpegI {
    const segments: JpegI['segments'] = [];

    let height = 0;
    let offset = 2;
    let width = 0;

    while (offset + 4 <= content.length) {
        const marker = content[offset + 1];
        const segmentEnd = offset + 2 + content.readUInt16BE(offset + 2);

        const segment = content.subarray(offset + 4, segmentEnd);

        if (marker >= 0xc0 && marker <= 0xc2) {
            height = segment.readUInt16BE(1);
            width = segment.readUInt16BE(3);
        }

        segments.push({content: segment, marker});

        if (marker === DRAWING_SCAN_MARKER) {
            break;
        }

        offset = segmentEnd;
    }

    return {height, segments, width};
}

export async function readDrawing(drawing: Locator, points: [x: number, y: number][]): Promise<PixelsI> {
    return drawing.evaluate((element, places) => {
        const canvas = element as HTMLCanvasElement;

        const context = canvas.getContext('2d')!;

        return {
            colors: places.map(([x, y]) => [
                ...context.getImageData(Math.floor(x * (canvas.width - 1)), Math.floor(y * (canvas.height - 1)), 1, 1)
                    .data,
            ]),
            height: canvas.height,
            width: canvas.width,
        };
    }, points);
}

export async function readPixels(page: Page, content: Buffer, points: [x: number, y: number][]): Promise<PixelsI> {
    const emptyPage = await page.context().newPage();

    try {
        return await emptyPage.evaluate(
            async ({base64, places}) => {
                const bytes = Uint8Array.from(atob(base64), (character) => character.charCodeAt(0));

                const bitmap = await createImageBitmap(new Blob([bytes]), {imageOrientation: 'none'});

                const canvas = document.createElement('canvas');

                canvas.height = bitmap.height;
                canvas.width = bitmap.width;

                const drawing = canvas.getContext('2d')!;

                drawing.drawImage(bitmap, 0, 0);

                return {
                    colors: places.map(([x, y]) => [
                        ...drawing.getImageData(
                            Math.floor(x * (canvas.width - 1)),
                            Math.floor(y * (canvas.height - 1)),
                            1,
                            1
                        ).data,
                    ]),
                    height: canvas.height,
                    width: canvas.width,
                };
            },
            {base64: content.toString('base64'), places: points}
        );
    } finally {
        await emptyPage.close();
    }
}

export function withPlace(jpeg: Buffer): Buffer {
    return Buffer.concat([
        jpeg.subarray(0, 2),
        createJpegSegment(EXIF_MARKER, createExifWithPlace()),
        createJpegSegment(
            EXIF_MARKER,
            Buffer.from(`http://ns.adobe.com/xap/1.0/\0<x:xmpmeta><place>${PLACE_TEXTS[1]}</place></x:xmpmeta>`)
        ),
        createJpegSegment(COMMENT_MARKER, Buffer.from(PLACE_TEXTS[2])),
        jpeg.subarray(2),
    ]);
}

function createExifEntry(tag: number, type: number, count: number, value: Buffer) {
    const entry = Buffer.alloc(12);

    entry.writeUInt16BE(tag, 0);
    entry.writeUInt16BE(type, 2);
    entry.writeUInt32BE(count, 4);

    value.copy(entry, 8);

    return entry;
}

function createExifWithPlace() {
    const camera = Buffer.from(`${PLACE_TEXTS[0]}\0`);

    const directoryStart = 8;
    const cameraStart = directoryStart + 2 + 3 * 12 + 4;

    const placeStart = cameraStart + camera.length;
    const latitudeStart = placeStart + 2 + 2 * 12 + 4;

    return Buffer.concat([
        Buffer.from('Exif\0\0MM\0*'),
        toBigEndian(directoryStart),
        Buffer.from([0, 3]),
        createExifEntry(0x0110, 2, camera.length, toBigEndian(cameraStart)),
        createExifEntry(ORIENTATION_TAG, 3, 1, Buffer.from([0, TURNED_RIGHT_ORIENTATION, 0, 0])),
        createExifEntry(GPS_TAG, 4, 1, toBigEndian(placeStart)),
        toBigEndian(0),
        camera,
        Buffer.from([0, 2]),
        createExifEntry(1, 2, 2, Buffer.from('N\0\0\0')),
        createExifEntry(2, 5, 3, toBigEndian(latitudeStart)),
        toBigEndian(0),
        ...LATITUDE_VALUES.flatMap((value) => [toBigEndian(value), toBigEndian(1)]),
        Buffer.alloc(PREVIEW_LENGTH),
    ]);
}

function createJpegSegment(marker: number, content: Buffer) {
    const start = Buffer.from([0xff, marker, 0, 0]);

    start.writeUInt16BE(content.length + 2, 2);

    return Buffer.concat([start, content]);
}

function createPng({height, width}: SizeI, format: number[], rows: Buffer) {
    return Buffer.concat([
        PNG_SIGNATURE,
        createPngChunk('IHDR', Buffer.concat([toBigEndian(width), toBigEndian(height), Buffer.from(format)])),
        createPngChunk('IDAT', deflateSync(rows)),
        createPngChunk('IEND', Buffer.alloc(0)),
    ]);
}

function createPngChunk(name: string, content: Buffer) {
    const checkedContent = Buffer.concat([Buffer.from(name), content]);

    return Buffer.concat([toBigEndian(content.length), checkedContent, toBigEndian(crc32(checkedContent))]);
}

function createWebpChunk(name: string, parts: Buffer[]) {
    const content = Buffer.concat(parts);

    return Buffer.concat([
        Buffer.from(name),
        toLittleEndian(content.length),
        content,
        Buffer.alloc(content.length % 2),
    ]);
}

async function drawPicture(page: Page, type: 'image/jpeg' | 'image/png', size: SizeI): Promise<Buffer> {
    const base64 = await page.evaluate(
        ({height, type: pictureType, width}) => {
            const canvas = document.createElement('canvas');

            canvas.height = height;
            canvas.width = width;

            const drawing = canvas.getContext('2d')!;

            drawing.fillStyle = 'rgb(255 0 0)';
            drawing.fillRect(0, 0, width / 2, height);

            if (pictureType === 'image/jpeg') {
                drawing.fillStyle = 'rgb(0 0 255)';
                drawing.fillRect(width / 2, 0, width / 2, height);
            }

            const dataUrl = canvas.toDataURL(pictureType, 0.9);

            return dataUrl.slice(dataUrl.indexOf(',') + 1);
        },
        {...size, type}
    );

    return Buffer.from(base64, 'base64');
}

function toBigEndian(value: number) {
    const bytes = Buffer.alloc(4);

    bytes.writeUInt32BE(value);

    return bytes;
}

function toLittleEndian(value: number) {
    const bytes = Buffer.alloc(4);

    bytes.writeUInt32LE(value);

    return bytes;
}
