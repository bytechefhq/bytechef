const CHART_FILE_NAME_PATTERN = /\.chart(-\d+)*\.json$/i;

const MAX_ROWS = 1000;
const MAX_SERIES = 8;
const MAX_SLICES = 50;

type ChartRowType = Record<string, unknown>;

export type SeriesChartRowType = {category: string} & {[seriesKey: `series${number}`]: number | null};

interface SeriesChartI {
    rows: SeriesChartRowType[];
    seriesLabels: string[];
    title?: string;
    type: 'area' | 'bar' | 'line';
}

interface PieChartI {
    slices: {label: string; value: number}[];
    title?: string;
    type: 'pie';
}

export type ChartType = PieChartI | SeriesChartI;

class InvalidChartError extends Error {}

const isRecord = (value: unknown): value is ChartRowType =>
    typeof value === 'object' && value !== null && !Array.isArray(value);

const getValue = (row: ChartRowType, key: string): unknown => (Object.hasOwn(row, key) ? row[key] : undefined);

const requireColumn = (rows: ChartRowType[], propertyName: string, key: unknown): string => {
    if (typeof key !== 'string' || !key) {
        throw new InvalidChartError(`${propertyName} must be the name of a column.`);
    }

    if (rows.every((row) => getValue(row, key) == null)) {
        throw new InvalidChartError(`${propertyName} "${key}" is not a column of data.`);
    }

    return key;
};

const toLabel = (row: ChartRowType, key: string): string => {
    const value = getValue(row, key);

    if (value == null) {
        return '';
    }

    if (typeof value === 'object') {
        throw new InvalidChartError(`Every value of "${key}" must be a text or a number.`);
    }

    return String(value);
};

const toNumber = (row: ChartRowType, key: string): number | null => {
    const value = getValue(row, key);

    if (value == null) {
        return null;
    }

    if (typeof value !== 'number' || !Number.isFinite(value)) {
        throw new InvalidChartError(`Every value of "${key}" must be a number.`);
    }

    return value;
};

const toPieChart = (chart: ChartRowType, rows: ChartRowType[], title?: string): PieChartI => {
    if (rows.length > MAX_SLICES) {
        throw new InvalidChartError(`A pie chart can have at most ${MAX_SLICES} rows of data.`);
    }

    const labelKey = requireColumn(rows, 'labelKey', chart.labelKey);
    const valueKey = requireColumn(rows, 'valueKey', chart.valueKey);

    const slices = rows.map((row) => {
        const value = toNumber(row, valueKey);

        if (value === null) {
            throw new InvalidChartError(`A pie chart needs a number in "${valueKey}" of every row.`);
        }

        return {label: toLabel(row, labelKey), value};
    });

    if (slices.some((slice) => slice.value < 0)) {
        throw new InvalidChartError(`A pie chart cannot show the negative values of "${valueKey}".`);
    }

    const sum = slices.reduce((total, slice) => total + slice.value, 0);

    if (sum <= 0 || !Number.isFinite(sum)) {
        throw new InvalidChartError(`The values of "${valueKey}" must add up to a finite number above 0.`);
    }

    return {slices, title, type: 'pie'};
};

const toSeriesChart = (
    chart: ChartRowType,
    rows: ChartRowType[],
    type: SeriesChartI['type'],
    title?: string
): SeriesChartI => {
    if (rows.length > MAX_ROWS) {
        throw new InvalidChartError(`A chart can have at most ${MAX_ROWS} rows of data.`);
    }

    const {yKeys} = chart;

    if (!Array.isArray(yKeys) || yKeys.length === 0 || yKeys.length > MAX_SERIES) {
        throw new InvalidChartError(`yKeys must be a list of 1 to ${MAX_SERIES} columns.`);
    }

    const xKey = requireColumn(rows, 'xKey', chart.xKey);
    const seriesLabels = yKeys.map((yKey) => requireColumn(rows, 'yKeys', yKey));

    if (new Set(seriesLabels).size < seriesLabels.length) {
        throw new InvalidChartError('yKeys must not contain a column twice.');
    }

    return {
        rows: rows.map((row) => {
            const chartRow: SeriesChartRowType = {category: toLabel(row, xKey)};

            seriesLabels.forEach((seriesLabel, index) => {
                chartRow[`series${index}`] = toNumber(row, seriesLabel);
            });

            return chartRow;
        }),
        seriesLabels,
        title,
        type,
    };
};

const toChart = (chart: unknown): ChartType => {
    if (!isRecord(chart)) {
        throw new InvalidChartError('The file must contain a JSON object.');
    }

    const {data, type} = chart;

    if (!Array.isArray(data) || data.length === 0 || !data.every(isRecord)) {
        throw new InvalidChartError('data must be a list with at least one row.');
    }

    const title = typeof chart.title === 'string' ? chart.title : undefined;

    switch (type) {
        case 'area':
        case 'bar':
        case 'line':
            return toSeriesChart(chart, data, type, title);
        case 'pie':
            return toPieChart(chart, data, title);
        default:
            throw new InvalidChartError('type must be area, bar, line or pie.');
    }
};

export const isChartFile = (name: string): boolean => CHART_FILE_NAME_PATTERN.test(name);

export const parseChart = (content: string): {chart: ChartType} | {error: string} => {
    try {
        return {chart: toChart(JSON.parse(content))};
    } catch (error) {
        return {error: error instanceof InvalidChartError ? error.message : 'The file is not valid JSON.'};
    }
};
