import {afterEach, describe, expect, it, vi} from 'vitest';

import {jsonResponse, lastRequest, mockFetch} from '../test/mockFetch';
import {DEFAULT_TIMEOUT_MS} from './config';
import {BytechefAppError, isSignInRequired} from './errors';
import {createRequester} from './request';
import {createTablesApi, type TableCalls, type TablesApi} from './tables';

const LARGE_ID = '9007199254740993';
const page = {rows: [{customer: null, id: 12, title: 'Laptop'}], total: 1};
const summary = {
    groups: [{keys: {customer: {id: 5, label: 'Ana'}}, values: {total: LARGE_ID}}],
    isTruncated: false,
    timeZone: 'UTC',
};
const options = {isTruncated: false, options: [{id: LARGE_ID, label: 'Ana', values: {}}]};
const upload = {isPicture: true, name: 'cat.png', size: 3, type: 'image/png', uploadId: 'upload-1'};
const FILE_HEADERS = {
    'cache-control': 'no-store',
    'content-disposition': `attachment; filename="cat.png"; filename*=UTF-8''cat.png`,
    'content-security-policy': "default-src 'none'; sandbox",
    'content-type': 'image/png',
    'cross-origin-resource-policy': 'same-origin',
    'x-content-type-options': 'nosniff',
};

type TableCall = [name: string, call: (tables: TableCalls) => Promise<unknown>, answer: unknown];

const ANSWERED_CALLS: TableCall[] = [
    ['list', (tables) => tables.list('orders'), page],
    ['insert', (tables) => tables.insert('orders', {title: 'Desk'}), {id: 12}],
    ['update', (tables) => tables.update('orders', 12, {title: 'Desk'}), {id: 12}],
    ['summarize', (tables) => tables.summarize('orders', {measures: [{function: 'COUNT', name: 'rows'}]}), summary],
    ['options', (tables) => tables.options('orders', {column: 'customer'}), options],
    ['uploadFile', (tables) => tables.uploadFile('orders', 'photo', new File(['a'], 'a.txt')), upload],
];

const ALL_CALLS: TableCall[] = [
    ...ANSWERED_CALLS,
    ['delete', (tables) => tables.delete('orders', 12), undefined],
    ['getFile', (tables) => tables.getFile('orders', 12, 'photo'), undefined],
];

function tablesWith(...responses: Parameters<typeof mockFetch>) {
    const {calls, fetch} = mockFetch(...responses);
    const config = {
        appKey: 'key-secret',
        baseUrl: 'https://bc.example',
        fetch,
        timeoutMs: 30_000,
        userToken: 'token-secret',
    };

    return {calls, tables: createTablesApi(createRequester(() => config))};
}

describe('tables', () => {
    it('has no call that leaves out whose rows it means', () => {
        const {tables} = tablesWith(jsonResponse());

        expect(Object.keys(tables).sort()).toEqual(['all', 'describe', 'own']);
    });
});

describe.each([
    ['own', 'OWN'],
    ['all', 'ALL'],
] as const)('tables.%s', (name, rows) => {
    const address = 'https://bc.example/api/app/v1/tables';

    function callsWith(...responses: Parameters<typeof mockFetch>) {
        const {calls, tables} = tablesWith(...responses);

        return {calls, tableCalls: tables[name]};
    }

    it('lists rows by the query, which is the whole body', async () => {
        const {calls, tableCalls} = callsWith(jsonResponse({body: page}));
        const query = {
            conditions: [[{column: 'title', operation: 'EQUALS', value: 'Laptop'}]],
            limit: 7,
            offset: 14,
            sorts: [{column: 'amount', direction: 'DESC'}],
        } as const;

        await expect(tableCalls.list('orders', query)).resolves.toEqual(page);

        const sent = lastRequest(calls);

        expect(sent.method).toBe('POST');
        expect(sent.url).toBe(`${address}/orders/rows/query?rows=${rows}`);
        expect(sent.headers.get('content-type')).toBe('application/json');
        expect(JSON.parse(sent.body as string)).toEqual(query);
    });

    it('sends an empty object when it lists without a query', async () => {
        const {calls, tableCalls} = callsWith(jsonResponse({body: page}));

        await tableCalls.list('orders');

        expect(lastRequest(calls).body).toBe('{}');
    });

    it('takes a query without a limit and an offset', async () => {
        const {calls, tableCalls} = callsWith(jsonResponse({body: page}));

        await tableCalls.list('orders', {sorts: [{column: 'title', direction: 'ASC'}]});

        expect(JSON.parse(lastRequest(calls).body as string)).toEqual({
            sorts: [{column: 'title', direction: 'ASC'}],
        });
    });

    it('inserts a row', async () => {
        const row = {customer: {id: 5, label: 'Ana', values: {}}, id: LARGE_ID, title: 'Desk'};
        const {calls, tableCalls} = callsWith(jsonResponse({body: row, status: 201}));

        await expect(tableCalls.insert('orders', {customer: 5, title: 'Desk'})).resolves.toEqual(row);

        const sent = lastRequest(calls);

        expect(sent.method).toBe('POST');
        expect(sent.url).toBe(`${address}/orders/rows?rows=${rows}`);
        expect(JSON.parse(sent.body as string)).toEqual({values: {customer: 5, title: 'Desk'}});
    });

    it('updates a row', async () => {
        const {calls, tableCalls} = callsWith(jsonResponse({body: {id: 12}}));

        await expect(tableCalls.update('orders', 12, {customer: null})).resolves.toEqual({id: 12});

        const sent = lastRequest(calls);

        expect(sent.method).toBe('PATCH');
        expect(sent.url).toBe(`${address}/orders/rows/12?rows=${rows}`);
        expect(JSON.parse(sent.body as string)).toEqual({values: {customer: null}});
    });

    it('deletes a row and accepts the empty 204', async () => {
        const {calls, tableCalls} = callsWith(new Response(null, {status: 204}));

        await expect(tableCalls.delete('orders', 12)).resolves.toBeUndefined();

        const sent = lastRequest(calls);

        expect(sent.method).toBe('DELETE');
        expect(sent.url).toBe(`${address}/orders/rows/12?rows=${rows}`);
        expect(sent.body).toBeUndefined();
        expect(sent.headers.has('content-type')).toBe(false);
    });

    it('summarizes rows', async () => {
        const {calls, tableCalls} = callsWith(jsonResponse({body: summary}));
        const query = {
            groupBy: [{column: 'customer'}],
            measures: [{column: 'amount', function: 'SUM', name: 'total'}],
            timeZone: 'Europe/Zagreb',
        } as const;

        await expect(tableCalls.summarize('orders', query)).resolves.toEqual(summary);

        const sent = lastRequest(calls);

        expect(sent.method).toBe('POST');
        expect(sent.url).toBe(`${address}/orders/summary?rows=${rows}`);
        expect(JSON.parse(sent.body as string)).toEqual(query);
    });

    it('lists the rows a link may point to', async () => {
        const {calls, tableCalls} = callsWith(jsonResponse({body: options}));

        await expect(tableCalls.options('orders', {column: 'customer', search: 'an'})).resolves.toEqual(options);

        const sent = lastRequest(calls);

        expect(sent.method).toBe('POST');
        expect(sent.url).toBe(`${address}/orders/options?rows=${rows}`);
        expect(JSON.parse(sent.body as string)).toEqual({column: 'customer', search: 'an'});
    });

    it('uploads the bytes of a file unchanged and never as their own type', async () => {
        const {calls, tableCalls} = callsWith(jsonResponse({body: upload, status: 201}));
        const file = new File([Uint8Array.of(0, 255, 10)], 'cat.png', {type: 'image/png'});

        await expect(tableCalls.uploadFile('a/b', 'photo & more', file)).resolves.toEqual(upload);

        const sent = lastRequest(calls);

        expect(sent.method).toBe('POST');
        expect(sent.url).toBe(`${address}/a%2Fb/uploads?column=photo+%26+more&rows=${rows}`);
        expect(sent.headers.get('content-type')).toBe('application/octet-stream');
        expect(sent.headers.get('x-bytechef-file-name')).toBe('cat.png');
        expect([...new Uint8Array(await new Response(sent.body).arrayBuffer())]).toEqual([0, 255, 10]);
    });

    it('reads a file with its bytes and only the headers a browser needs', async () => {
        const {calls, tableCalls} = callsWith(
            new Response(Uint8Array.of(0, 255, 10), {
                headers: {...FILE_HEADERS, 'content-length': '3', 'set-cookie': 'a=b', 'x-other': '1'},
            })
        );
        const response = await tableCalls.getFile('orders', 12, 'photo');
        const sent = lastRequest(calls);

        expect(sent.method).toBe('POST');
        expect(sent.url).toBe(`${address}/orders/files?rows=${rows}`);
        expect(sent.headers.get('content-type')).toBe('application/json');
        expect(JSON.parse(sent.body as string)).toEqual({column: 'photo', rowId: 12});
        expect(response).toBeInstanceOf(Response);
        expect(response.status).toBe(200);
        expect(Object.fromEntries(response.headers)).toEqual(FILE_HEADERS);
        expect([...new Uint8Array(await response.arrayBuffer())]).toEqual([0, 255, 10]);
    });
});

describe('tables.describe', () => {
    it('GETs /tables without saying whose rows', async () => {
        const table = {
            available: true,
            columns: {title: 'STRING'},
            links: {},
            needsUser: true,
            operations: ['READ'],
            rows: 'OWN',
            tableKey: 'orders',
            writableColumns: [],
        };
        const {calls, tables} = tablesWith(jsonResponse({body: [table]}));

        await expect(tables.describe()).resolves.toEqual([table]);
        expect(lastRequest(calls).method).toBe('GET');
        expect(lastRequest(calls).url).toBe('https://bc.example/api/app/v1/tables');
    });

    it('rejects an answer that is not a list', async () => {
        const {tables} = tablesWith(jsonResponse({body: {}}));

        await expect(tables.describe()).rejects.toMatchObject({code: 'INVALID_RESPONSE', status: 200});
    });
});

describe('keys and row ids in the address', () => {
    it('encodes the key and the row id', async () => {
        const {calls, tables} = tablesWith(jsonResponse({body: {id: 1}}));

        await tables.all.update('a b/c?d', '1/2?rows=ALL', {});

        expect(lastRequest(calls).url).toBe(
            'https://bc.example/api/app/v1/tables/a%20b%2Fc%3Fd/rows/1%2F2%3Frows%3DALL?rows=ALL'
        );
    });

    it('keeps a row id that JavaScript cannot hold as the text it came as', async () => {
        const {calls, tables} = tablesWith(jsonResponse({body: {id: LARGE_ID}}), new Response(null, {status: 204}));

        await tables.own.update('orders', LARGE_ID, {});

        expect(lastRequest(calls).url).toBe(`https://bc.example/api/app/v1/tables/orders/rows/${LARGE_ID}?rows=OWN`);

        await tables.own.delete('orders', LARGE_ID);

        expect(lastRequest(calls).url).toBe(`https://bc.example/api/app/v1/tables/orders/rows/${LARGE_ID}?rows=OWN`);
    });

    it.each([Number(LARGE_ID), -Number(LARGE_ID), 1.5, NaN, Infinity])(
        'refuses the number %d as a row id and sends nothing',
        async (rowId) => {
            const {calls, tables} = tablesWith(jsonResponse({body: {id: 1}}));

            await expect(tables.own.update('orders', rowId, {})).rejects.toBeInstanceOf(RangeError);
            await expect(tables.own.delete('orders', rowId)).rejects.toBeInstanceOf(RangeError);
            expect(calls).toHaveLength(0);
        }
    );

    it.each(['', '.', '..'])('refuses "%s" as a key or a row id, which would change the address', async (segment) => {
        const {calls, tables} = tablesWith(jsonResponse({body: {id: 1}}));

        await expect(tables.all.list(segment)).rejects.toMatchObject({code: 'INVALID_PATH'});
        await expect(tables.all.update('orders', segment, {})).rejects.toMatchObject({code: 'INVALID_PATH'});
        await expect(tables.all.delete('orders', segment)).rejects.toMatchObject({code: 'INVALID_PATH'});
        expect(calls).toHaveLength(0);
    });
});

describe('keys and row ids of plain JavaScript', () => {
    it.each([[['..']], [[]], [['orders']], [null], [undefined], [{}]])(
        'refuses %j as a key or a row id and sends nothing',
        async (value) => {
            const segment = value as unknown as string;
            const {calls, tables} = tablesWith(jsonResponse({body: {id: 1}}));

            await expect(tables.all.list(segment)).rejects.toMatchObject({code: 'INVALID_PATH'});
            await expect(tables.all.update('orders', segment, {})).rejects.toMatchObject({code: 'INVALID_PATH'});
            await expect(tables.all.delete('orders', segment)).rejects.toMatchObject({code: 'INVALID_PATH'});
            expect(calls).toHaveLength(0);
        }
    );
});

describe('numbers in values and conditions', () => {
    const large = Number(LARGE_ID);
    const inexactCalls: Array<[string, (tables: TablesApi) => Promise<unknown>]> = [
        ['a value of an insert', ({own}) => own.insert('orders', {customer: large})],
        ['a value of an update', ({own}) => own.update('orders', 1, {customer: large})],
        ['a value that is not a number', ({own}) => own.insert('orders', {amount: NaN})],
        ['an infinite value', ({own}) => own.insert('orders', {amount: -Infinity})],
        [
            'a condition of a list',
            ({all}) => all.list('orders', {conditions: [[{column: 'id', operation: 'EQUALS', value: large}]]}),
        ],
        [
            'one of the values of a condition',
            ({all}) => all.list('orders', {conditions: [[{column: 'id', operation: 'IN', value: [1, large]}]]}),
        ],
        [
            'a condition of a summary',
            ({all}) =>
                all.summarize('orders', {
                    conditions: [[{column: 'customer', operation: 'EQUALS', value: large}]],
                    measures: [{function: 'COUNT', name: 'rows'}],
                }),
        ],
    ];

    it.each(inexactCalls)('refuses %s that is not exact and sends nothing', async (_name, call) => {
        const {calls, tables} = tablesWith(jsonResponse({body: {id: 1}}));

        await expect(call(tables)).rejects.toBeInstanceOf(RangeError);
        expect(calls).toHaveLength(0);
    });

    it('names the column of the number', async () => {
        const {tables} = tablesWith(jsonResponse({body: {id: 1}}));

        await expect(tables.own.insert('orders', {customer: large})).rejects.toThrow(/'customer'.*as text/);
    });

    it('sends exact numbers and large numbers as text unchanged', async () => {
        const {calls, tables} = tablesWith(jsonResponse({body: {id: 1}}));

        await tables.own.insert('orders', {
            amount: 12.5,
            customer: LARGE_ID,
            done: false,
            note: null,
            ordered_at: new Date('2026-12-24T10:15:30Z'),
            rank: Number.MAX_SAFE_INTEGER,
        });

        expect(lastRequest(calls).body).toBe(
            '{"values":{"amount":12.5,"customer":"9007199254740993","done":false,"note":null,"ordered_at":"2026-12-24T10:15:30.000Z","rank":9007199254740991}}'
        );
    });
});

describe('an answer that is not the one of the call', () => {
    const wrongAnswers: Array<[string, unknown, (tables: TableCalls) => Promise<unknown>]> = [
        ['a page without rows', {total: 1}, (tables) => tables.list('orders')],
        ['a page without a total', {rows: []}, (tables) => tables.list('orders')],
        ['a page with a total that is text', {rows: [], total: LARGE_ID}, (tables) => tables.list('orders')],
        ['a page with a row without an id', {rows: [{title: 'a'}], total: 1}, (tables) => tables.list('orders')],
        ['a page with a row with an empty id', {rows: [{id: ''}], total: 1}, (tables) => tables.list('orders')],
        ['a page with a null row', {rows: [null], total: 1}, (tables) => tables.list('orders')],
        ['an inserted row without an id', {title: 'a'}, (tables) => tables.insert('orders', {})],
        ['an updated row without an id', {title: 'a'}, (tables) => tables.update('orders', 1, {})],
        ['a summary without groups', {isTruncated: false, timeZone: 'UTC'}, ANSWERED_CALLS[3]![1]],
        ['a summary with a group without values', {...summary, groups: [{keys: {}}]}, ANSWERED_CALLS[3]![1]],
        ['a summary with a group without keys', {...summary, groups: [{values: {}}]}, ANSWERED_CALLS[3]![1]],
        ['a summary that does not say if it is cut', {groups: [], timeZone: 'UTC'}, ANSWERED_CALLS[3]![1]],
        ['options without options', {isTruncated: false}, ANSWERED_CALLS[4]![1]],
        ['options without an id', {isTruncated: false, options: [{label: 'a'}]}, ANSWERED_CALLS[4]![1]],
        ['options that do not say if they are cut', {options: []}, ANSWERED_CALLS[4]![1]],
        ['an upload without an uploadId', {...upload, uploadId: undefined}, ANSWERED_CALLS[5]![1]],
        ['an upload with an empty uploadId', {...upload, uploadId: ''}, ANSWERED_CALLS[5]![1]],
        ['an upload that does not say if it is a picture', {...upload, isPicture: 'yes'}, ANSWERED_CALLS[5]![1]],
    ];

    it.each(wrongAnswers)('rejects %s with INVALID_RESPONSE', async (_name, answer, call) => {
        const {tables} = tablesWith(jsonResponse({body: answer}));

        await expect(call(tables.all)).rejects.toMatchObject({code: 'INVALID_RESPONSE', status: 200});
    });

    it('rejects an id that the answer holds as a rounded number', async () => {
        const {tables} = tablesWith(jsonResponse({text: `{"rows":[{"id":${LARGE_ID}}],"total":1}`}));

        await expect(tables.all.list('orders')).rejects.toMatchObject({code: 'INVALID_RESPONSE'});
    });

    it.each(ALL_CALLS)('%s rejects a page of a proxy with INVALID_RESPONSE', async (_name, call) => {
        const {tables} = tablesWith(
            jsonResponse({headers: {'content-type': 'text/html'}, text: '<!doctype html><html></html>'})
        );

        await expect(call(tables.own)).rejects.toMatchObject({code: 'INVALID_RESPONSE', status: 200});
    });

    it.each(ALL_CALLS)('%s rejects an empty 200 with INVALID_RESPONSE', async (_name, call) => {
        const {tables} = tablesWith(new Response(null, {status: 200}));

        await expect(call(tables.own)).rejects.toMatchObject({code: 'INVALID_RESPONSE', status: 200});
    });

    it.each(ALL_CALLS)('%s rejects a 200 with an error in it with INVALID_RESPONSE', async (_name, call) => {
        const {tables} = tablesWith(jsonResponse({body: {code: 'BLOCKED', message: 'no'}}));

        await expect(call(tables.own)).rejects.toMatchObject({code: 'INVALID_RESPONSE', status: 200});
    });

    it('names the path and what is missing', async () => {
        const {tables} = tablesWith(jsonResponse({body: {rows: []}}));

        await expect(tables.own.list('orders')).rejects.toThrow(
            'ByteChef answered 200 to /tables/orders/rows/query without rows with their ids and a total; check that BYTECHEF_URL points at the ByteChef server'
        );
    });
});

describe('errors of table calls', () => {
    it.each(ALL_CALLS)('%s says that a sign-in is required without a signed-in person', async (_name, call) => {
        const {tables} = tablesWith(
            jsonResponse({
                body: {code: 'APP_USER_REQUIRED', message: "The data table 'orders' needs a signed-in person."},
                status: 401,
            })
        );
        const error = await call(tables.own).catch((caught: unknown) => caught);

        expect(error).toBeInstanceOf(BytechefAppError);
        expect(error).toMatchObject({
            code: 'APP_USER_REQUIRED',
            message: "The data table 'orders' needs a signed-in person.",
            status: 401,
        });
        expect(isSignInRequired(error)).toBe(true);
    });

    it('does not take a call for the wrong kind of rows for a missing sign-in', async () => {
        const {tables} = tablesWith(
            jsonResponse({body: {code: 'APP_DATA_TABLE_REQUEST_INVALID', message: 'Ask for rows=OWN.'}, status: 400})
        );
        const error = await tables.all.list('orders').catch((caught: unknown) => caught);

        expect(error).toMatchObject({code: 'APP_DATA_TABLE_REQUEST_INVALID', status: 400});
        expect(isSignInRequired(error)).toBe(false);
    });

    it('says how long to wait after too many calls', async () => {
        const {calls, tables} = tablesWith(
            jsonResponse({
                body: {code: 'APP_CALL_LIMIT_EXCEEDED', message: 'Too many calls, try again later'},
                headers: {'retry-after': '12'},
                status: 429,
            })
        );

        await expect(tables.all.list('products')).rejects.toMatchObject({
            code: 'APP_CALL_LIMIT_EXCEEDED',
            retryAfterSeconds: 12,
        });
        expect(calls).toHaveLength(1);
    });

    it.each<[string, (tables: TableCalls, signal: AbortSignal) => Promise<unknown>]>([
        ['delete', (tables, signal) => tables.delete('orders', 12, {signal})],
        ['getFile', (tables, signal) => tables.getFile('orders', 12, 'photo', {signal})],
        ['insert', (tables, signal) => tables.insert('orders', {}, {signal})],
        ['list', (tables, signal) => tables.list('orders', {}, {signal})],
        ['options', (tables, signal) => tables.options('orders', {column: 'customer'}, {signal})],
        ['summarize', (tables, signal) => tables.summarize('orders', {measures: []}, {signal})],
        ['update', (tables, signal) => tables.update('orders', 12, {}, {signal})],
        [
            'uploadFile',
            (tables, signal) => tables.uploadFile('orders', 'photo', new Blob(['a']), {name: 'a.txt', signal}),
        ],
    ])('%s is ABORTED by the signal', async (_name, call) => {
        const controller = new AbortController();
        const {tables} = tablesWith(
            (_input, init) =>
                new Promise((_resolve, reject) => {
                    init?.signal?.addEventListener('abort', () => reject(init.signal!.reason));
                    queueMicrotask(() => controller.abort());
                })
        );

        await expect(call(tables.own, controller.signal)).rejects.toMatchObject({code: 'ABORTED'});
    });

    it('passes the signal of describe on', async () => {
        const {calls, tables} = tablesWith(jsonResponse({body: []}));

        await expect(tables.describe({signal: AbortSignal.abort()})).rejects.toMatchObject({code: 'ABORTED'});
        expect(calls).toHaveLength(0);
    });

    it.each([
        ['an error answer', jsonResponse({body: {code: 'X', message: 'no'}, status: 400})],
        ['an answer that is not JSON', jsonResponse({text: '<html>'})],
        ['a wrong answer', jsonResponse({body: {}})],
        ['a failed connection', new TypeError('fetch failed')],
    ])('keeps the key and the token out of %s', async (_name, response) => {
        const {tables} = tablesWith(response);
        const error = (await tables.own.list('orders').catch((caught: unknown) => caught)) as Error;
        const text = [error.message, error.stack, JSON.stringify(error), String(error.cause)].join('\n');

        expect(text).not.toContain('key-secret');
        expect(text).not.toContain('token-secret');
    });
});

describe('files', () => {
    const fileCalls: Array<[string, (tables: TableCalls, signal?: AbortSignal) => Promise<unknown>]> = [
        ['getFile', (tables, signal) => tables.getFile('orders', 12, 'photo', {signal})],
        ['uploadFile', (tables, signal) => tables.uploadFile('orders', 'photo', new File(['a'], 'a.txt'), {signal})],
    ];

    afterEach(() => {
        vi.useRealTimers();
    });

    it.each([
        ['letters and signs outside of ASCII', 'Grün 🐱.png', 'Gr%C3%BCn%20%F0%9F%90%B1.png'],
        ['a line break', 'a\r\nX-Evil: 1.png', 'a%0D%0AX-Evil%3A%201.png'],
        ['half of a character', 'a\ud83d.png', 'a%EF%BF%BD.png'],
    ])('sends a name with %s in the header', async (_name, name, expected) => {
        const {calls, tables} = tablesWith(jsonResponse({body: upload, status: 201}));

        await tables.own.uploadFile('orders', 'photo', new File(['a'], 'other.png'), {name});

        expect(lastRequest(calls).headers.get('x-bytechef-file-name')).toBe(expected);

        await tables.own.uploadFile('orders', 'photo', new Blob(['a']), {name});

        expect(lastRequest(calls).headers.get('x-bytechef-file-name')).toBe(expected);
    });

    it.each([
        ['a Blob without a name', new Blob(['a']), {}],
        ['bytes that are not a Blob', Uint8Array.of(1) as unknown as Blob, {name: 'a.txt'}],
    ])('refuses %s and sends nothing', async (_name, file, uploadOptions) => {
        const {calls, tables} = tablesWith(jsonResponse({body: upload, status: 201}));

        await expect(tables.own.uploadFile('orders', 'photo', file, uploadOptions)).rejects.toThrow(
            new TypeError('Pass a File, or a Blob together with the name option')
        );
        expect(calls).toHaveLength(0);
    });

    it('sends a row id as it came, and a purpose only when there is one', async () => {
        const {calls, tables} = tablesWith(new Response('a', {headers: FILE_HEADERS}));

        await tables.all.getFile('orders', LARGE_ID, 'photo', {purpose: 'SHOW'});

        expect(lastRequest(calls).body).toBe(`{"column":"photo","purpose":"SHOW","rowId":"${LARGE_ID}"}`);

        await tables.all.getFile('orders', 12, 'photo');

        expect(lastRequest(calls).body).toBe('{"column":"photo","rowId":12}');
    });

    it.each([Number(LARGE_ID), 1.5, NaN])('refuses the number %d as the row of a file', async (rowId) => {
        const {calls, tables} = tablesWith(new Response('a', {headers: FILE_HEADERS}));

        await expect(tables.all.getFile('orders', rowId, 'photo')).rejects.toBeInstanceOf(RangeError);
        expect(calls).toHaveLength(0);
    });

    it.each([
        ['content-disposition', undefined],
        ['content-disposition', 'inline; filename="attachment"'],
        ['content-disposition', 'attachments'],
        ['content-security-policy', undefined],
        ['content-security-policy', ' '],
        ['x-content-type-options', undefined],
        ['x-content-type-options', 'none'],
    ])('rejects a file whose %s is %s without telling what it holds', async (name, value) => {
        const headers = new Headers(FILE_HEADERS);

        if (value === undefined) {
            headers.delete(name);
        } else {
            headers.set(name, value);
        }

        const {tables} = tablesWith(new Response('content-secret', {headers}));
        const error = (await tables.own.getFile('orders', 12, 'photo').catch((caught: unknown) => caught)) as Error;

        expect(error).toMatchObject({code: 'INVALID_RESPONSE', status: 200});
        expect([error.message, JSON.stringify(error), String(error.cause)].join('\n')).not.toContain('content-secret');
    });

    it('accepts protective headers that a proxy sent a second time', async () => {
        const headers = {...FILE_HEADERS, 'x-content-type-options': 'nosniff, nosniff'};
        const {tables} = tablesWith(new Response('a', {headers}));

        await expect(tables.own.getFile('orders', 12, 'photo')).resolves.toBeInstanceOf(Response);
    });

    it.each(fileCalls)('%s says how long to wait and sends nothing a second time', async (_name, call) => {
        const {calls, tables} = tablesWith(
            jsonResponse({
                body: {code: 'APP_CALL_LIMIT_EXCEEDED', message: 'Too many files'},
                headers: {'retry-after': '17'},
                status: 429,
            })
        );

        await expect(call(tables.own)).rejects.toMatchObject({
            code: 'APP_CALL_LIMIT_EXCEEDED',
            message: 'Too many files',
            retryAfterSeconds: 17,
            status: 429,
        });
        expect(calls).toHaveLength(1);
    });

    it.each(fileCalls)('%s gives HTTP_ERROR for a 408 of the server itself', async (_name, call) => {
        const {tables} = tablesWith(new Response('<html>', {status: 408}));

        await expect(call(tables.own)).rejects.toMatchObject({code: 'HTTP_ERROR', status: 408});
    });

    it.each(fileCalls)('%s is ABORTED by the signal while the answer arrives', async (_name, call) => {
        const controller = new AbortController();
        const signals: Array<AbortSignal | null | undefined> = [];
        const {tables} = tablesWith((_input, init) => {
            signals.push(init?.signal);

            setTimeout(() => controller.abort(), 5);

            return new Response(new ReadableStream({start() {}}), {headers: FILE_HEADERS});
        });

        await expect(call(tables.own, controller.signal)).rejects.toMatchObject({code: 'ABORTED'});
        expect(signals).toHaveLength(1);
        expect(signals[0]!.aborted).toBe(true);
    });

    it.each<[string, (tables: TableCalls) => Promise<unknown>, number]>([
        ...fileCalls.map(([name, call]) => [name, call, 130_000] as [string, typeof call, number]),
        ['list', (tables) => tables.list('orders'), 70_000],
    ])('%s gives up while the answer arrives, after its own time', async (_name, call, expected) => {
        vi.useFakeTimers();

        const {fetch} = mockFetch(() => new Response(new ReadableStream({start() {}}), {headers: FILE_HEADERS}));
        const config = {appKey: 'key-1', baseUrl: 'https://bc.example', fetch, timeoutMs: DEFAULT_TIMEOUT_MS};
        const settled = vi.fn();
        const pending = call(createTablesApi(createRequester(() => config)).own).catch(settled);

        await vi.advanceTimersByTimeAsync(expected - 1);

        expect(settled).not.toHaveBeenCalled();

        await vi.advanceTimersByTimeAsync(1);
        await pending;

        expect(settled).toHaveBeenCalledWith(expect.objectContaining({code: 'TIMEOUT'}));
    });
});

describe('files in values', () => {
    const values = {
        cleared: null,
        customer: 5,
        location: {name: 'a', url: 'https://x.example'},
        photo: upload,
        scan: {id: 7, isPicture: false, name: 'a.pdf', size: 1, type: 'application/pdf'},
        strange: {id: 7, uploadId: 'upload-2'},
    };

    it.each<[string, (tables: TableCalls) => Promise<unknown>]>([
        ['insert', (tables) => tables.insert('orders', values)],
        ['update', (tables) => tables.update('orders', 12, values)],
    ])('%s sends only the uploadId of an upload and leaves everything else', async (_name, call) => {
        const {calls, tables} = tablesWith(jsonResponse({body: {id: 12}}));
        const before = structuredClone(values);

        await call(tables.own);

        expect(JSON.parse(lastRequest(calls).body as string)).toEqual({
            values: {...before, photo: {uploadId: 'upload-1'}},
        });
        expect(values).toEqual(before);
    });
});
