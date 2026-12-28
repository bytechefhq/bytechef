import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import type {AppUserAuthMode} from '../core/types';
import {fakeBytechef, type FakeBytechefI, SESSION_SECRET, sessionCookieHeader, user} from '../test/authServer';
import {jsonResponse} from '../test/mockFetch';
import type {BytechefAuthContextI} from './authMiddleware';
import type * as AuthMiddleware from './authMiddleware';
import type {FileColumnI, FileReadI, FileRouteHandler, FileRouteOptionsI} from './fileHandlers';
import type * as FileHandlers from './fileHandlers';

const APP = 'https://crm.example.com';

const MEGABYTE = 1024 * 1024;

const JPEG = [0xff, 0xd8, 0xff, 0xe0, 1, 2, 3];

const PNG = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 1, 2];

const WEBP = [0x52, 0x49, 0x46, 0x46, 9, 0, 0, 0, 0x57, 0x45, 0x42, 0x50, 1];

const HTML = [...new TextEncoder().encode('<!doctype html><script>alert(document.cookie)</script>')];

const SVG = [...new TextEncoder().encode('<svg xmlns="http://www.w3.org/2000/svg" onload="alert(1)"/>')];

const PDF = [...new TextEncoder().encode('%PDF-1.7 ...')];

const UPLOAD = {isPicture: true, name: 'photo.png', size: 3, type: 'image/png', uploadId: 'u-1'};

const NOT_FOUND = {code: 'APP_FILE_NOT_FOUND', message: 'The file does not exist'};

const SIGN_IN = {code: 'APP_USER_REQUIRED', message: 'You are not signed in. Sign in, then try again.'};

const BUSY = {code: 'APP_CALL_LIMIT_EXCEEDED', message: 'Too many files at once. Try again in a moment.'};

const FAILED = {
    code: 'FILE_SERVICE_FAILED',
    message: "Files can't be reached right now. Please try again later.",
};

const ORIGIN_WARNING =
    'A file request was refused because its origin is not the address of this app. Set appUrl in the options of the file handlers to the public URL of the app.';

const SAME_ORIGIN = {'sec-fetch-site': 'same-origin'};

const WAIT = {timeout: 5000};

type AnswerType = (url: URL, init: RequestInit | undefined) => Promise<Response> | Response;

interface CallI {
    body?: BodyInit | null;
    headers?: Record<string, string>;
    login?: string;
    signal?: AbortSignal;
}

let handlers: typeof FileHandlers;
let middlewares: typeof AuthMiddleware;
let consoleError: ReturnType<typeof vi.spyOn>;

function fileResponse(bytes: number[], {name = 'photo.png', type = 'image/png'} = {}): Response {
    return new Response(new Uint8Array(bytes), {
        headers: {
            'cache-control': 'private, max-age=60',
            'content-disposition': `attachment; filename="${name}"`,
            'content-security-policy': "default-src 'none'; sandbox",
            'content-type': type,
            'x-content-type-options': 'nosniff',
        },
    });
}

function errorResponse(status: number, code: string, message: string, headers?: Record<string, string>): Response {
    return jsonResponse({body: {code, message}, headers, status});
}

const answerWell: AnswerType = (url) =>
    url.pathname.endsWith('/uploads') ? jsonResponse({body: UPLOAD, status: 201}) : fileResponse(PNG);

class App {
    readonly fake: FakeBytechefI;
    readonly fileCalls: Array<{init?: RequestInit; url: URL}> = [];
    private readonly middleware: ReturnType<typeof AuthMiddleware.bytechefAuthMiddleware>;

    constructor(mode: AppUserAuthMode = 'OPTIONAL', answer: AnswerType = answerWell, maxFileSizeBytes?: number) {
        this.fake = fakeBytechef({
            answer: async ({url}, init) => {
                if (!url.includes('/tables/')) {
                    return undefined;
                }

                this.fileCalls.push({init, url: new URL(url)});

                return answer(new URL(url), init);
            },
            maxFileSizeBytes,
            mode,
            users: Object.fromEntries(
                ['ada', 'bob', 'cleo', 'dora', 'eve', 'fay'].map((login, index) => [login, user(login, index + 1)])
            ),
        });
        this.middleware = middlewares.bytechefAuthMiddleware({
            appKey: 'secret-app-key',
            fetch: this.fake.fetch,
            sessionSecret: SESSION_SECRET,
            url: 'https://bc.example',
        });
    }

    async send(handler: FileRouteHandler, method: string, path: string, call: CallI = {}): Promise<Response> {
        const {body, headers = SAME_ORIGIN, login, signal} = call;
        const cookie: Record<string, string> = login
            ? {cookie: await sessionCookieHeader(login, `refresh-${login}`, Date.now() + 300_000)}
            : {};
        const request = new Request(`${APP}${path}`, {
            body,
            duplex: 'half',
            headers: {...headers, ...cookie},
            method,
            signal,
        } as RequestInit);

        const next = async ({context}: {context: BytechefAuthContextI}) => ({
            response: await handler({context, request}),
        });

        const result = (await this.middleware.options.server!({
            context: {},
            handlerType: 'router',
            next,
            pathname: new URL(request.url).pathname,
            request,
        } as never)) as unknown as Response | {response: Response};

        return result instanceof Response ? result : result.response;
    }

    limit(options: FileRouteOptionsI, call?: CallI): Promise<Response> {
        return this.send(handlers.fileLimitHandler(options), 'GET', '/api/files/uploads', call);
    }

    upload(options: FileRouteOptionsI, {headers, ...call}: CallI = {}, query = 'key=requests&column=photo') {
        return this.send(handlers.uploadFileHandler(options), 'POST', `/api/files/uploads?${query}`, {
            body: 'abc',
            headers: headers ?? uploadHeaders(),
            ...call,
        });
    }

    read(options: FileRouteOptionsI, {headers, ...call}: CallI = {}, query: Record<string, unknown> = {}) {
        return this.send(handlers.readFileHandler(options), 'POST', '/api/files/content', {
            body: JSON.stringify({column: 'photo', key: 'requests', purpose: 'SAVE', rowId: '5', ...query}),
            headers: headers ?? {...SAME_ORIGIN, 'content-type': 'application/json'},
            ...call,
        });
    }
}

function uploadHeaders(headers: Record<string, string> = {}): Record<string, string> {
    return {
        ...SAME_ORIGIN,
        'content-type': 'application/octet-stream',
        'x-bytechef-file-name': 'photo.png',
        ...headers,
    };
}

function without(headers: Record<string, string>, name: string): Record<string, string> {
    return Object.fromEntries(Object.entries(headers).filter(([headerName]) => headerName !== name));
}

function untouchable(): ReadableStream<Uint8Array> {
    return new ReadableStream<Uint8Array>(
        {
            cancel() {
                throw new Error('The body was touched');
            },
            pull() {
                throw new Error('The body was touched');
            },
        },
        {highWaterMark: 0}
    );
}

function openBody(onRead: () => void): ReadableStream<Uint8Array> {
    return new ReadableStream<Uint8Array>({
        pull() {
            onRead();

            return new Promise(() => undefined);
        },
        start(controller) {
            controller.enqueue(new Uint8Array([1]));
        },
    });
}

function failingBody(error: Error): ReadableStream<Uint8Array> {
    return new ReadableStream<Uint8Array>({
        pull() {
            throw error;
        },
    });
}

function own(column: Partial<FileColumnI> = {}): FileRouteOptionsI {
    return {columns: [{column: 'photo', rows: 'own', tableKey: 'requests', upload: true, ...column} as FileColumnI]};
}

function all(column: Partial<FileColumnI> = {}): FileRouteOptionsI {
    return {
        columns: [
            {
                column: 'photo',
                mayRead: () => true,
                rows: 'all',
                tableKey: 'requests',
                upload: true,
                ...column,
            } as FileColumnI,
        ],
    };
}

async function expectRefusal(response: Response, status: number, body: object) {
    expect(response.status).toBe(status);
    expect(response.headers.get('cache-control')).toBe('no-store');
    expect(response.headers.get('x-content-type-options')).toBe('nosniff');
    expect(await response.json()).toEqual(body);
}

beforeEach(async () => {
    vi.resetModules();
    vi.stubEnv('VERCEL', '');

    consoleError = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    handlers = await import('./fileHandlers');
    middlewares = await import('./authMiddleware');
});

afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllEnvs();
    vi.restoreAllMocks();
});

describe('who may do what', () => {
    const visitors = () => all({visitors: true} as Partial<FileColumnI>);

    it.each<[AppUserAuthMode, string | undefined, number]>([
        ['REQUIRED', 'ada', 201],
        ['REQUIRED', undefined, 401],
        ['OPTIONAL', 'ada', 201],
        ['OPTIONAL', undefined, 401],
        ['NONE', undefined, 401],
        ['NONE', 'ada', 401],
    ])('an upload with the sign-in %s by %s answers %s', async (mode, login, status) => {
        for (const options of [own(), all(), visitors()]) {
            const app = new App(mode);
            const body = status === 201 ? 'abc' : untouchable();
            const response = await app.upload(options, {body, login});

            expect(response.status).toBe(status);
            expect(app.fileCalls).toHaveLength(status === 201 ? 1 : 0);
        }
    });

    it.each<[AppUserAuthMode, string | undefined, number, number, number]>([
        ['REQUIRED', 'ada', 200, 200, 200],
        ['REQUIRED', undefined, 401, 401, 401],
        ['OPTIONAL', 'ada', 200, 200, 200],
        ['OPTIONAL', undefined, 401, 401, 200],
        ['NONE', undefined, 401, 401, 200],
    ])(
        'a read with the sign-in %s by %s answers %s for own, %s for all and %s with visitors',
        async (mode, login, ownStatus, allStatus, visitorsStatus) => {
            const app = new App(mode);

            expect((await app.read(own(), {login})).status).toBe(ownStatus);
            expect((await app.read(all(), {login})).status).toBe(allStatus);
            expect((await app.read(visitors(), {login})).status).toBe(visitorsStatus);
            expect(app.fileCalls).toHaveLength(
                [ownStatus, allStatus, visitorsStatus].filter((status) => status === 200).length
            );
        }
    );

    it('asks ByteChef for the rows of the person or for all, with the token of the person', async () => {
        const app = new App();

        await app.upload(own(), {login: 'ada'});
        await app.upload(all(), {login: 'bob'});
        await app.read(own(), {login: 'cleo'});
        await app.read(all(), {login: 'dora'});

        expect(app.fileCalls.map(({url}) => `${url.pathname}${url.search}`)).toEqual([
            '/api/app/v1/tables/requests/uploads?column=photo&rows=OWN',
            '/api/app/v1/tables/requests/uploads?column=photo&rows=ALL',
            '/api/app/v1/tables/requests/files?rows=OWN',
            '/api/app/v1/tables/requests/files?rows=ALL',
        ]);
        expect(app.fileCalls.map(({init}) => new Headers(init!.headers).get('x-bytechef-user-token'))).toEqual([
            'ada',
            'bob',
            'cleo',
            'dora',
        ]);
    });

    it('says that the app has no sign-in instead of asking for one', async () => {
        await expectRefusal(await new App('NONE').upload(own()), 401, {
            code: 'NO_SIGN_IN',
            message: "Files can't be added here, because this app has no sign-in.",
        });
        await expectRefusal(await new App('OPTIONAL').upload(own()), 401, SIGN_IN);
        await expectRefusal(await new App('OPTIONAL').read(own()), 401, SIGN_IN);
        await expectRefusal(await new App('NONE').read(own()), 401, {
            code: 'NO_SIGN_IN',
            message: "This file can't be opened, because this app has no sign-in.",
        });
    });
});

describe('the list of columns', () => {
    it('answers everything with the same 404 while the list is empty, before the body is read', async () => {
        const app = new App();

        for (const login of ['ada', undefined]) {
            const options = {columns: []};

            await expectRefusal(await app.limit(options, {login}), 404, NOT_FOUND);
            await expectRefusal(await app.upload(options, {body: untouchable(), login}), 404, NOT_FOUND);
            await expectRefusal(await app.read(options, {body: untouchable(), login}), 404, NOT_FOUND);
        }

        expect(app.fileCalls).toHaveLength(0);
    });

    it.each(['key=other&column=photo', 'key=requests&column=other', 'key=requests', ''])(
        'answers an upload to "%s" with the same 404',
        async (query) => {
            const response = await new App().upload(own(), {body: untouchable(), login: 'ada'}, query);

            await expectRefusal(response, 404, NOT_FOUND);
        }
    );

    it('tells the author once per column that it takes no upload', async () => {
        const app = new App();
        const hint = 'in the columns of the file handlers with upload: true, so an upload was refused.';

        for (const options of [own({upload: false}), own({upload: undefined}), {columns: []}]) {
            await app.upload(options, {login: 'ada'});
        }

        await app.upload(own(), {login: 'ada'}, 'key=requests&column=other');
        await app.upload(own(), {login: 'ada'});

        expect(consoleError.mock.calls).toEqual([
            [`The File column "photo" of "requests" is not ${hint}`],
            [`The File column "other" of "requests" is not ${hint}`],
        ]);
    });

    it('tells the author once per column that a read was refused because it is not listed', async () => {
        const app = new App();
        const hint = 'is not in the columns of the file handlers, so a read was refused.';

        await app.read(own(), {login: 'ada'}, {column: 'other'});
        await app.read(own(), {login: 'ada'}, {column: 'other', rowId: '6'});
        await app.read(own(), {}, {key: 'orders'});
        await app.read(own({mayRead: () => false}), {login: 'ada'});
        await app.read(own({upload: false}), {login: 'ada'});

        expect(consoleError.mock.calls).toEqual([
            [`The File column "other" of "requests" ${hint}`],
            [`The File column "photo" of "orders" ${hint}`],
        ]);
    });

    it('tells the author once that no column is open, when the browser reads a file', async () => {
        const app = new App();

        await app.read({columns: []}, {login: 'ada'});
        await app.read({columns: []});

        expect(consoleError.mock.calls).toEqual([
            ['The columns of the file handlers are empty, so no file can be uploaded or read.'],
        ]);
    });

    it('tells the author once that no column is open, when the browser asks for the limit', async () => {
        const app = new App();

        await app.limit(own(), {login: 'ada'});

        expect(consoleError).not.toHaveBeenCalled();

        await app.limit({columns: []}, {login: 'ada'});
        await app.limit({columns: []});

        expect(consoleError.mock.calls).toEqual([
            ['The columns of the file handlers are empty, so no file can be uploaded or read.'],
        ]);
    });

    it('logs neither the name of the file nor the person, and no more than 100 columns with short names', async () => {
        const app = new App();

        await app.upload(
            own(),
            {headers: uploadHeaders({'x-bytechef-file-name': 'diagnosis.pdf'}), login: 'ada'},
            'key=x'
        );

        for (let index = 0; index < 110; index++) {
            await app.upload(own(), {login: 'ada'}, `key=x&column=${index}%0A${'y'.repeat(500)}`);
        }

        const lines = consoleError.mock.calls.map((call: unknown[]) => String(call[0]));

        expect(lines).toHaveLength(100);
        expect(lines.filter((line: string) => /diagnosis|ada|\n/.test(line) || line.length > 300)).toEqual([]);
    });

    it('logs nothing in production', async () => {
        vi.stubEnv('NODE_ENV', 'production');

        const app = new App();

        await app.upload({columns: []}, {login: 'ada'});
        await app.limit({columns: []}, {login: 'ada'});
        await app.read({columns: []}, {login: 'ada'});
        await app.read(own(), {login: 'ada'}, {column: 'other'});

        expect(consoleError).not.toHaveBeenCalled();
    });

    it('logs nothing for an upload from another origin', async () => {
        await new App().upload(own({upload: false}), {headers: {...uploadHeaders(), 'sec-fetch-site': 'cross-site'}});

        expect(consoleError.mock.calls.filter((call: unknown[]) => String(call[0]).includes('File column'))).toEqual(
            []
        );
    });

    it.each([undefined, false, 'yes'])('answers an upload to a column with upload: %s with 404', async (upload) => {
        const options = own({upload: upload as boolean});

        await expectRefusal(await new App().upload(options, {body: untouchable(), login: 'ada'}), 404, NOT_FOUND);
    });

    it('makes a row that mayRead refuses look like a missing row, a missing column and a missing file', async () => {
        const missing = new App('OPTIONAL', () => errorResponse(404, 'APP_FILE_NOT_FOUND', 'The file does not exist'));
        const app = new App();
        const responses = [
            await missing.read(all(), {login: 'ada'}),
            await app.read(all({mayRead: () => false}), {login: 'ada'}),
            await app.read(all({mayRead: async () => false}), {login: 'ada'}),
            await app.read(all({mayRead: () => 'yes' as unknown as boolean}), {login: 'ada'}),
            await app.read(own({mayRead: () => false}), {login: 'ada'}),
            await app.read(all(), {login: 'ada'}, {key: 'other'}),
            await app.read(all(), {login: 'ada'}, {column: 'other'}),
            await app.read(all(), {login: 'ada'}, {column: ['photo']}),
            await app.read({columns: []}, {login: 'ada'}),
        ];
        const seen = await Promise.all(
            responses.map(async (response) => [response.status, [...response.headers], await response.text()])
        );

        for (const answer of seen) {
            expect(answer).toEqual(seen[0]);
        }

        expect(seen[0]![0]).toBe(404);
        expect(app.fileCalls).toHaveLength(0);
    });

    it('tells mayRead who asks for which row', async () => {
        const reads: FileReadI[] = [];
        const mayRead = (read: FileReadI) => {
            reads.push(read);

            return read.context.user?.login === 'ada' && read.rowId === '5';
        };
        const app = new App();

        expect((await app.read(all({mayRead}), {login: 'ada'}, {rowId: 5})).status).toBe(200);
        expect((await app.read(all({mayRead}), {login: 'bob'})).status).toBe(404);
        expect((await app.read(all({mayRead}), {login: 'ada'}, {rowId: '6'})).status).toBe(404);
        expect(reads.map(({context, rowId}) => [context.user!.login, rowId])).toEqual([
            ['ada', '5'],
            ['bob', '5'],
            ['ada', '6'],
        ]);
        expect(JSON.parse(app.fileCalls[0]!.init!.body as string)).toEqual({
            column: 'photo',
            purpose: 'SAVE',
            rowId: '5',
        });
    });

    it.each([
        ['a visitor', 'SAVE', undefined],
        ['a visitor', 'SHOW', undefined],
        ['a signed-in person', 'SAVE', 'ada'],
        ['a signed-in person', 'SHOW', 'ada'],
    ])('gives %s only the row that mayRead allows with the purpose %s', async (_label, purpose, login) => {
        const mayRead = vi.fn(async ({rowId}: FileReadI) => rowId === '5');
        const options = all({mayRead, visitors: true} as Partial<FileColumnI>);
        const app = new App();

        expect((await app.read(options, {login}, {purpose, rowId: '5'})).status).toBe(200);
        expect(app.fileCalls).toHaveLength(1);

        await expectRefusal(await app.read(options, {login}, {purpose, rowId: '6'}), 404, NOT_FOUND);

        expect(app.fileCalls).toHaveLength(1);
        expect(mayRead.mock.calls.map(([{context, rowId}]) => [context.user?.login, rowId])).toEqual([
            [login, '5'],
            [login, '6'],
        ]);
    });

    it.each([
        '05',
        ' 5',
        '5.0',
        '5e0',
        '+5',
        '-5',
        '0',
        '',
        '5/../6',
        5.5,
        2 ** 53,
        '9223372036854775808',
        '9999999999999999999',
        null,
        [5],
        {id: 5},
        true,
    ])('never asks mayRead about the row %j', async (rowId) => {
        const mayRead = vi.fn(() => true);
        const app = new App();

        await expectRefusal(await app.read(all({mayRead}), {login: 'ada'}, {rowId}), 404, NOT_FOUND);

        expect(mayRead).not.toHaveBeenCalled();
        expect(app.fileCalls).toHaveLength(0);
    });

    describe('when mayRead fails', () => {
        const LINE = 'mayRead of the File column "photo" of "requests" failed: TypeError';
        const problem = new TypeError('row 5 of ada');

        it.each([
            [
                'throws',
                () => {
                    throw problem;
                },
            ],
            ['rejects', () => Promise.reject(problem)],
        ])('gives no file and shows the author the error when it %s', async (_label, mayRead) => {
            const app = new App();

            await expectRefusal(await app.read(all({mayRead}), {login: 'ada'}), 502, FAILED);

            expect(app.fileCalls).toHaveLength(0);
            expect(consoleError.mock.calls).toEqual([[LINE, problem]]);
        });

        it('keeps the error itself out of the log in production', async () => {
            vi.stubEnv('NODE_ENV', 'production');

            const options = all({mayRead: () => Promise.reject(problem)});

            await expectRefusal(await new App().read(options, {login: 'ada'}), 502, FAILED);

            expect(consoleError.mock.calls).toEqual([[LINE]]);
        });
    });

    it('takes the largest id of a row', async () => {
        const mayRead = vi.fn(() => true);
        const response = await new App().read(all({mayRead}), {login: 'ada'}, {rowId: '9223372036854775807'});

        expect(response.status).toBe(200);
        expect(mayRead).toHaveBeenCalledWith(expect.objectContaining({rowId: '9223372036854775807'}));
    });

    it.each<[string, number, string | undefined, string, string]>([
        ['asks to wait', 429, '17', 'APP_CALL_LIMIT_EXCEEDED', 'Too many calls'],
        ['asks to sign in again', 401, undefined, 'APP_USER_TOKEN_INVALID', SIGN_IN.message],
    ])('%s when ByteChef does so for a call of mayRead', async (_label, status, retryAfter, code, message) => {
        const headers: Record<string, string> = retryAfter ? {'retry-after': retryAfter} : {};
        const app = new App('OPTIONAL', () => errorResponse(status, code, 'Too many calls', headers));
        const mayRead = async ({context, rowId}: FileReadI) => {
            const {rows} = await context.bytechef.tables.all.list('requests');

            return rows.some(({id}) => String(id) === rowId);
        };

        const response = await app.read(all({mayRead}), {login: 'ada'});

        expect(response.headers.get('retry-after')).toBe(retryAfter ?? null);

        await expectRefusal(response, status, {code, message});

        expect(app.fileCalls).toHaveLength(1);
        expect(consoleError).not.toHaveBeenCalled();
    });

    it.each(['APP_USER_REQUIRED', 'APP_DISABLED'])('keeps %s of a call of mayRead for the log', async (code) => {
        const app = new App('OPTIONAL', () => errorResponse(403, code, 'no'));
        const mayRead = async ({context}: FileReadI) => {
            await context.bytechef.tables.all.list('requests');

            return true;
        };

        await expectRefusal(await app.read(all({mayRead}), {login: 'ada'}), 502, FAILED);

        expect(consoleError.mock.calls).toEqual([[`mayRead of the File column "photo" of "requests" failed: ${code}`]]);
    });

    it('opens every row with everyRow', async () => {
        const app = new App();
        const options = all({mayRead: handlers.everyRow, visitors: true} as Partial<FileColumnI>);

        expect((await app.read(options, {}, {rowId: '5'})).status).toBe(200);
        expect((await app.read(options, {}, {rowId: '6'})).status).toBe(200);
    });

    it.each<[string, unknown[], RegExp]>([
        ['rows: all without mayRead', [{column: 'photo', rows: 'all', tableKey: 'a'}], /rows: 'all'.*needs mayRead/],
        [
            'visitors without mayRead',
            [{column: 'photo', rows: 'all', tableKey: 'a', visitors: true}],
            /visitors: true.*needs mayRead/,
        ],
        [
            'visitors with own rows',
            [{column: 'photo', mayRead: () => true, rows: 'own', tableKey: 'a', visitors: true}],
            /no rows of their own/,
        ],
        [
            'a column that is listed twice',
            [
                {column: 'photo', rows: 'own', tableKey: 'a'},
                {column: 'photo', mayRead: () => true, rows: 'all', tableKey: 'a'},
            ],
            /listed twice/,
        ],
        ['another choice of rows', [{column: 'photo', rows: 'describe', tableKey: 'a'}], /needs rows/],
    ])('refuses %s when a handler is made', (_label, columns, message) => {
        const options = {columns} as FileRouteOptionsI;

        expect(() => handlers.fileLimitHandler(options)).toThrow(message);
        expect(() => handlers.uploadFileHandler(options)).toThrow(message);
        expect(() => handlers.readFileHandler(options)).toThrow(message);
    });

    it.each([Number.NaN, -1, 1.5, Infinity, '5'])('refuses the limit %s when a handler is made', (value) => {
        expect(() => handlers.uploadFileHandler({...own(), maxFileSizeBytes: value as number})).toThrow(
            /maxFileSizeBytes/
        );
    });

    it.each(['crm.example.com', 'crm.example.com:8080', 'localhost:3000', 'ftp://crm.example.com', ''])(
        'refuses the appUrl %j when a handler is made',
        (appUrl) => {
            expect(() => handlers.uploadFileHandler({...own(), appUrl})).toThrow(/appUrl/);
        }
    );

    it('demands mayRead for all rows in the types', () => {
        // @ts-expect-error rows: 'all' needs mayRead
        const missing: FileColumnI = {column: 'photo', rows: 'all', tableKey: 'requests'};
        // @ts-expect-error a visitor has no rows of their own
        const visitor: FileColumnI = {column: 'photo', rows: 'own', tableKey: 'requests', visitors: true};
        const complete: FileColumnI = {
            column: 'photo',
            mayRead: handlers.everyRow,
            rows: 'all',
            tableKey: 'requests',
        };

        expect([missing, visitor, complete]).toHaveLength(3);
    });
});

describe('the origin', () => {
    const FOREIGN: Array<[string, Record<string, string>]> = [
        ['another site', {'sec-fetch-site': 'cross-site'}],
        ['another origin of the same site', {'sec-fetch-site': 'same-site'}],
        ['the Origin of another site', {origin: 'https://evil.example'}],
        ['a broken Origin', {origin: 'null'}],
        ['nothing', {}],
    ];

    it.each(FOREIGN)('refuses a request with %s before anything else', async (_label, origin) => {
        const app = new App();
        const headers = without(uploadHeaders(), 'sec-fetch-site');

        for (const options of [own(), {columns: []}]) {
            const upload = await app.upload(options, {
                body: untouchable(),
                headers: {...headers, ...origin},
                login: 'ada',
            });
            const read = await app.read(options, {
                body: untouchable(),
                headers: {...origin, 'content-type': 'application/json'},
                login: 'ada',
            });

            for (const response of [upload, read]) {
                await expectRefusal(response, 403, {
                    code: 'ORIGIN_NOT_ALLOWED',
                    message: 'Files can be sent and read from the app itself only.',
                });
            }
        }

        expect(app.fileCalls).toHaveLength(0);
    });

    it('says once in the log that appUrl is missing', async () => {
        const app = new App();
        const headers = uploadHeaders({origin: 'https://public.example'});

        expect((await app.upload(own(), {headers, login: 'ada'})).status).toBe(403);
        expect((await app.upload(own(), {headers, login: 'ada'})).status).toBe(403);
        expect(
            (await app.read(own(), {headers: {...headers, 'content-type': 'application/json'}, login: 'ada'})).status
        ).toBe(403);
        expect(consoleError.mock.calls).toEqual([[ORIGIN_WARNING]]);
    });

    it('says once in the log that appUrl is not the address people use', async () => {
        const app = new App();
        const options = {...own(), appUrl: 'https://old.example'};
        const headers = uploadHeaders({origin: APP});

        expect((await app.upload(options, {headers, login: 'ada'})).status).toBe(403);
        expect((await app.upload(options, {headers, login: 'ada'})).status).toBe(403);
        expect(consoleError.mock.calls).toEqual([
            [
                'A file request was refused because appUrl is not the address people use. Set appUrl in the options of the file handlers to the public URL of the app.',
            ],
        ]);
    });

    it.each([
        ['another site', {origin: 'https://evil.example', 'sec-fetch-site': 'cross-site'}],
        ['a script that names only an origin', {origin: 'https://evil.example'}],
        ['the app without a readable origin', {origin: 'null', 'sec-fetch-site': 'same-origin'}],
    ])('does not blame appUrl for a request of %s', async (_label, origin) => {
        const headers = {...without(uploadHeaders(), 'sec-fetch-site'), ...origin};
        const response = await new App().upload({...own(), appUrl: APP}, {headers, login: 'ada'});

        expect(response.status).toBe(403);
        expect(consoleError).not.toHaveBeenCalled();
    });

    it('takes the origin of appUrl behind a proxy, and no other', async () => {
        const app = new App();
        const options = {...own(), appUrl: 'https://public.example'};

        expect(
            (await app.upload(options, {headers: uploadHeaders({origin: 'https://public.example'}), login: 'ada'}))
                .status
        ).toBe(201);
        expect(consoleError).not.toHaveBeenCalled();
        expect((await app.upload(options, {headers: uploadHeaders({origin: APP}), login: 'ada'})).status).toBe(403);
    });
});

describe('fileLimitHandler', () => {
    it.each<[AppUserAuthMode, string | undefined, string]>([
        ['REQUIRED', 'ada', 'ALLOWED'],
        ['OPTIONAL', 'ada', 'ALLOWED'],
        ['OPTIONAL', undefined, 'SIGN_IN_NEEDED'],
        ['NONE', undefined, 'NO_SIGN_IN'],
    ])('answers with the sign-in %s and %s', async (mode, login, uploadStatus) => {
        const response = await new App(mode, answerWell, 7).limit(own(), {login});

        expect(response.status).toBe(200);
        expect(response.headers.get('cache-control')).toBe('no-store');
        expect(response.headers.get('x-content-type-options')).toBe('nosniff');
        expect(await response.json()).toEqual({maxFileSizeBytes: 7, uploadStatus});
    });

    it('sends nobody without a session on in REQUIRED mode', async () => {
        expect((await new App('REQUIRED').limit(own())).status).toBe(302);
    });

    it.each<[string, number | undefined, string, number | undefined, number]>([
        ['the limit of ByteChef', 20 * MEGABYTE, '', undefined, 20 * MEGABYTE],
        ['10 MB for an older ByteChef', undefined, '', undefined, 10 * MEGABYTE],
        ['4 MB on Vercel', 10 * MEGABYTE, '1', undefined, 4 * MEGABYTE],
        ['a lower limit of ByteChef on Vercel', MEGABYTE, '1', undefined, MEGABYTE],
        ['the option instead of the 4 MB', 10 * MEGABYTE, '1', 6 * MEGABYTE, 6 * MEGABYTE],
        ['the option without Vercel', 10 * MEGABYTE, '', 2 * MEGABYTE, 2 * MEGABYTE],
        ['never more than ByteChef takes', 10 * MEGABYTE, '1', 50 * MEGABYTE, 10 * MEGABYTE],
        ['uploads that are off', 0, '1', 6 * MEGABYTE, 0],
        ['a value that is no size', -1, '', undefined, 10 * MEGABYTE],
    ])('names %s', async (_label, serverLimit, vercel, option, expected) => {
        vi.stubEnv('VERCEL', vercel);

        const app = new App('OPTIONAL', answerWell, serverLimit);

        expect(await (await app.limit({...own(), maxFileSizeBytes: option})).json()).toMatchObject({
            maxFileSizeBytes: expected,
        });
    });

    it('reads the context of ByteChef once for the requests of a minute', async () => {
        const app = new App();

        await app.limit(own(), {login: 'ada'});
        await app.limit(own(), {login: 'ada'});
        await app.upload(own(), {login: 'bob'});

        expect(app.fake.calls.filter(({url}) => url.endsWith('/context'))).toHaveLength(1);
    });
});

describe('uploadFileHandler', () => {
    it('passes the bytes and the name on and answers with the upload', async () => {
        const app = new App();
        const name = 'Straße \u00e9 100%.png';
        const response = await app.upload(own(), {
            body: new Uint8Array(PNG),
            headers: uploadHeaders({'x-bytechef-file-name': encodeURIComponent(name)}),
            login: 'ada',
        });

        expect(response.status).toBe(201);
        expect(response.headers.get('cache-control')).toBe('no-store');
        expect(await response.json()).toEqual(UPLOAD);

        const {init} = app.fileCalls[0]!;

        expect([...new Uint8Array(await (init!.body as Blob).arrayBuffer())]).toEqual(PNG);
        expect(new Headers(init!.headers).get('x-bytechef-file-name')).toBe(encodeURIComponent(name));
    });

    it('checks the column, the person, the type, the size and the name in this order, before the body', async () => {
        const app = new App('OPTIONAL', answerWell, 5);
        const wrong = {'content-length': '6', 'content-type': 'image/png', 'x-bytechef-file-name': '%'};
        const statusOf = async (headers: Record<string, string>, login?: string, query?: string) => {
            const response = await app.upload(
                own(),
                {body: untouchable(), headers: uploadHeaders(headers), login},
                query
            );

            return response.status;
        };

        expect(await statusOf(wrong, undefined, 'key=other')).toBe(404);
        expect(await statusOf(wrong)).toBe(401);
        expect(await statusOf(wrong, 'ada')).toBe(415);
        expect(await statusOf({...wrong, 'content-type': 'application/octet-stream'}, 'ada')).toBe(413);
        expect(await statusOf({'content-length': '5', 'x-bytechef-file-name': '%'}, 'ada')).toBe(400);
        expect(app.fileCalls).toHaveLength(0);
    });

    it('accepts exactly the limit and refuses one byte more, with and without a length', async () => {
        const app = new App('OPTIONAL', answerWell, 4 * MEGABYTE);
        const full = new Uint8Array(4 * MEGABYTE);
        const larger = new Uint8Array(4 * MEGABYTE + 1);
        const tooLarge = {code: 'APP_FILE_TOO_LARGE', message: 'The file is larger than 4 MB'};
        const announced = (length: number) => uploadHeaders({'content-length': String(length)});

        expect((await app.upload(own(), {body: full, login: 'ada'})).status).toBe(201);
        expect((await app.upload(own(), {body: full, headers: announced(full.length), login: 'ada'})).status).toBe(201);

        await expectRefusal(await app.upload(own(), {body: larger, login: 'ada'}), 413, tooLarge);
        await expectRefusal(
            await app.upload(own(), {body: untouchable(), headers: announced(larger.length), login: 'ada'}),
            413,
            tooLarge
        );

        expect(app.fileCalls).toHaveLength(2);
    });

    it('names a limit that is no whole number of megabytes in bytes', async () => {
        await expectRefusal(await new App('OPTIONAL', answerWell, 2).upload(own(), {login: 'ada'}), 413, {
            code: 'APP_FILE_TOO_LARGE',
            message: 'The file is larger than 2 bytes',
        });
    });

    it('refuses every file when uploads are off, before the body is read', async () => {
        const app = new App('OPTIONAL', answerWell, 0);

        await expectRefusal(await app.upload(own(), {body: untouchable(), login: 'ada'}), 413, {
            code: 'APP_FILE_TOO_LARGE',
            message: 'Files cannot be uploaded on this server',
        });
    });

    it('refuses an empty file', async () => {
        const app = new App();

        for (const body of [null, new Uint8Array()]) {
            await expectRefusal(await app.upload(own(), {body, login: 'ada'}), 400, {
                code: 'APP_FILE_EMPTY',
                message: 'The file is empty',
            });
        }

        expect(app.fileCalls).toHaveLength(0);
    });

    it('refuses a missing name', async () => {
        const headers = without(uploadHeaders(), 'x-bytechef-file-name');

        await expectRefusal(await new App().upload(own(), {body: untouchable(), headers, login: 'ada'}), 400, {
            code: 'APP_FILE_NAME_INVALID',
            message: 'The name of the file is missing or not valid',
        });
    });

    it('gives up a body that stops for two minutes and gives its place back', async () => {
        const app = new App();
        const onRead = vi.fn();

        vi.useFakeTimers({toFake: ['clearTimeout', 'setTimeout']});

        const uploads = [1, 2].map(() => app.upload(own(), {body: openBody(onRead), login: 'ada'}));

        await vi.waitFor(() => expect(onRead).toHaveBeenCalledTimes(2), WAIT);

        expect((await app.upload(own(), {body: untouchable(), login: 'ada'})).status).toBe(429);

        await vi.advanceTimersByTimeAsync(120_000);

        for (const response of await Promise.all(uploads)) {
            await expectRefusal(response, 408, {
                code: 'APP_FILE_NOT_RECEIVED',
                message: 'The file was not received completely. Please try again.',
            });
        }

        expect(consoleError).not.toHaveBeenCalled();
        expect((await app.upload(own(), {login: 'ada'})).status).toBe(201);
    });

    it('says that the host refuses a file above the limit of its server', async () => {
        const app = new App();
        const body = () => failingBody(Object.assign(new Error('too large'), {status: 413}));

        await expectRefusal(await app.upload(own(), {body: body(), login: 'ada'}), 413, {
            code: 'APP_FILE_TOO_LARGE',
            message: 'The host of this app does not accept a file of this size.',
        });
        await expectRefusal(await app.read(own(), {body: body(), login: 'ada'}), 413, {
            code: 'REQUEST_TOO_LARGE',
            message: 'The request is too large',
        });

        expect(app.fileCalls).toHaveLength(0);
        expect(consoleError).not.toHaveBeenCalled();
    });

    it('names in the log what broke a body while the browser was still there', async () => {
        const app = new App();
        const body = () => failingBody(Object.assign(new Error('photo.png of ada'), {code: 'ERR_STREAM_DESTROYED'}));

        await expectRefusal(await app.upload(own(), {body: body(), login: 'ada'}), 408, {
            code: 'APP_FILE_NOT_RECEIVED',
            message: 'The file was not received completely. Please try again.',
        });
        await expectRefusal(await app.read(own(), {body: body(), login: 'ada'}), 408, {
            code: 'REQUEST_NOT_RECEIVED',
            message: 'The request was not received completely',
        });

        expect(consoleError.mock.calls).toEqual([
            ['The body of a file request for the File column "photo" of "requests" broke off: ERR_STREAM_DESTROYED'],
            ['The body of a file request broke off: ERR_STREAM_DESTROYED'],
        ]);
    });

    it('logs nothing when the body breaks off because the browser went away', async () => {
        const controller = new AbortController();
        const body = new ReadableStream<Uint8Array>({
            pull() {
                controller.abort();

                throw Object.assign(new Error('aborted'), {code: 'ECONNRESET'});
            },
        });
        const response = await new App().upload(own(), {body, login: 'ada', signal: controller.signal});

        expect(response.status).toBe(408);
        expect(consoleError).not.toHaveBeenCalled();
    });

    it('lets one person send two files and all people ten', async () => {
        const app = new App();
        const controller = new AbortController();
        const onRead = vi.fn();
        const sendTwo = (login: string) =>
            [1, 2].map(() => app.upload(own(), {body: openBody(onRead), login, signal: controller.signal}));
        const running = sendTwo('ada');

        await vi.waitFor(() => expect(onRead).toHaveBeenCalledTimes(2), WAIT);

        const third = await app.upload(own(), {body: untouchable(), login: 'ada'});

        expect(third.headers.get('retry-after')).toBe('2');

        await expectRefusal(third, 429, BUSY);

        for (const login of ['bob', 'cleo', 'dora', 'eve']) {
            running.push(...sendTwo(login));
        }

        await vi.waitFor(() => expect(onRead).toHaveBeenCalledTimes(10), WAIT);

        await expectRefusal(await app.upload(own(), {body: untouchable(), login: 'fay'}), 429, BUSY);

        controller.abort();

        await Promise.all(running);

        expect((await app.upload(own(), {login: 'fay'})).status).toBe(201);
        expect(consoleError).not.toHaveBeenCalled();
    });

    it('gives the place back after a success, a failure and a refused body', async () => {
        const app = new App('OPTIONAL', answerWell, 3);
        const failing = new App('OPTIONAL', () => errorResponse(500, 'APP_FILE_NOT_STORED', 'no'));

        for (let index = 0; index < 5; index++) {
            expect((await app.upload(own(), {login: 'ada'})).status).toBe(201);
            expect((await app.upload(own(), {body: 'abcd', login: 'ada'})).status).toBe(413);
            expect((await failing.upload(own(), {login: 'ada'})).status).toBe(502);
        }
    });

    it('stops the call to ByteChef when the browser goes away', async () => {
        const signals: AbortSignal[] = [];
        const app = new App('OPTIONAL', (_url, init) => {
            signals.push(init!.signal!);

            return new Promise((_resolve, reject) => {
                init!.signal!.addEventListener('abort', () => reject(init!.signal!.reason));
            });
        });
        const controller = new AbortController();
        const uploads = [1, 2].map(() => app.upload(own(), {login: 'ada', signal: controller.signal}));

        await vi.waitFor(() => expect(signals).toHaveLength(2), WAIT);

        controller.abort();

        await Promise.all(uploads);

        expect(signals.every((signal) => signal.aborted)).toBe(true);
        expect((await app.upload(own(), {body: null, login: 'ada'})).status).toBe(400);
        expect(consoleError).not.toHaveBeenCalled();
    });
});

describe('readFileHandler', () => {
    it.each<[string, number[], string]>([
        ['a web page', HTML, 'text/html'],
        ['an SVG', SVG, 'image/svg+xml'],
        ['a PDF', PDF, 'application/pdf'],
        ['a picture', PNG, 'image/png'],
    ])('gives %s out as an attachment without a type', async (_label, bytes, type) => {
        const app = new App('OPTIONAL', () => fileResponse(bytes, {name: 'photo.png', type}));
        const response = await app.read(own(), {login: 'ada'});

        expect(response.status).toBe(200);
        expect(response.body).toBeInstanceOf(ReadableStream);
        expect(Object.fromEntries(response.headers)).toEqual({
            'cache-control': 'no-store',
            'content-disposition': 'attachment; filename="photo.png"',
            'content-security-policy': "default-src 'none'; sandbox",
            'content-type': 'application/octet-stream',
            'cross-origin-resource-policy': 'same-origin',
            'x-content-type-options': 'nosniff',
        });
        expect([...new Uint8Array(await response.arrayBuffer())]).toEqual(bytes);
    });

    it.each<[string, number[], string]>([
        ['a web page', HTML, 'image/png'],
        ['an SVG', SVG, 'image/svg+xml'],
        ['a PDF', PDF, 'image/jpeg'],
        ['the beginning of a PNG', PNG.slice(0, 7), 'image/png'],
        ['a sound', [...WEBP.slice(0, 8), 0x57, 0x41, 0x56, 0x45], 'image/webp'],
        ['an empty file', [], 'image/png'],
    ])('does not show %s', async (_label, bytes, type) => {
        const app = new App('OPTIONAL', () => fileResponse(bytes, {type}));

        for (let index = 0; index < 5; index++) {
            await expectRefusal(await app.read(own(), {login: 'ada'}, {purpose: 'SHOW'}), 404, NOT_FOUND);
        }
    });

    it.each([
        ['JPEG', JPEG],
        ['PNG', PNG],
        ['WebP', WEBP],
    ])('shows a %s', async (_label, bytes) => {
        const app = new App('OPTIONAL', () => fileResponse(bytes));
        const response = await app.read(own(), {login: 'ada'}, {purpose: 'SHOW'});

        expect(response.status).toBe(200);
        expect(response.headers.get('content-type')).toBe('application/octet-stream');
        expect([...new Uint8Array(await response.arrayBuffer())]).toEqual(bytes);
        expect(JSON.parse(app.fileCalls[0]!.init!.body as string)).toMatchObject({purpose: 'SHOW'});
    });

    it('never passes a file on that ByteChef did not send as an attachment', async () => {
        const app = new App(
            'OPTIONAL',
            () => new Response(new Uint8Array(HTML), {headers: {'content-disposition': 'inline'}})
        );

        await expectRefusal(await app.read(own(), {login: 'ada'}), 502, FAILED);
    });

    it('reads as SAVE without a purpose, so that ByteChef lists the read', async () => {
        const app = new App();

        await app.read(own(), {login: 'ada'}, {purpose: undefined});

        expect(JSON.parse(app.fileCalls[0]!.init!.body as string)).toMatchObject({purpose: 'SAVE'});
    });

    it('takes only JSON of at most 1 KB', async () => {
        const app = new App();
        const headers = {...SAME_ORIGIN, 'content-type': 'application/json'};
        const statusOf = async (call: CallI) => {
            const response = await app.read(own(), {headers, login: 'ada', ...call});

            expect(response.headers.get('cache-control')).toBe('no-store');

            return response.status;
        };

        expect(await statusOf({body: untouchable(), headers: {...headers, 'content-type': 'text/plain'}})).toBe(415);
        expect(await statusOf({body: untouchable(), headers: {...headers, 'content-length': '1025'}})).toBe(413);
        expect(await statusOf({body: `{"key":"${'x'.repeat(1017)}"}`})).toBe(413);
        expect(await statusOf({body: `{"key":"${'x'.repeat(1014)}"}`})).toBe(404);
        expect(await statusOf({body: 'no json'})).toBe(400);
        expect(await statusOf({body: 'null'})).toBe(400);
        expect(await statusOf({body: '{"purpose":"show"}'})).toBe(400);
        expect(app.fileCalls).toHaveLength(0);
    });

    it('refuses the fifth read of one person until one ends', async () => {
        const app = new App();
        const responses = [];

        for (let index = 0; index < 4; index++) {
            responses.push(await app.read(own(), {login: 'ada'}));
        }

        const fifth = await app.read(own(), {login: 'ada'});

        expect(fifth.headers.get('retry-after')).toBe('2');

        await expectRefusal(fifth, 429, BUSY);

        await responses[0]!.arrayBuffer();

        const next = await app.read(own(), {login: 'ada'});

        expect(next.status).toBe(200);

        await responses[1]!.body!.cancel();

        expect((await app.read(own(), {login: 'ada'})).status).toBe(200);
        expect((await app.read(own(), {login: 'ada'})).status).toBe(429);
    });

    it('keeps places for people who are signed in when twelve visitors do not read', async () => {
        const app = new App();
        const options = all({visitors: true} as Partial<FileColumnI>);

        for (let index = 0; index < 12; index++) {
            expect((await app.read(options)).status).toBe(200);
        }

        await expectRefusal(await app.read(options), 429, BUSY);

        const response = await app.read(options, {login: 'ada'});

        expect([...new Uint8Array(await response.arrayBuffer())]).toEqual(PNG);
    });

    it('gives the place back after a refusal, an error and a browser that went away', async () => {
        const app = new App();
        const failing = new App('OPTIONAL', () => errorResponse(500, 'APP_FILE_NOT_READ', 'no'));

        for (let index = 0; index < 5; index++) {
            const controller = new AbortController();

            expect((await app.read(own({mayRead: () => false}), {login: 'ada'})).status).toBe(404);
            expect((await failing.read(own(), {login: 'ada'})).status).toBe(502);
            expect((await app.read(own(), {login: 'ada', signal: controller.signal})).status).toBe(200);

            controller.abort();
        }
    });

    it('stops the call to ByteChef when the browser goes away', async () => {
        const signals: AbortSignal[] = [];
        const app = new App('OPTIONAL', (_url, init) => {
            signals.push(init!.signal!);

            return new Promise((_resolve, reject) => {
                init!.signal!.addEventListener('abort', () => reject(init!.signal!.reason));
            });
        });
        const controller = new AbortController();
        const read = app.read(own(), {login: 'ada', signal: controller.signal});

        await vi.waitFor(() => expect(signals).toHaveLength(1), WAIT);

        controller.abort();

        await read;

        expect(signals[0]!.aborted).toBe(true);
        expect(consoleError).not.toHaveBeenCalled();
    });

    it('gives the place back after 20 seconds without a reader and after a mayRead that never answers', async () => {
        const app = new App();

        vi.useFakeTimers({toFake: ['clearTimeout', 'setTimeout']});

        const stuck = [1, 2].map(() => app.read(own({mayRead: () => new Promise(() => undefined)}), {login: 'ada'}));

        for (let index = 0; index < 2; index++) {
            expect((await app.read(own(), {login: 'ada'})).status).toBe(200);
        }

        expect((await app.read(own(), {login: 'ada'})).status).toBe(429);

        await vi.advanceTimersByTimeAsync(20_000);

        expect((await app.read(own(), {login: 'ada'})).status).toBe(200);
        expect((await app.read(own(), {login: 'ada'})).status).toBe(200);
        expect((await app.read(own(), {login: 'ada'})).status).toBe(429);

        await vi.advanceTimersByTimeAsync(100_000);

        for (const response of await Promise.all(stuck)) {
            expect(response.status).toBe(502);
        }

        for (let index = 0; index < 4; index++) {
            expect((await app.read(own(), {login: 'ada'})).status).toBe(200);
        }
    });

    it('names the timeout in the log when ByteChef does not answer a read within two minutes', async () => {
        const app = new App('OPTIONAL', (_url, init) => {
            return new Promise((_resolve, reject) => {
                init!.signal!.addEventListener('abort', () => reject(init!.signal!.reason));
            });
        });

        vi.useFakeTimers({toFake: ['clearTimeout', 'setTimeout']});

        const read = app.read(own(), {login: 'ada'});

        await vi.waitFor(() => expect(app.fileCalls).toHaveLength(1), WAIT);
        await vi.advanceTimersByTimeAsync(120_000);
        await expectRefusal(await read, 502, FAILED);

        expect(consoleError.mock.calls).toEqual([
            ['A file request for the File column "photo" of "requests" failed: TIMEOUT'],
        ]);
    });
});

describe('errors of ByteChef', () => {
    const both = async (answer: AnswerType) => {
        const app = new App('OPTIONAL', answer);

        return [await app.upload(own(), {login: 'ada'}), await app.read(own(), {login: 'ada'})];
    };

    it.each([
        ['APP_FILE_NOT_FOUND', 404],
        ['APP_FILE_UPLOAD_NOT_FOUND', 409],
        ['APP_FILE_TOO_LARGE', 413],
        ['APP_FILE_EMPTY', 400],
        ['APP_FILE_NAME_INVALID', 400],
        ['APP_FILE_NOT_RECEIVED', 400],
        ['APP_FILE_SPACE_EXCEEDED', 507],
    ])('passes %s on with its text', async (code, status) => {
        const message = code === 'APP_FILE_NOT_FOUND' ? NOT_FOUND.message : `The text of ${code}`;

        for (const response of await both(() => errorResponse(status, code, message))) {
            expect(response.headers.get('retry-after')).toBeNull();

            await expectRefusal(response, status, {code, message});
        }

        expect(consoleError).not.toHaveBeenCalled();
    });

    it.each([
        ['17', '17'],
        [undefined, '2'],
    ])('passes APP_CALL_LIMIT_EXCEEDED on with Retry-After %s', async (retryAfter, expected) => {
        const headers: Record<string, string> = retryAfter ? {'retry-after': retryAfter} : {};
        const message = 'Too many files are being uploaded. Try again in a moment.';

        for (const response of await both(() => errorResponse(429, 'APP_CALL_LIMIT_EXCEEDED', message, headers))) {
            expect(response.headers.get('retry-after')).toBe(expected);

            await expectRefusal(response, 429, {code: 'APP_CALL_LIMIT_EXCEEDED', message});
        }
    });

    it.each(['APP_USER_REQUIRED', 'APP_USER_TOKEN_INVALID'])('asks to sign in after %s', async (code) => {
        for (const response of await both(() => errorResponse(401, code, 'token of ada'))) {
            await expectRefusal(response, 401, {code, message: SIGN_IN.message});
        }

        expect(consoleError).not.toHaveBeenCalled();
    });

    it.each<[string, AnswerType]>([
        ['APP_DISABLED', () => errorResponse(403, 'APP_DISABLED', 'secret-app-key requests ada 5')],
        [
            'APP_OPERATION_NOT_ALLOWED',
            () => errorResponse(403, 'APP_OPERATION_NOT_ALLOWED', 'secret-app-key requests ada 5'),
        ],
        ['APP_USER_FORBIDDEN', () => errorResponse(403, 'APP_USER_FORBIDDEN', 'secret-app-key requests ada 5')],
        ['UNAUTHORIZED', () => errorResponse(401, 'UNAUTHORIZED', 'secret-app-key requests ada 5')],
        ['HTTP_ERROR', () => new Response('secret-app-key', {status: 413})],
        ['UNKNOWN', () => errorResponse(500, 'row 5\nof photo.png', 'secret-app-key')],
        [
            'NETWORK_ERROR',
            () => {
                throw new TypeError('fetch failed for requests ada 5');
            },
        ],
    ])('keeps %s out of the browser and names it once in the log', async (code, answer) => {
        for (const response of await both(answer)) {
            await expectRefusal(response, 502, FAILED);
        }

        expect(consoleError.mock.calls).toEqual([
            [`A file request for the File column "photo" of "requests" failed: ${code}`],
            [`A file request for the File column "photo" of "requests" failed: ${code}`],
        ]);
    });

    it('names no column when a request fails before its column is known', async () => {
        const request = new Request(`${APP}/api/files/uploads`);
        const bytechef = {context: {get: () => Promise.reject(new TypeError('ada'))}};
        const context = {bytechef} as unknown as BytechefAuthContextI;

        await expectRefusal(await handlers.fileLimitHandler(own())({context, request}), 502, FAILED);

        expect(consoleError.mock.calls).toEqual([['A file request failed: TypeError']]);
    });
});
