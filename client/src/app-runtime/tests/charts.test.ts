import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {isDrawnChart} from '../frame/charts/chartLayout';
import {readChartDescription} from '../frame/charts/readChartDescription';
import {installTestResizeObserver} from '../frame/charts/tests/testResizeObserver';
import {createTestRenderer} from '../frame/tests/testRenderer';
import {type ChartOptionsI, createChartDescription} from '../worker/chartDescription';
import {rememberSummary} from '../worker/summaries';

import type {ChartDescriptionType} from '../worker/protocol';

const LARGEST_NUMBER = -1.7976931348623157e308;
const LONG_NAME = '"'.repeat(200);

const createForgedText = (categoryCount: number, seriesCount: number) =>
    JSON.stringify({
        categories: Array(categoryCount).fill(''),
        format: 'number',
        series: Array(seriesCount).fill({color: 0, label: '', values: Array(categoryCount).fill(null)}),
        title: '',
        type: 'bar',
    });

const createLargestRows = (categoryCount: number, seriesCount: number, total: number | null) =>
    Array.from({length: categoryCount * seriesCount}, (_, index) => ({
        category: `${Math.floor(index / seriesCount)}${LONG_NAME}`,
        status: `${index % seriesCount}${LONG_NAME}`,
        total,
    }));

const describeSummary = (
    categoryCount: number,
    seriesCount: number,
    total: number | null = LARGEST_NUMBER,
    changes: Partial<ChartOptionsI> = {}
) => {
    const groups = createLargestRows(categoryCount, seriesCount, total);

    rememberSummary(
        groups,
        {groupBy: [{column: 'category'}, {column: 'status'}], measures: [{function: 'COUNT', name: 'total'}]},
        true
    );

    return createChartDescription({
        series: [{key: 'total'}],
        splitBy: 'status',
        summary: {error: new Error('x'.repeat(300)), groups, isLoading: true},
        title: 'x'.repeat(300),
        type: 'bar',
        x: 'category',
        ...changes,
    });
};

const toSize = (description?: ChartDescriptionType) =>
    description && isDrawnChart(description) ? [description.categories.length, description.series.length] : undefined;

describe('the largest charts of the worker', () => {
    beforeEach(() => {
        installTestResizeObserver(900);
    });

    afterEach(() => {
        vi.unstubAllGlobals();
        vi.restoreAllMocks();

        document.body.replaceChildren();
    });

    it.each([
        ['500 categories with 4 series', 500, 4, [500, 4]],
        ['250 categories with 8 series', 250, 8, [250, 8]],
        ['250 categories with 7 series and "Other"', 250, 9, [250, 8]],
    ])('are read by the frame as they are: %s', (_, categoryCount, seriesCount, size) => {
        const description = describeSummary(categoryCount, seriesCount, 1.234567890123456e-300);

        const text = JSON.stringify(description);

        expect(toSize(description)).toEqual(size);
        expect(readChartDescription(text)).toEqual(JSON.parse(text));
    });

    it('are read with the longest numbers', () => {
        const text = JSON.stringify(describeSummary(500, 4));

        expect(readChartDescription(text)).toEqual(JSON.parse(text));
    });

    it.each([
        ['bars', LARGEST_NUMBER, 2000, 0],
        ['gaps', null, 0, 2000],
        ['zeros', 0, 0, 0],
    ])('are drawn with 2,000 marks at the most: %s', (_, total, barCount, gapCount) => {
        const frame = createTestRenderer();

        const chart = JSON.stringify(describeSummary(500, 4, total));

        const container = frame.drawElement('chart', {chart});

        expect(container.querySelectorAll('svg path')).toHaveLength(barCount);
        expect(container.querySelectorAll('svg line[stroke-dasharray]')).toHaveLength(gapCount);
        expect(frame.messages).toEqual([]);
    });

    it('take as many places with gaps as with bars', () => {
        const frame = createTestRenderer();

        const chart = createForgedText(500, 4);

        const containers = Array.from({length: 6}, (_, index) => frame.drawElement('chart', {chart}, index + 1));

        expect(containers.map((container) => container.querySelectorAll('svg line[stroke-dasharray]').length)).toEqual([
            2000, 2000, 2000, 2000, 2000, 0,
        ]);
        expect(frame.getBudgets()).toEqual([]);
        expect(containers[5]).toHaveTextContent('The app shows too many charts at once');
    });

    it.each([
        ['categories', 501, 1],
        ['marks', 251, 8],
    ])('are not passed by an app that sends one more of the %s', (_, categoryCount, seriesCount) => {
        const message = 'This chart has too many points to show';

        expect(describeSummary(categoryCount, seriesCount, null)).toHaveProperty('message', message);

        expect(readChartDescription(createForgedText(categoryCount, seriesCount))).toEqual({message, title: ''});
    });
});
