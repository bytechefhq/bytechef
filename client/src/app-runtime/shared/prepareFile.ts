import {PictureError, UNOPENED_MESSAGE, preparePicture} from './preparePicture';
import {UNREADABLE_MESSAGE, readPictureFile} from './readPictureFile';
import {runWithTimeLimit} from './timeLimit';

const PREPARATION_TIME = 60_000;

const FORMAT_MESSAGE = 'Please choose a JPEG or PNG picture';
const HEIC_MESSAGE =
    "This photo format (HEIC) can't be used here. Choose the photo from your photo library, or a JPEG or PNG picture.";

export function prepareFile(
    file: File,
    isPictures: boolean,
    maxFileSizeBytes: number,
    signal: AbortSignal
): Promise<File> {
    let timeoutMessage = UNREADABLE_MESSAGE;

    const prepare = async (limitedSignal: AbortSignal) => {
        const header = await readPictureFile(file, limitedSignal);

        if (header === 'heic') {
            throw new PictureError(HEIC_MESSAGE);
        }

        if (header === 'refused' || (!header && isPictures)) {
            throw new PictureError(FORMAT_MESSAGE);
        }

        if (!header) {
            return file;
        }

        timeoutMessage = UNOPENED_MESSAGE;

        return await preparePicture(file, header, maxFileSizeBytes, limitedSignal);
    };

    return runWithTimeLimit(prepare, {
        createError: () => new PictureError(timeoutMessage, true),
        signal,
        time: PREPARATION_TIME,
    });
}
