import {describe, expect, it} from 'vitest';

import {createSampleBackend} from '../createSampleBackend';
import {NOT_AVAILABLE_CODE, NOT_AVAILABLE_MESSAGE, isNotAvailableError} from '../sampleErrors';

import type {CallRequestI} from '../../worker/protocol';
import type {SampleBackendOptionsI} from '../createSampleBackend';
import type {SampleTableI} from '../sampleTypes';

interface ListAnswerI {
    rows: Record<string, unknown>[];
    total: number;
}

const ALL_OPERATIONS: SampleTableI['operations'] = ['READ', 'CREATE', 'UPDATE', 'DELETE'];
const NOW = new Date('2027-01-02T10:00:00Z');

const TASKS: SampleTableI = {
    columns: {
        active: 'BOOLEAN',
        amount: 'NUMBER',
        created_at: 'DATE_TIME',
        customer: 'LINK',
        due_date: 'DATE',
        email: 'STRING',
        photo: 'FILE',
        quantity: 'INTEGER',
        status: 'STRING',
        title: 'STRING',
    },
    key: 'tasks',
    links: {customer: {columns: {city: 'STRING'}, labelColumn: 'name', tableName: 'dt_customers'}},
    operations: ALL_OPERATIONS,
    ownerColumn: null,
    serverSetColumns: [],
    tableName: 'dt_tasks',
    writableColumns: ['customer', 'photo', 'title'],
};

const NOTES: SampleTableI = {
    columns: {text: 'STRING'},
    key: 'notes',
    operations: ALL_OPERATIONS,
    ownerColumn: 'owner_id',
    serverSetColumns: ['created_at', 'created_by', 'owner_id'],
    tableName: 'dt_notes',
    writableColumns: ['text'],
};

function createBackend(options: Partial<SampleBackendOptionsI> = {}) {
    return createSampleBackend({
        appId: 7,
        now: () => NOW,
        tables: [TASKS, NOTES],
        user: {id: 5, login: 'ana@example.com', name: 'Ana Horvat'},
        workflowDelay: 0,
        workflows: [
            {key: 'report', name: 'Report', outputSchema: '{"type":"object","properties":{"id":{"type":"integer"}}}'},
        ],
        ...options,
    });
}

async function listRows(options: Partial<SampleBackendOptionsI> = {}, key = 'tasks') {
    const {sendCall} = createBackend(options);

    return (await sendCall({key, method: 'list'})) as ListAnswerI;
}

describe('the made up rows', () => {
    it('gives every table twelve rows with a fitting value in every column', async () => {
        const {rows, total} = await listRows();

        expect(total).toBe(12);
        expect(rows.map(({id}) => id)).toEqual([1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12]);

        for (const row of rows) {
            expect(row).toEqual({
                active: expect.any(Boolean),
                amount: expect.any(Number),
                created_at: expect.stringMatching(/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\dZ$/),
                customer: {
                    id: expect.any(Number),
                    label: expect.stringMatching(/./),
                    values: {city: expect.stringMatching(/./)},
                },
                due_date: expect.stringMatching(/^\d{4}-\d\d-\d\d$/),
                email: expect.stringMatching(/^[a-z]+\.[a-z]+@example\.com$/),
                id: expect.any(Number),
                photo: null,
                quantity: expect.any(Number),
                status: expect.stringMatching(/^(open|in progress|done)$/),
                title: expect.stringMatching(/./),
            });
            expect(String(row.created_at) < NOW.toISOString()).toBe(true);
        }

        expect(new Set(rows.map(({title}) => title)).size).toBe(12);
        expect(new Set(rows.map(({active}) => active)).size).toBe(2);
    });

    it('gives the same rows for the same app and other rows for another app', async () => {
        const answer = await listRows();

        expect(await listRows()).toEqual(answer);
        expect(await listRows({appId: 8})).not.toEqual(answer);
    });

    it('keeps the rows of every backend apart and never hands out its own objects', async () => {
        const {sendCall} = createBackend();

        const answer = (await sendCall({key: 'tasks', method: 'list'})) as ListAnswerI;

        answer.rows[0].title = 'changed';

        await sendCall({key: 'tasks', method: 'update', rowId: 2, values: {title: 'saved'}});

        const {rows} = (await sendCall({key: 'tasks', method: 'list'})) as ListAnswerI;

        expect(rows[0].title).not.toBe('changed');
        expect(rows[1].title).toBe('saved');
        expect((await listRows()).rows[1].title).not.toBe('saved');
    });

    it('offers the rows of a linked table that the app has no need for', async () => {
        const {sendCall} = createBackend();

        const answer = await sendCall({column: 'customer', key: 'tasks', limit: 50, method: 'options', offset: 0});

        expect(answer).toEqual({isTruncated: false, options: expect.any(Array)});
        expect((answer as {options: unknown[]}).options).toHaveLength(12);
    });

    it('shows the same rows under two keys of one table', async () => {
        const {sendCall} = createBackend({
            tables: [TASKS, {...TASKS, columns: {title: 'STRING'}, key: 'titles', links: null}],
        });

        await sendCall({key: 'tasks', method: 'update', rowId: 1, values: {title: 'shared'}});

        const {rows} = (await sendCall({key: 'titles', method: 'list'})) as ListAnswerI;

        expect(rows[0]).toEqual({id: 1, title: 'shared'});
    });

    it('takes column names that objects already have', async () => {
        const columns = JSON.parse('{"__proto__": "STRING", "constructor": "INTEGER"}') as SampleTableI['columns'];

        const {rows} = await listRows(
            {tables: [{...NOTES, columns, ownerColumn: null, serverSetColumns: []}]},
            'notes'
        );

        expect(Object.keys(rows[0])).toEqual(['id', '__proto__', 'constructor']);
        expect(Object.getPrototypeOf(rows[0])).toBe(Object.prototype);
    });
});

describe('rows with an owner', () => {
    it('belong to the user, also after an insert', async () => {
        const {sendCall} = createBackend();

        await sendCall({key: 'notes', method: 'insert', values: {text: 'mine'}});

        const {rows, total} = (await sendCall({key: 'notes', method: 'list'})) as ListAnswerI;

        expect(total).toBe(13);
        expect(rows[12]).toEqual({id: 13, text: 'mine'});
    });

    it('fills the columns that the server sets', async () => {
        const columns: SampleTableI['columns'] = {
            created_at: 'DATE_TIME',
            created_by: 'NUMBER',
            owner_id: 'STRING',
            text: 'STRING',
        };

        const {sendCall} = createBackend({tables: [{...NOTES, columns}]});

        expect(await sendCall({key: 'notes', method: 'insert', values: {text: 'mine'}})).toEqual({
            created_at: '2027-01-02T10:00:00Z',
            created_by: 5,
            id: 13,
            owner_id: '5',
            text: 'mine',
        });
    });
});

describe('workflows', () => {
    it('answers with a result that fits, and finds the run again', async () => {
        const {sendCall} = createBackend();

        const run = (await sendCall({input: {}, key: 'report', method: 'runWorkflow'})) as {runId: string};

        expect(run).toEqual({
            errorMessage: null,
            result: {id: expect.any(Number)},
            runId: expect.any(String),
            status: 'COMPLETED',
            workflowKey: 'report',
        });
        expect(await sendCall({method: 'getRun', runId: run.runId})).toEqual(run);
    });

    it('refuses an unknown workflow, an unknown run and an input that is no object', async () => {
        const {sendCall} = createBackend();

        await expect(sendCall({key: 'other', method: 'runWorkflow'})).rejects.toMatchObject({
            code: 'APP_WORKFLOW_NOT_FOUND',
            message: "No workflow is bound to the app under 'other'",
        });
        await expect(sendCall({method: 'getRun', runId: 'other'})).rejects.toMatchObject({
            code: 'APP_WORKFLOW_RUN_NOT_FOUND',
        });
        await expect(
            sendCall({input: [], key: 'report', method: 'runWorkflow'} as unknown as CallRequestI)
        ).rejects.toMatchObject({code: 'APP_CALL_INVALID', message: "'input' must be an object"});
    });

    it('stops waiting when the app is stopped', async () => {
        const abortController = new AbortController();
        const {sendCall} = createBackend({workflowDelay: 60_000});

        const call = sendCall({key: 'report', method: 'runWorkflow'}, abortController.signal);

        abortController.abort();

        await expect(call).rejects.toThrow('The app is stopped.');
    });
});

describe('calls without sample data', () => {
    it.each(['upload', 'sendMessage', 'constructor', '__proto__'])('refuses %s', async (method) => {
        const {sendCall} = createBackend();

        const error = await sendCall({key: 'tasks', method} as unknown as CallRequestI).catch(
            (refusal: unknown) => refusal
        );

        expect(error).toMatchObject({code: NOT_AVAILABLE_CODE, message: NOT_AVAILABLE_MESSAGE});
        expect(isNotAvailableError(error)).toBe(true);
    });

    it('refuses an uploaded file', async () => {
        const {sendCall} = createBackend();

        const error = await sendCall({
            key: 'tasks',
            method: 'insert',
            values: {photo: {uploadId: 'abc'}},
        }).catch((refusal: unknown) => refusal);

        expect(isNotAvailableError(error)).toBe(true);
    });

    it('does not take another refusal for a missing one', () => {
        expect(isNotAvailableError(new Error(NOT_AVAILABLE_MESSAGE))).toBe(false);
    });
});

describe('the size of calls and rows', () => {
    it('refuses a call over one megabyte', async () => {
        const {sendCall} = createBackend();

        await expect(
            sendCall({key: 'tasks', method: 'insert', values: {title: 'a'.repeat(1_048_576)}})
        ).rejects.toThrow('A call can send at most 1 MB.');
    });

    it('refuses more text than it may hold, and keeps the rows it has', async () => {
        const {sendCall} = createBackend();

        const values = {title: 'a'.repeat(1_000_000)};

        await sendCall({key: 'tasks', method: 'insert', values});
        await sendCall({key: 'notes', method: 'insert', values: {text: 'a'.repeat(900_000)}});

        await expect(sendCall({key: 'tasks', method: 'insert', values})).rejects.toMatchObject({
            code: 'APP_DATA_TABLE_STORAGE_LIMIT_EXCEEDED',
        });
        expect(await sendCall({key: 'tasks', method: 'list', query: {limit: 1}})).toMatchObject({total: 13});
    });
});
