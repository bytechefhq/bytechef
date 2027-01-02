import {AppDataTableOperation, AppKind, ColumnType, DataTablesQuery} from '@/shared/middleware/graphql';
import {describe, expect, it} from 'vitest';

import {
    addLink,
    chooseDataTable,
    getLinkableColumns,
    removeLink,
    toLinkNeeds,
    toggleLinkedColumn,
} from '../appLinkNeeds';
import {AppTableNeedType, EMPTY_APP_NEEDS, validateAppNeeds} from '../appNeeds';

type DataTableType = DataTablesQuery['dataTables'][number];

const toLink = (targetDataTableId: string, targetDataTableName: string, displayColumnName: string | null = null) => ({
    displayColumnName,
    onDelete: 'RESTRICT',
    targetDataTableId,
    targetDataTableName,
});

const toDataTable = (id: string, baseName: string, columns: Array<Record<string, unknown>>) =>
    ({
        baseName,
        columns: columns.map((column, index) => ({id: String(index), link: null, ...column})),
        id,
    }) as unknown as DataTableType;

const customers = toDataTable('41', 'customers', [
    {name: 'code', type: 'STRING'},
    {name: 'name', type: 'STRING'},
    {name: 'size', type: 'INTEGER'},
    {link: toLink('43', 'regions'), name: 'region', type: 'LINK'},
]);

const counters = toDataTable('42', 'counters', [{name: 'total', type: 'INTEGER'}]);

const toRequests = (link: ReturnType<typeof toLink>) =>
    toDataTable('40', 'requests', [
        {name: 'title', type: 'STRING'},
        {link, name: 'customer', type: 'LINK'},
    ]);

const dataTables = [customers, counters];

const link = {
    column: 'customer',
    columns: [{name: 'name', type: ColumnType.String}],
    labelColumn: 'name',
    tableName: 'customers',
};

describe('toLinkNeeds', () => {
    it('shows the column the data table shows for the link', () => {
        expect(toLinkNeeds(toRequests(toLink('41', 'customers', 'name')), dataTables)).toEqual([link]);
    });

    it('shows the first text column when the data table shows none or no text', () => {
        const expected = [{...link, columns: [{name: 'code', type: 'STRING'}], labelColumn: 'code'}];

        expect(toLinkNeeds(toRequests(toLink('41', 'customers')), dataTables)).toEqual(expected);
        expect(toLinkNeeds(toRequests(toLink('41', 'customers', 'size')), dataTables)).toEqual(expected);
    });

    it('leaves out a link to a table without a text column, to its own table and to a table that is not listed', () => {
        expect(toLinkNeeds(toRequests(toLink('42', 'counters')), dataTables)).toEqual([]);
        expect(toLinkNeeds(toRequests(toLink('40', 'requests')), [toRequests(toLink('40', 'requests'))])).toEqual([]);
        expect(toLinkNeeds(toRequests(toLink('99', 'gone')), dataTables)).toEqual([]);
    });
});

describe('getLinkableColumns', () => {
    it('offers no column that is a link itself', () => {
        expect(getLinkableColumns(customers).map(({name}) => name)).toEqual(['code', 'name', 'size']);
    });

    it('offers no column that holds files', () => {
        const people = toDataTable('45', 'people', [
            {name: 'photo', type: 'FILE'},
            {name: 'name', type: 'STRING'},
        ]);

        expect(getLinkableColumns(people)).toEqual([{name: 'name', type: 'STRING'}]);
    });
});

describe('toggleLinkedColumn', () => {
    const linkableColumns = getLinkableColumns(customers);

    const toggle = (currentLink: typeof link, columnName: string, checked: boolean, displayColumnName?: string) =>
        toggleLinkedColumn({checked, columnName, displayColumnName, link: currentLink, linkableColumns});

    it('keeps the order of the linked table', () => {
        expect(toggle(link, 'code', true, 'name')).toEqual({
            ...link,
            columns: [
                {name: 'code', type: 'STRING'},
                {name: 'name', type: 'STRING'},
            ],
            labelColumn: 'name',
        });
    });

    it('takes the first chosen text column as the label once the shown column is not chosen', () => {
        const bothColumns = toggle(link, 'code', true, 'name');

        expect(toggle(bothColumns, 'name', false, 'name').labelColumn).toBe('code');
        expect(toggle(link, 'name', false, 'name')).toEqual({...link, columns: [], labelColumn: ''});
        expect(toggle(toggle(link, 'name', false, 'name'), 'size', true, 'name').labelColumn).toBe('');
    });

    it('keeps a label that was set elsewhere', () => {
        const labelledLink = {
            ...link,
            columns: [
                {name: 'code', type: ColumnType.String},
                {name: 'name', type: ColumnType.String},
            ],
            labelColumn: 'code',
        };

        expect(toggle(labelledLink, 'size', true, 'name').labelColumn).toBe('code');
        expect(toggle(labelledLink, 'code', false, 'name').labelColumn).toBe('name');
    });

    it('keeps the label when the data table shows no column and an earlier text column is chosen', () => {
        expect(toggle(link, 'code', true).labelColumn).toBe('name');
    });

    it('takes the column the data table shows as the label once it is chosen', () => {
        const codeLink = {...link, columns: [{name: 'code', type: ColumnType.String}], labelColumn: 'code'};

        expect(toggle(codeLink, 'name', true, 'name').labelColumn).toBe('name');
        expect(toggle(codeLink, 'name', true).labelColumn).toBe('code');
    });

    it('keeps a chosen column the linked table no longer has until it is unchecked', () => {
        const goneColumn = {name: 'gone', type: ColumnType.String};

        const changedLink = toggle({...link, columns: [...link.columns, goneColumn]}, 'code', true);

        expect(changedLink.columns.map(({name}) => name)).toEqual(['code', 'name', 'gone']);
        expect(toggle(changedLink, 'gone', false).columns.map(({name}) => name)).toEqual(['code', 'name']);
    });
});

describe('chooseDataTable', () => {
    const suppliers = toDataTable('44', 'suppliers', [{name: 'title', type: 'STRING'}]);

    const requests = toDataTable('40', 'requests', [
        {name: 'title', type: 'STRING'},
        {name: 'requester', type: 'STRING'},
        {link: toLink('41', 'customers', 'name'), name: 'customer', type: 'LINK'},
        {link: toLink('44', 'suppliers'), name: 'supplier', type: 'LINK'},
    ]);

    const wideLink = {
        ...link,
        columns: [
            {name: 'code', type: ColumnType.String},
            {name: 'name', type: ColumnType.String},
        ],
        labelColumn: 'code',
    };

    const movedLink = {
        column: 'supplier',
        columns: [{name: 'label', type: ColumnType.String}],
        labelColumn: 'label',
        tableName: 'vendors',
    };

    const need: AppTableNeedType = {
        columns: [
            {name: 'title', type: ColumnType.String},
            {name: 'requester', type: ColumnType.String},
            {name: 'gone', type: ColumnType.String},
            {name: 'customer', type: ColumnType.Link},
            {name: 'supplier', type: ColumnType.Link},
        ],
        key: 'requests',
        links: [wideLink, movedLink],
        operations: [AppDataTableOperation.Read, AppDataTableOperation.Create],
        ownerColumn: 'requester',
        serverSetValues: [],
        tableName: 'requests',
        writableColumns: ['title', 'gone', 'customer'],
    };

    const allTables = [requests, customers, suppliers];

    it('keeps the owner column, the writable columns and the links that did not move for the same table', () => {
        const chosenNeed = chooseDataTable(need, requests, allTables, false);

        expect(chosenNeed.ownerColumn).toBe('requester');
        expect(chosenNeed.writableColumns).toEqual(['title', 'customer']);
        expect(chosenNeed.columns.map(({name}) => name)).toEqual(['title', 'requester', 'customer', 'supplier']);
        expect(chosenNeed.links).toEqual([
            wideLink,
            {
                column: 'supplier',
                columns: [{name: 'title', type: 'STRING'}],
                labelColumn: 'title',
                tableName: 'suppliers',
            },
        ]);
    });

    it('keeps an owner column the same table no longer has, so that saving is refused', () => {
        const chosenNeed = chooseDataTable({...need, ownerColumn: 'gone'}, requests, allTables, false);

        expect(chosenNeed.ownerColumn).toBe('gone');
        expect(validateAppNeeds(AppKind.Bytechef, {...EMPTY_APP_NEEDS, tables: [chosenNeed]})).toEqual([
            "The owner column 'gone' is not a column of 'requests'.",
        ]);
    });

    it('keeps a link column of the same table left out', () => {
        const chosenNeed = chooseDataTable(removeLink(need, 'supplier'), requests, allTables, false);

        expect(chosenNeed.links).toEqual([wideLink]);
        expect(chosenNeed.columns.map(({name}) => name)).toEqual(['title', 'requester', 'customer']);
    });

    describe('with file columns', () => {
        const people = toDataTable('45', 'people', [
            {name: 'name', type: 'STRING'},
            {name: 'photo', type: 'FILE'},
            {name: 'contract', type: 'FILE'},
        ]);

        const peopleNeed = {
            ...need,
            columns: [
                {name: 'name', type: ColumnType.String},
                {name: 'photo', type: ColumnType.File},
            ],
            links: [],
            ownerColumn: null,
            tableName: 'people',
            writableColumns: ['name', 'photo'],
        };

        const getColumnNames = (chosenNeed: typeof need) => chosenNeed.columns.map(({name}) => name);

        it.each([
            [true, ['name', 'photo', 'contract']],
            [false, ['name']],
        ])('takes those of a newly chosen table only for a standalone app (standalone: %s)', (isStandalone, names) => {
            const chosenNeed = chooseDataTable(need, people, [people], isStandalone);

            expect(getColumnNames(chosenNeed)).toEqual(names);
            expect(chosenNeed.writableColumns).toEqual([]);
        });

        it.each([
            [true, ['name', 'photo', 'contract']],
            [false, ['name', 'photo']],
        ])('keeps those a need of the same table names (standalone: %s)', (isStandalone, names) => {
            const chosenNeed = chooseDataTable(peopleNeed, people, [people], isStandalone);

            expect(getColumnNames(chosenNeed)).toEqual(names);
            expect(chosenNeed.writableColumns).toEqual(['name', 'photo']);
        });

        it('leaves out one that the need names with another type', () => {
            const textNeed = {...peopleNeed, columns: [{name: 'photo', type: ColumnType.String}]};

            expect(getColumnNames(chooseDataTable(textNeed, people, [people], false))).toEqual(['name']);
        });

        it('leaves out one that only a need of another table names', () => {
            const albums = toDataTable('46', 'albums', [{name: 'photo', type: 'FILE'}]);

            expect(chooseDataTable(peopleNeed, albums, [albums], false)).toMatchObject({
                columns: [],
                links: [],
                tableName: 'albums',
                writableColumns: [],
            });
        });

        it('never offers them as columns of a link', () => {
            expect(getLinkableColumns(people)).toEqual([{name: 'name', type: 'STRING'}]);
        });
    });

    it('starts again for another table', () => {
        expect(chooseDataTable(need, customers, allTables, false)).toMatchObject({
            links: [],
            ownerColumn: null,
            tableName: 'customers',
            writableColumns: [],
        });
    });

    it('removes a link with its column and its writable entry, and adds it again', () => {
        const smallerNeed = removeLink(need, 'customer');

        expect(smallerNeed.links).toEqual([movedLink]);
        expect(smallerNeed.columns.map(({name}) => name)).not.toContain('customer');
        expect(smallerNeed.writableColumns).toEqual(['title', 'gone']);

        const widerNeed = addLink(smallerNeed, link);

        expect(widerNeed.links).toEqual([movedLink, link]);
        expect(widerNeed.columns.at(-1)).toEqual({name: 'customer', type: 'LINK'});
        expect(widerNeed.writableColumns).toEqual(['title', 'gone']);
    });
});
