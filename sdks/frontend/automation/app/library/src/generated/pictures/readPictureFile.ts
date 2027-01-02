import {readPictureHeader} from './pictureHeader';
import {MAXIMUM_PICTURE_BYTES, PictureError} from './preparePicture';

export const UNREADABLE_MESSAGE = 'The file could not be read. Please choose it again.';

const FIRST_BYTES_LENGTH = 1024;

export async function readPictureFile(file: File, signal: AbortSignal): Promise<ReturnType<typeof readPictureHeader>> {
    const firstBytes = await readBytes(file, FIRST_BYTES_LENGTH);

    signal.throwIfAborted();

    const firstHeader = readPictureHeader(firstBytes);

    if (!firstHeader || firstHeader === 'heic') {
        return firstHeader;
    }

    const bytes = await readBytes(file, MAXIMUM_PICTURE_BYTES);

    signal.throwIfAborted();

    return readPictureHeader(bytes);
}

async function readBytes(file: File, length: number) {
    try {
        const content = await file.slice(0, length).arrayBuffer();

        return new Uint8Array(content);
    } catch {
        throw new PictureError(UNREADABLE_MESSAGE);
    }
}
