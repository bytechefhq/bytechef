import type {SummaryUnitType} from './protocol';

type FormatUnitType = Exclude<SummaryUnitType, 'QUARTER' | 'WEEK'>;

const DAY_LENGTH = 86_400_000;
const DAYS_FROM_MONDAY_TO_EPOCH = 3;
const DAYS_PER_WEEK = 7;
const FORMAT_OPTIONS: Record<FormatUnitType, Intl.DateTimeFormatOptions> = {
    DAY: {day: 'numeric', month: 'short', year: 'numeric'},
    MONTH: {month: 'short', year: 'numeric'},
    YEAR: {year: 'numeric'},
};
const MONTHS_PER_QUARTER = 3;
const MONTHS_PER_YEAR = 12;
const PERIOD_PATTERN = /^([+-]?\d{4,6})-(\d{2})-(\d{2})$/;
const QUARTERS_PER_YEAR = 4;

const formats = new Map<string, Intl.DateTimeFormat>();

export function countPeriods(first: string, last: string, unit: SummaryUnitType): number {
    return toPeriodIndex(last, unit) - toPeriodIndex(first, unit) + 1;
}

export function formatPeriod(period: string, unit: SummaryUnitType, locale?: string): string {
    const date = toDate(period);

    switch (unit) {
        case 'QUARTER':
            return `Q${Math.floor(date.getUTCMonth() / MONTHS_PER_QUARTER) + 1} ${formatDate(date, 'YEAR', locale)}`;
        case 'WEEK':
            return `Week of ${formatDate(date, 'DAY', locale)}`;
        default:
            return formatDate(date, unit, locale);
    }
}

export function isPeriod(text: string): boolean {
    return parsePeriod(text) !== undefined;
}

export function listPeriods(first: string, last: string, unit: SummaryUnitType, maximum: number): string[] {
    const lastIndex = toPeriodIndex(last, unit);

    const firstIndex = Math.max(toPeriodIndex(first, unit), lastIndex - maximum + 1);

    return Array.from({length: Math.max(lastIndex - firstIndex + 1, 0)}, (_, offset) =>
        toPeriod(firstIndex + offset, unit)
    );
}

export function toFirstDay(period: string, unit: SummaryUnitType): string {
    return toPeriod(toPeriodIndex(period, unit), unit);
}

function createDate(year: number, month: number, day: number) {
    const date = new Date(0);

    date.setUTCFullYear(year, month, day);

    return date;
}

function formatDate(date: Date, unit: FormatUnitType, locale?: string) {
    const isBeforeChrist = date.getUTCFullYear() <= 0;

    const formatKey = JSON.stringify([unit, locale, isBeforeChrist]);

    let format = formats.get(formatKey);

    if (!format) {
        format = new Intl.DateTimeFormat(locale, {
            ...FORMAT_OPTIONS[unit],
            calendar: 'gregory',
            ...(isBeforeChrist && {era: 'short'}),
            timeZone: 'UTC',
        });

        formats.set(formatKey, format);
    }

    return format.format(date);
}

function parsePeriod(text: string) {
    const [, year, month, day] = PERIOD_PATTERN.exec(text) || [];

    if (!day) {
        return undefined;
    }

    const date = createDate(Number(year), Number(month) - 1, Number(day));

    return date.getUTCMonth() === Number(month) - 1 && date.getUTCDate() === Number(day) ? date : undefined;
}

function toDate(period: string) {
    const date = parsePeriod(period);

    if (!date) {
        throw new Error(`${JSON.stringify(period)} is not a date such as 2026-12-01.`);
    }

    return date;
}

function toPeriod(index: number, unit: SummaryUnitType) {
    switch (unit) {
        case 'DAY':
            return toText(new Date(index * DAY_LENGTH));
        case 'MONTH':
            return toText(createDate(0, index, 1));
        case 'QUARTER':
            return toText(createDate(0, index * MONTHS_PER_QUARTER, 1));
        case 'WEEK':
            return toText(new Date((index * DAYS_PER_WEEK - DAYS_FROM_MONDAY_TO_EPOCH) * DAY_LENGTH));
        case 'YEAR':
            return toText(createDate(index, 0, 1));
    }
}

function toPeriodIndex(period: string, unit: SummaryUnitType) {
    const date = toDate(period);

    const days = date.getTime() / DAY_LENGTH;
    const month = date.getUTCMonth();
    const year = date.getUTCFullYear();

    switch (unit) {
        case 'DAY':
            return days;
        case 'MONTH':
            return year * MONTHS_PER_YEAR + month;
        case 'QUARTER':
            return year * QUARTERS_PER_YEAR + Math.floor(month / MONTHS_PER_QUARTER);
        case 'WEEK':
            return Math.floor((days + DAYS_FROM_MONDAY_TO_EPOCH) / DAYS_PER_WEEK);
        case 'YEAR':
            return year;
    }
}

function toText(date: Date) {
    const year = date.getUTCFullYear();

    const sign = year < 0 ? '-' : year > 9999 ? '+' : '';

    return `${sign}${toDigits(Math.abs(year), 4)}-${toDigits(date.getUTCMonth() + 1, 2)}-${toDigits(date.getUTCDate(), 2)}`;
}

function toDigits(value: number, length: number) {
    const digits = String(value);

    return digits.padStart(length, '0');
}
