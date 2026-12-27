const MAXIMUM_NAME_LENGTH = 1000;

export const isName = (value: unknown): value is string =>
    typeof value === 'string' && value.length > 0 && value.length <= MAXIMUM_NAME_LENGTH;

export const isRowId = (value: unknown): value is number | string =>
    (Number.isSafeInteger(value) && (value as number) >= 0) || (typeof value === 'string' && /^\d{1,38}$/.test(value));
