import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import type {WorkerMessageType} from '../protocol';

const FORM_MESSAGE = 'getContent must return {rows, columns} or {text}.';
const TOO_LARGE_MESSAGE = 'This file is too large to save';

describe('downloads', () => {
    let calls: typeof import('../calls');
    let downloads: typeof import('../downloads');
    let messages: WorkerMessageType[];
    let summaries: typeof import('../summaries');

    const toContent = (content: unknown, fileName: unknown = 'requests.csv') =>
        downloads.toDownloadContent(fileName as string, content as Parameters<typeof downloads.toDownloadContent>[1]);

    beforeEach(async () => {
        vi.resetModules();

        messages = [];

        vi.spyOn(self, 'postMessage').mockImplementation((message: unknown) => {
            messages.push(structuredClone(message) as WorkerMessageType);
        });

        calls = await import('../calls');
        downloads = await import('../downloads');
        summaries = await import('../summaries');
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    describe('toDownloadContent', () => {
        it('takes columns as text or with a title', () => {
            const content = {
                columns: ['id', {key: 'item', title: 'Item'}, {key: 'price'}, {key: 'note', title: 5}],
                rows: [{hidden: 'x', id: 1, item: 'Desk', note: 'Oak', price: 12.5}],
            };

            expect(toContent(content)).toEqual({
                columns: ['id', 'Item', 'price', 'note'],
                fileName: 'requests.csv',
                rows: [[1, 'Desk', 12.5, 'Oak']],
            });
        });

        it.each([
            ['text', 'Desk', 'Desk'],
            ['a number', -12.5, -12.5],
            ['a boolean', false, false],
            ['null', null, null],
            ['undefined', undefined, null],
            ['a date', new Date(0), '1970-01-01T00:00:00.000Z'],
            ['a date that is not valid', new Date(NaN), null],
            ['an object', {name: 'Ana'}, '{"name":"Ana"}'],
            ['a list', ['a', 5], '["a",5]'],
            ['a linked row', {id: 3, label: 'ana', values: {city: 'split'}}, 'ana'],
            ['a file', {id: 9, isPicture: true, name: 'desk.jpg', size: 5, type: 'image/jpeg'}, 'desk.jpg'],
            ['a big number', 12345678901234567890n, '12345678901234567890'],
            ['NaN', NaN, null],
            ['an infinite number', -Infinity, null],
            ['a function', () => 5, null],
        ])('turns %s into a cell', (name, value, cell) => {
            expect(toContent({columns: ['value'], rows: [{value}]})).toMatchObject({rows: [[cell]]});
        });

        it.each(['Not all rows are shown', 'Not all groups are shown'])('says that rows are missing: %s', (note) => {
            const rows = [
                {id: 1, item: 'Chair'},
                {id: 2, item: 'Desk'},
            ];

            summaries.rememberPartialRows(rows, note);

            const file = {columns: ['item'], fileName: 'requests.csv'};

            expect(toContent({columns: ['item'], rows})).toEqual({
                ...file,
                isPartial: true,
                rows: [['Chair'], ['Desk']],
            });
            expect(toContent({columns: ['item'], rows: rows.slice(1)})).toEqual({
                ...file,
                isPartial: true,
                rows: [['Desk']],
            });
        });

        it('takes a text', () => {
            expect(toContent({hidden: 'x', text: 'Hello'}, 'a.txt')).toEqual({fileName: 'a.txt', text: 'Hello'});
        });

        it.each([
            ['rows', () => ({columns: ['item'], rows: Array(5001).fill({item: 1})})],
            [
                'columns',
                () => ({columns: Array.from({length: 51}, (_, index) => `column${index}`), rows: [{column0: 1}]}),
            ],
            ['characters', () => ({text: 'a'.repeat(5_242_881)})],
            ['characters in cells', () => ({columns: ['item'], rows: Array(5).fill({item: 'a'.repeat(1_100_000)})})],
        ])('refuses too many %s before anything is sent', (name, createContent) => {
            expect(() => toContent(createContent())).toThrow(TOO_LARGE_MESSAGE);
            expect(messages).toEqual([]);
        });

        it('takes the largest number of rows and columns', () => {
            const columns = Array.from({length: 50}, (_, index) => `column${index}`);

            expect(toContent({columns, rows: Array(5000).fill({column0: 1})})).toMatchObject({columns});
        });

        it.each([
            ['nothing', undefined],
            ['null', null],
            ['text', 'Hello'],
            ['a list', [{item: 'Desk'}]],
            ['an empty object', {}],
            ['rows without columns', {rows: []}],
            ['columns without rows', {columns: ['item']}],
            ['rows together with text', {columns: ['item'], rows: [], text: 'Hello'}],
            ['a text that is a number', {text: 5}],
            ['a row that is null', {columns: ['item'], rows: [null]}],
            ['a row that is a list', {columns: ['item'], rows: [['Desk']]}],
            ['a column that is null', {columns: [null], rows: []}],
            ['a column without a key', {columns: [{title: 'Item'}], rows: []}],
        ])('refuses %s', (name, content) => {
            expect(() => toContent(content)).toThrow(FORM_MESSAGE);
        });

        it('refuses a file without columns or without a name', () => {
            expect(() => toContent({columns: [], rows: []})).toThrow('A file needs at least one column.');
            expect(() => toContent({text: 'Hello'}, '')).toThrow('A file needs a name.');
            expect(() => toContent({text: 'Hello'}, null)).toThrow('A file needs a name.');
        });

        it('refuses a file name over 1,000 characters', () => {
            expect(toContent({text: 'Hello'}, 'a'.repeat(1000))).toMatchObject({text: 'Hello'});
            expect(() => toContent({text: 'Hello'}, 'a'.repeat(1001))).toThrow(
                'A file name can have at most 1,000 characters.'
            );
        });
    });

    describe('sendDownload', () => {
        it('posts one message and resolves on its result', async () => {
            const promise = downloads.sendDownload({fileName: 'a.txt', text: 'Hello'});

            expect(messages).toEqual([
                {fileName: 'a.txt', id: expect.any(Number), kind: 'download', text: 'Hello', version: 1},
            ]);

            const [{id}] = messages as {id: number}[];

            calls.settleRequest({id, kind: 'result', value: 'x', version: 1});

            await expect(promise).resolves.toBeUndefined();
            expect(messages).toHaveLength(1);
        });

        it('rejects with the text of an error', async () => {
            const promise = downloads.sendDownload({columns: ['Item'], fileName: 'a.csv', rows: [['Desk']]});

            const [{id}] = messages as {id: number}[];

            calls.settleRequest({error: TOO_LARGE_MESSAGE, id, kind: 'result', version: 1});

            await expect(promise).rejects.toThrow(TOO_LARGE_MESSAGE);
        });

        it('gets its own answer next to a call', async () => {
            const callPromise = calls.callServer({key: 'requests', method: 'list'});
            const downloadPromise = downloads.sendDownload({fileName: 'a.txt', text: 'Hello'});

            const [call, download] = messages as {id: number}[];

            expect(download.id).not.toBe(call.id);

            calls.settleRequest({error: 'Refused', id: download.id, kind: 'result', version: 1});
            calls.settleRequest({id: call.id, kind: 'result', value: {total: 0}, version: 1});

            await expect(downloadPromise).rejects.toThrow('Refused');
            await expect(callPromise).resolves.toEqual({total: 0});
        });
    });
});
