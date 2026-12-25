import {afterEach, describe, expect, it, vi} from 'vitest';

import {DEFAULT_TIMEOUT_MS, joinUrl, resolveConfig} from './config';

function errorOf(call: () => unknown): Error {
    try {
        call();
    } catch (error) {
        return error as Error;
    }

    throw new Error('The call did not throw');
}

describe('resolveConfig', () => {
    afterEach(() => {
        vi.unstubAllEnvs();
    });

    it('reads BYTECHEF_URL and BYTECHEF_APP_KEY from the environment', () => {
        vi.stubEnv('BYTECHEF_URL', 'https://bc.example/');
        vi.stubEnv('BYTECHEF_APP_KEY', 'key-1');

        const config = resolveConfig({});

        expect(config.baseUrl).toBe('https://bc.example');
        expect(config.appKey).toBe('key-1');
        expect(config.timeoutMs).toBe(DEFAULT_TIMEOUT_MS);
    });

    it('prefers explicit options over the environment', () => {
        vi.stubEnv('BYTECHEF_URL', 'https://env.example');
        vi.stubEnv('BYTECHEF_APP_KEY', 'env-key');

        const config = resolveConfig({appKey: 'opt-key', timeoutMs: 5, url: 'https://opt.example'});

        expect(config).toMatchObject({appKey: 'opt-key', baseUrl: 'https://opt.example', timeoutMs: 5});
    });

    it('fails with a message naming the variable and where a key comes from when the key is missing', () => {
        vi.stubEnv('BYTECHEF_URL', 'https://bc.example');
        vi.stubEnv('BYTECHEF_APP_KEY', '');

        expect(() => resolveConfig({})).toThrowError(/BYTECHEF_APP_KEY.*Rotate key/s);
    });

    it('fails when the url is missing', () => {
        vi.stubEnv('BYTECHEF_URL', '');
        vi.stubEnv('BYTECHEF_APP_KEY', 'k');

        expect(() => resolveConfig({})).toThrowError(/BYTECHEF_URL/);
    });

    it.each([
        ['no scheme', 'secret.example'],
        ['a port and no scheme', 'secret.example:8080'],
        ['a scheme that is not http or https', 'ftp://secret.example'],
        ['no host', 'https://'],
        ['a host that is not one', 'https://secret example'],
        ['a user and a password', 'https://user:secret@bc.example'],
        ['a user', 'https://secret@bc.example'],
        ['a password', 'https://:secret@bc.example'],
        ['a query', 'https://bc.example/?key=secret'],
        ['a fragment', 'https://bc.example/#secret'],
    ])('refuses an address with %s without showing it', (_name, url) => {
        const text =
            'BYTECHEF_URL or the url option is not an address the app can use. Set it to the http or https address of the ByteChef server, without a user, a password, a query or a fragment, for example https://app.bytechef.io.';

        vi.stubEnv('BYTECHEF_URL', url);

        for (const options of [{appKey: 'k'}, {appKey: 'k', url}]) {
            const error = errorOf(() => resolveConfig(options));

            expect(error.message).toBe(text);
            expect(error.stack).not.toContain('secret');
            expect(error.cause).toBeUndefined();
        }
    });

    it.each([
        ['http://localhost:9555', 'http://localhost:9555'],
        ['https://bc.example/bytechef//', 'https://bc.example/bytechef'],
        ['https://bc.example/@team', 'https://bc.example/@team'],
        ['https://bc.example/?', 'https://bc.example'],
        ['https://bc.example/ ', 'https://bc.example'],
        [' https://bc.example\n', 'https://bc.example'],
    ])('takes the address %j', (url, expected) => {
        expect(resolveConfig({appKey: 'k', url}).baseUrl).toBe(expected);
    });

    it.each([0, -1, Number.NaN, Number.POSITIVE_INFINITY])('rejects timeoutMs %s', (timeoutMs) => {
        expect(() => resolveConfig({appKey: 'k', timeoutMs, url: 'https://bc.example'})).toThrowError(
            'timeoutMs must be a positive number of milliseconds'
        );
    });

    it('never reads VITE_ prefixed variables', () => {
        vi.stubEnv('VITE_BYTECHEF_APP_KEY', 'leaked');
        vi.stubEnv('BYTECHEF_URL', 'https://bc.example');
        vi.stubEnv('BYTECHEF_APP_KEY', '');

        expect(() => resolveConfig({})).toThrowError(/BYTECHEF_APP_KEY/);
    });
});

describe('joinUrl', () => {
    it.each([
        ['https://x', '/api/app/v1/tools', 'https://x/api/app/v1/tools'],
        ['https://x/', '/api/app/v1/tools', 'https://x/api/app/v1/tools'],
        ['https://x/bytechef', '/api/app/v1/tools', 'https://x/bytechef/api/app/v1/tools'],
        ['https://x/bytechef/', '/api/app/v1/tools', 'https://x/bytechef/api/app/v1/tools'],
    ])('joins %s + %s', (base, path, expected) => {
        expect(joinUrl(base, path)).toBe(expected);
    });
});
