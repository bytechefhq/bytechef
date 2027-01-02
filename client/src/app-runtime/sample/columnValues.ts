import {formatDateTime, formatDay, fromEpochTime, parseDateTime, parseDay, toDay} from './dateValues';
import {
    type DecimalI,
    compareDecimals,
    parseLong,
    parseNumber,
    roundToStoredNumber,
    toDecimalText,
    toJsonNumber,
} from './decimals';
import {createInvalidRequestError} from './sampleErrors';

import type {SampleCellType, SampleColumnTypeType} from './sampleTypes';

interface ColumnI {
    name: string;
    type: SampleColumnTypeType;
}

const EPOCH_PATTERN = /^-?\d+$/;
const MAXIMUM_INTEGER = 2_147_483_647n;
const MAXIMUM_SHOWN_LENGTH = 1000;
const MINIMUM_INTEGER = -2_147_483_648n;
const NO_TEXTS = ['0', 'f', 'false', 'n', 'no'];
const YES_TEXTS = ['1', 't', 'true', 'y', 'yes'];

const collator = new Intl.Collator('en');

export function coerceValue({name, type}: ColumnI, rawValue: unknown, isStored: boolean): SampleCellType {
    if (rawValue === null || rawValue === undefined) {
        return null;
    }

    if (typeof rawValue === 'string' && isBlank(rawValue)) {
        return type === 'STRING' ? '' : null;
    }

    if (typeof rawValue === 'object') {
        throw createInvalidRequestError(`Value for column '${name}' must be a single value, not a list or an object`);
    }

    const text = trimText(String(rawValue));

    if ((type === 'DATE' || type === 'DATE_TIME') && (typeof rawValue !== 'string' || EPOCH_PATTERN.test(text))) {
        const time = isStored ? readEpochTime(rawValue, text) : undefined;

        if (time === undefined) {
            throw createInvalidRequestError(
                `Value '${toShownValue(rawValue)}' is not a valid ${type.toLowerCase()} for column '${name}'; ` +
                    `use an ISO format such as ${type === 'DATE' ? '2026-01-31' : '2026-01-31T08:00:00'}`
            );
        }

        return type === 'DATE' ? toDay(time) : time;
    }

    const value = parseValue(type, text);

    if (value === undefined) {
        throw createInvalidRequestError(
            `Value '${toShownValue(rawValue)}' is not a valid ${type.toLowerCase()} for column '${name}'`
        );
    }

    return isStored && isDecimal(value) ? roundToStoredNumber(value) : value;
}

export function compareCells(first: SampleCellType, second: SampleCellType): number {
    if (isDecimal(first) && isDecimal(second)) {
        return compareDecimals(first, second);
    }

    if (typeof first === 'string' && typeof second === 'string') {
        return collator.compare(first, second) || Number(first > second) - Number(first < second);
    }

    return Number(first! > second!) - Number(first! < second!);
}

export function isBlank(text: string) {
    return /^[^\S\u00a0\u2007\u202f\ufeff]*$/.test(text);
}

export function isDecimal(value: SampleCellType): value is DecimalI {
    return typeof value === 'object' && value !== null;
}

export function isStorableCell(cell: SampleCellType) {
    if (typeof cell === 'bigint') {
        return cell >= MINIMUM_INTEGER && cell <= MAXIMUM_INTEGER;
    }

    return typeof cell !== 'string' || !cell.includes('\0');
}

export function toCellText(value: SampleCellType) {
    return isDecimal(value) ? toDecimalText(value) : String(value);
}

export function toJsonValue(type: SampleColumnTypeType, value: SampleCellType): boolean | null | number | string {
    if (isDecimal(value)) {
        return toJsonNumber(value);
    }

    if (typeof value === 'bigint') {
        return toJsonNumber({digits: value, scale: 0});
    }

    if (typeof value === 'number') {
        return type === 'DATE' ? formatDay(value) : formatDateTime(value);
    }

    return value;
}

export function toShownValue(rawValue: unknown) {
    const text = String(rawValue);

    return text.length > MAXIMUM_SHOWN_LENGTH ? '(too long)' : text;
}

function parseBoolean(text: string) {
    const lowerCaseText = text.toLowerCase();

    if (YES_TEXTS.includes(lowerCaseText)) {
        return true;
    }

    return NO_TEXTS.includes(lowerCaseText) ? false : undefined;
}

function parseValue(type: SampleColumnTypeType, text: string): SampleCellType | undefined {
    switch (type) {
        case 'BOOLEAN':
            return parseBoolean(text);
        case 'DATE':
            return parseDay(text);
        case 'DATE_TIME':
            return parseDateTime(text);
        case 'FILE':
            return undefined;
        case 'INTEGER':
        case 'LINK':
            return parseLong(text);
        case 'NUMBER':
            return parseNumber(text);
        default:
            return text;
    }
}

function readEpochTime(rawValue: unknown, text: string) {
    const time = typeof rawValue === 'boolean' ? undefined : parseLong(text);

    return time === undefined ? undefined : fromEpochTime(Number(time));
}

function trimText(text: string) {
    let start = 0;
    let end = text.length;

    while (start < end && text.charCodeAt(start) <= 32) {
        start++;
    }

    while (end > start && text.charCodeAt(end - 1) <= 32) {
        end--;
    }

    return text.slice(start, end);
}
