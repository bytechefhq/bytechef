import {describe, expect, it} from 'vitest';

import {coerceValue, toJsonValue} from '../columnValues';
import {createZoneDayReader, formatDay} from '../dateValues';
import {divideDecimal, parseDecimal, roundToDigits, toJsonNumber} from '../decimals';

import type {SampleColumnTypeType} from '../sampleTypes';

function store(type: SampleColumnTypeType, value: unknown) {
    return toJsonValue(type, coerceValue({name: 'field', type}, value, true));
}

describe('stored values', () => {
    it.each<[SampleColumnTypeType, unknown, unknown]>([
        ['NUMBER', '1.0000000005', 1.000000001],
        ['NUMBER', '-1.0000000005', -1.000000001],
        ['NUMBER', '1e3', 1000],
        ['NUMBER', '.5', 0.5],
        ['NUMBER', 0.30000000000000004, 0.3],
        ['NUMBER', '9007199254740993', '9007199254740993'],
        ['INTEGER', '1.0', 1],
        ['INTEGER', '9223372036854775807', '9223372036854775807'],
        ['BOOLEAN', 'No', false],
        ['BOOLEAN', 1, true],
        ['STRING', 12, '12'],
        ['DATE', '2026-1-5', '2026-01-05'],
        ['DATE', '2026-01-01T00:30:00+01:00', '2025-12-31'],
        ['DATE', 1767225600000, '2026-01-01'],
        ['DATE_TIME', '2026-01-01T08:00', '2026-01-01T08:00:00Z'],
        ['DATE_TIME', '2026-01-01 08:00:01', '2026-01-01T08:00:01Z'],
        ['DATE_TIME', '2026-01-01T08:00:00.25Z', '2026-01-01T08:00:00.250Z'],
        ['DATE_TIME', '1767225600000', '2026-01-01T00:00:00Z'],
    ])('%s %j becomes %j', (type, value, storedValue) => {
        expect(store(type, value)).toBe(storedValue);
    });

    it.each<[SampleColumnTypeType, unknown]>([
        ['INTEGER', '9223372036854775808'],
        ['NUMBER', 'NaN'],
        ['NUMBER', '1e999999999'],
        ['NUMBER', '9'.repeat(39)],
        ['DATE', '2026-13-01'],
        ['DATE', 20260101],
        ['DATE', true],
        ['DATE_TIME', '2026-01-01T25:00:00Z'],
    ])('%s refuses %j', (type, value) => {
        expect(() => store(type, value)).toThrow(/is not a valid/);
    });
});

describe('averages', () => {
    it('round to nine decimals and then to fifteen digits', () => {
        const average = divideDecimal(parseDecimal('30000002')!, 3);

        expect(toJsonNumber(roundToDigits(average, 15))).toBe(10000000.6666667);
    });
});

describe('createZoneDayReader', () => {
    it.each([
        ['Asia/Kathmandu', '2026-03-10T18:14:59Z', '2026-03-10'],
        ['Asia/Kathmandu', '2026-03-10T18:15:00Z', '2026-03-11'],
        ['Europe/Zagreb', '2026-03-28T23:00:00Z', '2026-03-29'],
        ['Europe/Zagreb', '2026-03-29T21:59:59Z', '2026-03-29'],
        ['Europe/Zagreb', '2026-03-29T22:00:00Z', '2026-03-30'],
    ])('in %s puts %s on %s', (timeZone, time, day) => {
        const readDay = createZoneDayReader(timeZone);

        expect(formatDay(readDay(Date.parse(time)))).toBe(day);
    });
});
