import {describe, expect, it} from 'vitest';

import {
    MAXIMUM_DOWNLOAD_BYTES,
    MAXIMUM_DOWNLOAD_COLUMNS,
    MAXIMUM_DOWNLOAD_ROWS,
    countDownloadCharacters,
    readDownload,
} from '../download';

const FILE_NAME = 'requests.csv';

const createColumns = (count: number) => Array.from({length: count}, (_, index) => `Column ${index}`);

const createRows = (count: number, columnCount: number) =>
    Array.from({length: count}, () => Array<number>(columnCount).fill(1));

describe('countDownloadCharacters', () => {
    it('counts the file name, the headers and every kind of cell', () => {
        const content = {
            columns: ['Item', 'Price', 'Open', 'Note'],
            fileName: 'a.csv',
            rows: [
                ['Desk', -12.5, true, null],
                ['', 1000, false, null],
            ],
        };

        expect(countDownloadCharacters(content)).toBe(5 + 17 + (4 + 5 + 5) + (4 + 5));
    });

    it('counts the file name and the text', () => {
        expect(countDownloadCharacters({fileName: 'a.txt', text: 'Hello'})).toBe(10);
    });
});

describe('readDownload', () => {
    it('accepts the largest table', () => {
        const columns = createColumns(MAXIMUM_DOWNLOAD_COLUMNS);
        const rows = createRows(MAXIMUM_DOWNLOAD_ROWS, MAXIMUM_DOWNLOAD_COLUMNS);

        expect(readDownload({columns, fileName: FILE_NAME, rows})).toEqual({columns, fileName: FILE_NAME, rows});
    });

    it('accepts a table without rows', () => {
        const content = {columns: ['Item'], fileName: FILE_NAME, rows: []};

        expect(readDownload(content)).toEqual(content);
    });

    it('keeps only a true sign that rows are missing', () => {
        const content = {columns: ['Item'], fileName: FILE_NAME, rows: [['Desk']]};

        expect(readDownload({...content, isPartial: true})).toEqual({...content, isPartial: true});

        for (const isPartial of [false, undefined, 'Sign in at example.com', {}]) {
            expect(readDownload({...content, isPartial})).toEqual(content);
        }

        expect(readDownload({fileName: 'a.txt', isPartial: true, text: 'Hello'})).toEqual({
            fileName: 'a.txt',
            text: 'Hello',
        });
    });

    it('accepts all kinds of cells', () => {
        const content = {
            columns: ['Item', 'Price', 'Open', 'Note'],
            fileName: FILE_NAME,
            rows: [['Desk', -12.5, true, null]],
        };

        expect(readDownload(content)).toEqual(content);
    });

    it('accepts a text up to the limit, with the file name counted', () => {
        const fileName = 'a.txt';
        const text = 'a'.repeat(MAXIMUM_DOWNLOAD_BYTES - fileName.length);

        expect(MAXIMUM_DOWNLOAD_BYTES).toBe(5_242_880);
        expect(readDownload({fileName, text})).toEqual({fileName, text});
        expect(readDownload({fileName, text: `${text}a`})).toBeUndefined();
    });

    it('accepts an empty text and the longest file name', () => {
        const content = {fileName: 'a'.repeat(1000), text: ''};

        expect(readDownload(content)).toEqual(content);
    });

    it.each([
        ['too many rows', {columns: ['Item'], rows: createRows(5001, 1)}],
        ['too many columns', {columns: createColumns(51), rows: createRows(1, 51)}],
        ['no columns', {columns: [], rows: [[]]}],
        ['columns that are not a list', {columns: 'Item', rows: [['Desk']]}],
        ['a column that is not text', {columns: [5], rows: [['Desk']]}],
        ['rows that are not a list', {columns: ['Item'], rows: {length: 1}}],
        ['a row that is not a list', {columns: ['Item'], rows: [{0: 'Desk', length: 1}]}],
        ['a row that is null', {columns: ['Item'], rows: [null]}],
        ['a row that is too short', {columns: ['Item', 'Price'], rows: [['Desk', 5], ['Desk']]}],
        ['a row that is too long', {columns: ['Item'], rows: [['Desk', 5]]}],
        ['a cell that is an object', {columns: ['Item'], rows: [[{}]]}],
        ['a cell that is a date', {columns: ['Item'], rows: [[new Date(0)]]}],
        ['a cell that is undefined', {columns: ['Item'], rows: [[undefined]]}],
        ['a cell that is missing', {columns: ['Item'], rows: [Array(1)]}],
        ['a cell that is NaN', {columns: ['Item'], rows: [[NaN]]}],
        ['a cell that is infinite', {columns: ['Item'], rows: [[Infinity]]}],
        ['a cell that is a big number', {columns: ['Item'], rows: [[5n]]}],
        ['rows without columns', {rows: [['Desk']]}],
        ['columns without rows', {columns: ['Item']}],
        ['rows together with text', {columns: ['Item'], rows: [['Desk']], text: 'Desk'}],
        ['neither rows nor text', {}],
        ['a text that is not text', {text: 5}],
    ])('refuses %s', (name, content) => {
        expect(readDownload({fileName: FILE_NAME, ...content})).toBeUndefined();
    });

    it.each([
        ['is empty', ''],
        ['is too long', 'a'.repeat(1001)],
        ['is a number', 5],
        ['is a list', ['a.txt']],
        ['is missing', undefined],
    ])('refuses a file name that %s', (name, fileName) => {
        expect(readDownload({fileName, text: 'Hello'})).toBeUndefined();
    });

    it('refuses texts that are too long together, also when one row is repeated', () => {
        const row = ['a'.repeat(1_100_000)];

        expect(readDownload({columns: ['Item'], fileName: FILE_NAME, rows: Array(4).fill(row)})).toBeDefined();
        expect(readDownload({columns: ['Item'], fileName: FILE_NAME, rows: Array(5).fill(row)})).toBeUndefined();
    });

    it('refuses headers that are too long together', () => {
        const columns = Array(5).fill('a'.repeat(1_100_000));

        expect(readDownload({columns, fileName: FILE_NAME, rows: []})).toBeUndefined();
    });

    it('leaves out unknown fields, also those of lists', () => {
        const columns = Object.assign(['Item'], {hidden: 'x'});
        const row = Object.assign(['Desk'], {hidden: 'x'});
        const rows = Object.assign([row], {hidden: 'x'});

        const content = readDownload({columns, fileName: FILE_NAME, hidden: 'x', id: 1, kind: 'download', rows});

        expect(content).toStrictEqual({columns: ['Item'], fileName: FILE_NAME, rows: [['Desk']]});

        const {columns: readColumns, rows: readRows} = content as {columns: string[]; rows: unknown[][]};

        expect(Object.keys(readColumns)).toEqual(['0']);
        expect(Object.keys(readRows)).toEqual(['0']);
        expect(Object.keys(readRows[0])).toEqual(['0']);
        expect(readDownload({fileName: 'a.txt', hidden: 'x', text: 'Hello'})).toStrictEqual({
            fileName: 'a.txt',
            text: 'Hello',
        });
    });

    it.each(['columns', 'rows', 'row'])('refuses a far too long list as %s without reading it', (place) => {
        const readNames: PropertyKey[] = [];

        const longList = new Proxy(Object.assign([], {length: 4_294_967_295}), {
            get: (target, name) => {
                readNames.push(name);

                return Reflect.get(target, name);
            },
        });

        const content = {
            columns: place === 'columns' ? longList : ['Item'],
            fileName: FILE_NAME,
            rows: place === 'rows' ? longList : [place === 'row' ? longList : ['Desk']],
        };

        expect(readDownload(content)).toBeUndefined();
        expect(new Set(readNames)).toEqual(new Set(['length']));
    });
});
