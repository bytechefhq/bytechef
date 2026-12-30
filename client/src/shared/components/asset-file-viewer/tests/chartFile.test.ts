import {describe, expect, it} from 'vitest';

import {isChartFile, parseChart} from '../chartFile';

const ROWS = [
    {costs: 4, month: 'Jan', revenue: 10},
    {month: 'Feb', revenue: -3},
];

const parse = (chart: unknown) => parseChart(JSON.stringify(chart));

describe('isChartFile', () => {
    it.each(['sales.chart.json', 'sales.chart-2.json', 'sales.chart-2-2.json', 'SALES.CHART.JSON'])(
        'accepts %s',
        (name) => {
            expect(isChartFile(name)).toBe(true);
        }
    );

    it.each(['sales.json', 'chart.json', 'sales.chart.json.txt', 'sales.chart-copy.json'])('refuses %s', (name) => {
        expect(isChartFile(name)).toBe(false);
    });
});

describe('parseChart', () => {
    it('copies the rows to fixed keys', () => {
        expect(parse({data: ROWS, title: 'Sales', type: 'bar', xKey: 'month', yKeys: ['revenue', 'costs']})).toEqual({
            chart: {
                rows: [
                    {category: 'Jan', series0: 10, series1: 4},
                    {category: 'Feb', series0: -3, series1: null},
                ],
                seriesLabels: ['revenue', 'costs'],
                title: 'Sales',
                type: 'bar',
            },
        });
    });

    it('reads a column whose name has a dot', () => {
        expect(parse({data: [{'net.total': 5, year: 2026}], type: 'line', xKey: 'year', yKeys: ['net.total']})).toEqual(
            {
                chart: {
                    rows: [{category: '2026', series0: 5}],
                    seriesLabels: ['net.total'],
                    title: undefined,
                    type: 'line',
                },
            }
        );
    });

    it('reads the slices of a pie chart', () => {
        expect(
            parse({
                data: [
                    {name: 'A', share: 3},
                    {name: 'B', share: 0},
                ],
                labelKey: 'name',
                title: 5,
                type: 'pie',
                valueKey: 'share',
            })
        ).toEqual({
            chart: {
                slices: [
                    {label: 'A', value: 3},
                    {label: 'B', value: 0},
                ],
                title: undefined,
                type: 'pie',
            },
        });
    });

    it.each([
        ['a list', [], 'The file must contain a JSON object.'],
        ['no data', {type: 'bar'}, 'data must be a list with at least one row.'],
        ['a row that is not an object', {data: [1], type: 'bar'}, 'data must be a list with at least one row.'],
        ['an unknown type', {data: ROWS, type: 'radar'}, 'type must be area, bar, line or pie.'],
        ['no yKeys', {data: ROWS, type: 'bar', xKey: 'month'}, 'yKeys must be a list of 1 to 8 columns.'],
        [
            'too many yKeys',
            {data: ROWS, type: 'bar', xKey: 'month', yKeys: Array(9).fill('revenue')},
            'yKeys must be a list of 1 to 8 columns.',
        ],
        ['no xKey', {data: ROWS, type: 'bar', yKeys: ['revenue']}, 'xKey must be the name of a column.'],
        [
            'a yKey that no row has',
            {data: ROWS, type: 'bar', xKey: 'month', yKeys: ['profit']},
            'yKeys "profit" is not a column of data.',
        ],
        [
            'a yKey that every object inherits',
            {data: ROWS, type: 'bar', xKey: 'month', yKeys: ['constructor']},
            'yKeys "constructor" is not a column of data.',
        ],
        [
            'text where a number belongs',
            {data: ROWS, type: 'bar', xKey: 'revenue', yKeys: ['month']},
            'Every value of "month" must be a number.',
        ],
        [
            'an object as a label',
            {data: [{month: {}, revenue: 1}], type: 'bar', xKey: 'month', yKeys: ['revenue']},
            'Every value of "month" must be a text or a number.',
        ],
        [
            'too many rows',
            {data: Array(1001).fill(ROWS[0]), type: 'bar', xKey: 'month', yKeys: ['revenue']},
            'A chart can have at most 1000 rows of data.',
        ],
        [
            'too many slices',
            {data: Array(51).fill(ROWS[0]), labelKey: 'month', type: 'pie', valueKey: 'revenue'},
            'A pie chart can have at most 50 rows of data.',
        ],
        [
            'a column twice',
            {data: ROWS, type: 'bar', xKey: 'month', yKeys: ['revenue', 'revenue']},
            'yKeys must not contain a column twice.',
        ],
        [
            'an empty slice',
            {data: ROWS, labelKey: 'month', type: 'pie', valueKey: 'costs'},
            'A pie chart needs a number in "costs" of every row.',
        ],
        [
            'slices without a size',
            {data: [{name: 'A', share: 0}], labelKey: 'name', type: 'pie', valueKey: 'share'},
            'The values of "share" must add up to a finite number above 0.',
        ],
        [
            'slices whose sum is too large',
            {
                data: Array(2).fill({name: 'A', share: Number.MAX_VALUE}),
                labelKey: 'name',
                type: 'pie',
                valueKey: 'share',
            },
            'The values of "share" must add up to a finite number above 0.',
        ],
        [
            'a negative slice',
            {data: ROWS, labelKey: 'month', type: 'pie', valueKey: 'revenue'},
            'A pie chart cannot show the negative values of "revenue".',
        ],
    ])('refuses %s', (_description, chart, error) => {
        expect(parse(chart)).toEqual({error});
    });

    it('accepts the limits', () => {
        const yKeys = Array.from({length: 8}, (_value, index) => `column${index}`);
        const row = {month: 'Jan', ...Object.fromEntries(yKeys.map((yKey) => [yKey, 1]))};

        expect(parse({data: Array(1000).fill(row), type: 'bar', xKey: 'month', yKeys})).toEqual({
            chart: expect.objectContaining({seriesLabels: yKeys}),
        });
        expect(parse({data: Array(50).fill(row), labelKey: 'month', type: 'pie', valueKey: 'column0'})).toEqual({
            chart: expect.objectContaining({type: 'pie'}),
        });
    });

    it('refuses text that is not JSON and a number that is too large', () => {
        expect(parseChart('{')).toEqual({error: 'The file is not valid JSON.'});
        expect(parseChart('{"type":"bar","xKey":"a","yKeys":["b"],"data":[{"a":1,"b":1e999}]}')).toEqual({
            error: 'Every value of "b" must be a number.',
        });
    });
});
