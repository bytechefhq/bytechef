import {createHash} from 'node:crypto';
import {describe, expect, it} from 'vitest';

import {createSha256, toBase64, toHex} from '../sha256';

describe('createSha256', () => {
    it.each([
        '',
        'abc',
        'x'.repeat(55),
        'x'.repeat(56),
        'x'.repeat(64),
        'x'.repeat(119),
        `Žaba \u{1F438}\r\n${'a b\tc'.repeat(50_000)}`,
        '﻿\0\uD800',
    ])('gives the hash of the UTF-8 bytes of text %#', (text) => {
        const expectedHash = createHash('sha256').update(text, 'utf8');

        const hash = createSha256(text);

        expect(toHex(hash)).toBe(expectedHash.copy().digest('hex'));
        expect(toBase64(hash)).toBe(expectedHash.digest('base64'));
    });
});
