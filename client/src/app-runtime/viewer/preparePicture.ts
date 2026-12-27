import type {PictureHeaderI} from './pictureHeader';

interface SizeI {
    height: number;
    width: number;
}

export const MAXIMUM_PICTURE_BYTES = 50 * 1024 * 1024;
export const UNOPENED_MESSAGE = 'This picture could not be opened. Please choose another one.';

const MAXIMUM_PICTURE_PIXELS = 64_000_000;
const PREPARATION_TIME = 60_000;

const MAXIMUM_SIDE = 2048;
const QUALITY = 0.9;
const SMALLER_STEPS = [
    {maximumSide: MAXIMUM_SIDE, quality: 0.8},
    {maximumSide: 1024, quality: 0.8},
];

const PATTERN_COLORS = ['#e02020', '#20a040', '#2040c0', '#f0c010'];
const PATTERN_SIDE = 8;

const READ_TOLERANCE = 16;

const PICTURE_EXTENSION = /\.(jpe?g|png|webp)$/i;

const PRIVACY_MESSAGE =
    "Your browser's privacy settings keep ByteChef from removing the place from photos, so pictures can't be " +
    'uploaded here. Allow this site to read canvas data, or use another browser.';
const TOO_LARGE_MESSAGE = 'This picture is too large. Please choose a smaller one.';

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
    signal?: AbortSignal
): Promise<File> {
    signal?.throwIfAborted();

    if (file.size > MAXIMUM_PICTURE_BYTES || header.width * header.height > MAXIMUM_PICTURE_PIXELS) {
        throw new PictureError(TOO_LARGE_MESSAGE);
    }

    isCanvasReadable ||= readTestPattern();

    if (!isCanvasReadable) {
        throw new PictureError(PRIVACY_MESSAGE);
    }

    const abortController = new AbortController();

    const stop = () => abortController.abort();

    let timeoutId: ReturnType<typeof setTimeout> | undefined;

    const timeout = new Promise<never>((_, reject) => {
        timeoutId = setTimeout(() => {
            stop();

            reject(new PictureError(UNOPENED_MESSAGE, true));
        }, PREPARATION_TIME);
    });

    signal?.addEventListener('abort', stop);

    try {
        return await Promise.race([redrawPicture(file, header, maxFileSizeBytes, abortController.signal), timeout]);
    } catch (error) {
        signal?.throwIfAborted();

        throw error instanceof PictureError ? error : new PictureError(UNOPENED_MESSAGE);
    } finally {
        clearTimeout(timeoutId);

        signal?.removeEventListener('abort', stop);
    }
}

function drawPicture(canvas: HTMLCanvasElement, bitmap: ImageBitmap, {height, width}: SizeI) {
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
        if (data[index] < 255 - READ_TOLERANCE) {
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

            const color = PATTERN_COLORS[Math.floor(y / half) * 2 + Math.floor(x / half)];

            const expectedValue = channel === 3 ? 255 : parseInt(color.slice(1 + channel * 2, 3 + channel * 2), 16);

            return Math.abs(value - expectedValue) <= READ_TOLERANCE;
        });
    } catch {
        return false;
    }
}

async function redrawPicture(file: File, header: PictureHeaderI, maxFileSizeBytes: number, signal: AbortSignal) {
    const bitmap = await createImageBitmap(file, toBitmapOptions(header));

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

        drawPicture(canvas, bitmap, toTargetSize(bitmap, Math.min(longerSide, MAXIMUM_SIDE)));

        const isPng = header.type === 'image/png' || (header.type === 'image/webp' && hasTransparency(canvas));

        if (isPng) {
            return toFile(await writePicture(canvas, 'image/png', signal), file.name, header);
        }

        let blob = await writePicture(canvas, 'image/jpeg', signal, QUALITY);

        for (const {maximumSide, quality} of SMALLER_STEPS) {
            if (blob.size <= maxFileSizeBytes) {
                break;
            }

            drawPicture(canvas, bitmap, toTargetSize(bitmap, Math.min(longerSide, maximumSide)));

            blob = await writePicture(canvas, 'image/jpeg', signal, quality);
        }

        return toFile(blob, file.name, header);
    } finally {
        release();
    }
}

function toBitmapOptions(header: PictureHeaderI): ImageBitmapOptions {
    if (Math.max(header.height, header.width) <= MAXIMUM_SIDE) {
        return {};
    }

    const {width} = toTargetSize(header, MAXIMUM_SIDE);

    const maximumTurnedWidth = Math.floor(Math.sqrt((MAXIMUM_PICTURE_PIXELS * header.height) / header.width));

    return {resizeQuality: 'high', resizeWidth: Math.max(1, Math.min(width, maximumTurnedWidth))};
}

function toFile(blob: Blob, name: string, header: PictureHeaderI) {
    const extension = blob.type === 'image/png' ? '.png' : '.jpg';

    const fileName = blob.type === header.type ? name : `${name.replace(PICTURE_EXTENSION, '')}${extension}`;

    return new File([blob], fileName, {type: blob.type});
}

function toTargetSize({height, width}: SizeI, maximumSide: number): SizeI {
    const scale = Math.min(1, maximumSide / Math.max(height, width));

    return {height: Math.max(1, Math.round(height * scale)), width: Math.max(1, Math.round(width * scale))};
}

async function writePicture(canvas: HTMLCanvasElement, type: string, signal: AbortSignal, quality?: number) {
    const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, type, quality));

    signal.throwIfAborted();

    if (!blob || blob.size === 0 || blob.type !== type) {
        throw new PictureError(UNOPENED_MESSAGE);
    }

    return blob;
}
