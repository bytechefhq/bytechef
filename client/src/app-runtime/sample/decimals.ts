export interface DecimalI {
    digits: bigint;
    scale: number;
}

const DECIMAL_PATTERN = /^([+-]?)(?:(\d+)\.?(\d*)|\.(\d+))(?:[eE]([+-]?\d+))?$/;
const MAXIMUM_LENGTH = 1000;
const MAXIMUM_LONG = 9_223_372_036_854_775_807n;
const MAXIMUM_PRECISION = 38;
const MAXIMUM_SCALE = 9;

export function addDecimals(first: DecimalI, second: DecimalI): DecimalI {
    const scale = Math.max(first.scale, second.scale);

    return {digits: toDigits(first, scale) + toDigits(second, scale), scale};
}

export function compareDecimals(first: DecimalI, second: DecimalI) {
    const scale = Math.max(first.scale, second.scale);

    const firstDigits = toDigits(first, scale);
    const secondDigits = toDigits(second, scale);

    return Number(firstDigits > secondDigits) - Number(firstDigits < secondDigits);
}

export function divideDecimal({digits, scale}: DecimalI, count: number): DecimalI {
    const scaledDigits = toDigits({digits, scale}, Math.max(scale, MAXIMUM_SCALE));

    const quotient = {digits: divideRounded(scaledDigits, BigInt(count)), scale: Math.max(scale, MAXIMUM_SCALE)};

    return roundDecimal(quotient, MAXIMUM_SCALE);
}

export function parseDecimal(text: string): DecimalI | undefined {
    const match = text.length > MAXIMUM_LENGTH ? null : DECIMAL_PATTERN.exec(text);

    if (!match) {
        return undefined;
    }

    const [, sign, whole = '', fraction = '', onlyFraction = '', exponent = '0'] = match;

    const fractionDigits = fraction || onlyFraction;

    const scale = fractionDigits.length - Number(exponent);

    if (Math.abs(scale) > MAXIMUM_LENGTH) {
        return undefined;
    }

    const absoluteDigits = BigInt(whole + fractionDigits);

    const digits = sign === '-' ? -absoluteDigits : absoluteDigits;

    return scale < 0 ? {digits: digits * 10n ** BigInt(-scale), scale: 0} : {digits, scale};
}

export function parseLong(text: string): bigint | undefined {
    const decimal = parseDecimal(text);

    if (!decimal) {
        return undefined;
    }

    const {digits, scale} = stripDecimal(decimal);

    return scale > 0 || digits > MAXIMUM_LONG || digits < -MAXIMUM_LONG - 1n ? undefined : digits;
}

export function parseNumber(text: string): DecimalI | undefined {
    const decimal = parseDecimal(text);

    if (!decimal) {
        return undefined;
    }

    const roundedDecimal = roundDecimal(decimal, MAXIMUM_SCALE);

    return countDigits(toDigits(roundedDecimal, MAXIMUM_SCALE)) > MAXIMUM_PRECISION ? undefined : decimal;
}

export function roundDecimal(decimal: DecimalI, scale: number): DecimalI {
    if (decimal.scale <= scale) {
        return decimal;
    }

    return {digits: divideRounded(decimal.digits, 10n ** BigInt(decimal.scale - scale)), scale};
}

export function roundToDigits(decimal: DecimalI, digitCount: number): DecimalI {
    const surplus = countDigits(decimal.digits) - digitCount;

    if (surplus <= 0) {
        return decimal;
    }

    const factor = 10n ** BigInt(surplus);

    return {digits: divideRounded(decimal.digits, factor) * factor, scale: decimal.scale};
}

export function roundToStoredNumber(decimal: DecimalI) {
    return stripDecimal(roundDecimal(decimal, MAXIMUM_SCALE));
}

export function stripDecimal({digits, scale}: DecimalI): DecimalI {
    let strippedDigits = digits;
    let strippedScale = scale;

    while (strippedScale > 0 && strippedDigits % 10n === 0n) {
        strippedDigits /= 10n;
        strippedScale--;
    }

    return {digits: strippedDigits, scale: strippedScale};
}

export function toDecimalText(decimal: DecimalI) {
    const {digits, scale} = stripDecimal(decimal);

    const sign = digits < 0n ? '-' : '';

    const text = toAbsoluteText(digits).padStart(scale + 1, '0');

    const wholeLength = text.length - scale;

    return sign + text.slice(0, wholeLength) + (scale > 0 ? `.${text.slice(wholeLength)}` : '');
}

export function toJsonNumber(decimal: DecimalI): number | string {
    const text = toDecimalText(decimal);

    const value = Number(text);

    if (Number.isInteger(value) && !text.includes('.')) {
        return Number.isSafeInteger(value) ? value : text;
    }

    const valueDecimal = parseDecimal(String(value));

    return valueDecimal && compareDecimals(valueDecimal, decimal) === 0 ? value : text;
}

function countDigits(digits: bigint) {
    return toAbsoluteText(digits).length;
}

function divideRounded(dividend: bigint, divisor: bigint) {
    const absoluteDividend = dividend < 0n ? -dividend : dividend;

    const quotient = (absoluteDividend * 2n + divisor) / (divisor * 2n);

    return dividend < 0n ? -quotient : quotient;
}

function toAbsoluteText(digits: bigint) {
    return String(digits < 0n ? -digits : digits);
}

function toDigits({digits, scale}: DecimalI, targetScale: number) {
    return digits * 10n ** BigInt(targetScale - scale);
}
