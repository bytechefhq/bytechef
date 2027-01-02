import {compareCells, isDecimal, toCellText, toJsonValue} from './columnValues';
import {createZoneDayReader, toDay, toFirstDayOfUnit} from './dateValues';
import {type DecimalI, addDecimals, divideDecimal, roundToDigits, toJsonNumber} from './decimals';
import {createInvalidRequestError} from './sampleErrors';
import {type StoredRowI, getCell, toColumnKey} from './storedTables';

import type {SummaryUnitType} from '../worker/protocol';
import type {SampleMeasureI, SampleSortI} from './callReader';
import type {SampleCellType, SampleColumnTypeType} from './sampleTypes';

export interface ResolvedGroupColumnI {
    column: string;
    findLabel?: (id: bigint) => string;
    type: SampleColumnTypeType;
    unit?: SummaryUnitType;
}

export interface ResolvedMeasureI extends SampleMeasureI {
    type?: SampleColumnTypeType;
}

export interface RowSummaryI {
    groupColumns: ResolvedGroupColumnI[];
    limit: number;
    measures: ResolvedMeasureI[];
    sorts: SampleSortI[];
}

interface KeyI {
    cell: SampleCellType;
    label?: string;
}

interface GroupI {
    keys: KeyI[];
    rows: StoredRowI[];
    values: SampleCellType[];
}

type CompareType = (first: GroupI, second: GroupI) => number;

const AVERAGE_DIGITS = 15;
const DATE_TYPES: SampleColumnTypeType[] = ['DATE', 'DATE_TIME'];
const MAXIMUM_LIMIT = 500;
const NUMBER_TYPES: SampleColumnTypeType[] = ['NUMBER', 'INTEGER'];

const ORDERED_TYPES = [...NUMBER_TYPES, ...DATE_TYPES];

export function checkNames({groupColumns, limit, measures, sorts}: RowSummaryI) {
    if (limit < 1 || limit > MAXIMUM_LIMIT) {
        throw createInvalidRequestError(`The limit of a summary must be from 1 to ${MAXIMUM_LIMIT}, got ${limit}`);
    }

    const names = new Set<string>();
    const sortNames = new Set<string>();

    for (const {column} of groupColumns) {
        addName(names, column, `Group column '${column}' is given twice`);
    }

    for (const {name} of measures) {
        addName(names, name, `Measure '${name}' has the name of another measure or of a group column`);
    }

    for (const {column} of sorts) {
        addName(sortNames, column, `Sort '${column}' is given twice`);
    }
}

export function checkTypes({groupColumns, measures}: RowSummaryI) {
    for (const {column, type, unit} of groupColumns) {
        if (type === 'FILE') {
            throw createInvalidRequestError(`Column '${column}' holds files and cannot be grouped`);
        }

        if (unit) {
            checkType(`The unit ${unit}`, column, type, DATE_TYPES);
        }
    }

    for (const {column, function: measureFunction, type} of measures) {
        if (column && type) {
            const isNumberFunction = measureFunction === 'SUM' || measureFunction === 'AVERAGE';

            checkType(`The function ${measureFunction}`, column, type, isNumberFunction ? NUMBER_TYPES : ORDERED_TYPES);
        }
    }
}

export function summarizeRows(rows: StoredRowI[], summary: RowSummaryI, timeZone: string) {
    const {groupColumns, limit, measures, sorts} = summary;

    const isLatestFirst = sorts.length === 0 && groupColumns.length > 0 && DATE_TYPES.includes(groupColumns[0].type);

    const sortedGroups = createGroups(rows, summary, timeZone).sort(createOrder(summary, isLatestFirst));

    const isTruncated = sortedGroups.length > limit;

    const groups = isTruncated ? dropCutValue(sortedGroups, summary) : sortedGroups;

    if (isLatestFirst) {
        groups.reverse();
    }

    const shownGroups = groups.map(({keys, values}) => ({
        keys: Object.fromEntries(groupColumns.map(({column, type}, index) => [column, toJsonKey(type, keys[index])])),
        values: Object.fromEntries(
            measures.map(({name, type = 'INTEGER'}, index) => [name, toJsonValue(type, values[index])])
        ),
    }));

    return {groups: shownGroups, isTruncated, timeZone};
}

function addName(names: Set<string>, name: string, message: string) {
    const key = toColumnKey(name);

    if (names.has(key)) {
        throw createInvalidRequestError(message);
    }

    names.add(key);
}

function checkType(subject: string, column: string, type: SampleColumnTypeType, types: SampleColumnTypeType[]) {
    if (!types.includes(type)) {
        throw createInvalidRequestError(
            `${subject} does not fit column '${column}' of type ${type}; it fits columns of type ${types.join(', ')}`
        );
    }
}

function compareKeys(first: KeyI, second: KeyI, sign: number, emptySign: number) {
    if (first.cell === null || second.cell === null) {
        return emptySign * (Number(first.cell === null) - Number(second.cell === null));
    }

    if (first.label !== undefined && second.label !== undefined) {
        return sign * compareCells(first.label, second.label);
    }

    return sign * compareCells(first.cell, second.cell);
}

function createGroups(rows: StoredRowI[], {groupColumns, measures}: RowSummaryI, timeZone: string) {
    const groups = new Map<string, GroupI>();
    const keyReaders = groupColumns.map((groupColumn) => createKeyReader(groupColumn, timeZone));

    if (groupColumns.length === 0) {
        groups.set('[]', {keys: [], rows: [], values: []});
    }

    for (const row of rows) {
        const keys = keyReaders.map((readKey) => readKey(row));

        const groupKey = JSON.stringify(keys.map(({cell}) => (cell === null ? null : toCellText(cell))));

        const group = groups.get(groupKey) || {keys, rows: [], values: []};

        group.rows.push(row);

        groups.set(groupKey, group);
    }

    return [...groups.values()].map((group) => ({
        ...group,
        values: measures.map((measure) => measureRows(group.rows, measure)),
    }));
}

function createKeyReader({column, findLabel, type, unit = 'DAY'}: ResolvedGroupColumnI, timeZone: string) {
    const columnKey = toColumnKey(column);

    const toZoneDay = type === 'DATE_TIME' ? createZoneDayReader(timeZone) : toDay;

    return (row: StoredRowI): KeyI => {
        const cell = getCell(row, columnKey);

        if (cell === null || cell === '') {
            return {cell: null};
        }

        if (typeof cell === 'number') {
            return {cell: toFirstDayOfUnit(type === 'DATE_TIME' ? toZoneDay(cell) : cell, unit)};
        }

        return findLabel ? {cell, label: findLabel(cell as bigint)} : {cell};
    };
}

function createOrder({groupColumns, measures, sorts}: RowSummaryI, isLatestFirst: boolean): CompareType {
    const compares: CompareType[] = [];

    const addKeyCompares = (index: number, sign: number, idSign: number, emptySign: number) => {
        compares.push((first, second) => compareKeys(first.keys[index], second.keys[index], sign, emptySign));

        if (groupColumns[index].findLabel) {
            compares.push((first, second) =>
                compareKeys({cell: first.keys[index].cell}, {cell: second.keys[index].cell}, idSign, emptySign)
            );
        }
    };

    for (const {column, direction} of sorts) {
        const sign = direction === 'DESC' ? -1 : 1;
        const sortKey = toColumnKey(column);

        const groupIndex = groupColumns.findIndex((groupColumn) => toColumnKey(groupColumn.column) === sortKey);

        if (groupIndex >= 0) {
            addKeyCompares(groupIndex, sign, 1, 1);
        } else {
            const measureIndex = measures.findIndex(({name}) => toColumnKey(name) === sortKey);

            compares.push((first, second) =>
                compareKeys({cell: first.values[measureIndex]}, {cell: second.values[measureIndex]}, sign, 1)
            );
        }
    }

    const keySign = isLatestFirst ? -1 : 1;

    groupColumns.forEach((_, index) => addKeyCompares(index, keySign, keySign, keySign));

    return (first, second) => {
        for (const compare of compares) {
            const order = compare(first, second);

            if (order !== 0) {
                return order;
            }
        }

        return 0;
    };
}

function dropCutValue(groups: GroupI[], {groupColumns, limit, sorts}: RowSummaryI) {
    const keptGroups = groups.slice(0, limit);

    const isFirstColumnFirst =
        sorts.length === 0 || toColumnKey(sorts[0].column) === toColumnKey(groupColumns[0]?.column ?? '');

    if (groupColumns.length < 2 || !isFirstColumnFirst) {
        return keptGroups;
    }

    const [cutKey] = groups[limit].keys;

    const completeGroups = keptGroups.filter(({keys: [key]}) => toCellText(key.cell) !== toCellText(cutKey.cell));

    return completeGroups.length > 0 ? completeGroups : keptGroups;
}

function measureRows(rows: StoredRowI[], {column, function: measureFunction}: ResolvedMeasureI): SampleCellType {
    if (!column) {
        return BigInt(rows.length);
    }

    const columnKey = toColumnKey(column);

    const cells = rows.map((row) => getCell(row, columnKey)).filter((cell) => cell !== null);

    switch (measureFunction) {
        case 'AVERAGE':
            return cells.length > 0
                ? roundToDigits(divideDecimal(sumCells(cells), cells.length), AVERAGE_DIGITS)
                : null;
        case 'SUM':
            return sumCells(cells);
        default: {
            const sign = measureFunction === 'MAXIMUM' ? 1 : -1;

            return cells.reduce<SampleCellType>(
                (foundCell, cell) =>
                    foundCell === null || sign * compareCells(cell, foundCell) > 0 ? cell : foundCell,
                null
            );
        }
    }
}

function sumCells(cells: SampleCellType[]) {
    return cells.reduce<DecimalI>(
        (sum, cell) => addDecimals(sum, isDecimal(cell) ? cell : {digits: cell as bigint, scale: 0}),
        {digits: 0n, scale: 0}
    );
}

function toJsonKey(type: SampleColumnTypeType, {cell, label}: KeyI) {
    if (label !== undefined) {
        return {id: toJsonNumber({digits: cell as bigint, scale: 0}), label};
    }

    return toJsonValue(type === 'DATE_TIME' ? 'DATE' : type, cell);
}
