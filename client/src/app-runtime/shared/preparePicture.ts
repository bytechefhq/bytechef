import {type PictureSizeI, toBitmapOptions, toTargetSize} from './pictureSize';

import type {PictureHeaderI} from './pictureHeader';

export interface PictureStepI {
    maximumSide: number;
    quality: number;
}

export type PictureStepsType = [PictureStepI, ...PictureStepI[]];

export const MAXIMUM_PICTURE_BYTES = 50 * 1024 * 1024;
export const TOO_LARGE_MESSAGE = 'This picture is too large. Please choose a smaller one.';
export const UNOPENED_MESSAGE = 'This picture could not be opened. Please choose another one.';

const DECODING_ERROR_NAMES = ['EncodingError', 'InvalidStateError'];
const MAXIMUM_PICTURE_PIXELS = 64_000_000;

const DEFAULT_STEPS: PictureStepsType = [
    {maximumSide: 2048, quality: 0.9},
    {maximumSide: 2048, quality: 0.8},
    {maximumSide: 1024, quality: 0.8},
];

const PATTERN_COLORS = ['#e02020', '#20a040', '#2040c0', '#f0c010'];
const PATTERN_SIDE = 8;

const READ_TOLERANCE = 16;

const PICTURE_EXTENSION = /\.(jpe?g|png|webp)$/i;

const PRIVACY_MESSAGE =
    "Your browser's privacy settings keep the place from being removed from photos, so pictures can't be uploaded " +
    'here. Allow this site to read canvas data, or use another browser.';

let isCanvasReadable = false;

export class PictureError extends Error {
    constructor(
        message: string,
        readonly canRetry = false
    ) {
        super(message);
    }
}

export async function preparePicture(
    file: File,
    header: PictureHeaderI,
    maxFileSizeBytes: number,
    signal: AbortSignal,
    steps?: PictureStepsType
): Promise<File> {
    signal.throwIfAborted();

    if (file.size > MAXIMUM_PICTURE_BYTES || header.width * header.height > MAXIMUM_PICTURE_PIXELS) {
        throw new PictureError(TOO_LARGE_MESSAGE);
    }

    isCanvasReadable ||= readTestPattern();

    if (!isCanvasReadable) {
        throw new PictureError(PRIVACY_MESSAGE);
    }

    try {
        return await redrawPicture(file, header, maxFileSizeBytes, signal, steps);
    } catch (error) {
        signal.throwIfAborted();

        throw error instanceof PictureError ? error : toPictureError(error);
    }
}

function drawPicture(canvas: HTMLCanvasElement, bitmap: ImageBitmap, {height, width}: PictureSizeI) {
    canvas.height = height;
    canvas.width = width;

    const context = getContext(canvas);

    context.imageSmoothingQuality = 'high';

    context.drawImage(bitmap, 0, 0, width, height);
}

function getContext(canvas: HTMLCanvasElement) {
    const context = canvas.getContext('2d');

    if (!context) {
        throw new Error('The canvas has no context.');
    }

    return context;
}

function hasTransparency(canvas: HTMLCanvasElement) {
    const {data} = getContext(canvas).getImageData(0, 0, canvas.width, canvas.height);

    for (let index = 3; index < data.length; index += 4) {
        if (data[index]! < 255 - READ_TOLERANCE) {
            return true;
        }
    }

    return false;
}

function readTestPattern() {
    const half = PATTERN_SIDE / 2;

    try {
        const canvas = document.createElement('canvas');

        canvas.height = PATTERN_SIDE;
        canvas.width = PATTERN_SIDE;

        const context = getContext(canvas);

        PATTERN_COLORS.forEach((color, index) => {
            context.fillStyle = color;

            context.fillRect((index % 2) * half, Math.floor(index / 2) * half, half, half);
        });

        const {data} = context.getImageData(0, 0, PATTERN_SIDE, PATTERN_SIDE);

        return data.every((value, index) => {
            const channel = index % 4;
            const x = Math.floor(index / 4) % PATTERN_SIDE;
            const y = Math.floor(index / 4 / PATTERN_SIDE);

            const color = PATTERN_COLORS[Math.floor(y / half) * 2 + Math.floor(x / half)]!;

            const expectedValue = channel === 3 ? 255 : parseInt(color.slice(1 + channel * 2, 3 + channel * 2), 16);

            return Math.abs(value - expectedValue) <= READ_TOLERANCE;
        });
    } catch {
        return false;
    }
}

async function redrawPicture(
    file: File,
    header: PictureHeaderI,
    maxFileSizeBytes: number,
    signal: AbortSignal,
    steps?: PictureStepsType
) {
    const [firstStep, ...smallerSteps] = steps ?? DEFAULT_STEPS;

    const bitmap = await createImageBitmap(
        file,
        toBitmapOptions(header, firstStep.maximumSide, MAXIMUM_PICTURE_PIXELS)
    );

    const canvas = document.createElement('canvas');
    const longerSide = Math.max(header.height, header.width);

    const release = () => {
        bitmap.close();

        canvas.height = 0;
        canvas.width = 0;
    };

    signal.addEventListener('abort', release);

    try {
        signal.throwIfAborted();

        drawPicture(canvas, bitmap, toTargetSize(bitmap, Math.min(longerSide, firstStep.maximumSide)));

        const isPng = header.type === 'image/png' || (header.type === 'image/webp' && hasTransparency(canvas));

        const nextSteps = isPng && !steps ? [] : smallerSteps;
        const type = isPng ? 'image/png' : 'image/jpeg';

        let blob = await writePicture(canvas, type, signal, isPng ? undefined : firstStep.quality);

        for (const {maximumSide, quality} of nextSteps) {
            if (blob.size <= maxFileSizeBytes) {
                break;
            }

            drawPicture(canvas, bitmap, toTargetSize(bitmap, Math.min(longerSide, maximumSide)));

            blob = await writePicture(canvas, type, signal, isPng ? undefined : quality);
        }

        return toFile(blob, file.name, header);
    } finally {
        release();
    }
}

function toFile(blob: Blob, name: string, header: PictureHeaderI) {
    const extension = blob.type === 'image/png' ? '.png' : '.jpg';

    const fileName = blob.type === header.type ? name : `${name.replace(PICTURE_EXTENSION, '')}${extension}`;

    return new File([blob], fileName, {type: blob.type});
}

function toPictureError(error: unknown) {
    const name = error instanceof DOMException || error instanceof Error ? error.name : 'unknown';

    console.warn(`A picture could not be prepared: ${name}`);

    return new PictureError(UNOPENED_MESSAGE, !DECODING_ERROR_NAMES.includes(name));
}

async function writePicture(canvas: HTMLCanvasElement, type: string, signal: AbortSignal, quality?: number) {
    const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, type, quality));

    signal.throwIfAborted();

    if (!blob || blob.size === 0 || blob.type !== type) {
        throw new PictureError(UNOPENED_MESSAGE);
    }

    return blob;
}
