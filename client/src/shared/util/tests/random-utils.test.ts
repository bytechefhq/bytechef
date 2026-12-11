import {afterEach, describe, expect, it, vi} from 'vitest';

import {generateUuid} from '../random-utils';

describe('generateUuid', () => {
    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('uses crypto.randomUUID when the browser exposes it', () => {
        const randomUUID = vi.fn().mockReturnValue('11111111-2222-4333-8444-555555555555');

        vi.stubGlobal('crypto', {randomUUID});

        expect(generateUuid()).toBe('11111111-2222-4333-8444-555555555555');
        expect(randomUUID).toHaveBeenCalledOnce();
    });

    it('makes a v4 UUID from crypto.getRandomValues outside a secure context', () => {
        vi.stubGlobal('crypto', {
            getRandomValues: (array: Uint8Array) => array.fill(0xff),
            randomUUID: undefined,
        });

        expect(generateUuid()).toBe('ffffffff-ffff-4fff-bfff-ffffffffffff');
    });
});
