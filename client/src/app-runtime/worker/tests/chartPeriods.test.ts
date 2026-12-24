import {afterAll, describe, expect, it, vi} from 'vitest';

const {originalTimeZone} = vi.hoisted(() => {
    const originalTimeZone = process.env.TZ;

    process.env.TZ = 'America/New_York';

    return {originalTimeZone};
});

import {countPeriods, formatPeriod, isPeriod, listPeriods, toFirstDay} from '../chartPeriods';

import type {SummaryUnitType} from '../protocol';

describe('chartPeriods', () => {
    afterAll(() => {
        if (originalTimeZone === undefined) {
            delete process.env.TZ;
        } else {
            process.env.TZ = originalTimeZone;
        }
    });

    it('runs in a zone behind UTC', () => {
        expect(new Date('2026-12-01T00:00:00Z').getDate()).toBe(30);
    });

    it.each<[string, string, SummaryUnitType, number]>([
        ['0202-03-01', '2026-12-01', 'DAY', 666_479],
        ['0050-01-01', '2026-01-01', 'YEAR', 1977],
        ['2026-12-01', '2026-12-01', 'DAY', 1],
        ['2024-02-28', '2024-03-01', 'DAY', 3],
        ['2026-11-30', '2026-12-14', 'WEEK', 3],
        ['1969-12-22', '1970-01-05', 'WEEK', 3],
        ['2025-11-01', '2026-02-01', 'MONTH', 4],
        ['2025-10-01', '2026-04-01', 'QUARTER', 3],
        ['-0001-01-01', '0001-01-01', 'YEAR', 3],
        ['12026-01-01', '+12026-01-03', 'DAY', 3],
    ])('counts from %s to %s by %s', (first, last, unit, count) => {
        expect(countPeriods(first, last, unit)).toBe(count);
    });

    it.each<[SummaryUnitType, string, string, string[]]>([
        ['DAY', '2024-02-28', '2024-03-01', ['2024-02-28', '2024-02-29', '2024-03-01']],
        ['DAY', '2025-12-31', '2026-01-01', ['2025-12-31', '2026-01-01']],
        ['WEEK', '2024-02-26', '2024-03-04', ['2024-02-26', '2024-03-04']],
        ['WEEK', '2025-12-22', '2026-01-05', ['2025-12-22', '2025-12-29', '2026-01-05']],
        ['MONTH', '2025-12-01', '2026-02-01', ['2025-12-01', '2026-01-01', '2026-02-01']],
        ['QUARTER', '2025-10-01', '2026-04-01', ['2025-10-01', '2026-01-01', '2026-04-01']],
        ['YEAR', '2023-01-01', '2025-01-01', ['2023-01-01', '2024-01-01', '2025-01-01']],
        ['YEAR', '0098-01-01', '0101-01-01', ['0098-01-01', '0099-01-01', '0100-01-01', '0101-01-01']],
        ['YEAR', '9999-01-01', '+10000-01-01', ['9999-01-01', '+10000-01-01']],
        ['DAY', '-0043-03-15', '-0043-03-16', ['-0043-03-15', '-0043-03-16']],
    ])('lists the first days by %s from %s to %s', (unit, first, last, periods) => {
        expect(listPeriods(first, last, unit, 500)).toEqual(periods);
    });

    it('lists only the newest periods', () => {
        const periods = listPeriods('0202-03-01', '2026-12-01', 'DAY', 500);

        expect(periods).toHaveLength(500);
        expect(periods[0]).toBe('2025-07-20');
        expect(periods.at(-1)).toBe('2026-12-01');
    });

    it('writes a year with five digits in one form', () => {
        expect(toFirstDay('12026-01-01', 'DAY')).toBe('+12026-01-01');
        expect(toFirstDay('+12026-01-01', 'DAY')).toBe('+12026-01-01');
    });

    it.each(['not a date', '', '2026-02-30', '2026-13-01', '2026-12-01T00:00:00Z', '26-12-01', ' 2026-12-01'])(
        'refuses %j by name',
        (text) => {
            expect(isPeriod(text)).toBe(false);
            expect(() => countPeriods(text, '2026-12-01', 'DAY')).toThrow(JSON.stringify(text));
            expect(() => listPeriods('2026-12-01', text, 'MONTH', 5)).toThrow(JSON.stringify(text));
            expect(() => formatPeriod(text, 'DAY', 'en')).toThrow(JSON.stringify(text));
        }
    );

    it.each<[string, SummaryUnitType, string]>([
        ['2026-12-01', 'DAY', 'Dec 1, 2026'],
        ['2026-11-30', 'WEEK', 'Week of Nov 30, 2026'],
        ['2026-12-01', 'MONTH', 'Dec 2026'],
        ['2026-10-01', 'QUARTER', 'Q4 2026'],
        ['2026-01-01', 'QUARTER', 'Q1 2026'],
        ['2026-01-01', 'YEAR', '2026'],
        ['0202-03-01', 'DAY', 'Mar 1, 202'],
        ['+12026-03-01', 'DAY', 'Mar 1, 12026'],
        ['-0043-03-15', 'DAY', 'Mar 15, 44 BC'],
    ])('writes %s by %s', (period, unit, text) => {
        expect(formatPeriod(period, unit, 'en')).toBe(text);
    });

    it.each([
        ['fa-IR', '\u06f2\u06f0\u06f2\u06f6'],
        ['th-TH', '2026'],
    ])('writes the year of the Gregorian calendar in %s', (locale, year) => {
        expect(formatPeriod('2026-01-01', 'YEAR', locale)).toContain(year);
        expect(formatPeriod('2026-12-01', 'MONTH', locale)).toContain(year);
        expect(formatPeriod('2026-12-01', 'DAY', locale)).toContain(year);
        expect(formatPeriod('2026-10-01', 'QUARTER', locale)).toContain(year);
    });

    it('writes in the given language, else in the one of the browser', () => {
        const format = new Intl.DateTimeFormat(undefined, {month: 'short', timeZone: 'UTC', year: 'numeric'});

        expect(formatPeriod('2026-12-01', 'MONTH', 'de')).toBe('Dez. 2026');
        expect(formatPeriod('2026-12-01', 'MONTH')).toBe(format.format(new Date('2026-12-01T00:00:00Z')));
    });
});
