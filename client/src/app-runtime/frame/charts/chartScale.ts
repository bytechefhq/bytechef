export interface ChartScaleI {
    maximum: number;
    minimum: number;
    ticks: number[];
}

export interface ChartFormatsI {
    tick: (value: number) => string;
    value: (value: number) => string;
}

const EXACT_DIGITS = 15;
const LARGE_VALUE = 1e15;
const MAXIMUM_INTERVALS = 5;
const MINIMUM_STEP = 1e-300;
const SMALL_DIGITS = 2;
const STEP_FACTORS = [1, 2, 5];
const TINY_VALUE = 1e-15;

export function createScale(values: (number | null)[]): ChartScaleI {
    const numbers = values.filter((value) => value !== null);

    const lowest = numbers.reduce((first, second) => Math.min(first, second), 0);
    const highest = numbers.reduce((first, second) => Math.max(first, second), 0);

    if (lowest === 0 && highest === 0) {
        return {maximum: 1, minimum: 0, ticks: [0, 1]};
    }

    const minimumStep = Math.max(
        numbers.every((value) => Number.isInteger(value)) ? 1 : MINIMUM_STEP,
        highest / MAXIMUM_INTERVALS - lowest / MAXIMUM_INTERVALS
    );

    for (let exponent = Math.floor(Math.log10(minimumStep)); ; exponent++) {
        for (const factor of STEP_FACTORS) {
            const step = toStepMultiple(factor, exponent);

            if (step < minimumStep) {
                continue;
            }

            const first = lowest < 0 ? Math.min(-1, Math.floor(lowest / step)) : 0;
            const last = highest > 0 ? Math.max(1, Math.ceil(highest / step)) : 0;

            if (last - first <= MAXIMUM_INTERVALS) {
                const ticks = Array.from({length: last - first + 1}, (_, index) =>
                    toFinite(toStepMultiple((first + index) * factor, exponent))
                );

                return {maximum: ticks[ticks.length - 1], minimum: ticks[0], ticks};
            }
        }
    }
}

export function getPosition(value: number, {maximum, minimum}: ChartScaleI) {
    const magnitude = Math.max(maximum, -minimum);

    const position = (value / magnitude - minimum / magnitude) / (maximum / magnitude - minimum / magnitude);

    return Math.min(1, Math.max(0, position));
}

export function createFormats(format: string, locale?: string): ChartFormatsI {
    const style: Intl.NumberFormatOptions =
        format === 'number' ? {} : format === 'percent' ? {style: 'percent'} : {currency: format, style: 'currency'};

    const plainFormat = new Intl.NumberFormat(locale, {
        ...style,
        ...(format === 'percent' ? {maximumFractionDigits: 2} : {}),
    });
    const compactFormat = new Intl.NumberFormat(locale, {
        ...style,
        maximumSignificantDigits: EXACT_DIGITS,
        notation: 'compact',
    });
    const smallFormat = new Intl.NumberFormat(locale, {...style, maximumSignificantDigits: SMALL_DIGITS});
    const scientificFormat = new Intl.NumberFormat(locale, {
        ...style,
        maximumFractionDigits: 3,
        minimumFractionDigits: 0,
        notation: 'scientific',
    });

    const {maximumFractionDigits = 0} = plainFormat.resolvedOptions();

    const smallValue = 10 ** (1 - maximumFractionDigits) / (format === 'percent' ? 100 : 1);

    const isScientific = (value: number) =>
        value !== 0 && (Math.abs(value) >= LARGE_VALUE || Math.abs(value) < TINY_VALUE);

    return {
        tick: (value) => (isScientific(value) ? scientificFormat : compactFormat).format(value),
        value: (value) => {
            if (isScientific(value)) {
                return scientificFormat.format(value);
            }

            return (value !== 0 && Math.abs(value) < smallValue ? smallFormat : plainFormat).format(value);
        },
    };
}

function toFinite(value: number) {
    return Math.min(Number.MAX_VALUE, Math.max(-Number.MAX_VALUE, value));
}

function toStepMultiple(multiple: number, exponent: number) {
    return exponent < 0 ? multiple / 10 ** -exponent : multiple * 10 ** exponent;
}
