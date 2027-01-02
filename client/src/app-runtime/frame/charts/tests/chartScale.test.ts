import {describe, expect, it} from 'vitest';

import {createFormats, createScale, getPosition} from '../chartScale';

const EXTREME_VALUES: [string, (number | null)[]][] = [
    ['one value', [42]],
    ['equal values', [100, 100]],
    ['equal negative values', [-7, -7]],
    ['0.1 + 0.2', [0.1 + 0.2]],
    ['5e-324', [5e-324]],
    ['-5e-324', [-5e-324]],
    ['5e-324 next to -5e-324', [5e-324, -5e-324]],
    ['1e308 next to -1e308', [1e308, -1e308]],
    ['the largest numbers', [Number.MAX_VALUE, -Number.MAX_VALUE]],
    ['the largest number', [Number.MAX_VALUE]],
    ['5e-324 next to -1e308', [5e-324, -1e308]],
];

const getStepBase = (step: number) => Math.round((step / 10 ** Math.floor(Math.log10(step) + 1e-9)) * 1e6) / 1e6;

describe('createScale', () => {
    it('steps to 15 for 3, 7 and 12', () => {
        expect(createScale([3, 7, 12])).toStrictEqual({maximum: 15, minimum: 0, ticks: [0, 5, 10, 15]});
    });

    it.each([
        ['only zeros', [0, 0]],
        ['only gaps', [null, null]],
        ['nothing', []],
    ])('goes from 0 to 1 for %s', (_, values) => {
        expect(createScale(values)).toStrictEqual({maximum: 1, minimum: 0, ticks: [0, 1]});
    });

    it('has no fraction for a count of 1', () => {
        expect(createScale([1])).toStrictEqual({maximum: 1, minimum: 0, ticks: [0, 1]});
    });

    it('has fractions when a value is one', () => {
        expect(createScale([0.3]).ticks).toStrictEqual([0, 0.1, 0.2, 0.3]);
    });

    it('keeps 0 and puts negative values on the other side of it', () => {
        expect(createScale([50, 100]).minimum).toBe(0);
        expect(createScale([-50, -100])).toStrictEqual({
            maximum: 0,
            minimum: -100,
            ticks: [-100, -80, -60, -40, -20, 0],
        });
        expect(createScale([-3, null, 8]).ticks).toStrictEqual([-5, 0, 5, 10]);
    });

    it('steps by 1, 2 or 5 times a power of ten with 2 to 6 ticks', () => {
        for (let exponent = -6; exponent <= 12; exponent++) {
            for (let factor = 1; factor < 100; factor++) {
                for (const values of [[factor * 10 ** exponent], [-3 * 10 ** exponent, factor * 10 ** exponent]]) {
                    const {maximum, minimum, ticks} = createScale(values);

                    expect(ticks.length).toBeGreaterThanOrEqual(2);
                    expect(ticks.length).toBeLessThanOrEqual(6);
                    expect([1, 2, 5]).toContain(getStepBase(ticks[1] - ticks[0]));
                    expect(ticks).toContain(0);
                    expect(maximum * (1 + 1e-12)).toBeGreaterThanOrEqual(Math.max(0, ...values));
                    expect(minimum * (1 + 1e-12)).toBeLessThanOrEqual(Math.min(0, ...values));
                    expect(maximum).toBe(ticks.at(-1));
                    expect(minimum).toBe(ticks[0]);
                }
            }
        }
    });

    it.each([
        ['above', [5e-324, -1e308]],
        ['below', [-5e-324, 1e308]],
    ])('has a tick %s 0 for a value too small to divide', (side, values) => {
        const {maximum, minimum} = createScale(values);

        expect(side === 'above' ? maximum : -minimum).toBeGreaterThan(0);
    });

    it.each(EXTREME_VALUES)('has only finite ticks and positions for %s', (_, values) => {
        const scale = createScale(values);

        expect(scale.ticks.length).toBeGreaterThanOrEqual(2);
        expect(scale.ticks.length).toBeLessThanOrEqual(6);
        expect(scale.maximum).toBeGreaterThan(scale.minimum);

        for (const value of [...scale.ticks, ...values.filter((entry) => entry !== null)]) {
            const position = getPosition(value, scale);

            expect(Number.isFinite(value)).toBe(true);
            expect(position).toBeGreaterThanOrEqual(0);
            expect(position).toBeLessThanOrEqual(1);
        }
    });
});

describe('getPosition', () => {
    it('keeps a value outside the scale at its edge', () => {
        const scale = createScale([0, 10]);

        expect(getPosition(-5, scale)).toBe(0);
        expect(getPosition(50, scale)).toBe(1);
    });

    it('is the share of the way from the minimum to the maximum', () => {
        const scale = createScale([-5, 15]);

        expect(getPosition(scale.minimum, scale)).toBe(0);
        expect(getPosition(0, scale)).toBe(0.25);
        expect(getPosition(scale.maximum, scale)).toBe(1);
    });
});

describe('createFormats', () => {
    it.each([
        ['number', 1234.5, '1,234.5'],
        ['EUR', 1234.5, '\u20ac1,234.50'],
        ['percent', 0.256, '25.6%'],
        ['percent', 0.25678, '25.68%'],
        ['number', 0, '0'],
        ['EUR', 0, '\u20ac0.00'],
        ['number', 0.0002, '0.0002'],
        ['number', 0.00012, '0.00012'],
        ['number', 0.0006, '0.0006'],
        ['number', 0.0014, '0.0014'],
        ['number', 0.0123, '0.012'],
        ['percent', 0.000056, '0.0056%'],
        ['EUR', 0.006, '\u20ac0.006'],
        ['EUR', 0.5, '\u20ac0.50'],
        ['JPY', 0.6, '\u00a50.6'],
        ['JPY', 1.4, '\u00a51.4'],
        ['JPY', 12.4, '\u00a512'],
        ['number', -0.0002, '-0.0002'],
        ['percent', 0.000002, '0.0002%'],
        ['EUR', 0.0002, '\u20ac0.0002'],
        ['JPY', 0.2, '\u00a50.2'],
        ['number', 999_999_999_999_999, '999,999,999,999,999'],
        ['number', 1e15, '1E15'],
        ['number', 1.23456e15, '1.235E15'],
        ['number', -1.5e15, '-1.5E15'],
        ['EUR', 1e15, '\u20ac1E15'],
        ['percent', 1e15, '1E17%'],
        ['number', 1e308, '1E308'],
        ['number', 5e-324, '5E-324'],
    ])('shows the %s value %s as %s', (format, value, text) => {
        expect(createFormats(format, 'en').value(value)).toBe(text);
    });

    it.each([
        ['number', 0, '0'],
        ['number', 500, '500'],
        ['number', 9500, '9.5K'],
        ['number', 10_000, '10K'],
        ['number', 10_500, '10.5K'],
        ['number', -10_500, '-10.5K'],
        ['number', 12_345, '12.345K'],
        ['number', 2_500_000, '2.5M'],
        ['number', 0.0002, '0.0002'],
        ['number', (3 * 1) / 10, '0.3'],
        ['EUR', 10_500, '\u20ac10.5K'],
        ['percent', 0.25, '25%'],
        ['percent', 0.000002, '0.0002%'],
        ['number', 1e15, '1E15'],
        ['number', 1e-300, '1E-300'],
    ])('shows the %s tick %s as %s', (format, value, text) => {
        expect(createFormats(format, 'en').tick(value)).toBe(text);
    });

    it('uses the given locale', () => {
        expect(createFormats('number', 'de').value(1234.5)).toBe('1.234,5');
    });

    it("uses the browser's locale when none is given", () => {
        expect(createFormats('number').value(1234.5)).toBe(new Intl.NumberFormat().format(1234.5));
    });
});
