import {createHash} from 'node:crypto';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {loadApp, loadSourceState} from '../loadApp';

const SOURCE = "export default function App() { return 'Žaba \u{1F438}'; }\n";
const SHA_256 = createHash('sha256').update(SOURCE, 'utf8').digest('hex');

const ACCOUNT = {firstName: 'Ana', id: 1050, lastName: 'Kovac', login: 'ana@example.com'};
const APP = {appName: 'Purchase requests', environment: 'PRODUCTION', ownerName: 'Marko Horvat'};

describe('loadApp', () => {
    let answers: Record<string, () => Response>;
    let fetchMock: ReturnType<typeof vi.fn<typeof fetch>>;

    beforeEach(() => {
        answers = {
            '/api/account': () => new Response(JSON.stringify(ACCOUNT)),
            '/api/automation/internal/bytechef-app-instances/7/published-source': () =>
                new Response(JSON.stringify({...APP, sha256: SHA_256, source: SOURCE})),
        };

        fetchMock = vi.fn(async (url) => answers[url as string]?.() ?? new Response('', {status: 404}));

        vi.stubGlobal('fetch', fetchMock);
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('loads the published source with the app and the person', async () => {
        expect(await loadApp('7', 'published')).toEqual({
            ...APP,
            hasIcon: false,
            maxFileSizeBytes: 0,
            sha256: SHA_256,
            source: SOURCE,
            user: {id: 1050, login: 'ana@example.com', name: 'Ana Kovac'},
        });

        for (const [, init] of fetchMock.mock.calls) {
            expect(init).toMatchObject({credentials: 'same-origin', method: 'GET'});
        }
    });

    it('passes on the public URL of ByteChef', async () => {
        answers['/api/automation/internal/bytechef-app-instances/7/published-source'] = () =>
            new Response(
                JSON.stringify({...APP, publicUrl: 'https://bytechef.example.com', sha256: SHA_256, source: SOURCE})
            );

        expect((await loadApp('7', 'published')).publicUrl).toBe('https://bytechef.example.com');
    });

    it.each([
        ['no public URL', {}],
        ['a public URL that is a number', {publicUrl: 7}],
    ])('leaves the public URL out for %s', async (_, answer) => {
        answers['/api/automation/internal/bytechef-app-instances/7/published-source'] = () =>
            new Response(JSON.stringify({...APP, ...answer, sha256: SHA_256, source: SOURCE}));

        expect(await loadApp('7', 'published')).not.toHaveProperty('publicUrl');
    });

    it.each([
        ['published', 'published-source'],
        ['preview', 'source'],
    ] as const)('takes over the size limit of files for %s', async (mode, path) => {
        answers[`/api/automation/internal/bytechef-app-instances/7/${path}`] = () =>
            new Response(JSON.stringify({...APP, maxFileSizeBytes: 10485760, sha256: SHA_256, source: SOURCE}));

        expect((await loadApp('7', mode)).maxFileSizeBytes).toBe(10485760);
    });

    it('takes over a size limit above the whole numbers that JavaScript keeps', async () => {
        const answer = JSON.stringify({...APP, sha256: SHA_256, source: SOURCE});

        answers['/api/automation/internal/bytechef-app-instances/7/published-source'] = () =>
            new Response(`{"maxFileSizeBytes":9223372036854775807,${answer.slice(1)}`);

        expect((await loadApp('7', 'published')).maxFileSizeBytes).toBe(2 ** 63);
    });

    it.each([
        ['no size limit', ''],
        ['a size limit of zero', '"maxFileSizeBytes":0,'],
        ['a negative size limit', '"maxFileSizeBytes":-1,'],
        ['a size limit with a fraction', '"maxFileSizeBytes":10.5,'],
        ['an endless size limit', '"maxFileSizeBytes":1e999,'],
        ['an empty size limit', '"maxFileSizeBytes":null,'],
        ['a size limit as text', '"maxFileSizeBytes":"10485760",'],
    ])('lets no file be sent for %s', async (_, field) => {
        const answer = JSON.stringify({...APP, sha256: SHA_256, source: SOURCE});

        answers['/api/automation/internal/bytechef-app-instances/7/published-source'] = () =>
            new Response(`{${field}${answer.slice(1)}`);

        expect((await loadApp('7', 'published')).maxFileSizeBytes).toBe(0);
    });

    it.each([
        ['published', 'published-source'],
        ['preview', 'source'],
    ] as const)('knows for %s that the app has an icon', async (mode, path) => {
        answers[`/api/automation/internal/bytechef-app-instances/7/${path}`] = () =>
            new Response(JSON.stringify({...APP, hasIcon: true, sha256: SHA_256, source: SOURCE}));

        expect((await loadApp('7', mode)).hasIcon).toBe(true);
    });

    it.each([undefined, null, false, 0, 1, 'true', {}, [true]])(
        'takes %j as an app without an icon',
        async (hasIcon) => {
            answers['/api/automation/internal/bytechef-app-instances/7/published-source'] = () =>
                new Response(JSON.stringify({...APP, hasIcon, sha256: SHA_256, source: SOURCE}));

            expect((await loadApp('7', 'published')).hasIcon).toBe(false);
        }
    );

    it('loads the draft in preview mode', async () => {
        answers['/api/automation/internal/bytechef-app-instances/7/source'] = () =>
            new Response(JSON.stringify({...APP, environment: 'DEVELOPMENT', sha256: SHA_256, source: 'draft'}));

        await expect(loadApp('7', 'preview')).rejects.toThrow(
            'The source of the app does not match its checksum, so it was not started.'
        );

        answers['/api/automation/internal/bytechef-app-instances/7/source'] = () =>
            new Response(JSON.stringify({...APP, environment: 'DEVELOPMENT', sha256: SHA_256, source: SOURCE}));

        expect(await loadApp('7', 'preview')).toMatchObject({environment: 'DEVELOPMENT', source: SOURCE});
    });

    it('refuses a source whose bytes have another hash', async () => {
        answers['/api/automation/internal/bytechef-app-instances/7/published-source'] = () =>
            new Response(JSON.stringify({...APP, sha256: SHA_256, source: `${SOURCE} `}));

        await expect(loadApp('7', 'published')).rejects.toThrow(
            'The source of the app does not match its checksum, so it was not started.'
        );
    });

    it('uses the login when the person has no name', async () => {
        answers['/api/account'] = () => new Response(JSON.stringify({id: 1, lastName: ' ', login: 'ana'}));

        expect((await loadApp('7', 'published')).user).toEqual({id: 1, login: 'ana', name: 'ana'});
    });

    it.each([
        [401, {}, 'Sign in to ByteChef to open this app.'],
        [403, {detail: 'Access denied', errorCode: 'ACCESS_DENIED'}, 'You may not open this app.'],
        [409, {detail: 'App instance 7 is not active', errorCode: 'APP_DISABLED'}, 'App instance 7 is not active'],
        [500, {}, 'The app could not be loaded.'],
    ])('says in plain words when the server answers %i', async (status, body, message) => {
        answers['/api/automation/internal/bytechef-app-instances/7/published-source'] = () =>
            new Response(JSON.stringify(body), {status});

        await expect(loadApp('7', 'published')).rejects.toThrow(message);
    });

    it('refuses an answer of another shape', async () => {
        answers['/api/automation/internal/bytechef-app-instances/7/published-source'] = () =>
            new Response(JSON.stringify({sha256: SHA_256, source: 7}));

        await expect(loadApp('7', 'published')).rejects.toThrow('The app could not be loaded.');
    });

    it('refuses an instance id that is not a number', async () => {
        await expect(loadApp('../users', 'published')).rejects.toThrow('The address of the app is not valid.');
        expect(fetchMock).not.toHaveBeenCalled();
    });
});

describe('loadSourceState', () => {
    const answerWith = (response: Response) => {
        const fetchMock = vi.fn(async () => response);

        vi.stubGlobal('fetch', fetchMock);

        return fetchMock;
    };

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('returns the hash of the accepted source', async () => {
        const fetchMock = answerWith(new Response(JSON.stringify({sha256: SHA_256})));

        expect(await loadSourceState('7')).toEqual({isRefused: false, sha256: SHA_256});
        expect(fetchMock).toHaveBeenCalledWith('/api/automation/internal/bytechef-app-instances/7/source-state', {
            credentials: 'same-origin',
            method: 'GET',
        });
    });

    it('returns null for an app without a source', async () => {
        answerWith(new Response(JSON.stringify({sha256: null})));

        expect(await loadSourceState('7')).toEqual({isRefused: false, sha256: null});
    });

    it.each([
        [401, true],
        [403, true],
        [400, false],
        [500, false],
    ])('knows no hash after status %s', async (status, isRefused) => {
        answerWith(new Response('', {status}));

        expect(await loadSourceState('7')).toEqual({isRefused});
    });
});
