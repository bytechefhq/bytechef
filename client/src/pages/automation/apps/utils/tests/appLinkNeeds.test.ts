import {ColumnType, DataTablesQuery} from '@/shared/middleware/graphql';
import {describe, expect, it} from 'vitest';

import {getLinkableColumns, getMovedLinkColumns, toLinkNeeds, toggleLinkedColumn} from '../appLinkNeeds';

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

    it('keeps a chosen column the linked table no longer has until it is unchecked', () => {
        const goneColumn = {name: 'gone', type: ColumnType.String};

        const changedLink = toggle({...link, columns: [...link.columns, goneColumn]}, 'code', true);

        expect(changedLink.columns.map(({name}) => name)).toEqual(['code', 'name', 'gone']);
        expect(toggle(changedLink, 'gone', false).columns.map(({name}) => name)).toEqual(['code', 'name']);
    });
});

describe('getMovedLinkColumns', () => {
    const otherLink = {...link, column: 'supplier'};

    it('names the only link of the need', () => {
        expect(getMovedLinkColumns([link], undefined)).toEqual(['customer']);
    });

    it('names the links whose table has another name now', () => {
        const dataTable = toDataTable('40', 'requests', [
            {link: toLink('41', 'Customers'), name: 'customer', type: 'LINK'},
            {link: toLink('42', 'counters'), name: 'supplier', type: 'LINK'},
        ]);

        expect(getMovedLinkColumns([link, otherLink], dataTable)).toEqual(['supplier']);
    });

    it('names none when it cannot tell which of several links moved', () => {
        expect(getMovedLinkColumns([link, otherLink], undefined)).toEqual([]);
    });
});
