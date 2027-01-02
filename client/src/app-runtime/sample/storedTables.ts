import {coerceValue} from './columnValues';
import {createRandom, pickInteger} from './randomNumbers';
import {createSampleCell, isCallerColumn} from './sampleValues';

import type {SampleCellType, SampleColumnTypeType, SampleLinkI, SampleRowI, SampleTableI} from './sampleTypes';

export interface StoredRowI {
    id: bigint;
    size: number;
    values: Map<string, SampleCellType>;
}

export interface StoredTableI {
    columns: Map<string, StoredColumnI>;
    nextId: bigint;
    rows: StoredRowI[];
    tableName: string;
}

interface StoredColumnI {
    linkedTable?: StoredTableI;
    name: string;
    type: SampleColumnTypeType;
}

interface StoredTablesOptionsI {
    appId: number;
    now: number;
    rows?: Record<string, SampleRowI[]>;
    tables: SampleTableI[];
    userId: number;
}

export const ROW_COUNT = 12;

const LINKED_ROW_COUNT = 8;

export function createStoredTables({appId, now, rows, tables, userId}: StoredTablesOptionsI) {
    const storedTables = new Map<string, StoredTableI>();
    const userColumns = new Map<StoredTableI, Set<string>>();

    for (const {columns, links, tableName} of tables) {
        const storedTable = getStoredTable(storedTables, tableName);

        addColumns(storedTable, columns);

        for (const [columnName, link] of Object.entries(links || {})) {
            const linkedTable = addLinkedTable(storedTables, link);

            storedTable.columns.set(toColumnKey(columnName), {linkedTable, name: columnName, type: 'LINK'});
        }
    }

    for (const {ownerColumn, serverSetColumns, tableName} of tables) {
        const storedTable = getStoredTable(storedTables, tableName);

        const columnKeys = userColumns.get(storedTable) || new Set();

        if (ownerColumn) {
            addColumns(storedTable, {[ownerColumn]: 'STRING'});

            columnKeys.add(toColumnKey(ownerColumn));
        }

        for (const columnKey of (serverSetColumns || []).map(toColumnKey)) {
            const column = storedTable.columns.get(columnKey);

            if (column && isCallerColumn(column.name, column.type)) {
                columnKeys.add(columnKey);
            }
        }

        userColumns.set(storedTable, columnKeys);
    }

    const givenRows = rows && new Map(Object.entries(rows).map(([name, tableRows]) => [toColumnKey(name), tableRows]));

    for (const [tableKey, storedTable] of storedTables) {
        storedTable.rows = givenRows
            ? (givenRows.get(tableKey) || []).map((row) => toStoredRow(storedTable, row))
            : createRows(storedTable, {appId, now, userColumnKeys: userColumns.get(storedTable), userId});

        storedTable.nextId = storedTable.rows.reduce((nextId, {id}) => (id < nextId ? nextId : id + 1n), 1n);
    }

    return storedTables;
}

export function createServerSetCell(
    storedTable: StoredTableI,
    columnKey: string,
    {appId, now, userId}: {appId: number; now: number; userId: number}
): SampleCellType {
    const {name, type} = storedTable.columns.get(columnKey)!;

    if (isCallerColumn(name, type)) {
        return toUserCell(storedTable, columnKey, userId);
    }

    switch (type) {
        case 'DATE':
        case 'DATE_TIME':
            return coerceValue({name, type}, now, true);
        default:
            return createSampleCell({
                index: 0,
                name,
                now,
                seed: toSeed(appId, storedTable),
                topic: storedTable.tableName,
                type,
            });
    }
}

export function getCell({id, values}: StoredRowI, columnKey: string): SampleCellType {
    return columnKey === 'id' ? id : (values.get(columnKey) ?? null);
}

export function toColumnKey(columnName: string) {
    return columnName.toLowerCase();
}

export function toUserCell(storedTable: StoredTableI, columnKey: string, userId: number) {
    return coerceValue(storedTable.columns.get(columnKey)!, userId, true);
}

function addColumns({columns}: StoredTableI, newColumns: Record<string, SampleColumnTypeType>) {
    for (const [name, type] of Object.entries(newColumns)) {
        const columnKey = toColumnKey(name);

        if (!columns.has(columnKey)) {
            columns.set(columnKey, {name, type});
        }
    }
}

function addLinkedTable(storedTables: Map<string, StoredTableI>, {columns, labelColumn, tableName}: SampleLinkI) {
    const linkedTable = getStoredTable(storedTables, tableName);

    addColumns(linkedTable, columns || {});

    if (labelColumn) {
        addColumns(linkedTable, {[labelColumn]: 'STRING'});
    }

    return linkedTable;
}

function createRows(
    storedTable: StoredTableI,
    {appId, now, userColumnKeys, userId}: {appId: number; now: number; userColumnKeys?: Set<string>; userId: number}
) {
    const seed = toSeed(appId, storedTable);

    return Array.from({length: ROW_COUNT}, (_, index): StoredRowI => {
        const values = new Map<string, SampleCellType>();

        for (const [columnKey, {linkedTable, name, type}] of storedTable.columns) {
            if (userColumnKeys?.has(columnKey)) {
                values.set(columnKey, toUserCell(storedTable, columnKey, userId));
            } else if (linkedTable) {
                values.set(columnKey, BigInt(pickInteger(createRandom(seed, columnKey, index), 1, LINKED_ROW_COUNT)));
            } else {
                values.set(columnKey, createSampleCell({index, name, now, seed, topic: storedTable.tableName, type}));
            }
        }

        return {id: BigInt(index + 1), size: 0, values};
    });
}

function getStoredTable(storedTables: Map<string, StoredTableI>, tableName: string) {
    const tableKey = toColumnKey(tableName);

    const storedTable = storedTables.get(tableKey) || {columns: new Map(), nextId: 1n, rows: [], tableName};

    storedTables.set(tableKey, storedTable);

    return storedTable;
}

function toSeed(appId: number, {tableName}: StoredTableI) {
    return `${appId} ${tableName}`;
}

function toStoredRow({columns}: StoredTableI, {id, values}: SampleRowI): StoredRowI {
    const cells = Object.entries(values).map(([name, value]): [string, SampleCellType] => {
        const columnKey = toColumnKey(name);

        const column = columns.get(columnKey);

        return [columnKey, column ? coerceValue(column, value, true) : null];
    });

    return {id: BigInt(id), size: 0, values: new Map(cells)};
}
