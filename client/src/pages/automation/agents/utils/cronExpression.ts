interface CronFieldI {
    allowedValues: string;
    label: string;
    max: number;
    maxStep: number;
    min: number;
    names?: string[];
    specialValuePattern?: RegExp;
}

const MONTH_NAMES = ['JAN', 'FEB', 'MAR', 'APR', 'MAY', 'JUN', 'JUL', 'AUG', 'SEP', 'OCT', 'NOV', 'DEC'];

const DAY_OF_WEEK_NAMES = ['SUN', 'MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT'];

const CRON_FIELDS: CronFieldI[] = [
    {allowedValues: '0 to 59', label: 'minute', max: 59, maxStep: 59, min: 0},
    {allowedValues: '0 to 23', label: 'hour', max: 23, maxStep: 23, min: 0},
    {
        allowedValues: '1 to 31',
        label: 'day of the month',
        max: 31,
        maxStep: 31,
        min: 1,
        specialValuePattern: /^(L(-([12]?\d|30))?W?|(0?[1-9]|[12]\d|3[01])W)$/,
    },
    {allowedValues: '1 to 12 or names such as JAN', label: 'month', max: 12, maxStep: 12, min: 1, names: MONTH_NAMES},
    {
        allowedValues: '1 (Sunday) to 7 (Saturday) or names such as MON-FRI',
        label: 'day of the week',
        max: 7,
        maxStep: 7,
        min: 1,
        names: DAY_OF_WEEK_NAMES,
        specialValuePattern: new RegExp(`^(L|([1-7]|${DAY_OF_WEEK_NAMES.join('|')})(L|#[1-5]))$`),
    },
    {allowedValues: '1970 to 2099', label: 'year', max: 2099, maxStep: 129, min: 1970},
];

const DAY_OF_MONTH_INDEX = 2;

const DAY_OF_WEEK_INDEX = 4;

const YEAR_INDEX = 5;

const FIELD_COUNT_ERROR =
    'Enter five fields: minute, hour, day of the month, month and day of the week, for example "0 9 * * ?".';

const isNumberBetween = (value: string, min: number, max: number) =>
    /^\d+$/.test(value) && Number(value) >= min && Number(value) <= max;

const isValidValue = (value: string, {max, maxStep, min, names, specialValuePattern}: CronFieldI): boolean => {
    if (specialValuePattern?.test(value)) {
        return true;
    }

    const [range, step, ...extraSteps] = value.split('/');

    if (extraSteps.length > 0 || (step !== undefined && !isNumberBetween(step, 1, maxStep))) {
        return false;
    }

    if (range === '*' || (range === '' && step !== undefined)) {
        return true;
    }

    const bounds = range.split('-');

    if (bounds.length > 2) {
        return false;
    }

    if (step === undefined && bounds.every((bound) => names?.includes(bound))) {
        return true;
    }

    return bounds.every((bound) => isNumberBetween(bound, min, max));
};

const findInvalidValue = (cronField: CronFieldI, expressionField: string): string | undefined => {
    const values = expressionField.split(',');

    if (cronField.label === 'day of the week' && values.length > 1 && values.some((value) => /L$/.test(value))) {
        return expressionField;
    }

    return values.find((value) => !isValidValue(value, cronField));
};

const getDayFieldsError = (expressionFields: string[]): string | undefined => {
    const dayOfMonth = expressionFields[DAY_OF_MONTH_INDEX];
    const dayOfWeek = expressionFields[DAY_OF_WEEK_INDEX];

    if ((dayOfMonth === '?') !== (dayOfWeek === '?')) {
        return undefined;
    }

    const replaceField = (fieldIndex: number, replacement: string) =>
        expressionFields.map((field, index) => (index === fieldIndex ? replacement : field)).join(' ');

    if (dayOfMonth === '?') {
        return `Only one of the two day fields can be ?, for example "${replaceField(DAY_OF_MONTH_INDEX, '*')}".`;
    }

    let example = '0 9 ? * MON-FRI';

    if (dayOfWeek === '*') {
        example = replaceField(DAY_OF_WEEK_INDEX, '?');
    } else if (dayOfMonth === '*' && !/\d/.test(dayOfWeek)) {
        example = replaceField(DAY_OF_MONTH_INDEX, '?');
    }

    return `One of the two day fields (third and fifth) must be ?, for example "${example}".`;
};

export const getCronExpressionError = (expression: string): string | undefined => {
    const expressionFields = expression.trim().toUpperCase().split(/\s+/);

    if (expressionFields.length < YEAR_INDEX || expressionFields.length > CRON_FIELDS.length) {
        return FIELD_COUNT_ERROR;
    }

    for (const [index, expressionField] of expressionFields.entries()) {
        const dayField = index === DAY_OF_MONTH_INDEX || index === DAY_OF_WEEK_INDEX;

        if (dayField && expressionField === '?') {
            continue;
        }

        const cronField = CRON_FIELDS[index];

        const invalidValue = findInvalidValue(cronField, expressionField);

        if (invalidValue !== undefined) {
            return index === YEAR_INDEX
                ? FIELD_COUNT_ERROR
                : `"${invalidValue}" is not a valid ${cronField.label}. Use ${cronField.allowedValues}.`;
        }
    }

    return getDayFieldsError(expressionFields);
};
