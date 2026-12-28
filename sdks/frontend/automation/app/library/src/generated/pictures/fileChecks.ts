export const EMPTY_MESSAGE = 'The file is empty';
export const NOT_RECEIVED_MESSAGE = 'The file was not received completely. Please try again.';
export const TOO_SLOW_MESSAGE =
    'The connection is too slow to send this file in two minutes. Try again on a faster connection.';
export const UPLOADS_OFF_MESSAGE = 'Files cannot be uploaded on this server';

const BYTES_PER_UNIT = 1024;
const BYTES_PER_MEGABYTE = BYTES_PER_UNIT ** 2;
const SIZE_UNITS = ['B', 'KB', 'MB', 'GB'];

export function formatFileSize(sizeBytes: number): string {
    let amount = sizeBytes;
    let unitIndex = 0;

    while (amount >= BYTES_PER_UNIT && unitIndex < SIZE_UNITS.length - 1) {
        amount /= BYTES_PER_UNIT;
        unitIndex++;
    }

    return `${amount.toFixed(unitIndex === 0 || amount >= 10 ? 0 : 1)} ${SIZE_UNITS[unitIndex]}`;
}

export function getFileProblem(sizeBytes: number, maxFileSizeBytes: number): string | undefined {
    const problem = getUnpreparedFileProblem(sizeBytes, maxFileSizeBytes);

    return problem || sizeBytes <= maxFileSizeBytes ? problem : getTooLargeMessage(maxFileSizeBytes);
}

export function getTooLargeMessage(maxFileSizeBytes: number): string {
    const megabytes = maxFileSizeBytes / BYTES_PER_MEGABYTE;

    const limit = Number.isInteger(megabytes) ? `${megabytes} MB` : `${maxFileSizeBytes} bytes`;

    return `The file is larger than ${limit}`;
}

export function getUnpreparedFileProblem(sizeBytes: number, maxFileSizeBytes: number): string | undefined {
    if (maxFileSizeBytes === 0) {
        return UPLOADS_OFF_MESSAGE;
    }

    return sizeBytes === 0 ? EMPTY_MESSAGE : undefined;
}
