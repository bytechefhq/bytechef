import {
    MAXIMUM_CATEGORIES,
    MAXIMUM_MARKS,
    findUnit,
    isMissingPairEmpty,
    listCategories,
    sortColumnValues,
} from './chartCategories';
import {OTHER_COLOR, holdColors, takeColors} from './chartColors';
import {
    type ColumnValueI,
    type NamedValueI,
    isWithoutValue,
    listColumnValues,
    readColumnValue,
    readField,
    toLinkedGroups,
    toLinkedRows,
    toShownLabels,
} from './chartColumns';
import {
    ChartMistakeError,
    type ChartOptionsI,
    type ChartRowType,
    type ChartSummaryI,
    MAXIMUM_SERIES,
    checkLineOrder,
    checkOptions,
    checkRows,
    isAdditive,
    isSortedByMeasure,
    readFormat,
    readSummary,
    toNumber,
} from './chartOptions';
import {cutText} from './cutText';
import {getErrorMessage} from './errors';
import {NOT_ALL_GROUPS_NOTE, findNote} from './summaries';

import type {ChartDescriptionType, SummaryUnitType} from './protocol';

export {ChartMistakeError};
export type {ChartOptionsI};

interface SeriesI extends NamedValueI {
    isOther?: boolean;
    key: string;
    values: (number | null)[];
}

interface ShapeI {
    categories: NamedValueI[];
    colorGroup: string;
    series: SeriesI[];
}

export const TOO_MANY_POINTS_MESSAGE = 'This chart has too many points to show';
export const TOO_MANY_SERIES_MESSAGE = 'This chart has too many series to show';

const colorsByDescription = new WeakMap<ChartDescriptionType, [groupName: string, keys: string[]]>();

const DATELESS_ROWS_NOTE = 'Rows without a date are not shown';
const LOADING_MESSAGE = 'Loading\u2026';
const MAXIMUM_LABEL_LENGTH = 100;
const MAXIMUM_TEXT_LENGTH = 200;
const NEGATIVE_PIE_MESSAGE = "A pie can't show negative values";
const NOTHING_MESSAGE = 'Nothing to show yet';
const NUMBERLESS_ROWS_NOTE = 'Rows without a number are not shown';
const OTHER_LABEL = 'Other';
const SERIES_COLOR_GROUP = 'series';
const UTC_DAYS_NOTE = 'Days are in UTC, not in your time zone';

export function createChartDescription(options: ChartOptionsI, locale?: string): ChartDescriptionType {
    checkOptions(options);

    const {data, summary} = options;

    if (!summary) {
        return describeRows(data!, options);
    }

    const stateTexts = getStateTexts(summary);

    try {
        return describeSummary(summary, stateTexts, options, locale);
    } catch (error) {
        if (stateTexts.length > 0 && error instanceof ChartMistakeError) {
            return createMessage(options, stateTexts[0]);
        }

        throw error;
    }
}

export function createMessage({title}: ChartOptionsI, message: string, notes: string[] = []): ChartDescriptionType {
    return {
        message: cutText(message, MAXIMUM_TEXT_LENGTH),
        ...toNote(notes),
        title: typeof title === 'string' ? cutText(title, MAXIMUM_TEXT_LENGTH) : '',
    };
}

export function getShownOptions(
    options: ChartOptionsI,
    answeredOptions?: ChartOptionsI,
    drawnOptions?: ChartOptionsI
): ChartOptionsI {
    const {summary} = options;

    if (!summary || isAnswered(options)) {
        return options;
    }

    if (summary.groups && summary.groups === answeredOptions?.summary?.groups) {
        return {...answeredOptions, summary};
    }

    if (drawnOptions?.summary && summary.isLoading && !summary.groups?.length) {
        return {...drawnOptions, summary: {...drawnOptions.summary, error: null, isLoading: true}};
    }

    return options;
}

export function holdDescriptionColors(description: ChartDescriptionType) {
    const colors = colorsByDescription.get(description);

    return colors && holdColors(...colors);
}

export function isAnswered({summary}: ChartOptionsI): boolean {
    return !summary || getStateTexts(summary).length === 0;
}

function addUpOthers(series: SeriesI[]): SeriesI[] {
    const bySize = series
        .map(({key, values}) => ({key, size: Math.abs(addUp(values.filter((value) => value !== null)))}))
        .sort((first, second) => second.size - first.size);

    const keptKeys = new Set(bySize.slice(0, MAXIMUM_SERIES - 1).map(({key}) => key));

    const others = series.filter(({key}) => !keptKeys.has(key));

    const values = series[0].values.map((_, index) => {
        const parts = others.map((other) => other.values[index]);

        return parts.includes(null) ? null : addUp(parts as number[]);
    });

    return [
        ...series.filter(({key}) => keptKeys.has(key)),
        {isOther: true, key: OTHER_LABEL, label: OTHER_LABEL, values},
    ];
}

function addUp(values: number[]) {
    return values.reduce((sum, value) => sum + value, 0);
}

function createDescription(
    options: ChartOptionsI,
    {categories, colorGroup, series}: ShapeI,
    notes: string[]
): ChartDescriptionType {
    if (categories.length === 0) {
        return createMessage(options, NOTHING_MESSAGE, notes);
    }

    if (categories.length > MAXIMUM_CATEGORIES || categories.length * series.length > MAXIMUM_MARKS) {
        return createMessage(options, TOO_MANY_POINTS_MESSAGE, notes);
    }

    const colorKeys = series.filter(({isOther}) => !isOther).map(({key}) => key);

    const colors = takeColors(colorGroup, colorKeys);

    const seriesLabels = toShownLabels(series, MAXIMUM_LABEL_LENGTH);

    const description: ChartDescriptionType = {
        categories: toShownLabels(categories, MAXIMUM_LABEL_LENGTH),
        format: readFormat(options.format),
        ...toNote(notes),
        series: series.map(({isOther, values}, index) => ({
            color: isOther ? OTHER_COLOR : colors[index],
            label: seriesLabels[index],
            values,
        })),
        title: cutText(options.title, MAXIMUM_TEXT_LENGTH),
        type: options.type,
    };

    colorsByDescription.set(description, [colorGroup, colorKeys]);

    return description;
}

function describePie(
    options: ChartOptionsI,
    rows: ChartRowType[],
    stateTexts: string[],
    unit?: SummaryUnitType,
    locale?: string
): ChartDescriptionType {
    const {series, x} = options;

    const [{key: seriesKey}] = series;

    const sizedValues = rows.map((row) => ({
        ...readColumnValue(row, x, unit, locale),
        size: toNumber(readField(row, seriesKey), seriesKey),
    }));

    const slices = sizedValues
        .filter((value): value is ColumnValueI & {size: number} => value.size !== null && value.size !== 0)
        .sort((first, second) => second.size - first.size);

    const notes = sizedValues.some(({size}) => size === null) ? [NUMBERLESS_ROWS_NOTE, ...stateTexts] : stateTexts;

    if (slices.some(({size}) => size < 0)) {
        return createMessage(options, NEGATIVE_PIE_MESSAGE, notes);
    }

    if (slices.length === 0) {
        return createMessage(options, NOTHING_MESSAGE, notes);
    }

    const shownCount = slices.length > MAXIMUM_SERIES ? MAXIMUM_SERIES - 1 : MAXIMUM_SERIES;

    const shownSeries: SeriesI[] = slices
        .slice(0, shownCount)
        .map(({key, label, linkId, size}) => ({key, label, linkId, values: [size]}));

    const otherSlices = slices.slice(shownCount);

    if (otherSlices.length > 0) {
        const values = [addUp(otherSlices.map(({size}) => size))];

        shownSeries.push({isOther: true, key: OTHER_LABEL, label: OTHER_LABEL, values});
    }

    return createDescription(
        options,
        {categories: [{label: getSeriesLabel(series[0])}], colorGroup: toColorGroup(x), series: shownSeries},
        notes
    );
}

function describeRows(data: ChartRowType[], options: ChartOptionsI): ChartDescriptionType {
    checkRows(data, options);

    if (data.length === 0) {
        return createMessage(options, NOTHING_MESSAGE);
    }

    const {series, splitBy, type, x} = options;

    const note = findNote(data);
    const rows = toLinkedRows(data, splitBy ? [x, splitBy] : [x]);

    const notes = note ? [note] : [];

    if (type === 'pie') {
        return note ? createMessage(options, note) : describePie(options, rows, []);
    }

    if (splitBy) {
        return describeSplitRows(rows, splitBy, notes, options);
    }

    return createDescription(
        options,
        {
            categories: rows.map((row) => readColumnValue(row, x)),
            colorGroup: SERIES_COLOR_GROUP,
            series: series.map((entry) => ({
                key: entry.key,
                label: getSeriesLabel(entry),
                values: rows.map((row) => toNumber(readField(row, entry.key), entry.key)),
            })),
        },
        notes
    );
}

function describeSplitRows(
    rows: ChartRowType[],
    splitBy: string,
    notes: string[],
    options: ChartOptionsI
): ChartDescriptionType {
    const {series, x} = options;

    const [{key: seriesKey}] = series;

    const cells = new Map<string, number | null>();

    for (const row of rows) {
        const cellKey = toCellKey(readColumnValue(row, x), readColumnValue(row, splitBy));

        if (cells.has(cellKey)) {
            throw new ChartMistakeError(
                `Two rows have the same '${x}' and '${splitBy}'. Use useSummary to add them up.`
            );
        }

        cells.set(cellKey, toNumber(readField(row, seriesKey), seriesKey));
    }

    const categories = listColumnValues(rows, x);
    const splitValues = listColumnValues(rows, splitBy);

    if (splitValues.length > MAXIMUM_SERIES) {
        return createMessage(options, TOO_MANY_SERIES_MESSAGE, notes);
    }

    return createDescription(
        options,
        {
            categories,
            colorGroup: toColorGroup(splitBy),
            series: splitValues.map((splitValue) => ({
                key: splitValue.key,
                label: splitValue.label,
                linkId: splitValue.linkId,
                values: categories.map((category) => cells.get(toCellKey(category, splitValue)) ?? null),
            })),
        },
        notes
    );
}

function describeSummary(
    summary: ChartSummaryI,
    stateTexts: string[],
    options: ChartOptionsI,
    locale?: string
): ChartDescriptionType {
    const rememberedSummary = readSummary(summary.groups, options);

    if (!Array.isArray(summary.groups) || summary.groups.length === 0) {
        return createMessage(options, stateTexts[0] || NOTHING_MESSAGE);
    }

    const {
        hasUtcDays,
        isTruncated,
        linkColumns,
        query,
        query: {measures},
    } = rememberedSummary;
    const {series, splitBy, type, x} = options;

    const groups = toLinkedGroups(summary.groups, linkColumns);

    const unit = findUnit(groups, x, rememberedSummary);

    const splitUnit = splitBy ? findUnit(groups, splitBy, rememberedSummary) : undefined;

    const noteTexts = [...(hasUtcDays && (unit || splitUnit) ? [UTC_DAYS_NOTE] : []), ...stateTexts];

    checkLineOrder(options, unit !== undefined, isSortedByMeasure(query));

    if (type === 'pie') {
        return isTruncated
            ? createMessage(options, NOT_ALL_GROUPS_NOTE, stateTexts)
            : describePie(options, groups, noteTexts, unit, locale);
    }

    const isWithoutDateless = type === 'line' && unit !== undefined;

    const shownGroups = isWithoutDateless ? groups.filter((group) => !isWithoutValue(readField(group, x))) : groups;

    const canBeZero = isMissingPairEmpty(groups, rememberedSummary);

    const isAdditiveMeasure = (key: string) => isAdditive(measures.find(({name}) => name === key)?.function);

    const splitValues = splitBy
        ? sortColumnValues(listColumnValues(shownGroups, splitBy, splitUnit, locale), splitBy, rememberedSummary)
        : [];

    if (splitValues.length > MAXIMUM_SERIES && !isAdditiveMeasure(series[0].key)) {
        return createMessage(options, TOO_MANY_SERIES_MESSAGE, stateTexts);
    }

    const cells = new Map<string, ChartRowType>();

    for (const group of shownGroups) {
        const cellKey = toCellKey(
            readColumnValue(group, x, unit, locale),
            splitBy ? readColumnValue(group, splitBy, splitUnit, locale) : undefined
        );

        if (cells.has(cellKey)) {
            throw new Error(`Two groups of the summary have the same '${x}'${splitBy ? ` and '${splitBy}'` : ''}.`);
        }

        cells.set(cellKey, group);
    }

    const {categories: allCategories, notes: rangeNotes} = listCategories(
        listColumnValues(shownGroups, x, unit, locale),
        Math.min(splitBy ? splitValues.length : series.length, MAXIMUM_SERIES),
        x,
        unit,
        rememberedSummary,
        locale
    );

    const createSeries = (key: string, label: string, measureName: string, splitValue?: ColumnValueI): SeriesI => {
        const missingValue = canBeZero && isAdditiveMeasure(measureName) ? 0 : null;

        return {
            key,
            label,
            linkId: splitValue?.linkId,
            values: allCategories.map((category) => {
                const group = cells.get(toCellKey(category, splitValue));

                return group ? toNumber(readField(group, measureName), measureName) : missingValue;
            }),
        };
    };

    const allSeries = splitBy
        ? splitValues.map((splitValue) => createSeries(splitValue.key, splitValue.label, series[0].key, splitValue))
        : series.map((entry) => createSeries(entry.key, getSeriesLabel(entry), entry.key));

    return createDescription(
        options,
        {
            categories: allCategories,
            colorGroup: splitBy ? toColorGroup(splitBy) : SERIES_COLOR_GROUP,
            series: allSeries.length > MAXIMUM_SERIES ? addUpOthers(allSeries) : allSeries,
        },
        [
            ...(isTruncated ? [NOT_ALL_GROUPS_NOTE] : []),
            ...rangeNotes,
            ...(shownGroups.length < groups.length ? [DATELESS_ROWS_NOTE] : []),
            ...noteTexts,
        ]
    );
}

function getSeriesLabel({key, label}: ChartOptionsI['series'][number]) {
    return typeof label === 'string' && label.trim() !== '' ? label : key;
}

function getStateTexts({error, isLoading}: ChartSummaryI) {
    return [...(isLoading ? [LOADING_MESSAGE] : []), ...(error ? [getErrorMessage(error)] : [])];
}

function toCellKey(category: ColumnValueI, splitValue?: ColumnValueI) {
    return JSON.stringify([category.key, splitValue?.key]);
}

function toColorGroup(columnName: string) {
    return `column:${columnName}`;
}

function toNote(notes: string[]) {
    return notes.length > 0 ? {note: cutText([...new Set(notes)].join('. '), MAXIMUM_TEXT_LENGTH)} : {};
}
