import {describe, expect, it} from 'vitest';

import {readChartDescription} from '../readChartDescription';

const TOO_MANY_POINTS = 'This chart has too many points to show';

const bar = {
    categories: ['Oct', 'Nov'],
    format: 'number',
    series: [{color: 0, label: 'Total', values: [3, null]}],
    title: 'Requests',
    type: 'bar',
};

const createSeries = (count: number, length: number) =>
    Array.from({length: count}, () => ({color: 0, label: 'Total', values: Array.from({length}, () => 1)}));

const createCategories = (length: number) => Array.from({length}, (_, index) => `${index}`);

const read = (changes: Record<string, unknown> = {}) => readChartDescription(JSON.stringify({...bar, ...changes}));

const pie = (values: (number | null)[]) =>
    read({
        categories: ['Total'],
        series: values.map((value) => ({color: 1, label: 'Open', values: [value]})),
        type: 'pie',
    });

describe('readChartDescription', () => {
    it.each([
        ['a bar chart', bar],
        ['a line chart with a note', {...bar, note: 'Not all groups are shown', type: 'line'}],
        ['a percent', {...bar, format: 'percent'}],
        ['a currency', {...bar, format: 'EUR'}],
        ['a pie', {...bar, categories: ['Total'], series: [{color: 8, label: 'Other', values: [2]}], type: 'pie'}],
        ['a message', {message: 'Nothing to show yet', title: 'Requests'}],
        ['a message with a note', {message: 'Nothing to show yet', note: 'Loading', title: 'Requests'}],
        ['8 series', {...bar, series: createSeries(8, 2)}],
        ['500 categories', {...bar, categories: createCategories(500), series: createSeries(4, 500)}],
        ['2,000 marks', {...bar, categories: createCategories(250), series: createSeries(8, 250)}],
    ])('takes %s', (_, description) => {
        expect(readChartDescription(JSON.stringify(description))).toStrictEqual(description);
    });

    it('takes a pie with a zero and a gap beside a value', () => {
        expect(pie([0, null, 2])).toHaveProperty('type', 'pie');
    });

    it.each([
        ['nothing', undefined],
        ['an object that is no text', bar],
        ['no JSON', '{'],
        ['a list', '[]'],
        ['null', 'null'],
        ['a number', '3'],
        ['a text', '"bar"'],
        ['100,000 open brackets', '['.repeat(100_000)],
        ['100,000 nested lists', '['.repeat(100_000) + ']'.repeat(100_000)],
        ['1e999', JSON.stringify(bar).replace('[3,null]', '[3,1e999]')],
    ])('refuses %s', (_, text) => {
        expect(readChartDescription(text)).toBeUndefined();
    });

    it.each([
        ['an unknown type', {type: 'area'}],
        ['no type and no message', {type: undefined}],
        ['no title', {title: undefined}],
        ['a title that is no text', {title: 3}],
        ['a note that is no text', {note: {}}],
        ['a message that is no text', {message: 3, type: undefined}],
        ['categories that are no list', {categories: 'ab'}],
        ['no category', {categories: [], series: [{color: 0, label: 'Total', values: []}]}],
        ['a category that is an object', {categories: ['Oct', {}]}],
        ['series that are no list', {series: {}}],
        ['no series', {series: []}],
        ['9 series', {series: createSeries(9, 2)}],
        ['a series that is no object', {series: [null]}],
        ['a label that is no text', {series: [{color: 0, label: 1, values: [1, 2]}]}],
        ['values that are no list', {series: [{color: 0, label: 'Total', values: 'ab'}]}],
        ['values shorter than the categories', {series: [{color: 0, label: 'Total', values: [1]}]}],
        ['values longer than the categories', {series: [{color: 0, label: 'Total', values: [1, 2, 3]}]}],
        ['a value that is text', {series: [{color: 0, label: 'Total', values: [1, '2']}]}],
        ['a color below 0', {series: [{color: -1, label: 'Total', values: [1, 2]}]}],
        ['a color above 8', {series: [{color: 9, label: 'Total', values: [1, 2]}]}],
        ['a color between two numbers', {series: [{color: 1.5, label: 'Total', values: [1, 2]}]}],
        ['a color that is text', {series: [{color: '1', label: 'Total', values: [1, 2]}]}],
        ['no format', {format: undefined}],
        ['an unknown format', {format: 'money'}],
        ['a format of small letters', {format: 'eur'}],
        ['a format of four letters', {format: 'EURO'}],
        ['a format that is a list', {format: ['EUR']}],
        ['a pie with two categories', {type: 'pie'}],
    ])('refuses %s', (_, changes) => {
        expect(read(changes)).toBeUndefined();
    });

    it.each([
        ['a negative value', [2, -1]],
        ['only zeros', [0, 0]],
        ['only gaps', [null]],
    ])('refuses a pie with %s', (_, values) => {
        expect(pie(values)).toBeUndefined();
    });

    it.each([
        ['501 categories', {categories: createCategories(501), series: createSeries(1, 501)}],
        ['2,008 marks', {categories: createCategories(251), series: createSeries(8, 251)}],
    ])('shows a sentence for %s', (_, changes) => {
        expect(read({...changes, note: 'Loading'})).toStrictEqual({message: TOO_MANY_POINTS, title: 'Requests'});
    });

    it('parses a text of 200,000 characters and no longer one', () => {
        const text = JSON.stringify(bar);

        expect(readChartDescription(text + ' '.repeat(200_000 - text.length))).toStrictEqual(bar);
        expect(readChartDescription(text + ' '.repeat(200_001 - text.length))).toStrictEqual({
            message: TOO_MANY_POINTS,
            title: '',
        });
    });

    it('reads a negative 0 as 0', () => {
        const text = JSON.stringify(bar).replace(/"values":\[[^\]]*\]/g, '"values":[-0,-1e-999]');

        const {series} = readChartDescription(text) as {series: {color: number; values: number[]}[]};

        expect(series[0].values).toStrictEqual([0, 0]);
    });

    it('leaves out unknown fields', () => {
        const text =
            '{"__proto__":{"message":"x"},"categories":["Oct"],"constructor":1,"format":"number","href":"x",' +
            '"message":"x","series":[{"__proto__":{"a":1},"color":0,"label":"a","url":"x","values":[1]}],' +
            '"title":"t","type":"bar"}';

        const description = readChartDescription(text);

        expect(description).toStrictEqual({
            categories: ['Oct'],
            format: 'number',
            series: [{color: 0, label: 'a', values: [1]}],
            title: 't',
            type: 'bar',
        });
        expect(Object.getPrototypeOf(description)).toBe(Object.prototype);
    });

    it('leaves out unknown fields of a message', () => {
        expect(readChartDescription('{"format":"x","message":"m","series":[],"title":"t"}')).toStrictEqual({
            message: 'm',
            title: 't',
        });
    });

    it('cuts titles, notes and messages to 200 characters and labels to 100', () => {
        const long = 'a'.repeat(300);

        expect(
            read({
                categories: [long, 'Nov'],
                note: long,
                series: [{color: 0, label: long, values: [1, 2]}],
                title: long,
            })
        ).toMatchObject({
            categories: ['a'.repeat(100), 'Nov'],
            note: 'a'.repeat(200),
            series: [{label: 'a'.repeat(100)}],
            title: 'a'.repeat(200),
        });
        expect(readChartDescription(JSON.stringify({message: long, title: long}))).toStrictEqual({
            message: 'a'.repeat(200),
            title: 'a'.repeat(200),
        });
    });

    it('never cuts through a surrogate pair', () => {
        const emoji = '\ud83d\ude00';

        expect(
            read({
                categories: [`${'a'.repeat(99)}${emoji}`, `${'a'.repeat(98)}${emoji}b`],
                title: `${'a'.repeat(199)}${emoji}`,
            })
        ).toMatchObject({
            categories: ['a'.repeat(99), `${'a'.repeat(98)}${emoji}`],
            title: 'a'.repeat(199),
        });
    });
});
