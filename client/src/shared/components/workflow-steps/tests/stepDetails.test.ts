import {describe, expect, it} from 'vitest';

import {getReferencedNames, getStepSummary, getTextParts} from '../utils/stepDetails';

const titlesByName = new Map([
    ['dataStorage_1', 'Get the stored id'],
    ['httpClient_1', 'Get the weather'],
    ['loop_1', 'For each product'],
]);

const getSummary = (type: string, parameters: Record<string, unknown>) =>
    getStepSummary({parameters, type}, titlesByName)?.text;

const getConditionSummary = (...conditions: unknown[][]) =>
    getSummary('condition/v1', {conditions, rawExpression: false});

describe('getTextParts', () => {
    it('names a data pill by its last part, or by its step when it stands for the whole output', () => {
        expect(getTextParts("Takes ${httpClient_1.body['city']} and ${dataStorage_1[0]}.", titlesByName)).toEqual([
            {reference: false, text: 'Takes '},
            {reference: true, text: 'city'},
            {reference: false, text: ' and '},
            {reference: true, text: 'Get the stored id'},
            {reference: false, text: '.'},
        ]);
    });

    it('keeps what is not a step as it is written', () => {
        expect(getTextParts('Reads ${docsDirectory} for $5 {each}', titlesByName)).toEqual([
            {reference: false, text: 'Reads '},
            {reference: true, text: 'docsDirectory'},
            {reference: false, text: ' for $5 {each}'},
        ]);
    });
});

describe('getReferencedNames', () => {
    it('lists every known step whose data is used once, also inside formulas and nested values', () => {
        expect(
            getReferencedNames(
                {
                    body: {greeting: "='Hi ' + (${httpClient_1.body}['name'] ?: 'there')"},
                    list: ['${loop_1.item}', '${httpClient_1.id}', '${docsDirectory}', 5, null],
                },
                titlesByName
            )
        ).toEqual(['httpClient_1', 'loop_1']);
    });
});

describe('getStepSummary of a condition', () => {
    it.each([
        [{operation: 'GREATER', type: 'number', value1: '${httpClient_1.current.rain}', value2: 0}, 'rain > 0'],
        [
            {operation: 'NOT_EQUALS', type: 'number', value1: '${loop_1.item.id}', value2: '${dataStorage_1}'},
            'id ≠ Get the stored id',
        ],
        [{operation: 'EQUALS', type: 'string', value1: '${loop_1.item.state}', value2: 'paid'}, 'state = "paid"'],
        [{operation: 'EQUALS', type: 'boolean', value1: '${loop_1.item.paid}', value2: false}, 'paid = false'],
        [{operation: 'EMPTY', type: 'string', value1: '${loop_1.item.name}'}, 'name is empty'],
        [
            {operation: 'NOT_CONTAINS', type: 'string', value1: '${loop_1.item.name}', value2: 'a'},
            'name does not contain "a"',
        ],
        [
            {operation: 'SOUNDS_LIKE', type: 'string', value1: '${loop_1.item.name}', value2: 'a'},
            'name sounds like "a"',
        ],
    ])('reads %j', (condition, summary) => {
        expect(getConditionSummary([condition])).toBe(summary);
    });

    it('joins all of a group with and, and the groups with or', () => {
        const isCheap = {operation: 'LESS', type: 'number', value1: '${loop_1.item.price}', value2: 20};
        const isNew = {operation: 'EQUALS', type: 'boolean', value1: '${loop_1.item.new}', value2: true};

        expect(getConditionSummary([isCheap, isNew], [isCheap])).toBe('price < 20 and new = true or price < 20');
    });

    it('reads an expression without its formula sign', () => {
        expect(getSummary('condition/v1', {expression: '=${httpClient_1.diff}>0', rawExpression: true})).toBe('diff>0');
    });

    it.each([
        [{}],
        [{conditions: []}],
        [{conditions: [[]]}],
        [{conditions: [[null]]}],
        [{expression: '', rawExpression: true}],
    ])('has nothing to say about %j', (parameters) => {
        expect(getSummary('condition/v1', parameters)).toBeUndefined();
    });
});

describe('getStepSummary of a schedule', () => {
    it.each([
        ['interval', {interval: 1, timeUnit: 2, timezone: 'UTC'}, 'Every hour, UTC'],
        ['interval', {interval: 15, timeUnit: 1}, 'Every 15 minutes'],
        [
            'everyDay',
            {dayOfWeek: [2, 3, 4, 5, 6, 7, 1], hour: 8, minute: 0, timezone: 'Europe/London'},
            'Every day at 08:00, Europe/London',
        ],
        ['everyDay', {dayOfWeek: [2, 3, 4, 5, 6], hour: 8, minute: 30}, 'Monday to Friday at 08:30'],
        ['everyDay', {dayOfWeek: [1, 4], hour: 18, minute: 5}, 'Wednesday, Sunday at 18:05'],
        ['everyWeek', {dayOfWeek: 2, hour: 9, minute: 0}, 'Every Monday at 09:00'],
        ['everyMonth', {dayOfMonth: 1, hour: 9, minute: 0}, 'Every month on day 1 at 09:00'],
        ['cron', {expression: '0 9 * * 1'}, 'Cron 0 9 * * 1'],
    ])('reads %s %j', (operationName, parameters, summary) => {
        expect(getSummary(`schedule/v1/${operationName}`, parameters)).toBe(summary);
    });

    it.each([
        ['interval', {}],
        ['interval', {interval: 5, timeUnit: 9}],
        ['everyWeek', {dayOfWeek: '${day}', hour: 9, minute: 0}],
        ['cron', {}],
    ])('has nothing to say about an unfinished %s %j', (operationName, parameters) => {
        expect(getSummary(`schedule/v1/${operationName}`, parameters)).toBeUndefined();
    });
});

it('never repeats the parameters of other steps, which can hold private values', () => {
    expect(getSummary('httpClient/v1/get', {uri: 'https://internal.example.com?key=secret'})).toBeUndefined();
});
