import {toMistakenValue} from './chartOptions';
import {formatPeriod, toFirstDay} from './chartPeriods';

import type {ChartRowType} from './chartOptions';
import type {SummaryUnitType} from './protocol';

export interface ColumnValueI {
    key: string;
    label: string;
    period?: string;
}

export const NO_VALUE: ColumnValueI = {key: 'null', label: 'No value'};

export function isWithoutValue(value: unknown) {
    return value === undefined || value === null || value === '';
}

export function listColumnValues(
    rows: ChartRowType[],
    columnName: string,
    unit?: SummaryUnitType,
    locale?: string
): ColumnValueI[] {
    const values = new Map<string, ColumnValueI>();

    for (const row of rows) {
        const value = readColumnValue(row, columnName, unit, locale);

        if (!values.has(value.key)) {
            values.set(value.key, value);
        }
    }

    return [...values.values()];
}

export function readColumnValue(
    row: ChartRowType,
    columnName: string,
    unit?: SummaryUnitType,
    locale?: string
): ColumnValueI {
    const value = readField(row, columnName);

    if (isWithoutValue(value)) {
        return NO_VALUE;
    }

    if (unit) {
        return toPeriodValue(toFirstDay(String(value), unit), unit, locale);
    }

    switch (typeof value) {
        case 'boolean':
            return {key: `boolean:${value}`, label: value ? 'Yes' : 'No'};
        case 'number':
            return {key: `number:${value}`, label: String(value)};
        case 'string':
            return {key: `string:${value}`, label: value.trim() === '' ? NO_VALUE.label : value};
        default:
            throw toMistakenValue(columnName, value, 'a text, a number, true or false');
    }
}

export function readField(row: ChartRowType, columnName: string) {
    return Object.hasOwn(row, columnName) ? row[columnName] : undefined;
}

export function toPeriodValue(period: string, unit: SummaryUnitType, locale?: string): ColumnValueI {
    return {key: `string:${period}`, label: formatPeriod(period, unit, locale), period};
}
