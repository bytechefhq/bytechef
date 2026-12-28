import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {prepareFile} from '../prepareFile';
import {PictureError, preparePicture} from '../preparePicture';
import {createBrands, createExif, createJpeg, createPng, toBytes} from './pictureTestFiles';

vi.mock('../preparePicture', async (importOriginal) => ({
    ...(await importOriginal<typeof import('../preparePicture')>()),
    preparePicture: vi.fn(),
}));

const FORMAT_MESSAGE = 'Please choose a JPEG or PNG picture';
const HEIC_MESSAGE =
    "This photo format (HEIC) can't be used here. Choose the photo from your photo library, or a JPEG or PNG picture.";
const MAXIMUM_FILE_BYTES = 1_048_576;
const UNOPENED_MESSAGE = 'This picture could not be opened. Please choose another one.';
const UNREADABLE_MESSAGE = 'The file could not be read. Please choose it again.';

describe('prepareFile', () => {
    let abortController: AbortController;

    const createFile = (content: Uint8Array<ArrayBuffer>, name = 'a.jpg') => new File([content], name);

    const createHangingFile = () => {
        const file = createFile(toBytes('pdf'));

        vi.spyOn(file, 'slice').mockReturnValue({arrayBuffer: () => new Promise(() => undefined)} as unknown as Blob);

        return file;
    };

    const prepare = (file: File, isPictures = false) =>
        prepareFile(file, isPictures, MAXIMUM_FILE_BYTES, abortController.signal);

    const watch = (preparation: Promise<File>) => {
        const outcome: {error?: unknown; file?: File} = {};

        preparation.then(
            (file) => (outcome.file = file),
            (error: unknown) => (outcome.error = error)
        );

        return outcome;
    };

    beforeEach(() => {
        abortController = new AbortController();

        vi.mocked(preparePicture).mockReset();
    });

    afterEach(() => {
        vi.useRealTimers();
    });

    it.each([
        ['a HEIC', createBrands('heic', 'mif1'), HEIC_MESSAGE],
        ['a GIF', toBytes('GIF89a....'), FORMAT_MESSAGE],
        ['a broken JPEG', new Uint8Array([0xff, 0xd8, 0xff, 0xd9]), FORMAT_MESSAGE],
    ])('refuses %s in every field', async (_, content, message) => {
        for (const isPictures of [false, true]) {
            const preparation = prepare(createFile(content), isPictures);

            await expect(preparation).rejects.toBeInstanceOf(PictureError);
            await expect(preparation).rejects.toMatchObject({canRetry: false, message});
        }

        expect(preparePicture).not.toHaveBeenCalled();
    });

    it('leaves a file that is no picture as it is', async () => {
        const file = createFile(toBytes('%PDF-1.7'), 'a.pdf');

        expect(await prepare(file)).toBe(file);
        expect(preparePicture).not.toHaveBeenCalled();
    });

    it('refuses a file that is no picture in a field for pictures', async () => {
        await expect(prepare(createFile(toBytes('%PDF-1.7')), true)).rejects.toMatchObject({
            canRetry: false,
            message: FORMAT_MESSAGE,
        });
    });

    it.each([
        ['a PNG', createPng(40, 30), {height: 30, orientation: 1, type: 'image/png', width: 40}],
        [
            'a photo whose size comes after more than 1 KB',
            createJpeg(4032, 3024, createExif(6, {preview: new Uint8Array(20_000)})),
            {height: 4032, orientation: 6, type: 'image/jpeg', width: 3024},
        ],
    ])('gives back %s redrawn', async (_, content, header) => {
        const file = createFile(content);
        const redrawnFile = createFile(toBytes('redrawn'));

        vi.mocked(preparePicture).mockResolvedValue(redrawnFile);

        expect(await prepare(file)).toBe(redrawnFile);
        expect(preparePicture).toHaveBeenCalledExactlyOnceWith(
            file,
            header,
            MAXIMUM_FILE_BYTES,
            expect.any(AbortSignal)
        );
    });

    it('passes on what the redrawing says', async () => {
        const error = new PictureError('Not opened', true);

        vi.mocked(preparePicture).mockRejectedValue(error);

        await expect(prepare(createFile(createPng(40, 30)))).rejects.toBe(error);
    });

    it('gives up after 60 seconds of reading', async () => {
        vi.useFakeTimers();

        const outcome = watch(prepare(createHangingFile()));

        await vi.advanceTimersByTimeAsync(59_999);

        expect(outcome).toEqual({});

        await vi.advanceTimersByTimeAsync(1);

        expect(outcome.error).toBeInstanceOf(PictureError);
        expect(outcome.error).toMatchObject({canRetry: true, message: UNREADABLE_MESSAGE});
    });

    it('names the picture when the 60 seconds end while it is redrawn', async () => {
        vi.mocked(preparePicture).mockReturnValue(new Promise(() => undefined));

        vi.useFakeTimers();

        const outcome = watch(prepare(createFile(createPng(40, 30))));

        await vi.waitFor(() => expect(preparePicture).toHaveBeenCalledOnce(), {interval: 1, timeout: 1000});

        await vi.advanceTimersByTimeAsync(60_000);

        expect(outcome.error).toMatchObject({canRetry: true, message: UNOPENED_MESSAGE});
        expect(vi.mocked(preparePicture).mock.calls[0][3].aborted).toBe(true);
    });

    it('does not redraw after a cancel', async () => {
        const reason = new Error('Canceled');

        const preparation = prepare(createFile(createPng(40, 30)));

        abortController.abort(reason);

        await expect(preparation).rejects.toBe(reason);
        expect(preparePicture).not.toHaveBeenCalled();
    });
});
