import {PictureError, preparePicture} from '@/app-runtime/shared/preparePicture';
import {createBrands, createExif, createJpeg, createPng, toBytes} from '@/app-runtime/shared/tests/pictureTestFiles';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {prepareAppIcon} from '../appIcon';

vi.mock('@/app-runtime/shared/preparePicture', async (importOriginal) => {
    const original = await importOriginal<typeof import('@/app-runtime/shared/preparePicture')>();

    return {...original, preparePicture: vi.fn(original.preparePicture)};
});

const FORMAT_MESSAGE = 'The icon must be a PNG, JPEG or WebP image.';
const ICON_BYTES = 256 * 1024;
const PRIVACY_MESSAGE =
    "Your browser's privacy settings keep ByteChef from removing the place from photos, so pictures can't be " +
    'uploaded here. Allow this site to read canvas data, or use another browser.';

const createFile = (content: Uint8Array<ArrayBuffer>, name = 'logo.png', type = 'image/png') =>
    new File([content], name, {type});

const createLargeFile = (size: number) => createFile(new Uint8Array(size), 'icon.png');

describe('prepareAppIcon', () => {
    let abortController: AbortController;

    beforeEach(() => {
        abortController = new AbortController();

        vi.mocked(preparePicture).mockClear();
    });

    afterEach(() => {
        vi.useRealTimers();
    });

    it('redraws a turned photo with at most 512 pixels, then 256', async () => {
        const redrawnFile = createLargeFile(ICON_BYTES);

        vi.mocked(preparePicture).mockResolvedValueOnce(redrawnFile);

        const file = createFile(createJpeg(4032, 3024, createExif(6)), 'photo.jpg', 'image/jpeg');

        await expect(prepareAppIcon(file, abortController.signal)).resolves.toBe(redrawnFile);

        expect(preparePicture).toHaveBeenCalledExactlyOnceWith(
            file,
            {height: 4032, orientation: 6, type: 'image/jpeg', width: 3024},
            ICON_BYTES,
            expect.any(AbortSignal),
            [
                {maximumSide: 512, quality: 0.9},
                {maximumSide: 256, quality: 0.9},
            ]
        );
    });

    it('takes a chosen file above 256 KB and refuses only a redrawn one', async () => {
        const photo = createFile(new Uint8Array([...createPng(4000, 3000), ...new Uint8Array(ICON_BYTES)]));

        vi.mocked(preparePicture).mockResolvedValueOnce(createLargeFile(10));

        await expect(prepareAppIcon(photo, abortController.signal)).resolves.toHaveProperty('size', 10);

        vi.mocked(preparePicture).mockResolvedValueOnce(createLargeFile(ICON_BYTES + 1));

        await expect(prepareAppIcon(photo, abortController.signal)).rejects.toThrow(
            'This picture is still too large for an icon. Choose a simpler one.'
        );
    });

    it.each([
        ['a GIF', toBytes('GIF89a.........')],
        ['an SVG', toBytes('<svg xmlns="http://www.w3.org/2000/svg"/>')],
        ['a HEIC photo', createBrands('heic')],
        ['a PNG without pixels', createPng(0, 0)],
        ['an empty file', new Uint8Array()],
    ])('refuses %s named logo.png by its first bytes', async (_, content) => {
        await expect(
            prepareAppIcon(createFile(content as Uint8Array<ArrayBuffer>), abortController.signal)
        ).rejects.toThrow(FORMAT_MESSAGE);

        expect(preparePicture).not.toHaveBeenCalled();
    });

    it.each([
        ['a picture', createPng(3, 2)],
        ['another file', toBytes('%PDF-1.7')],
    ])('refuses %s above 50 MB without reading it', async (_, content) => {
        const file = createFile(content as Uint8Array<ArrayBuffer>);

        Object.defineProperty(file, 'size', {value: 50 * 1024 * 1024 + 1});

        const slice = vi.spyOn(file, 'slice');

        await expect(prepareAppIcon(file, abortController.signal)).rejects.toThrow(
            'This picture is too large. Please choose a smaller one.'
        );

        expect(slice).not.toHaveBeenCalled();
        expect(preparePicture).not.toHaveBeenCalled();
    });

    it('reads only the first bytes of a file that is no picture', async () => {
        const file = createFile(toBytes('%PDF-1.7'));

        const slice = vi.spyOn(file, 'slice');

        await expect(prepareAppIcon(file, abortController.signal)).rejects.toThrow(FORMAT_MESSAGE);

        expect(slice).toHaveBeenCalledExactlyOnceWith(0, 1024);
    });

    it('takes a picture whatever its name and declared type are', async () => {
        vi.mocked(preparePicture).mockResolvedValueOnce(createLargeFile(10));

        await expect(
            prepareAppIcon(createFile(createPng(3, 2), 'logo.gif', 'image/gif'), abortController.signal)
        ).resolves.toBeInstanceOf(File);
    });

    it('tells why a damaged picture cannot be used', async () => {
        const error = new PictureError('This picture could not be opened. Please choose another one.');

        vi.mocked(preparePicture).mockRejectedValueOnce(error);

        await expect(prepareAppIcon(createFile(createPng(3, 2)), abortController.signal)).rejects.toBe(error);
    });

    it('names the privacy settings of a browser that protects the canvas', async () => {
        vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(null);

        await expect(prepareAppIcon(createFile(createPng(3, 2)), abortController.signal)).rejects.toThrow(
            PRIVACY_MESSAGE
        );
    });

    it('says when the file cannot be read', async () => {
        const file = createFile(createPng(3, 2));

        vi.spyOn(file, 'slice').mockReturnValue({
            arrayBuffer: () => Promise.reject(new DOMException('Gone', 'NotFoundError')),
        } as Blob);

        await expect(prepareAppIcon(file, abortController.signal)).rejects.toThrow(
            'The file could not be read. Please choose it again.'
        );
    });

    it('ends without redrawing when it is canceled while the file is read', async () => {
        const reason = new Error('Canceled');

        const preparation = prepareAppIcon(createFile(createPng(3, 2)), abortController.signal);

        abortController.abort(reason);

        await expect(preparation).rejects.toBe(reason);

        expect(preparePicture).not.toHaveBeenCalled();
    });

    it.each(['read', 'redrawn'])('gives up after 60 seconds when the file is never %s', async (step) => {
        vi.useFakeTimers();

        const file = createFile(createPng(3, 2));

        if (step === 'read') {
            vi.spyOn(file, 'slice').mockReturnValue({arrayBuffer: () => new Promise(() => {})} as unknown as Blob);
        } else {
            vi.mocked(preparePicture).mockReturnValueOnce(new Promise(() => {}));
        }

        const onRefused = vi.fn();

        prepareAppIcon(file, abortController.signal).catch(onRefused);

        await vi.advanceTimersByTimeAsync(59_999);

        expect(onRefused).not.toHaveBeenCalled();

        await vi.advanceTimersByTimeAsync(1);

        expect(onRefused).toHaveBeenCalledExactlyOnceWith(
            new PictureError('The file could not be read. Please choose it again.')
        );

        if (step === 'redrawn') {
            expect(vi.mocked(preparePicture).mock.calls[0][3].aborted).toBe(true);
        }
    });
});
