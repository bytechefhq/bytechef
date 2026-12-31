import {prepareFile} from './prepareFile';
import {PictureError} from './preparePicture';

export interface PreparedChatFileI {
    file: File;
    maxFileSizeBytes: number;
}

export const ACCEPTED_FILES = '.txt,.md,.csv,image/jpeg,image/png,image/webp';

const TEXT_NAME = /\.(?:csv|md|txt)$/i;
const UNSUPPORTED_TEXT = 'Only JPEG, PNG and WebP pictures, text files and CSV files can be sent.';

export async function prepareChatFile(
    file: File,
    maxPictureSizeBytes: number,
    maxTextSizeBytes: number,
    signal: AbortSignal
): Promise<PreparedChatFileI> {
    const preparedFile = await prepareFile(file, false, maxPictureSizeBytes, signal);

    signal.throwIfAborted();

    if (preparedFile !== file) {
        return {file: preparedFile, maxFileSizeBytes: maxPictureSizeBytes};
    }

    if (!TEXT_NAME.test(file.name)) {
        throw new PictureError(UNSUPPORTED_TEXT);
    }

    return {file, maxFileSizeBytes: maxTextSizeBytes};
}
