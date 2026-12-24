import {createElement, useEffect, useMemo, useRef} from 'react';

import {
    ChartMistakeError,
    type ChartOptionsI,
    TOO_MANY_POINTS_MESSAGE,
    TOO_MANY_SERIES_MESSAGE,
    createChartDescription,
    createMessage,
    getShownOptions,
    isAnswered,
} from './chartDescription';
import {getErrorMessage, reportError} from './errors';
import {serialize} from './useServerData';

import type {ChartDescriptionType} from './protocol';

interface ShownChartI {
    description: ChartDescriptionType;
    mistake?: string;
}

const MISTAKE_MESSAGE = "This chart can't be shown";
const REPORTED_MESSAGES = [TOO_MANY_POINTS_MESSAGE, TOO_MANY_SERIES_MESSAGE];

export const Chart = (options: ChartOptionsI) => {
    const answeredOptionsRef = useRef<ChartOptionsI>(undefined);
    const drawnOptionsRef = useRef<ChartOptionsI>(undefined);

    const shownOptions = getShownOptions(options, answeredOptionsRef.current, drawnOptionsRef.current);

    const {data, format, splitBy, summary, title, type, x} = shownOptions;

    const dataContent = data && (serialize(data) ?? Symbol());
    const hasSummary = Boolean(summary);
    const series = serialize(shownOptions.series) ?? shownOptions.series;

    const {error, groups, isLoading} = summary || {};

    const {isDrawn, mistake, text} = useMemo(() => {
        const {description, mistake} = describeChart({
            data: dataContent ? data : undefined,
            format,
            series: typeof series === 'string' ? JSON.parse(series) : series,
            splitBy,
            summary: hasSummary ? {error, groups: groups!, isLoading} : undefined,
            title,
            type,
            x,
        });

        return {isDrawn: 'type' in description, mistake, text: JSON.stringify(description)};
    }, [data, dataContent, error, format, groups, hasSummary, isLoading, series, splitBy, title, type, x]);

    useEffect(() => {
        if (isAnswered(options)) {
            answeredOptionsRef.current = options;
        }

        drawnOptionsRef.current = isDrawn ? shownOptions : undefined;
    }, [isDrawn, options, shownOptions]);

    useEffect(() => {
        if (mistake) {
            reportError(new Error(mistake), 'render');
        }
    }, [mistake]);

    return <div className="app-chart">{createElement('chart', {chart: text})}</div>;
};

function describeChart(options: ChartOptionsI): ShownChartI {
    try {
        const description = createChartDescription(options);

        const message = 'message' in description ? description.message : '';

        return {description, mistake: REPORTED_MESSAGES.find((reportedMessage) => reportedMessage === message)};
    } catch (error) {
        return {
            description: createMessage(options, MISTAKE_MESSAGE),
            mistake:
                error instanceof ChartMistakeError
                    ? error.message
                    : `The chart could not be made: ${getErrorMessage(error)}`,
        };
    }
}
