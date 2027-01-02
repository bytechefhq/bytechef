import {describe, expect, it} from 'vitest';

import {type ChartLabelI, DOT_RADIUS, PLOT_HEIGHT, getCategoryCenter, layoutChart, measureLabel} from '../chartLayout';
import {createTestChart, createTestPie} from './testCharts';

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

const withValues = (...valueLists: (number | null)[][]) =>
    createTestChart({
        categories: valueLists[0].map(() => 'Same'),
        series: valueLists.map((values, color) => ({color, label: 'Same', values})),
    });

const expectApart = (labels: ChartLabelI[], width: number) => {
    labels.forEach((label, index) => {
        expect(label.left).toBeGreaterThanOrEqual(0);
        expect(label.left + label.width).toBeLessThanOrEqual(width + 1e-6);
        expect(label.width).toBeLessThanOrEqual(144);
        expect(label.width).toBeGreaterThanOrEqual(Math.min(144, width, measureLabel(label.text)) - 1e-6);

        if (index > 0) {
            expect(label.left).toBeGreaterThan(labels[index - 1].left + labels[index - 1].width);
        }
    });
};

describe('layoutChart', () => {
    describe('bars', () => {
        it('gives a bar the height of its value on the scale', () => {
            const {area, bars, ticks} = layoutChart(withValues([5, 10]), 600);

            const height = area.bottom - area.top;

            expect(ticks.map(({text}) => text)).toEqual(['0', '2', '4', '6', '8', '10']);
            expect(ticks[0].y).toBe(area.bottom);
            expect(ticks[5].y).toBe(area.top);
            expect(bars.map((bar) => bar.height)).toEqual([height / 2, height]);
            expect(bars.map((bar) => bar.y + bar.height)).toEqual([area.bottom, area.bottom]);
            expect(bars.every((bar) => !bar.isBelowZero)).toBe(true);
        });

        it('hangs a negative bar below 0', () => {
            const {area, bars} = layoutChart(withValues([-5, 5]), 600);

            const middle = (area.top + area.bottom) / 2;

            expect(bars[0]).toMatchObject({isBelowZero: true, y: middle});
            expect(bars[0].y + bars[0].height).toBeCloseTo(area.bottom);
            expect(bars[1]).toMatchObject({isBelowZero: false, y: area.top});
            expect(bars[1].y + bars[1].height).toBeCloseTo(middle);
        });

        it('draws no bar for 0 and for a gap, and marks only the gap', () => {
            const layout = layoutChart(withValues([0, null, 3]), 600);

            expect(layout.bars.map(({category}) => category)).toEqual([2]);

            const center = getCategoryCenter(layout, 1);

            expect(layout.gaps).toEqual([{left: center - 12, right: center + 12, y: layout.area.bottom}]);
        });

        it('gives every value but 0 a bar of at least 2 px, on its side of 0', () => {
            const {area, bars} = layoutChart(withValues([1e15, 0.0006, 0, -0.004, -1e15], [5e-324, -1, 0, 1, 2]), 600);

            const middle = (area.top + area.bottom) / 2;

            expect(bars).toHaveLength(8);

            const smallBars = bars.filter(({height}) => height < 50);

            expect(smallBars.map(({height, isBelowZero, y}) => [height, isBelowZero, y])).toEqual([
                [2, false, middle - 2],
                [2, true, middle],
                [2, false, middle - 2],
                [2, true, middle],
                [2, false, middle - 2],
                [2, false, middle - 2],
            ]);
        });

        it('marks a gap in the place of its own bar at the line of 0', () => {
            const complete = layoutChart(withValues([1, -1], [2, -2], [3, -3]), 600);
            const incomplete = layoutChart(withValues([1, -1], [null, -2], [3, -3]), 600);

            const [missingBar] = complete.bars.filter(({category, color}) => category === 0 && color === 1);

            expect(incomplete.gaps).toEqual([
                {left: missingBar.x, right: missingBar.x + missingBar.width, y: missingBar.y + missingBar.height},
            ]);
        });

        it.each([1, 40, 320, 900])('keeps the mark of a gap in narrow bars wide enough at a width of %i', (width) => {
            const {area, bars, gaps} = layoutChart(withValues(...Array(4).fill(Array(500).fill(null))), width);

            expect(bars).toEqual([]);
            expect(gaps).toHaveLength(2000);

            for (const {left, right, y} of gaps) {
                expect(right - left).toBeGreaterThanOrEqual(Math.min(6, area.right - area.left) / 2);
                expect(left).toBeGreaterThanOrEqual(area.left);
                expect(right).toBeLessThanOrEqual(area.right);
                expect(y).toBe(area.bottom);
            }
        });

        it('puts the bars of a category side by side, 2 px apart', () => {
            const {bars} = layoutChart(withValues([1, 1], [2, 2], [3, 3]), 600);

            const firstBars = bars.filter(({category}) => category === 0).sort((first, second) => first.x - second.x);

            expect(firstBars.map(({color}) => color)).toEqual([0, 1, 2]);
            expect(firstBars.every(({width}) => width === 24)).toBe(true);
            expect(firstBars[1].x - firstBars[0].x).toBeCloseTo(26);
            expect(firstBars[2].x - firstBars[1].x).toBeCloseTo(26);
        });

        it('leaves the place of a missing bar free', () => {
            const complete = layoutChart(withValues([1], [2], [3]), 600);
            const incomplete = layoutChart(withValues([1], [null], [3]), 600);

            expect(incomplete.bars[1].x).toBe(complete.bars[2].x);
        });

        it('leaves no gap between bars that would be narrower than 4 px', () => {
            const {bars} = layoutChart(createTestChart({categoryCount: 100, seriesCount: 4}), 600);

            const firstBars = bars.filter(({category}) => category === 0).sort((first, second) => first.x - second.x);

            expect(firstBars[0].width).toBeLessThan(4);
            expect(firstBars[1].x).toBeCloseTo(firstBars[0].x + firstBars[0].width);
        });

        it.each([1, 40, 280, 320, 900])('keeps every bar in its category and in the plot at a width of %i', (width) => {
            for (const [categoryCount, seriesCount] of [
                [500, 1],
                [500, 4],
                [250, 8],
                [12, 3],
                [1, 8],
            ]) {
                const {area, bars, categoryWidth} = layoutChart(createTestChart({categoryCount, seriesCount}), width);

                expect(bars).toHaveLength(categoryCount * seriesCount);
                expect(area.right).toBeLessThanOrEqual(width);

                for (const bar of bars) {
                    const left = area.left + bar.category * categoryWidth;

                    expect(bar.width).toBeGreaterThan(0);
                    expect(bar.width).toBeLessThanOrEqual(24);
                    expect(bar.x).toBeGreaterThanOrEqual(left - 1e-9);
                    expect(bar.x + bar.width).toBeLessThanOrEqual(left + categoryWidth + 1e-9);
                    expect(bar.y).toBeGreaterThanOrEqual(area.top - 1e-9);
                    expect(bar.y + bar.height).toBeLessThanOrEqual(area.bottom + 1e-9);
                }
            }
        });

        it('leaves no gap between categories that are narrower than 4 px', () => {
            const {area, bars} = layoutChart(createTestChart({categoryCount: 500}), 900);

            expect(bars[1].x).toBeCloseTo(bars[0].x + bars[0].width);
            expect(bars[0].x).toBeCloseTo(area.left);
        });

        it('has only finite numbers for the largest values', () => {
            const {bars} = layoutChart(withValues([1e308, -1e308, 5e-324]), 600);

            for (const {height, y} of bars) {
                expect(Number.isFinite(height)).toBe(true);
                expect(Number.isFinite(y)).toBe(true);
            }
        });
    });

    describe('lines', () => {
        const layoutLine = (...values: (number | null)[]) => layoutChart({...withValues(values), type: 'line'}, 600);

        it('goes through the center of each category', () => {
            const layout = layoutLine(0, 10);

            expect(layout.lines).toEqual([
                {
                    color: 0,
                    points: [
                        {x: getCategoryCenter(layout, 0), y: layout.area.bottom},
                        {x: getCategoryCenter(layout, 1), y: layout.area.top},
                    ],
                },
            ]);
            expect(layout.bars).toEqual([]);
            expect(layout.dots).toEqual([]);
        });

        it('breaks at a gap and shows a point between two gaps as a dot', () => {
            const layout = layoutLine(1, 2, null, 3, null, 4, 5, 6);

            expect(layout.lines.map(({points}) => points.length)).toEqual([2, 3]);
            expect(layout.dots.map(({x}) => x)).toEqual([getCategoryCenter(layout, 3)]);
        });

        it.each([40, 320, 900])('keeps the first and the last of 500 dots whole at a width of %i', (width) => {
            const values = Array.from({length: 500}, (_, index) => (index === 0 || index === 499 ? 1 : null));

            const {area, dots} = layoutChart({...withValues(values), type: 'line'}, width);

            expect(dots).toHaveLength(2);

            expect(dots[0].x - DOT_RADIUS).toBeGreaterThanOrEqual(0);
            expect(dots[0].x).toBeGreaterThanOrEqual(area.left);
            expect(dots[1].x + DOT_RADIUS).toBeLessThanOrEqual(width);
        });

        it('shows the only point of a line as a dot', () => {
            expect(layoutLine(7).dots).toHaveLength(1);
            expect(layoutLine(null, null, 7).dots).toHaveLength(1);
            expect(layoutLine(null, null).dots).toHaveLength(0);
            expect(layoutLine(1, null).gaps).toEqual([]);
        });
    });

    describe('slices', () => {
        it('start at the top and add up to a full circle', () => {
            const {pie, slices} = layoutChart(createTestPie([2, 1, 1]), 600);

            expect(slices).toEqual([
                {color: 0, end: 0.5, series: 0, start: 0},
                {color: 1, end: 0.75, series: 1, start: 0.5},
                {color: 2, end: 1, series: 2, start: 0.75},
            ]);
            expect(pie!.x).toBe(300);
            expect(pie!.y).toBe(PLOT_HEIGHT / 2);
            expect(pie!.radius).toBeLessThan(PLOT_HEIGHT / 2);
        });

        it('leaves out a 0 and a gap and keeps the number of the series', () => {
            expect(layoutChart(createTestPie([0, 3, null]), 600).slices).toEqual([
                {color: 1, end: 1, series: 1, start: 0},
            ]);
        });

        it('adds up values whose sum is too large for a number', () => {
            const {slices} = layoutChart(createTestPie(Array(8).fill(1e308)), 600);

            expect(slices.map(({end}) => end)).toEqual([0.125, 0.25, 0.375, 0.5, 0.625, 0.75, 0.875, 1]);
        });

        it('fits into a narrow plot', () => {
            const {pie} = layoutChart(createTestPie([1]), 100);

            expect(pie!.radius).toBeLessThanOrEqual(50);
            expect(pie!.radius).toBeGreaterThan(0);
        });
    });

    describe('labels', () => {
        const layoutMonths = (width: number) =>
            layoutChart(createTestChart({categories: MONTHS, categoryCount: 12}), width);

        it('shows all 12 months at 900 px and every second or third at 280 px', () => {
            expect(layoutMonths(900).labels.map(({text}) => text)).toEqual(MONTHS);

            const shownMonths = layoutMonths(280).labels.map(({text}) => text);

            expect([6, 4]).toContain(shownMonths.length);
            expect(shownMonths).toEqual(MONTHS.filter((_, index) => index % (12 / shownMonths.length) === 0));
        });

        it('gives short labels with wide digits 4 px more than a usual text needs', () => {
            const years = Array.from({length: 300}, (_, index) => `${1700 + index}`);

            const {labels} = layoutChart(createTestChart({categories: years, categoryCount: years.length}), 900);

            labels.forEach((label) => expect(label.width).toBeGreaterThanOrEqual(32));
        });

        it('centers a label below its category', () => {
            const layout = layoutMonths(900);

            layout.labels.forEach(({left, width}, index) =>
                expect(left + width / 2).toBeCloseTo(getCategoryCenter(layout, index))
            );
        });

        it('shows the name of a week whole', () => {
            const weeks = Array.from({length: 12}, (_, index) => `Week of Oct ${index + 10}, 2026`);

            for (const width of [320, 375, 900, 1200]) {
                const {labels} = layoutChart(createTestChart({categories: weeks, categoryCount: weeks.length}), width);

                labels.forEach((label) => expect(label.width).toBeGreaterThanOrEqual(measureLabel(label.text)));
            }
        });

        it.each([
            ['days', Array.from({length: 500}, (_, index) => `Oct ${(index % 31) + 1}, 2026`)],
            ['long names', Array.from({length: 7}, () => 'A customer with a long name '.repeat(3))],
            ['wide characters', Array.from({length: 30}, () => '\u6771\u4eac\u90fd')],
            ['emoji', Array.from({length: 30}, () => '\ud83d\ude80\ud83d\ude80')],
            ['names of any length', Array.from({length: 60}, (_, index) => 'x'.repeat((index * 7) % 23))],
            ['one long name', ['A customer with a long name'.repeat(3)]],
        ])('never lets two labels overlap or leave the plot for %s', (_, categories) => {
            for (const type of ['bar', 'line'] as const) {
                for (let width = 120; width <= 1000; width += 7) {
                    const chart = createTestChart({categories, categoryCount: categories.length, type});

                    const {labels} = layoutChart(chart, width);

                    expect(labels.length).toBeGreaterThan(0);

                    expectApart(labels, width);
                }
            }
        });

        it('assumes 7 px for a character and 14 px for a wide one', () => {
            expect(measureLabel('abc')).toBe(21);
            expect(measureLabel('\u6771\u4eac')).toBe(28);
            expect(measureLabel('\ud83d\ude80')).toBe(14);
        });

        it('leaves room for the ticks beside the plot', () => {
            const {area} = layoutChart(withValues([9_500_000]), 600);

            expect(area.left).toBeGreaterThan(measureLabel('10M'));
        });
    });
});
