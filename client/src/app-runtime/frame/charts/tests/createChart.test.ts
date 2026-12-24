import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {captureDomFunctions} from '../../domFunctions';
import {createChart} from '../createChart';
import {createTestChart, createTestPie} from './testCharts';
import {installTestResizeObserver} from './testResizeObserver';

import type {ChartDescriptionType} from '../../../worker/protocol';

describe('createChart', () => {
    let sizes: ReturnType<typeof installTestResizeObserver>;

    beforeEach(() => {
        vi.useFakeTimers();

        sizes = installTestResizeObserver();
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
        vi.useRealTimers();

        document.body.replaceChildren();
    });

    const createTestedChart = (startWidth = 0, description: ChartDescriptionType = createTestChart()) => {
        const container = document.createElement('div');

        document.body.appendChild(container);

        const askToRedraw = vi.fn(() => true);

        sizes.setWidth(container, startWidth);

        const chart = createChart(captureDomFunctions(), container, askToRedraw);

        const show = (nextDescription: ChartDescriptionType) => {
            chart.show(nextDescription);
            chart.draw();
        };

        show(description);

        return {askToRedraw, chart, container, setWidth: (width: number) => sizes.setWidth(container, width), show};
    };

    const readTexts = (container: Element, selector: string) =>
        [...container.querySelectorAll(selector)].map(({textContent}) => textContent);

    it('only remembers what it shall show', () => {
        const {chart} = createTestedChart(300);

        chart.show(createTestChart({categoryCount: 5}));

        expect(sizes.countDrawings()).toBe(1);
    });

    it('waits at a width of 0 and is drawn at once when it gets one', () => {
        const {askToRedraw, chart, container, setWidth} = createTestedChart();

        expect(container.querySelector('svg')).toBeNull();
        expect(askToRedraw).not.toHaveBeenCalled();

        setWidth(300);

        expect(sizes.countDrawings()).toBe(1);
        expect(container.querySelector('svg')).toHaveAttribute('width', '300');
        expect(askToRedraw.mock.calls).toEqual([[chart]]);
    });

    it('is drawn again 100 ms after the width has changed by a pixel or more', () => {
        const {container, setWidth} = createTestedChart(300);

        setWidth(300.4);

        vi.advanceTimersByTime(1000);

        expect(sizes.countDrawings()).toBe(1);

        setWidth(500);

        vi.advanceTimersByTime(99);

        setWidth(600);

        vi.advanceTimersByTime(99);

        expect(sizes.countDrawings()).toBe(1);

        vi.advanceTimersByTime(1);

        expect(sizes.countDrawings()).toBe(2);
        expect(container.querySelector('svg')).toHaveAttribute('width', '600');

        vi.advanceTimersByTime(10_000);

        expect(sizes.countDrawings()).toBe(2);
    });

    it('is not drawn again when the width comes back or the chart is hidden', () => {
        const {setWidth} = createTestedChart(300);

        setWidth(500);
        setWidth(300);

        vi.advanceTimersByTime(1000);

        setWidth(0);

        vi.advanceTimersByTime(1000);

        setWidth(300);

        vi.advanceTimersByTime(1000);

        expect(sizes.countDrawings()).toBe(1);
    });

    it('asks again 250 ms after it was refused', () => {
        const {askToRedraw, setWidth} = createTestedChart(300);

        askToRedraw.mockReturnValueOnce(false);

        setWidth(600);

        vi.advanceTimersByTime(100);

        expect(askToRedraw).toHaveBeenCalledTimes(1);

        vi.advanceTimersByTime(249);

        expect(askToRedraw).toHaveBeenCalledTimes(1);
        expect(sizes.countDrawings()).toBe(1);

        vi.advanceTimersByTime(1);

        expect(askToRedraw).toHaveBeenCalledTimes(2);
        expect(sizes.countDrawings()).toBe(2);
    });

    it('asks again when a first drawing was refused', () => {
        const {askToRedraw, setWidth} = createTestedChart();

        askToRedraw.mockReturnValueOnce(false);

        setWidth(300);

        expect(sizes.countDrawings()).toBe(0);

        vi.advanceTimersByTime(250);

        expect(sizes.countDrawings()).toBe(1);
    });

    it('does not draw a second time for a width that a new description already used', () => {
        const {setWidth, show} = createTestedChart(300);

        setWidth(600);

        show(createTestChart({categoryCount: 5}));

        vi.advanceTimersByTime(1000);

        expect(sizes.countDrawings()).toBe(2);
    });

    it('does nothing after it was removed', () => {
        const {askToRedraw, chart, setWidth} = createTestedChart(300);

        setWidth(600);

        vi.advanceTimersByTime(50);

        expect(sizes.countObserved()).toBe(1);

        chart.remove();

        expect(sizes.countObserved()).toBe(0);
        expect(vi.getTimerCount()).toBe(0);

        setWidth(900);

        chart.show(createTestChart());
        chart.draw();

        vi.advanceTimersByTime(1000);

        expect(askToRedraw).not.toHaveBeenCalled();
        expect(sizes.countDrawings()).toBe(1);
    });

    it('keeps the container, the title, the plot and the table and changes only what is in them', () => {
        const {container, show} = createTestedChart(300);

        const findParts = () => ['.chart-title', '.chart-plot', 'table'].map((name) => container.querySelector(name));

        const parts = findParts();

        const plot = parts[1] as HTMLElement;

        plot.tabIndex = 0;

        plot.focus();

        show(
            createTestChart({
                categoryCount: 2,
                note: 'Loading\u2026',
                seriesCount: 2,
                title: 'Costs',
                type: 'line',
            })
        );

        expect(findParts()).toEqual(parts);
        expect(parts.every((part, index) => part === findParts()[index])).toBe(true);
        expect(document.activeElement).toBe(plot);
        expect(container.querySelectorAll('svg')).toHaveLength(1);
        expect(readTexts(container, '.chart-title')).toEqual(['Costs']);
        expect([...container.children].map(({className}) => className)).toEqual([
            'chart-title',
            'chart-plot',
            'chart-legend',
            'chart-note',
        ]);
        expect(readTexts(container, 'tbody tr')).toHaveLength(2);
    });

    it('draws neither an empty title nor an empty note', () => {
        const {container, show} = createTestedChart(300, createTestChart({note: '', title: ''}));

        expect([...container.children].map(({className}) => className)).toEqual(['chart-plot']);

        show({message: 'Nothing to show yet', note: '', title: ''});

        expect([...container.children].map(({className}) => className)).toEqual(['chart-message']);
    });

    it('shows only the sentence of a description without a plot, at any width', () => {
        const {askToRedraw, container, setWidth, show} = createTestedChart(0, {
            message: 'Nothing to show yet',
            note: 'Not all rows are shown',
            title: 'Requests',
        });

        expect([...container.children].map(({textContent}) => textContent)).toEqual([
            'Requests',
            'Nothing to show yet',
            'Not all rows are shown',
        ]);

        setWidth(300);

        vi.advanceTimersByTime(1000);

        expect(askToRedraw).not.toHaveBeenCalled();

        show(createTestChart());

        expect(container.querySelector('.chart-message')).toBeNull();
        expect(container.querySelector('svg')).not.toBeNull();

        show({message: 'Nothing to show yet', title: 'Requests'});

        expect(container.querySelector('.chart-plot')).toBeNull();
        expect(container.querySelector('.chart-note')).toBeNull();
    });

    it('draws bars, lines, dots and slices', () => {
        const {container, show} = createTestedChart(600, createTestChart({categoryCount: 4, seriesCount: 3}));

        const countShapes = () =>
            Object.fromEntries(
                ['circle', 'path', 'rect'].map((name) => [
                    name,
                    container.querySelectorAll(`.chart-plot svg ${name}`).length,
                ])
            );

        expect(countShapes()).toEqual({circle: 0, path: 12, rect: 0});
        expect(container.querySelector('path')).toHaveAttribute('fill', '#2563eb');

        show(
            createTestChart({
                categoryCount: 5,
                series: [{color: 8, label: 'Other', values: [1, 2, null, 3, null]}],
                type: 'line',
            })
        );

        expect(countShapes()).toEqual({circle: 1, path: 1, rect: 0});
        expect(container.querySelector('path')).toHaveAttribute('stroke', '#6b7280');

        show(createTestPie([2, 1, 1]));

        expect(countShapes()).toEqual({circle: 0, path: 3, rect: 0});
        expect(container.querySelectorAll('.chart-plot svg line')).toHaveLength(0);

        show(createTestPie([2, 0]));

        expect(countShapes()).toEqual({circle: 1, path: 0, rect: 0});
    });

    it('draws a slice that is almost the whole circle in two arcs', () => {
        const {container} = createTestedChart(600, createTestPie([1e12, 1]));

        const [start, middle] = container
            .querySelector('path')!
            .getAttribute('d')!
            .split('A')
            .map((part) => part.trim());

        expect(container.querySelector('path')!.getAttribute('d')!.split('A')).toHaveLength(3);
        expect(start.endsWith('L300,12')).toBe(true);
        expect(middle.endsWith('300,228')).toBe(true);
    });

    it('has a legend for two or more series and for every pie', () => {
        const {container, show} = createTestedChart(600);

        expect(container.querySelector('.chart-legend')).toBeNull();

        show(createTestChart({seriesCount: 2}));

        expect(readTexts(container, '.chart-legend-item')).toEqual(['Series 0', 'Series 1']);

        expect(container.querySelector('.chart-legend')).not.toHaveClass('chart-legend-centered');

        show(createTestPie([4]));

        expect(readTexts(container, '.chart-legend-item')).toEqual(['Slice 0']);
        expect(container.querySelector('.chart-legend')).toHaveClass('chart-legend-centered');
    });

    it('has a table with every value', () => {
        const {container, show} = createTestedChart(
            600,
            createTestChart({
                categories: ['Oct', 'Oct'],
                series: [
                    {color: 0, label: 'Total', values: [1234.5, null]},
                    {color: 1, label: 'Total', values: [0, -2]},
                ],
            })
        );

        const readRows = () =>
            [...container.querySelectorAll('tr')].map((row) => [...row.children].map(({textContent}) => textContent));

        expect(readRows()).toEqual([
            ['', 'Total', 'Total'],
            ['Oct', '1,234.5', '0'],
            ['Oct', 'No value', '-2'],
        ]);

        show(createTestPie([3, 1]));

        expect(readRows()).toEqual([
            ['', 'Total'],
            ['Slice 0', '3'],
            ['Slice 1', '1'],
        ]);
    });

    it('keeps the direction of each text to itself', () => {
        const {container} = createTestedChart(600, createTestChart({note: 'Loading', seriesCount: 2}));

        const texts = [
            ...container.querySelectorAll(
                '.chart-title, .chart-note, .chart-label, .chart-tick, .chart-legend-item, th:not(:empty), td'
            ),
        ];

        expect(texts.length).toBeGreaterThan(10);
        expect(texts.every((text) => text.closest('[dir=auto]') || text.querySelector('[dir=auto]'))).toBe(true);
    });
});
