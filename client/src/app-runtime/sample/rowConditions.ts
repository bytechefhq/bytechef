import {coerceValue, compareCells, toShownValue} from './columnValues';
import {createInvalidRequestError} from './sampleErrors';
import {type StoredRowI, getCell, toColumnKey} from './storedTables';

import type {SampleFilterI} from './callReader';
import type {SampleCellType, SampleColumnTypeType} from './sampleTypes';

export type RowCheckType = (row: StoredRowI) => boolean;

export interface ResolvedFilterI extends SampleFilterI {
    type: SampleColumnTypeType;
}

const TEXT_OPERATIONS = [
    'CONTAINS',
    'CONTAINS_IGNORE_CASE',
    'ENDS_WITH',
    'EQUALS_IGNORE_CASE',
    'NOT_CONTAINS',
    'STARTS_WITH',
];

export function createRowCheck(groups: ResolvedFilterI[][]): RowCheckType {
    if (groups.length === 0 || groups.some((group) => group.length === 0)) {
        return () => true;
    }

    const groupChecks = groups.map((group) => group.map(createFilterCheck));

    return (row) => groupChecks.some((checks) => checks.every((check) => check(row)));
}

function createFilterCheck(filter: ResolvedFilterI): RowCheckType {
    const {column, operation, type, value} = filter;

    if (TEXT_OPERATIONS.includes(operation) && type !== 'STRING') {
        throw createInvalidRequestError(
            `Filter operation ${operation} is only supported on text columns, but column '${column}' is ${type}`
        );
    }

    const checkCell = createCellCheck(filter);
    const columnKey = toColumnKey(column);

    const isNullMatching = operation === 'EMPTY' || operation === 'NOT_CONTAINS' || operation === 'NOT_EQUALS';

    if (operation === 'BETWEEN') {
        checkBounds(filter, value as unknown[]);
    }

    return (row) => {
        const cell = getCell(row, columnKey);

        return cell === null ? isNullMatching : checkCell(cell);
    };
}

function checkBounds({column, type}: ResolvedFilterI, [lowerValue, upperValue]: unknown[]) {
    const lowerCell = coerceValue({name: column, type}, lowerValue, false);
    const upperCell = coerceValue({name: column, type}, upperValue, false);

    if (type !== 'STRING' && compareCells(lowerCell, upperCell) > 0) {
        throw createInvalidRequestError(
            `Filter on column '${column}' with operation BETWEEN has Value ${toShownValue(lowerValue)} ` +
                `after To Value ${toShownValue(upperValue)}`
        );
    }
}

function createCellCheck({column, operation, type, value}: ResolvedFilterI): (cell: SampleCellType) => boolean {
    const toCell = (rawValue: unknown) => coerceValue({name: column, type}, rawValue, false);

    const isEqual = (cell: SampleCellType, otherCell: SampleCellType) => compareCells(cell, otherCell) === 0;

    switch (operation) {
        case 'BETWEEN': {
            const [lowerCell, upperCell] = (value as unknown[]).map(toCell);

            return (cell) => compareCells(cell, lowerCell) >= 0 && compareCells(cell, upperCell) <= 0;
        }
        case 'EMPTY':
            return (cell) => cell === '';
        case 'IN': {
            const filterCells = (value as unknown[]).map(toCell);

            return (cell) => filterCells.some((filterCell) => isEqual(cell, filterCell));
        }
        case 'NOT_EMPTY':
            return (cell) => cell !== '';
        default:
    }

    const filterCell = toCell(value);

    const filterText = typeof value === 'string' ? value : String(filterCell);

    const lowerCaseText = filterText.toLowerCase();

    switch (operation) {
        case 'CONTAINS':
            return (cell) => String(cell).includes(filterText);
        case 'CONTAINS_IGNORE_CASE':
            return (cell) => String(cell).toLowerCase().includes(lowerCaseText);
        case 'ENDS_WITH':
            return (cell) => String(cell).endsWith(filterText);
        case 'EQUALS_IGNORE_CASE':
            return (cell) => String(cell).toLowerCase() === String(filterCell).toLowerCase();
        case 'GREATER':
            return (cell) => compareCells(cell, filterCell) > 0;
        case 'GREATER_EQUALS':
            return (cell) => compareCells(cell, filterCell) >= 0;
        case 'LESS':
            return (cell) => compareCells(cell, filterCell) < 0;
        case 'LESS_EQUALS':
            return (cell) => compareCells(cell, filterCell) <= 0;
        case 'NOT_CONTAINS':
            return (cell) => !String(cell).includes(filterText);
        case 'NOT_EQUALS':
            return (cell) => !isEqual(cell, filterCell);
        case 'STARTS_WITH':
            return (cell) => String(cell).startsWith(filterText);
        default:
            return (cell) => isEqual(cell, filterCell);
    }
}
