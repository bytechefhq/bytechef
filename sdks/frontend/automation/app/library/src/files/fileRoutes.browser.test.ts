// @vitest-environment jsdom
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import type * as Config from '../core/config';
import type {AppUserAuthMode} from '../core/types';
import type * as Files from '../files';
import type * as PreparePicture from '../generated/pictures/preparePicture';
import type {BytechefAuthContextI} from '../tanstack/authMiddleware';
import type * as AuthMiddleware from '../tanstack/authMiddleware';
import type {FileColumnI} from '../tanstack/fileHandlers';
import type * as FileHandlers from '../tanstack/fileHandlers';
import {
    cookiePair,
    fakeBytechef,
    type FakeBytechefI,
    rotatingTokens,
    SESSION_SECRET,
    sessionCookieHeader,
    setCookies,
    user,
} from '../test/authServer';
import {installBrowser, type SentRequestI} from '../test/fakeBrowser';
import {jsonResponse} from '../test/mockFetch';
import {HTML, jpegBytes, PDF, pngBytes, SVG} from '../test/pictureFiles';

vi.mock('../core/config', async (importOriginal) => {
    const original = await importOriginal<typeof Config>();

    return {
        ...original,
        assertServerRuntime: () => undefined,
        resolveConfig: (...parameters: Parameters<typeof Config.resolveConfig>) => {
            const {window: browserWindow} = globalThis;

            Object.assign(globalThis, {window: undefined});

            try {
                return original.resolveConfig(...parameters);
            } finally {
                Object.assign(globalThis, {window: browserWindow});
            }
        },
    };
});

vi.mock('../generated/pictures/preparePicture', async (importOriginal) => ({
    ...(await importOriginal<typeof PreparePicture>()),
    preparePicture: vi.fn(
        async (_file: File, _header: unknown, maxFileSizeBytes: number) =>
            new File([new Uint8Array(maxFileSizeBytes)], 'photo.jpg')
    ),
}));

const APP = 'https://crm.example.com';
const MEGABYTE = 1024 * 1024;
const COLUMN = {column: 'photo', tableKey: 'requests'};
const SIGN_IN = 'You are not signed in. Sign in, then try again.';
const UPLOAD = {isPicture: false, name: 'plan.pdf', size: 16, type: 'application/pdf', uploadId: 'u-1'};

interface AppOptionsI {
    columns?: FileColumnI[];
    expiresIn?: number;
    hasAccess?: boolean;
    hostMaxBytes?: number;
    isSignedIn?: boolean;
    maxFileSizeBytes?: number;
    mode?: AppUserAuthMode;
}

function limitBody(bytes: ArrayBuffer, maxBytes: number): ArrayBuffer | ReadableStream<Uint8Array> {
    if (bytes.byteLength <= maxBytes) {
        return bytes;
    }

    return new ReadableStream<Uint8Array>({
        pull() {
            throw Object.assign(new Error('Request body exceeds the maximum'), {status: 413});
        },
    });
}

describe('the browser part with the handlers of the app', () => {
    let answerTables: (url: URL, init?: RequestInit) => Promise<Response> | Response;
    let bytechef: FakeBytechefI;
    let cookie: string | undefined;
    let files: typeof Files;
    let onRenewal: () => void;
    let requests: SentRequestI[];
    let tableCalls: {body: Uint8Array | string; url: URL}[];

    const startApp = async ({
        columns = [{column: 'photo', rows: 'own', tableKey: 'requests', upload: true}],
        expiresIn = 300_000,
        hasAccess = true,
        hostMaxBytes = Infinity,
        isSignedIn = true,
        maxFileSizeBytes,
        mode = 'OPTIONAL',
    }: AppOptionsI = {}) => {
        const handlers: typeof FileHandlers = await import('../tanstack/fileHandlers');
        const {bytechefAuthMiddleware}: typeof AuthMiddleware = await import('../tanstack/authMiddleware');

        cookie = isSignedIn ? await sessionCookieHeader('access-1', 'refresh-1', Date.now() + expiresIn) : undefined;

        const answerToken = rotatingTokens();

        bytechef = fakeBytechef({
            answer: async ({url}, init) => {
                if (!url.includes('/tables/')) {
                    return undefined;
                }

                const {body} = init!;

                tableCalls.push({
                    body: typeof body === 'string' ? body : new Uint8Array(await (body as Blob).arrayBuffer()),
                    url: new URL(url),
                });

                return await answerTables(new URL(url), init);
            },
            maxFileSizeBytes,
            mode,
            token: (form) => {
                onRenewal();

                return answerToken(form);
            },
            users: {
                'access-1': hasAccess
                    ? user('ada')
                    : jsonResponse({body: {code: 'APP_USER_FORBIDDEN', message: 'no'}, status: 403}),
                'access-2': user('ada'),
                'access-3': user('ada'),
            },
        });

        const middleware = bytechefAuthMiddleware({
            appKey: 'secret-app-key',
            fetch: bytechef.fetch,
            sessionSecret: SESSION_SECRET,
            url: 'https://bc.example',
        });

        const options = {columns};
        const limitHandler = handlers.fileLimitHandler(options);
        const readHandler = handlers.readFileHandler(options);
        const uploadHandler = handlers.uploadFileHandler(options);

        requests = installBrowser(async ({body, headers, method, signal, url}) => {
            const {pathname} = new URL(url, APP);

            const handler =
                pathname === '/api/files/content' ? readHandler : method === 'GET' ? limitHandler : uploadHandler;

            const request = new Request(`${APP}${url}`, {
                body: body instanceof Blob ? limitBody(await body.arrayBuffer(), hostMaxBytes) : (body as string),
                duplex: 'half',
                headers: {...headers, ...(cookie && {cookie}), 'sec-fetch-site': 'same-origin'},
                method,
                signal,
            } as RequestInit);

            const next = async ({context}: {context: BytechefAuthContextI}) => ({
                response: await handler({context, request}),
            });

            const result = (await middleware.options.server!({
                context: {},
                handlerType: 'router',
                next,
                pathname,
                request,
            } as never)) as unknown as Response | {response: Response};

            const response = result instanceof Response ? result : result.response;

            if (!signal?.aborted) {
                setCookies(response).forEach((setCookie) => (cookie = cookiePair(setCookie)));
            }

            return response;
        });
    };

    const storedFile = (bytes: Uint8Array<ArrayBuffer>, type: string, name: string) =>
        new Response(bytes, {
            headers: {
                'content-disposition': `attachment; filename="${name}"`,
                'content-security-policy': "default-src 'none'; sandbox",
                'content-type': type,
                'x-content-type-options': 'nosniff',
            },
        });

    const pdf = () => new File([PDF], 'plan ž.pdf');

    beforeEach(async () => {
        vi.resetModules();
        vi.stubEnv('VERCEL', '');
        vi.spyOn(console, 'error').mockImplementation(() => undefined);

        answerTables = () => jsonResponse({body: UPLOAD, status: 201});
        onRenewal = () => undefined;
        tableCalls = [];

        files = await import('../files');
    });

    afterEach(() => {
        Reflect.deleteProperty(URL, 'createObjectURL');
        Reflect.deleteProperty(URL, 'revokeObjectURL');

        vi.unstubAllEnvs();
        vi.unstubAllGlobals();
        vi.restoreAllMocks();
    });

    it('brings the bytes and the name of a file to ByteChef', async () => {
        await startApp();

        expect(await files.uploadFile({...COLUMN, file: pdf()})).toEqual(UPLOAD);
        expect(tableCalls).toHaveLength(1);
        expect(`${tableCalls[0]!.url.pathname}${tableCalls[0]!.url.search}`).toBe(
            '/api/app/v1/tables/requests/uploads?column=photo&rows=OWN'
        );
        expect([...(tableCalls[0]!.body as Uint8Array)]).toEqual([...PDF]);
        expect(requests.find(({method}) => method === 'POST')!.headers['X-ByteChef-File-Name']).toBe(
            'plan%20%C5%BE.pdf'
        );
    });

    it('prepares a photo for 4 MB and sends it once more when the server of the host stops its body', async () => {
        await startApp({hostMaxBytes: 6 * MEGABYTE});

        expect(await files.uploadFile({...COLUMN, file: new File([jpegBytes()], 'photo.jpg')})).toEqual(UPLOAD);

        const sizes = requests.filter(({method}) => method === 'POST').map(({body}) => (body as Blob).size);

        expect(sizes).toEqual([10 * MEGABYTE, 4 * MEGABYTE]);
        expect(tableCalls.map(({body}) => body.length)).toEqual([4 * MEGABYTE]);
    });

    it('sends a PDF once that the server of the host stops, and says so', async () => {
        await startApp({hostMaxBytes: 6 * MEGABYTE});

        const file = new File([PDF, new Uint8Array(7 * MEGABYTE)], 'plan.pdf');

        await expect(files.uploadFile({...COLUMN, file})).rejects.toMatchObject({
            canRetry: false,
            message: 'The host of this app does not accept a file of this size.',
        });

        expect(requests.filter(({method}) => method === 'POST')).toHaveLength(1);
        expect(tableCalls).toEqual([]);
    });

    it('renews a token with two minutes left in the short request, not in the upload', async () => {
        await startApp({expiresIn: 120_000});

        const tokenCallCounts: number[] = [];

        answerTables = () => {
            tokenCallCounts.push(bytechef.tokenCalls().length);

            return jsonResponse({body: UPLOAD, status: 201});
        };

        const oldCookie = cookie;

        await files.uploadFile({...COLUMN, file: pdf()});

        expect(tokenCallCounts).toEqual([1]);
        expect(bytechef.tokenCalls()).toHaveLength(1);
        expect(cookie).not.toBe(oldCookie);
    });

    it('keeps the renewed cookie when the person cancels during the short request', async () => {
        await startApp({expiresIn: 120_000});

        const abortController = new AbortController();
        const oldCookie = cookie;

        onRenewal = () => abortController.abort(new Error('Canceled'));

        await expect(files.uploadFile({...COLUMN, file: pdf(), signal: abortController.signal})).rejects.toThrow(
            'Canceled'
        );

        expect(cookie).toBe(oldCookie);
        await vi.waitFor(() => expect(cookie).not.toBe(oldCookie), {timeout: 5000});

        expect(requests.filter(({method}) => method === 'POST')).toEqual([]);
        expect(await files.uploadFile({...COLUMN, file: pdf()})).toEqual(UPLOAD);
    });

    it('keeps the renewed cookie when a picture leaves the page or a download is canceled meanwhile', async () => {
        for (const read of ['loadPicture', 'downloadFile'] as const) {
            await startApp({expiresIn: 10_000});

            const abortController = new AbortController();
            const oldCookie = cookie;

            answerTables = () => storedFile(pngBytes(), 'image/png', 'photo.png');
            onRenewal = () => abortController.abort(new Error('Canceled'));

            await expect(files[read]({...COLUMN, rowId: 5, signal: abortController.signal})).rejects.toThrow(
                'Canceled'
            );
            await vi.waitFor(() => expect(cookie).not.toBe(oldCookie), {timeout: 5000});
        }
    });

    it('says that a person has no access to the app', async () => {
        await startApp({hasAccess: false, mode: 'REQUIRED'});

        const error = {canRetry: false, message: 'You do not have access to this app.', needsSignIn: false};

        await expect(files.uploadFile({...COLUMN, file: pdf()})).rejects.toMatchObject(error);
        await expect(files.loadPicture({...COLUMN, rowId: 5})).rejects.toMatchObject(error);
    });

    it.each<[AppUserAuthMode, string, boolean]>([
        ['REQUIRED', SIGN_IN, true],
        ['OPTIONAL', SIGN_IN, true],
        ['NONE', "Files can't be added here, because this app has no sign-in.", false],
    ])('says what a visitor of an app with the sign-in %s can do', async (mode, message, needsSignIn) => {
        await startApp({isSignedIn: false, mode});

        await expect(files.uploadFile({...COLUMN, file: pdf()})).rejects.toMatchObject({
            canRetry: needsSignIn,
            message,
            needsSignIn,
        });
        await expect(files.loadPicture({...COLUMN, rowId: 5})).rejects.toMatchObject({needsSignIn});

        expect(tableCalls).toEqual([]);
        expect(requests.filter(({url}) => url.startsWith('/api/files/uploads'))).toHaveLength(1);
    });

    it('says that uploads are off, and that a column is not open', async () => {
        await startApp({maxFileSizeBytes: 0});

        await expect(files.uploadFile({...COLUMN, file: pdf()})).rejects.toMatchObject({
            canRetry: false,
            message: 'Files cannot be uploaded on this server',
        });

        await startApp({columns: []});

        await expect(files.uploadFile({...COLUMN, file: pdf()})).rejects.toMatchObject({
            canRetry: false,
            code: 'APP_FILE_NOT_FOUND',
            message: 'The file does not exist',
        });
    });

    it('shows a picture, and neither a web page nor an SVG that is stored as one', async () => {
        await startApp();

        answerTables = () => storedFile(pngBytes(), 'text/html', 'photo.png');

        const picture = await files.loadPicture({...COLUMN, rowId: '5'});

        expect(picture.type).toBe('image/png');
        expect(JSON.parse(tableCalls[0]!.body as string)).toMatchObject({purpose: 'SHOW'});

        for (const [bytes, type] of [
            [HTML, 'text/html'],
            [SVG, 'image/svg+xml'],
            [HTML, 'image/png'],
        ] as const) {
            answerTables = () => storedFile(bytes, type, 'photo.png');

            await expect(files.loadPicture({...COLUMN, rowId: '5'})).rejects.toMatchObject({canRetry: false});
        }
    });

    it('saves a web page as plain bytes', async () => {
        await startApp();

        const blobs: Blob[] = [];
        const names: string[] = [];

        URL.createObjectURL = (blob: Blob) => `blob:app/${blobs.push(blob)}`;
        URL.revokeObjectURL = () => undefined;

        vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
            names.push(this.download);
        });

        answerTables = () => storedFile(HTML, 'text/html', 'page.html');

        await files.downloadFile({...COLUMN, rowId: 5});

        expect(JSON.parse(tableCalls[0]!.body as string)).toMatchObject({purpose: 'SAVE'});
        expect(names).toEqual(['page.html']);
        expect(blobs[0]!.type).toBe('application/octet-stream');
        expect([...new Uint8Array(await blobs[0]!.arrayBuffer())]).toEqual([...HTML]);
    });

    it('gets every picture of a page with more pictures than the app gives out at once', async () => {
        await startApp({
            columns: [{column: 'photo', mayRead: () => true, rows: 'all', tableKey: 'requests', visitors: true}],
            isSignedIn: false,
        });

        let runningCount = 0;
        let largestCount = 0;

        answerTables = async () => {
            largestCount = Math.max(largestCount, ++runningCount);

            await new Promise((resolve) => setTimeout(resolve, 5));

            runningCount--;

            return storedFile(pngBytes(), 'image/png', 'photo.png');
        };

        const pictures = await Promise.all(
            Array.from({length: 10}, (_, index) => files.loadPicture({...COLUMN, rowId: index + 1}))
        );

        expect(pictures).toHaveLength(10);
        expect(largestCount).toBe(3);
    });
});
