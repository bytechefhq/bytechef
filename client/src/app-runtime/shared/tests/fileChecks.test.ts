import {describe, expect, it} from 'vitest';

import {
    NOT_RECEIVED_MESSAGE,
    TOO_SLOW_MESSAGE,
    formatFileSize,
    getFileProblem,
    getTooLargeMessage,
    getUnpreparedFileProblem,
} from '../fileChecks';

const MEGABYTE = 1024 * 1024;

const EMPTY_MESSAGE = 'The file is empty';
const UPLOADS_OFF_MESSAGE = 'Files cannot be uploaded on this server';

describe('formatFileSize', () => {
    it.each([
        [0, '0 B'],
        [900, '900 B'],
        [1024, '1.0 KB'],
        [81_234, '79 KB'],
        [2_621_440, '2.5 MB'],
        [10 * MEGABYTE, '10 MB'],
        [5000 * 1024 * MEGABYTE, '5000 GB'],
    ])('writes %i bytes for a person as %s', (sizeBytes, text) => {
        expect(formatFileSize(sizeBytes)).toBe(text);
    });
});

describe('getTooLargeMessage', () => {
    it.each([
        [MEGABYTE, '1 MB'],
        [10 * MEGABYTE, '10 MB'],
        [1_500_000, '1500000 bytes'],
        [MEGABYTE + 1, '1048577 bytes'],
        [2, '2 bytes'],
    ])('names the limit of %i bytes exactly, as %s', (maxFileSizeBytes, text) => {
        expect(getTooLargeMessage(maxFileSizeBytes)).toBe(`The file is larger than ${text}`);
    });
});

describe('getFileProblem', () => {
    it.each([
        ['a file above the limit', 4 * MEGABYTE + 1, 4 * MEGABYTE, 'The file is larger than 4 MB'],
        ['a file above a limit that is no whole number of MB', 1_500_001, 1_500_000, getTooLargeMessage(1_500_000)],
        ['an empty file', 0, MEGABYTE, EMPTY_MESSAGE],
        ['every file when the limit is 0', 3, 0, UPLOADS_OFF_MESSAGE],
        ['an empty file when the limit is 0', 0, 0, UPLOADS_OFF_MESSAGE],
    ])('names the problem of %s', (_, sizeBytes, maxFileSizeBytes, message) => {
        expect(getFileProblem(sizeBytes, maxFileSizeBytes)).toBe(message);
    });

    it.each([1, 1_500_000])('finds none in a file of %i bytes within the limit', (sizeBytes) => {
        expect(getFileProblem(sizeBytes, 1_500_000)).toBeUndefined();
    });
});

describe('getUnpreparedFileProblem', () => {
    it.each([
        ['an empty file', 0, MEGABYTE, EMPTY_MESSAGE],
        ['every file when the limit is 0', 3, 0, UPLOADS_OFF_MESSAGE],
    ])('names the problem of %s', (_, sizeBytes, maxFileSizeBytes, message) => {
        expect(getUnpreparedFileProblem(sizeBytes, maxFileSizeBytes)).toBe(message);
    });

    it('lets a file above the limit pass, because a photo becomes smaller', () => {
        expect(getUnpreparedFileProblem(MEGABYTE + 1, MEGABYTE)).toBeUndefined();
    });
});

describe('the texts of a broken upload', () => {
    it('say what happened and what to do', () => {
        expect(NOT_RECEIVED_MESSAGE).toBe('The file was not received completely. Please try again.');
        expect(TOO_SLOW_MESSAGE).toBe(
            'The connection is too slow to send this file in two minutes. Try again on a faster connection.'
        );
    });
});
