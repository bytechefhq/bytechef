import {type Mock, afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {type PictureHeaderI, readPictureHeader} from '../pictureHeader';
import {createWebpExtended, toBytes} from './pictureTestFiles';

import type {PictureStepsType} from '../preparePicture';

const MAXIMUM_FILE_BYTES = 10 * 1024 * 1024;
const MEGABYTE = 1024 * 1024;

const PRIVACY_MESSAGE =
    "Your browser's privacy settings keep the place from being removed from photos, so pictures can't be uploaded " +
    'here. Allow this site to read canvas data, or use another browser.';
const TOO_LARGE_MESSAGE = 'This picture is too large. Please choose a smaller one.';
const UNOPENED_MESSAGE = 'This picture could not be opened. Please choose another one.';

interface BitmapI {
    close: Mock<() => void>;
    height: number;
    width: number;
}

interface DrawingI {
    bitmap: BitmapI;
    height: number;
    width: number;
}

interface OutputI {
    height: number;
    quality?: number;
    type: string;
    width: number;
}

describe('preparePicture', () => {
    let bitmaps: BitmapI[];
    let createBitmap: Mock<(file: File, options: ImageBitmapOptions) => Promise<BitmapI>>;
    let drawings: DrawingI[];
    let getOutput: (output: OutputI) => Blob | null;
    let isPatternChanged: boolean;
    let outputs: OutputI[];
    let patternReadCount: number;
    let pictureAlpha: number;
    let pictureSize: {height: number; width: number};
    let preparePicture: (
        file: File,
        header: PictureHeaderI,
        limit: number,
        signal?: AbortSignal,
        steps?: PictureStepsType
    ) => Promise<File>;

    const createBitmapOf = (width: number, height: number): BitmapI => {
        const bitmap = {close: vi.fn<() => void>(), height, width};

        bitmaps.push(bitmap);

        return bitmap;
    };

    const createContext = (canvas: HTMLCanvasElement) => {
        const fills: {color: string; x: number; y: number}[] = [];

        const context = {
            drawImage: (bitmap: BitmapI, _x: number, _y: number, width: number, height: number) => {
                expect(bitmap.close).not.toHaveBeenCalled();
                expect([canvas.width, canvas.height]).toEqual([width, height]);

                drawings.push({bitmap, height, width});
            },
            fillRect: (x: number, y: number) => fills.push({color: context.fillStyle, x, y}),
            fillStyle: '',
            getImageData: (_x: number, _y: number, width: number, height: number) => {
                const data = new Uint8ClampedArray(width * height * 4).fill(255);

                if (fills.length === 0) {
                    data[data.length - 1] = pictureAlpha;

                    return {data};
                }

                patternReadCount++;

                if (!isPatternChanged) {
                    for (let index = 0; index < width * height; index++) {
                        const x = index % width;
                        const y = Math.floor(index / width);

                        const fill = fills.filter((candidate) => candidate.x <= x && candidate.y <= y).at(-1);

                        const color = Number.parseInt(fill!.color.slice(1), 16);

                        data.set([(color >> 16) ^ 1, (color >> 8) & 0xff, color & 0xff, 255], index * 4);
                    }
                }

                return {data};
            },
            imageSmoothingQuality: 'low',
        };

        return context;
    };

    const createFile = (name = 'IMG_1.JPG', size = 10) => {
        const file = new File(['x'.repeat(10)], name, {type: 'text/plain'});

        Object.defineProperty(file, 'size', {value: size});

        return file;
    };

    const createHeader = (
        width: number,
        height: number,
        type: PictureHeaderI['type'] = 'image/jpeg',
        orientation = 1
    ): PictureHeaderI => {
        pictureSize = {height, width};

        return {height, orientation, type, width};
    };

    const getWrittenCanvas = () => vi.mocked(HTMLCanvasElement.prototype.toBlob).mock.contexts[0];

    const createOutput = (size: number, type: string, content = 'redrawn') => {
        const blob = new Blob([content], {type});

        Object.defineProperty(blob, 'size', {value: size});

        return blob;
    };

    beforeEach(async () => {
        bitmaps = [];
        createBitmap = vi.fn(async (_file, {resizeWidth}) =>
            resizeWidth
                ? createBitmapOf(resizeWidth, Math.round((pictureSize.height * resizeWidth) / pictureSize.width))
                : createBitmapOf(pictureSize.width, pictureSize.height)
        );
        drawings = [];
        getOutput = ({type}) => createOutput(100, type);
        isPatternChanged = false;
        outputs = [];
        patternReadCount = 0;
        pictureAlpha = 255;

        vi.stubGlobal('createImageBitmap', createBitmap);

        vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockImplementation(function (this: HTMLCanvasElement) {
            return createContext(this) as unknown as RenderingContext;
        });

        vi.spyOn(HTMLCanvasElement.prototype, 'toBlob').mockImplementation(function (
            this: HTMLCanvasElement,
            callback,
            type,
            quality
        ) {
            const output = {height: this.height, quality, type: type!, width: this.width};

            outputs.push(output);

            callback(getOutput(output));
        });

        vi.resetModules();

        const preparation = await import('../preparePicture');

        preparePicture = (file, header, limit, signal = new AbortController().signal, steps) =>
            preparation.preparePicture(file, header, limit, signal, steps);
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
    });

    it.each([
        ['landscape', createHeader(4032, 3024), 2048, 1536],
        ['turned by 90 degrees', createHeader(3024, 4032, 'image/jpeg', 6), 1536, 2048],
        ['exactly at the limit', createHeader(2048, 10), 2048, 10],
        ['small', createHeader(300, 200), 300, 200],
        ['very narrow', createHeader(1, 60_000), 1, 2048],
        ['wide', createHeader(15_000, 1000), 2048, 137],
    ])('decodes and draws a picture that is %s with the upright target width', async (_, header, width, height) => {
        const file = createFile();

        pictureSize = {height: header.height, width: header.width};

        await preparePicture(file, header, MAXIMUM_FILE_BYTES);

        expect(createBitmap).toHaveBeenCalledExactlyOnceWith(
            file,
            width < header.width || height < header.height ? {resizeQuality: 'high', resizeWidth: width} : {}
        );
        expect(drawings).toEqual([{bitmap: bitmaps[0], height, width}]);
        expect(outputs).toEqual([{height, quality: 0.9, type: 'image/jpeg', width}]);
    });

    it.each([
        ['a wide', createHeader(4000, 3000, 'image/png'), {height: 4000, width: 3000}, 1536, 2048],
        ['a narrow', createHeader(3000, 4000, 'image/png'), {height: 3000, width: 4000}, 1536, 1152],
        ['a small', createHeader(300, 200, 'image/png'), {height: 300, width: 200}, 200, 300],
    ])(
        'keeps the proportions of %s PNG that only the browser turns and never enlarges it',
        async (_, header, turnedSize, width, height) => {
            pictureSize = turnedSize;

            await preparePicture(createFile('scan.png'), header, MAXIMUM_FILE_BYTES);

            expect(outputs).toEqual([{height, quality: undefined, type: 'image/png', width}]);
        }
    );

    it.each([
        [64_000, 1000],
        [32_000, 2000],
        [8_000_000, 8],
        [64_000_000, 1],
    ])('opens at most 64 million pixels when only the browser turns a PNG of %i x %i', async (width, height) => {
        const header = createHeader(width, height, 'image/png');

        pictureSize = {height: width, width: height};

        await preparePicture(createFile('scan.png'), header, MAXIMUM_FILE_BYTES);

        expect(bitmaps[0].width).toBeGreaterThanOrEqual(1);
        expect(bitmaps[0].width * bitmaps[0].height).toBeLessThanOrEqual(64_000_000);
        expect(Math.max(outputs[0].height, outputs[0].width)).toBeLessThanOrEqual(2048);
    });

    it('draws the picture down when the browser ignores the options', async () => {
        createBitmap.mockImplementation(async () => createBitmapOf(4032, 3024));

        await preparePicture(createFile(), createHeader(4032, 3024), MAXIMUM_FILE_BYTES);

        expect(drawings).toEqual([{bitmap: bitmaps[0], height: 1536, width: 2048}]);
        expect(outputs).toEqual([{height: 1536, quality: 0.9, type: 'image/jpeg', width: 2048}]);
    });

    it.each([
        ['IMG_1.JPG', 'image/jpeg', 'image/jpeg', 'IMG_1.JPG'],
        ['scan.png', 'image/png', 'image/png', 'scan.png'],
        ['photo.webp', 'image/webp', 'image/jpeg', 'photo.jpg'],
        ['photo.of.May.WEBP', 'image/webp', 'image/jpeg', 'photo.of.May.jpg'],
        ['photo.png', 'image/webp', 'image/jpeg', 'photo.jpg'],
        ['photo v1.2', 'image/webp', 'image/jpeg', 'photo v1.2.jpg'],
    ] as const)('gives %s of type %s back as %s with the name %s', async (name, type, preparedType, preparedName) => {
        const file = await preparePicture(createFile(name), createHeader(30, 20, type), MAXIMUM_FILE_BYTES);

        expect(file).toBeInstanceOf(File);
        expect(file.name).toBe(preparedName);
        expect(file.type).toBe(preparedType);
        expect(await file.text()).toBe('redrawn');
    });

    it('gives a WebP with transparency back as PNG', async () => {
        pictureAlpha = 200;

        const file = await preparePicture(
            createFile('logo.webp'),
            createHeader(30, 20, 'image/webp'),
            MAXIMUM_FILE_BYTES
        );

        expect(file.name).toBe('logo.png');
        expect(file.type).toBe('image/png');
    });

    it('takes a WebP as opaque when the browser adds noise to what it reads', async () => {
        pictureAlpha = 240;

        const file = await preparePicture(
            createFile('photo.webp'),
            createHeader(30, 20, 'image/webp'),
            MAXIMUM_FILE_BYTES
        );

        expect(file.name).toBe('photo.jpg');
        expect(file.type).toBe('image/jpeg');
    });

    it('makes a still picture of an animated WebP', async () => {
        const animatedWebp = createWebpExtended(30, 20);

        animatedWebp[20] = 0x02;

        const header = readPictureHeader(animatedWebp) as PictureHeaderI;

        pictureSize = {height: 20, width: 30};

        const file = await preparePicture(new File([animatedWebp], 'party.webp'), header, MAXIMUM_FILE_BYTES);

        expect(drawings).toEqual([{bitmap: bitmaps[0], height: 20, width: 30}]);
        expect(outputs).toHaveLength(1);
        expect(file.name).toBe('party.jpg');
        expect(file.type).toBe('image/jpeg');
    });

    it.each([
        [3 * MEGABYTE, [[2048, 0.9]]],
        [
            2 * MEGABYTE,
            [
                [2048, 0.9],
                [2048, 0.8],
            ],
        ],
        [
            MEGABYTE,
            [
                [2048, 0.9],
                [2048, 0.8],
                [1024, 0.8],
            ],
        ],
    ])('draws a JPEG again until it fits into %i bytes', async (maxFileSizeBytes, steps) => {
        getOutput = ({quality, type, width}) => {
            if (width === 1024) {
                return createOutput(MEGABYTE, type, '1024 0.8');
            }

            return createOutput(quality === 0.9 ? 3 * MEGABYTE : 2 * MEGABYTE, type, `${width} ${quality}`);
        };

        const file = await preparePicture(createFile(), createHeader(4032, 3024), maxFileSizeBytes);

        expect(outputs.map(({quality, width}) => [width, quality])).toEqual(steps);
        expect(await file.text()).toBe(steps.at(-1)!.join(' '));
        expect(file.type).toBe('image/jpeg');
        expect(createBitmap).toHaveBeenCalledOnce();
    });

    it('gives the smallest drawing back when a JPEG never fits', async () => {
        getOutput = ({type, width}) => createOutput(width * MEGABYTE, type);

        await expect(preparePicture(createFile(), createHeader(4032, 3024), MEGABYTE)).resolves.toBeInstanceOf(File);

        expect(outputs).toHaveLength(3);
        expect(outputs[2]).toMatchObject({height: 768, width: 1024});
    });

    it('draws a PNG above the limit only once', async () => {
        getOutput = ({type}) => createOutput(20 * MEGABYTE, type);

        await preparePicture(createFile('scan.png'), createHeader(4032, 3024, 'image/png'), MEGABYTE);

        expect(outputs).toHaveLength(1);
    });

    describe('with steps', () => {
        const steps: PictureStepsType = [
            {maximumSide: 512, quality: 0.9},
            {maximumSide: 256, quality: 0.6},
        ];

        it('decodes a picture only as large as the first step needs it', async () => {
            await preparePicture(createFile(), createHeader(4032, 3024), MEGABYTE, undefined, steps);

            expect(createBitmap).toHaveBeenCalledExactlyOnceWith(expect.any(File), {
                resizeQuality: 'high',
                resizeWidth: 512,
            });
            expect(outputs).toEqual([{height: 384, quality: 0.9, type: 'image/jpeg', width: 512}]);
        });

        it('never enlarges a picture', async () => {
            await preparePicture(createFile(), createHeader(300, 200), MEGABYTE, undefined, steps);

            expect(createBitmap).toHaveBeenCalledExactlyOnceWith(expect.any(File), {});
            expect(outputs).toEqual([{height: 200, quality: 0.9, type: 'image/jpeg', width: 300}]);
        });

        it('draws a JPEG again with the side and the quality of each step', async () => {
            getOutput = ({type}) => createOutput(2 * MEGABYTE, type);

            await preparePicture(createFile(), createHeader(4032, 3024), MEGABYTE, undefined, steps);

            expect(outputs.map(({quality, width}) => [width, quality])).toEqual([
                [512, 0.9],
                [256, 0.6],
            ]);
        });

        it.each(['image/png', 'image/webp'] as const)(
            'draws a transparent %s above the limit again as PNG with each smaller side',
            async (type) => {
                pictureAlpha = 0;

                getOutput = ({type: outputType, width}) => createOutput(width * 4096, outputType);

                const file = await preparePicture(
                    createFile('logo.png'),
                    createHeader(4000, 3000, type),
                    MEGABYTE,
                    undefined,
                    steps
                );

                expect(outputs).toEqual([
                    {height: 384, quality: undefined, type: 'image/png', width: 512},
                    {height: 192, quality: undefined, type: 'image/png', width: 256},
                ]);
                expect(file).toMatchObject({name: 'logo.png', type: 'image/png'});
            }
        );

        it('draws a PNG that fits only once', async () => {
            await preparePicture(
                createFile('logo.png'),
                createHeader(4000, 3000, 'image/png'),
                MEGABYTE,
                undefined,
                steps
            );

            expect(outputs).toHaveLength(1);
        });
    });

    it('opens 50 MB and 64 million pixels and nothing larger', async () => {
        await preparePicture(createFile('a.jpg', 50 * MEGABYTE), createHeader(8000, 8000), MAXIMUM_FILE_BYTES);

        expect(createBitmap).toHaveBeenCalledOnce();

        await expect(
            preparePicture(createFile('a.jpg', 50 * MEGABYTE + 1), createHeader(3, 2), MAXIMUM_FILE_BYTES)
        ).rejects.toMatchObject({canRetry: false, message: TOO_LARGE_MESSAGE});
        await expect(preparePicture(createFile(), createHeader(8000, 8001), MAXIMUM_FILE_BYTES)).rejects.toMatchObject({
            canRetry: false,
            message: TOO_LARGE_MESSAGE,
        });

        expect(createBitmap).toHaveBeenCalledOnce();
    });

    it('draws the test pattern only once after a good result', async () => {
        expect(patternReadCount).toBe(0);

        await preparePicture(createFile(), createHeader(3, 2), MAXIMUM_FILE_BYTES);
        await preparePicture(createFile(), createHeader(3, 2), MAXIMUM_FILE_BYTES);

        expect(patternReadCount).toBe(1);
    });

    it('refuses pictures, but no PDF, until the browser gives the test pattern back unchanged', async () => {
        isPatternChanged = true;

        for (let round = 0; round < 2; round++) {
            await expect(preparePicture(createFile(), createHeader(3, 2), MAXIMUM_FILE_BYTES)).rejects.toMatchObject({
                canRetry: false,
                message: PRIVACY_MESSAGE,
            });
        }

        expect(createBitmap).not.toHaveBeenCalled();
        expect(patternReadCount).toBe(2);
        expect(readPictureHeader(toBytes('%PDF-1.7'))).toBeUndefined();

        isPatternChanged = false;

        await expect(preparePicture(createFile(), createHeader(3, 2), MAXIMUM_FILE_BYTES)).resolves.toBeInstanceOf(
            File
        );
    });

    it('refuses pictures when the browser forbids to read a canvas', async () => {
        vi.mocked(HTMLCanvasElement.prototype.getContext).mockImplementation(() => {
            throw new DOMException('Not allowed', 'SecurityError');
        });

        await expect(preparePicture(createFile(), createHeader(3, 2), MAXIMUM_FILE_BYTES)).rejects.toMatchObject({
            message: PRIVACY_MESSAGE,
        });
    });

    it('refuses a picture that the browser cannot decode', async () => {
        createBitmap.mockRejectedValue(new DOMException('Broken', 'InvalidStateError'));

        await expect(preparePicture(createFile(), createHeader(3, 2), MAXIMUM_FILE_BYTES)).rejects.toMatchObject({
            canRetry: false,
            message: UNOPENED_MESSAGE,
        });
    });

    it.each([
        ['InvalidStateError', false],
        ['EncodingError', false],
        ['UnknownError', true],
    ])('names only the error %s in the console, Try again: %s', async (name, canRetry) => {
        const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined);

        createBitmap.mockRejectedValue(new DOMException('IMG_1.JPG is broken', name));

        await expect(preparePicture(createFile(), createHeader(3, 2), MAXIMUM_FILE_BYTES)).rejects.toMatchObject({
            canRetry,
            message: UNOPENED_MESSAGE,
        });

        expect(warn).toHaveBeenCalledExactlyOnceWith(`A picture could not be prepared: ${name}`);
    });

    it('can try again when the browser refuses to draw, and warns of no refusal of its own', async () => {
        const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined);

        await expect(preparePicture(createFile(), createHeader(8000, 8001), MAXIMUM_FILE_BYTES)).rejects.toThrow();

        expect(warn).not.toHaveBeenCalled();

        vi.mocked(HTMLCanvasElement.prototype.toBlob).mockImplementation(() => {
            throw new RangeError('Out of memory');
        });

        await expect(preparePicture(createFile(), createHeader(3, 2), MAXIMUM_FILE_BYTES)).rejects.toMatchObject({
            canRetry: true,
        });

        expect(warn).toHaveBeenCalledExactlyOnceWith('A picture could not be prepared: RangeError');
    });

    it.each([
        ['nothing', () => null],
        ['another type', () => createOutput(100, 'image/png')],
        ['an empty file', ({type}: OutputI) => createOutput(0, type)],
    ])('refuses a picture when the canvas gives %s and closes the bitmap', async (_, output) => {
        getOutput = output;

        await expect(preparePicture(createFile(), createHeader(3, 2), MAXIMUM_FILE_BYTES)).rejects.toMatchObject({
            canRetry: false,
            message: UNOPENED_MESSAGE,
        });

        expect(bitmaps).toHaveLength(1);
        expect(bitmaps[0].close).toHaveBeenCalled();
    });

    it('closes the bitmap of a prepared picture', async () => {
        await preparePicture(createFile(), createHeader(3, 2), MAXIMUM_FILE_BYTES);

        expect(bitmaps[0].close).toHaveBeenCalled();
    });

    describe('with a signal', () => {
        const reason = new Error('Canceled');

        let abortController: AbortController;
        let onSettled: Mock<(result: unknown) => void>;

        const start = () => {
            void preparePicture(createFile(), createHeader(3, 2), MEGABYTE, abortController.signal).then(
                onSettled,
                onSettled
            );
        };

        beforeEach(() => {
            vi.useFakeTimers();

            abortController = new AbortController();
            onSettled = vi.fn();
        });

        it('opens nothing when it was aborted before', async () => {
            abortController.abort(reason);

            start();

            await vi.advanceTimersByTimeAsync(0);

            expect(onSettled).toHaveBeenCalledExactlyOnceWith(reason);
            expect(createBitmap).not.toHaveBeenCalled();
            expect(vi.getTimerCount()).toBe(0);
        });

        it.each([
            ['opens the picture', () => createBitmapOf(3, 2)],
            ['cannot open the picture', () => Promise.reject(new Error('Broken'))],
        ])('waits when it is aborted while decoding until the decoder %s', async (_, getAnswer) => {
            let finishDecoding: (bitmap: BitmapI | Promise<BitmapI>) => void = () => undefined;

            createBitmap.mockReturnValue(new Promise((resolve) => (finishDecoding = resolve)));

            start();

            await vi.advanceTimersByTimeAsync(1000);

            abortController.abort(reason);

            await vi.advanceTimersByTimeAsync(1000);

            expect(onSettled).not.toHaveBeenCalled();

            finishDecoding(getAnswer());

            await vi.advanceTimersByTimeAsync(0);

            expect(onSettled).toHaveBeenCalledExactlyOnceWith(reason);
            expect(drawings).toEqual([]);
            expect(vi.getTimerCount()).toBe(0);

            bitmaps.forEach(({close}) => expect(close).toHaveBeenCalled());
        });

        it('closes the bitmap and empties the canvas at once when it is aborted after decoding', async () => {
            let finishWriting: BlobCallback = () => undefined;

            vi.mocked(HTMLCanvasElement.prototype.toBlob).mockImplementation((callback) => {
                finishWriting = callback;
            });

            start();

            await vi.advanceTimersByTimeAsync(0);

            abortController.abort(reason);

            expect(bitmaps[0].close).toHaveBeenCalled();
            expect(getWrittenCanvas()).toMatchObject({height: 0, width: 0});

            finishWriting(createOutput(3 * MEGABYTE, 'image/jpeg'));

            await vi.advanceTimersByTimeAsync(0);

            expect(onSettled).toHaveBeenCalledExactlyOnceWith(reason);
            expect(HTMLCanvasElement.prototype.toBlob).toHaveBeenCalledOnce();
        });

        it('gives the picture back when it is never aborted', async () => {
            start();

            await vi.advanceTimersByTimeAsync(0);

            expect(onSettled).toHaveBeenCalledExactlyOnceWith(expect.any(File));
        });
    });
});
