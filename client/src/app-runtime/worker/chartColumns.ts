import {toMistakenValue} from './chartOptions';
import {formatPeriod, toFirstDay} from './chartPeriods';
import {cutText} from './cutText';
import {getLinkLabel, hasRememberedLink, isLinkValue, isRowId, toIdName, toShortLinkLabel} from './links';

import type {ChartRowType} from './chartOptions';
import type {LinkValueI} from './links';
import type {RowIdType, SummaryUnitType} from './protocol';

export interface ColumnValueI extends NamedValueI {
    key: string;
    period?: string;
}

export interface NamedValueI {
    label: string;
    linkId?: RowIdType;
}

interface TextWithIdI {
    id: RowIdType;
    text: string;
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

    if (isLinkValue(value)) {
        const {id, label} = value;

        return {key: `link:${JSON.stringify([String(id), label])}`, label: getLinkLabel(id, label), linkId: id};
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

export function toLinkedGroups(groups: ChartRowType[], linkColumns: string[]) {
    return linkColumns.reduce((rows, column) => replaceTexts(rows, column, () => true), groups);
}

export function toLinkedRows(rows: ChartRowType[], columnNames: string[]) {
    return columnNames.reduce((linkedRows, column) => {
        const otherTexts = new Set<string>();

        for (const row of linkedRows) {
            const textWithId = readTextWithId(row, column);

            if (textWithId && !hasRememberedLink(column, textWithId.id, textWithId.text)) {
                otherTexts.add(textWithId.text);
            }
        }

        return replaceTexts(linkedRows, column, ({text}) => !otherTexts.has(text));
    }, rows);
}

export function toPeriodValue(period: string, unit: SummaryUnitType, locale?: string): ColumnValueI {
    return {key: `string:${period}`, label: formatPeriod(period, unit, locale), period};
}

export function toShownLabels(values: NamedValueI[], maximumLength: number) {
    const texts = values.map(({label, linkId}) =>
        linkId === undefined ? cutText(label, maximumLength) : toShortLinkLabel(linkId, label, maximumLength)
    );

    const idsByText = new Map<string, Set<string>>();

    values.forEach(({linkId}, index) => {
        if (linkId !== undefined) {
            const ids = idsByText.get(texts[index]) || new Set();

            idsByText.set(texts[index], ids.add(String(linkId)));
        }
    });

    return values.map(({linkId}, index) => {
        const text = texts[index];

        const ids = idsByText.get(text);

        if (linkId === undefined || !ids || ids.size < 2) {
            return text;
        }

        const suffix = ` (${linkId})`;

        return cutText(cutText(text, Math.max(maximumLength - suffix.length, 0)) + suffix, maximumLength);
    });
}

function readTextWithId(row: ChartRowType, columnName: string): TextWithIdI | undefined {
    const id = readField(row, toIdName(columnName));
    const text = readField(row, columnName);

    return typeof text === 'string' && isRowId(id) ? {id, text} : undefined;
}

function replaceTexts(rows: ChartRowType[], columnName: string, isLink: (textWithId: TextWithIdI) => boolean) {
    return rows.map((row) => {
        const textWithId = readTextWithId(row, columnName);

        if (!textWithId || !isLink(textWithId)) {
            return row;
        }

        const link: LinkValueI = {id: textWithId.id, label: textWithId.text, values: {}};

        return {...row, [columnName]: link};
    });
}
