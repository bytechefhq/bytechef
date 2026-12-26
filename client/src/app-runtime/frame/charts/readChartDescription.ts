import {isRecord} from '../attributes';

import type {ChartDescriptionType, ChartSeriesI, ChartTypeType} from '../../worker/protocol';

export const MAXIMUM_CHARACTERS = 200_000;

const CHART_TYPES: ChartTypeType[] = ['bar', 'line', 'pie'];
const FORMAT_PATTERN = /^(number|percent|[A-Z]{3})$/;
const MAXIMUM_CATEGORIES = 500;
const MAXIMUM_COLOR = 8;
const MAXIMUM_LABEL_LENGTH = 100;
const MAXIMUM_MARKS = 2000;
const MAXIMUM_SERIES = 8;
const MAXIMUM_TEXT_LENGTH = 200;
const TOO_MANY_POINTS_MESSAGE = 'This chart has too many points to show';

export function readChartDescription(text: unknown): ChartDescriptionType | undefined {
    if (typeof text !== 'string') {
        return undefined;
    }

    if (text.length > MAXIMUM_CHARACTERS) {
        return {message: TOO_MANY_POINTS_MESSAGE, title: ''};
    }

    const description = parse(text);

    if (!isRecord(description)) {
        return undefined;
    }

    const {message, note, title, type} = description;

    if (typeof title !== 'string' || (note !== undefined && typeof note !== 'string')) {
        return undefined;
    }

    const texts = {
        ...(note === undefined ? {} : {note: cutText(note, MAXIMUM_TEXT_LENGTH)}),
        title: cutText(title, MAXIMUM_TEXT_LENGTH),
    };

    if (type === undefined) {
        return typeof message === 'string' ? {message: cutText(message, MAXIMUM_TEXT_LENGTH), ...texts} : undefined;
    }

    return readChart(description, texts);
}

function cutText(text: string, maximumLength: number) {
    if (text.length <= maximumLength) {
        return text;
    }

    const cut = text.slice(0, maximumLength);

    return /[\ud800-\udbff]$/.test(cut) ? cut.slice(0, -1) : cut;
}

function isColor(color: unknown): color is number {
    return Number.isInteger(color) && (color as number) >= 0 && (color as number) <= MAXIMUM_COLOR;
}

function isValue(value: unknown): value is number | null {
    return value === null || Number.isFinite(value);
}

function parse(text: string): unknown {
    try {
        return JSON.parse(text);
    } catch {
        return undefined;
    }
}

function readChart(
    {categories, format, series, type}: Record<string, unknown>,
    texts: {note?: string; title: string}
): ChartDescriptionType | undefined {
    const chartType = CHART_TYPES.find((knownType) => knownType === type);

    if (
        !chartType ||
        typeof format !== 'string' ||
        !FORMAT_PATTERN.test(format) ||
        !Array.isArray(categories) ||
        categories.length === 0 ||
        !Array.isArray(series) ||
        series.length === 0 ||
        series.length > MAXIMUM_SERIES
    ) {
        return undefined;
    }

    if (categories.length > MAXIMUM_CATEGORIES || categories.length * series.length > MAXIMUM_MARKS) {
        return {message: TOO_MANY_POINTS_MESSAGE, title: texts.title};
    }

    const readSeriesList = series.map((entry) => readSeries(entry, categories.length));

    if (
        !categories.every((category) => typeof category === 'string') ||
        !readSeriesList.every((entry) => entry !== undefined) ||
        (chartType === 'pie' && (categories.length > 1 || !isPie(readSeriesList)))
    ) {
        return undefined;
    }

    return {
        categories: categories.map((category) => cutText(category, MAXIMUM_LABEL_LENGTH)),
        format,
        series: readSeriesList,
        type: chartType,
        ...texts,
    };
}

function isPie(series: ChartSeriesI[]) {
    const values = series.map((entry) => entry.values[0] ?? 0);

    return values.every((value) => value >= 0) && values.some((value) => value > 0);
}

function readSeries(series: unknown, length: number): ChartSeriesI | undefined {
    if (!isRecord(series)) {
        return undefined;
    }

    const {color, label, values} = series;

    if (
        !isColor(color) ||
        typeof label !== 'string' ||
        !Array.isArray(values) ||
        values.length !== length ||
        !values.every(isValue)
    ) {
        return undefined;
    }

    return {
        color,
        label: cutText(label, MAXIMUM_LABEL_LENGTH),
        values: values.map((value) => (value === 0 ? 0 : value)),
    };
}
