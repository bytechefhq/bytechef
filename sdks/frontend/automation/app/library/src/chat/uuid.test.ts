import {afterEach, describe, expect, it, vi} from 'vitest';

import {generateUuid} from './uuid';

const UUID = /^[\da-f]{8}-[\da-f]{4}-4[\da-f]{3}-[89ab][\da-f]{3}-[\da-f]{12}$/;

describe('generateUuid', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('gives a new UUID of version 4 every time', () => {
        expect(generateUuid()).toMatch(UUID);
        expect(generateUuid()).not.toBe(generateUuid());
    });

    it('does so on a page without https too, where the browser has no randomUUID', () => {
        const {crypto} = globalThis;

        vi.stubGlobal('crypto', {getRandomValues: (bytes: Uint8Array) => crypto.getRandomValues(bytes)});

        for (let index = 0; index < 100; index++) {
            expect(generateUuid()).toMatch(UUID);
        }
    });
});
