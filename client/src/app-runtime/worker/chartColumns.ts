import {toMistakenValue} from './chartOptions';
import {formatPeriod, toFirstDay} from './chartPeriods';
import {getLinkLabel, isLinkValue, isRowId, toIdName} from './links';

import type {ChartRowType} from './chartOptions';
import type {RowIdType, SummaryUnitType} from './protocol';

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
    const linkId = readLinkId(row, columnName);

    if (linkId !== undefined) {
        return {key: `link:${linkId}`, label: getLinkLabel(linkId, isLinkValue(value) ? value.label : String(value))};
    }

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

export function readLinkId(row: ChartRowType, columnName: string): RowIdType | undefined {
    const value = readField(row, columnName);

    if (isLinkValue(value)) {
        return value.id;
    }

    const id = typeof value === 'string' ? readField(row, toIdName(columnName)) : undefined;

    return isRowId(id) ? id : undefined;
}

export function toPeriodValue(period: string, unit: SummaryUnitType, locale?: string): ColumnValueI {
    return {key: `string:${period}`, label: formatPeriod(period, unit, locale), period};
}
