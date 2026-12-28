export const EMPTY_MESSAGE = 'The file is empty';
export const NOT_RECEIVED_MESSAGE = 'The file was not received completely. Please try again.';
export const TOO_SLOW_MESSAGE =
    'The connection is too slow to send this file in two minutes. Try again on a faster connection.';
export const UPLOADS_OFF_MESSAGE = 'Files cannot be uploaded on this server';

const BYTES_PER_MEGABYTE = 1024 * 1024;

export function formatFileSize(sizeBytes: number): string {
    return sizeBytes % BYTES_PER_MEGABYTE === 0 ? `${sizeBytes / BYTES_PER_MEGABYTE} MB` : `${sizeBytes} bytes`;
}

export function getFileProblem(sizeBytes: number, maxFileSizeBytes: number): string | undefined {
    const problem = getUnpreparedFileProblem(sizeBytes, maxFileSizeBytes);

    return problem || sizeBytes <= maxFileSizeBytes ? problem : getTooLargeMessage(maxFileSizeBytes);
}

export function getTooLargeMessage(maxFileSizeBytes: number): string {
    return `The file is larger than ${formatFileSize(maxFileSizeBytes)}`;
}

export function getUnpreparedFileProblem(sizeBytes: number, maxFileSizeBytes: number): string | undefined {
    if (maxFileSizeBytes === 0) {
        return UPLOADS_OFF_MESSAGE;
    }

    return sizeBytes === 0 ? EMPTY_MESSAGE : undefined;
}
