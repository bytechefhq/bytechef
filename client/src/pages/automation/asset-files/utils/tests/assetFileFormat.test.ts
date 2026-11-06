import {describe, expect, it} from 'vitest';

import {formatBytes, formatDate} from '../assetFileFormat';

describe('formatBytes', () => {
    it.each([
        [0, '0 B'],
        [512, '512 B'],
        [1536, '1.5 KB'],
        [10 * 1024, '10 KB'],
        [5 * 1024 * 1024, '5.0 MB'],
        [Math.pow(1024, 6), '1048576 TB'],
    ])('formats %d bytes as %s', (bytes, expected) => {
        expect(formatBytes(bytes)).toBe(expected);
    });
});

describe('formatDate', () => {
    it('formats epoch millis as a locale string', () => {
        expect(formatDate(1700000000000)).toBe(new Date(1700000000000).toLocaleString());
    });

    it('parses numeric strings', () => {
        expect(formatDate('1700000000000')).toBe(new Date(1700000000000).toLocaleString());
    });

    it.each([null, undefined, 'not a date'])('returns an empty string for %s', (value) => {
        expect(formatDate(value)).toBe('');
    });
});
