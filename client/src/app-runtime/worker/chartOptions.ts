import {findSummary} from './summaries';

import type {ChartTypeType, SummaryFunctionType, SummaryQueryI} from './protocol';

export type ChartRowType = Record<string, unknown>;

export interface ChartSummaryI {
    error?: Error | null;
    groups: ChartRowType[];
    isLoading?: boolean;
}

export interface ChartOptionsI {
    data?: ChartRowType[];
    format?: string;
    series: {key: string; label?: string}[];
    splitBy?: string;
    summary?: ChartSummaryI;
    title: string;
    type: ChartTypeType;
    x: string;
}

export class ChartMistakeError extends Error {
    override name = 'ChartMistakeError';
}

export const MAXIMUM_SERIES = 8;

const ADDITIVE_FUNCTIONS: SummaryFunctionType[] = ['COUNT', 'SUM'];
const CHART_TYPES: ChartTypeType[] = ['bar', 'line', 'pie'];
const CURRENCY_PATTERN = /^[a-z]{3}$/i;
const DECIMAL_PATTERN = /^[+-]?(\d+\.?\d*|\.\d+)(e[+-]?\d+)?$/i;
const FORMATS = ['number', 'percent'];
const MAXIMUM_NAMED_COLUMNS = 20;
const MAXIMUM_VALUE_LENGTH = 100;
const ROWS_MESSAGE = "'data' takes a list of rows, such as [{month: 'Oct', total: 3}].";
const SERIES_MESSAGE = "Write the numbers to show as a list, such as series: [{key: 'total', label: 'Total'}].";
const SORTED_LINE_MESSAGE = "A line needs its dates in order. Leave out 'sort'.";

export function checkOptions({data, format, series, splitBy, summary, title, type, x}: ChartOptionsI) {
    if (!data && !summary) {
        throw new ChartMistakeError(
            "A chart needs 'summary', the result of useSummary, or 'data', a list of rows, which may be empty."
        );
    }

    if (data && summary) {
        throw new ChartMistakeError("A chart takes 'summary' or 'data', not both. Leave out one of them.");
    }

    if (!isName(title)) {
        throw new ChartMistakeError("Add 'title', a text that says what the chart shows.");
    }

    if (!CHART_TYPES.includes(type)) {
        throw new ChartMistakeError(`The type of a chart is 'bar', 'line' or 'pie', not ${toShortText(type)}.`);
    }

    if (!isName(x)) {
        throw new ChartMistakeError("Add 'x', the name of the column with the categories, such as x: 'status'.");
    }

    if (format !== undefined && format !== null && !isFormat(format)) {
        throw new ChartMistakeError(
            `The format of a chart is 'number', 'percent' or a currency code such as 'EUR', not ${toShortText(format)}.`
        );
    }

    const rows = data || summary?.groups;

    const isWithoutRows = !rows || rows.length === 0;

    if (
        !Array.isArray(series) ||
        (series.length === 0 && !isWithoutRows) ||
        !series.every((entry) => isName(entry?.key))
    ) {
        throw new ChartMistakeError(SERIES_MESSAGE);
    }

    if (series.length > MAXIMUM_SERIES) {
        throw new ChartMistakeError(`'series' has ${series.length} entries. Write at most ${MAXIMUM_SERIES}.`);
    }

    if (type === 'pie' && splitBy) {
        throw new ChartMistakeError("A pie has one slice for each value of 'x'. Leave out 'splitBy'.");
    }

    if (series.length > 1 && (splitBy || type === 'pie')) {
        throw new ChartMistakeError(
            `${splitBy ? "A chart with 'splitBy'" : 'A pie'} shows one number. Write 'series' with one entry.`
        );
    }
}

export function checkLineOrder({type}: ChartOptionsI, isDate: boolean, isSortedByMeasure: boolean) {
    if (type === 'line' && isDate && isSortedByMeasure) {
        throw new ChartMistakeError(SORTED_LINE_MESSAGE);
    }
}

export function checkRows(rows: unknown, {series, splitBy, x}: ChartOptionsI) {
    if (!Array.isArray(rows) || !rows.every((row) => typeof row === 'object' && row !== null)) {
        throw new ChartMistakeError(ROWS_MESSAGE);
    }

    if (rows.length === 0) {
        return;
    }

    const neededColumns = [x, ...(splitBy ? [splitBy] : []), ...series.map(({key}) => key)];

    const missingColumn = neededColumns.find((column) => !rows.some((row) => Object.hasOwn(row, column)));

    if (missingColumn !== undefined) {
        const columns = [...new Set(rows.flatMap((row) => Object.keys(row)))];

        throw new ChartMistakeError(
            `No row has the column '${missingColumn}'. The columns are ${toNames(columns.slice(0, MAXIMUM_NAMED_COLUMNS))}.`
        );
    }
}

export function isAdditive(functionName?: SummaryFunctionType) {
    return functionName !== undefined && ADDITIVE_FUNCTIONS.includes(functionName);
}

export function isSameName(firstName: string, secondName: string) {
    return firstName.toLowerCase() === secondName.toLowerCase();
}

export function isSortedByMeasure({groupBy = [], sorts = []}: SummaryQueryI) {
    const [sort] = sorts;

    return sort !== undefined && !groupBy.some(({column}) => isSameName(column, sort.column));
}

export function readFormat(format?: string | null) {
    if (!format) {
        return 'number';
    }

    return FORMATS.includes(format) ? format : format.toUpperCase();
}

export function readSummary(groups: ChartRowType[], options: ChartOptionsI) {
    const rememberedSummary = findSummary(groups);

    if (!rememberedSummary) {
        throw new ChartMistakeError("Pass the result of useSummary unchanged, or use 'data'.");
    }

    checkQuery(rememberedSummary.query, options);

    return rememberedSummary;
}

export function toMistakenValue(column: string, value: unknown, expected: string) {
    return new ChartMistakeError(`The column '${column}' holds ${toShortText(value)}, which is not ${expected}.`);
}

export function toNumber(value: unknown, column: string): number | null {
    if (value === undefined || value === null) {
        return null;
    }

    if (typeof value === 'number') {
        return Number.isFinite(value) ? value : null;
    }

    const text = typeof value === 'string' ? value.trim() : undefined;

    if (text === '') {
        return null;
    }

    if (text === undefined || !DECIMAL_PATTERN.test(text)) {
        throw toMistakenValue(column, value, "a number. Name a column with numbers in 'series'");
    }

    const parsedNumber = Number(text);

    return Number.isFinite(parsedNumber) ? parsedNumber : null;
}

function checkQuery(query: SummaryQueryI, options: ChartOptionsI) {
    const {groupBy = [], measures} = query;
    const {series, splitBy, type, x} = options;

    const groupColumns = groupBy.map(({column}) => column);

    if (groupColumns.length === 0) {
        throw new ChartMistakeError(`The summary has only one total. Add groupBy: '${x}' to useSummary.`);
    }

    if (!groupColumns.includes(x)) {
        throw new ChartMistakeError(
            `The summary is grouped by ${toNames(groupColumns)}, not by '${x}'. Write x: '${groupColumns[0]}'.`
        );
    }

    const otherColumn = groupColumns.find((column) => column !== x);

    if (otherColumn && type === 'pie') {
        throw new ChartMistakeError(
            `The summary is grouped by ${toNames(groupColumns)}. Group by one column for a pie, such as groupBy: '${x}'.`
        );
    }

    if (otherColumn && !splitBy) {
        throw new ChartMistakeError(
            `The summary is grouped by ${toNames(groupColumns)}. Add splitBy: '${otherColumn}'.`
        );
    }

    if (otherColumn && splitBy !== otherColumn) {
        throw new ChartMistakeError(
            `The summary is grouped by ${toNames(groupColumns)}. Write splitBy: '${otherColumn}'.`
        );
    }

    if (!otherColumn && splitBy === x) {
        throw new ChartMistakeError(
            "'splitBy' must name another column than 'x'. Leave it out or group by two columns."
        );
    }

    if (!otherColumn && splitBy) {
        throw new ChartMistakeError(
            `The summary is grouped by '${x}' only. Add '${splitBy}' to groupBy or leave out 'splitBy'.`
        );
    }

    for (const {key} of series) {
        const measure = measures.find(({name}) => name === key);

        if (!measure) {
            throw new ChartMistakeError(
                `The summary has no measure '${key}'. Its measures are ${toNames(measures.map(({name}) => name))}.`
            );
        }

        if (type === 'pie' && !isAdditive(measure.function)) {
            throw new ChartMistakeError(
                `A pie shows a count or a sum, and '${key}' is neither. Use type: 'bar' or another measure.`
            );
        }
    }

    const {unit} = groupBy.find(({column}) => column === x)!;

    checkLineOrder(options, unit !== undefined, isSortedByMeasure(query));
}

function isFormat(format: unknown) {
    return typeof format === 'string' && (FORMATS.includes(format) || CURRENCY_PATTERN.test(format));
}

function isName(value: unknown) {
    return typeof value === 'string' && value.trim() !== '';
}

function toNames(names: string[]) {
    const quotedNames = names.map((name) => `'${name}'`);

    return quotedNames.length > 1
        ? `${quotedNames.slice(0, -1).join(', ')} and ${quotedNames.at(-1)}`
        : quotedNames.join('');
}

export function toShortText(value: unknown) {
    let text: string | undefined;

    try {
        text = JSON.stringify(value);
    } catch {
        text = undefined;
    }

    return (text ?? typeof value).slice(0, MAXIMUM_VALUE_LENGTH);
}
