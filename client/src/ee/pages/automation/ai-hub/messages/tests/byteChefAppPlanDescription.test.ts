import {TABLE_OWN_FILES_SENTENCE, TABLE_ROW_FILES_SENTENCE} from '@/pages/automation/apps/utils/appTableVisitorTexts';
import {ColumnType} from '@/shared/middleware/graphql';
import {describe, expect, it} from 'vitest';

import {type PlanEntryI, type PlanNamesI, comparePlans, describePlan} from '../byteChefAppPlanDescription';
import {parsePlan} from '../toolApprovalArguments';

const OPEN_TEXT = {text: TABLE_ROW_FILES_SENTENCE, warning: true};

const OWN_TEXT = {text: TABLE_OWN_FILES_SENTENCE, warning: false};

const toAddText = (column: string) => ({
    text: `People can add a file to '${column}'. Files are not checked for viruses.`,
    warning: true,
});

const newTable = {
    key: 'reports',
    newColumns: [
        {name: 'title', type: 'STRING'},
        {name: 'photo', type: 'FILE'},
    ],
    newTableName: 'reports',
    operations: ['READ', 'CREATE'],
};

const existingTable = {
    columns: ['title', 'photo'],
    dataTableId: 40,
    key: 'reports',
    operations: ['READ', 'CREATE'],
};

const describeTables = (tables: Record<string, unknown>[], names?: PlanNamesI) =>
    describePlan(parsePlan({name: 'Reports', tables})!, names);

const describeTable = (table: Record<string, unknown>, names?: PlanNamesI) => describeTables([table], names).tables[0];

const getItems = (entry: PlanEntryI, label: string) => entry.fields.find((field) => field.label === label)?.items;

const fileColumnNames = {reports: ['photo']};

describe('describePlan with file columns', () => {
    it.each([
        ['readable only', {operations: ['READ']}, [OPEN_TEXT]],
        ['writable with CREATE', {writableColumns: ['photo']}, [OPEN_TEXT, toAddText('photo')]],
        [
            'writable with UPDATE',
            {operations: ['READ', 'UPDATE'], writableColumns: ['photo']},
            [OPEN_TEXT, toAddText('photo')],
        ],
        [
            'writable without CREATE and UPDATE',
            {operations: ['READ', 'DELETE'], writableColumns: ['photo']},
            [OPEN_TEXT],
        ],
        ['without READ', {operations: ['CREATE'], writableColumns: ['photo']}, [toAddText('photo')]],
        [
            'with an owner column',
            {ownerColumn: 'requester', writableColumns: ['photo']},
            [OWN_TEXT, toAddText('photo')],
        ],
        ['written in other letters', {writableColumns: ['PHOTO']}, [OPEN_TEXT, toAddText('photo')]],
    ])('says who can open and add files: %s', (_case, overrides, texts) => {
        expect(describeTable({...newTable, ...overrides}).texts).toEqual(texts);
        expect(describeTable({...newTable, ...overrides}, {fileColumnNames}).texts).toEqual(texts);
        expect(describeTable({...existingTable, ...overrides}, {fileColumnNames}).texts).toEqual(texts);
    });

    it('says once who can open the files of two columns and names each column that takes files', () => {
        const entry = describeTable({
            ...newTable,
            newColumns: [...newTable.newColumns, {name: 'receipt', type: 'FILE'}],
            writableColumns: ['photo', 'receipt'],
        });

        expect(entry.texts).toEqual([OPEN_TEXT, toAddText('photo'), toAddText('receipt')]);
    });

    it('puts the file texts after those of the links', () => {
        const entry = describeTable({
            ...newTable,
            newColumns: [{linkTo: {dataTableId: 41}, name: 'customer', type: 'LINK'}, ...newTable.newColumns],
        });

        expect(entry.texts).toHaveLength(3);
        expect(entry.texts?.[0].text).toMatch(/^With each row/);
        expect(entry.texts?.[1].text).toMatch(/can then no longer be deleted/);
        expect(entry.texts?.[2]).toEqual(OPEN_TEXT);
    });

    it('makes hidden and turned characters of a column visible', () => {
        const name = 'pho\u202Eto\u200B';

        const entry = describeTable({
            ...newTable,
            newColumns: [{name, type: 'FILE'}],
            writableColumns: [name],
        });

        expect(entry.texts).toEqual([OPEN_TEXT, toAddText('pho<U+202E>to<U+200B>')]);
    });

    it('says nothing about files for an existing table that the review does not name', () => {
        const table = {...existingTable, writableColumns: ['photo']};

        const namesWithoutTable: Array<PlanNamesI | undefined> = [
            undefined,
            {},
            {fileColumnNames: {}},
            {fileColumnNames: {other: ['photo']}},
        ];

        namesWithoutTable.forEach((names) => {
            const entry = describeTable(table, names);

            expect(entry.texts).toEqual([]);
            expect(getItems(entry, 'Readable columns')).toEqual([
                {id: 'title', text: 'title'},
                {id: 'photo', text: 'photo'},
            ]);
        });

        expect(describeTable({...table, key: 'constructor'}, {fileColumnNames: {}}).texts).toEqual([]);
    });

    it('marks the file columns in the lists and keeps their ids', () => {
        const entry = describeTable({...newTable, writableColumns: ['title', 'photo']});

        expect(getItems(entry, 'New columns, all readable')?.map(({text}) => text)).toEqual([
            'title (Text)',
            'photo (File)',
        ]);
        expect(getItems(entry, 'Writable columns')).toEqual([
            {id: 'title', text: 'title'},
            {id: 'photo', text: 'photo (File)'},
        ]);
    });

    it('names the type of each new column in the same style', () => {
        const entry = describeTable({
            ...newTable,
            newColumns: Object.values(ColumnType).map((type) => ({
                linkTo: type === ColumnType.Link ? {dataTableId: 41} : undefined,
                name: type.toLowerCase(),
                type,
            })),
        });

        const texts = getItems(entry, 'New columns, all readable')?.map(({text}) => text);

        expect(texts?.toSorted()).toEqual([
            'boolean (Boolean)',
            'date (Date)',
            'date_time (Date and time)',
            'file (File)',
            'integer (Integer)',
            'link (Link)',
            'number (Number)',
            'string (Text)',
        ]);
    });

    it('knows a file column that the plan writes in other letters than the table', () => {
        const entry = describeTable(
            {...existingTable, columns: ['Photo'], writableColumns: ['PHOTO']},
            {fileColumnNames}
        );

        expect(getItems(entry, 'Readable columns')).toEqual([{id: 'Photo', text: 'Photo (File)'}]);
        expect(getItems(entry, 'Writable columns')).toEqual([{id: 'PHOTO', text: 'PHOTO (File)'}]);
        expect(entry.texts).toEqual([OPEN_TEXT, toAddText('photo')]);
    });
});

describe('comparePlans with file columns', () => {
    it('marks no change on an unchanged file column, whether or not the review names it', () => {
        const table = {...existingTable, writableColumns: ['photo']};

        const before = describeTables([table], {fileColumnNames});

        [{fileColumnNames}, {}].forEach((names) => {
            const [entry] = comparePlans(before, describeTables([table], names)).tables;

            expect(entry.fields.flatMap(({items}) => items).filter(({change}) => change)).toEqual([]);
        });

        const newTables = describeTables([newTable]);

        const [entry] = comparePlans(newTables, newTables).tables;

        expect(entry.fields.flatMap(({items}) => items).filter(({change}) => change)).toEqual([]);
    });

    it('marks a new column as changed only when its type is another one', () => {
        const toTables = (type: string) => describeTables([{...newTable, newColumns: [{name: 'title', type}]}]);

        const getNewColumns = (type: string) => {
            const [entry] = comparePlans(toTables('STRING'), toTables(type)).tables;

            return getItems(entry, 'New columns, all readable')?.map(({change, text}) => [change, text]);
        };

        expect(getNewColumns('STRING')).toEqual([[undefined, 'title (Text)']]);
        expect(getNewColumns('DATE_TIME')).toEqual([
            ['added', 'title (Date and time)'],
            ['removed', 'title (Text)'],
        ]);
    });

    it('marks a file column that becomes writable only among the writable columns', () => {
        const [entry] = comparePlans(
            describeTables([existingTable], {fileColumnNames}),
            describeTables([{...existingTable, writableColumns: ['photo']}], {fileColumnNames})
        ).tables;

        expect(entry.fields.flatMap(({items}) => items).filter(({change}) => change)).toEqual([
            {change: 'added', id: 'photo', text: 'photo (File)'},
        ]);
        expect(getItems(entry, 'Writable columns')?.[0].change).toBe('added');
        expect(entry.texts).toEqual([OPEN_TEXT, toAddText('photo')]);
    });

    it('says of a removed table nothing about files', () => {
        const [entry] = comparePlans(describeTables([newTable]), describeTables([])).tables;

        expect(entry.change).toBe('removed');
        expect(entry.texts).toEqual([]);
    });
});
