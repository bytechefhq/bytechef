import {toFirstDay} from '../worker/chartPeriods';

import type {SummaryUnitType} from '../worker/protocol';

export const DAY_LENGTH = 86_400_000;

const DATE_PATTERN = /^(-?\d{4}|[+-]\d{5,9})-(\d{1,2})-(\d{1,2})$/;
const DATE_TIME_PATTERN =
    /^(-?\d{4}|[+-]\d{5,9})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2})(?:\.(\d{1,9}))?)?(Z|[+-]\d{2}:\d{2}(?::\d{2})?)?(?:\[[\w+\-/]+\])?$/i;
const MAXIMUM_OFFSET_SECONDS = 64_800;
const MAXIMUM_TIME = 8_640_000_000_000_000;
const MINIMUM_EPOCH_TIME = 100_000_000_000;
const SPACED_DATE_TIME_PATTERN = /^(-?\d{4}|[+-]\d{5,9})-(\d{2})-(\d{2}) (\d{2}):(\d{2})(?::(\d{2}))?$/;

export function createZoneDayReader(timeZone: string): (time: number) => number {
    if (timeZone === 'UTC') {
        return toDay;
    }

    const format = new Intl.DateTimeFormat('en-US', {
        calendar: 'gregory',
        day: 'numeric',
        era: 'short',
        month: 'numeric',
        numberingSystem: 'latn',
        timeZone,
        year: 'numeric',
    });

    return (time) => {
        const parts = new Map(format.formatToParts(time).map(({type, value}) => [type, value]));

        const eraYear = Number(parts.get('year'));
        const isBeforeChrist = parts.get('era')?.startsWith('B');

        return toDay(
            createTime(isBeforeChrist ? 1 - eraYear : eraYear, Number(parts.get('month')), Number(parts.get('day')))
        );
    };
}

export function formatDateTime(time: number) {
    const date = new Date(time);

    const text = date.toISOString();

    const [, clock] = text.split('T');

    return `${formatDay(toDay(time))}T${clock.replace('.000Z', 'Z')}`;
}

export function formatDay(day: number) {
    const date = new Date(day * DAY_LENGTH);

    const year = date.getUTCFullYear();

    const sign = year < 0 ? '-' : year > 9999 ? '+' : '';

    return `${sign}${toPaddedText(Math.abs(year), 4)}-${toPaddedText(date.getUTCMonth() + 1, 2)}-${toPaddedText(date.getUTCDate(), 2)}`;
}

export function fromEpochTime(time: number) {
    return Math.abs(time) < MINIMUM_EPOCH_TIME || Math.abs(time) > MAXIMUM_TIME ? undefined : time;
}

export function parseDateTime(text: string): number | undefined {
    const match = DATE_TIME_PATTERN.exec(text) || SPACED_DATE_TIME_PATTERN.exec(text);

    if (!match) {
        return undefined;
    }

    const [, year, month, day, hourText, minuteText, secondText = '0', fraction = '', offset = 'Z'] = match;

    const dayTime = createValidTime(Number(year), Number(month), Number(day));
    const hour = Number(hourText);
    const minute = Number(minuteText);
    const offsetSeconds = parseOffset(offset);
    const second = Number(secondText);

    if (dayTime === undefined || offsetSeconds === undefined || hour > 23 || minute > 59 || second > 59) {
        return undefined;
    }

    const milliseconds = Number(fraction.slice(0, 3).padEnd(3, '0'));

    const time = dayTime + ((hour * 60 + minute) * 60 + second - offsetSeconds) * 1000 + milliseconds;

    return Math.abs(time) > MAXIMUM_TIME ? undefined : time;
}

export function parseDay(text: string): number | undefined {
    const match = DATE_PATTERN.exec(text);

    if (match) {
        const [, year, month, day] = match;

        const time = createValidTime(Number(year), Number(month), Number(day));

        return time === undefined ? undefined : toDay(time);
    }

    const time = parseDateTime(text);

    return time === undefined ? undefined : toDay(time);
}

export function toDay(time: number) {
    return Math.floor(time / DAY_LENGTH);
}

export function toFirstDayOfUnit(day: number, unit: SummaryUnitType) {
    return parseDay(toFirstDay(formatDay(day), unit)) as number;
}

function createTime(year: number, month: number, day: number) {
    const date = new Date(0);

    return date.setUTCFullYear(year, month - 1, day);
}

function createValidTime(year: number, month: number, day: number) {
    const time = createTime(year, month, day);

    const date = new Date(time);

    return date.getUTCMonth() === month - 1 && date.getUTCDate() === day ? time : undefined;
}

function parseOffset(offset: string) {
    if (offset.toUpperCase() === 'Z') {
        return 0;
    }

    const [hours, minutes, seconds = 0] = offset.slice(1).split(':').map(Number);

    const offsetSeconds = (hours * 60 + minutes) * 60 + seconds;

    if (minutes > 59 || seconds > 59 || offsetSeconds > MAXIMUM_OFFSET_SECONDS) {
        return undefined;
    }

    return offset.startsWith('-') ? -offsetSeconds : offsetSeconds;
}

function toPaddedText(value: number, length: number) {
    return String(value).padStart(length, '0');
}
