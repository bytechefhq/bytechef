import {afterEach, describe, expect, it, vi} from 'vitest';

import {generateUuid} from '../random-utils';

const UUID_V4_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;

describe('generateUuid', () => {
    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('uses crypto.randomUUID when the browser exposes it', () => {
        const randomUUID = vi.fn().mockReturnValue('11111111-2222-4333-8444-555555555555');

        vi.stubGlobal('crypto', {getRandomValues: vi.fn(), randomUUID});

        expect(generateUuid()).toBe('11111111-2222-4333-8444-555555555555');
        expect(randomUUID).toHaveBeenCalledOnce();
    });

    it('makes a v4 UUID from crypto.getRandomValues outside a secure context', () => {
        const nativeCrypto = globalThis.crypto;

        vi.stubGlobal('crypto', {
            getRandomValues: (array: Uint8Array<ArrayBuffer>) => nativeCrypto.getRandomValues(array),
            randomUUID: undefined,
        });

        expect(generateUuid()).toMatch(UUID_V4_PATTERN);
    });

    it('sets the version and variant bits on the random bytes', () => {
        vi.stubGlobal('crypto', {
            getRandomValues: (array: Uint8Array) => array.fill(0xff),
            randomUUID: undefined,
        });

        expect(generateUuid()).toBe('ffffffff-ffff-4fff-bfff-ffffffffffff');
    });
});
