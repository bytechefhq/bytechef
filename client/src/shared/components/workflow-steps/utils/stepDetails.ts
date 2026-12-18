import {humanizeOperationName} from './workflowOperations';

const REFERENCE_PATTERN = /\$\{([^{}]+)\}/g;
const REFERENCE_PATH_PATTERN = /\.([\w-]+)|\[['"]([^'"]+)['"]\]/g;

const OPERATION_TEXTS: Record<string, string> = {
    AFTER: 'is after',
    BEFORE: 'is before',
    CONTAINS: 'contains',
    EMPTY: 'is empty',
    ENDS_WITH: 'ends with',
    EQUALS: '=',
    EQUALS_IGNORE_CASE: '= (any case)',
    GREATER: '>',
    GREATER_EQUALS: '≥',
    LESS: '<',
    LESS_EQUALS: '≤',
    NOT_CONTAINS: 'does not contain',
    NOT_EQUALS: '≠',
    REGEX: 'matches',
    STARTS_WITH: 'starts with',
};

/** In the order people name them; a schedule counts them from Sunday, which is 1. */
const WEEKDAYS: [number, string][] = [
    [2, 'Monday'],
    [3, 'Tuesday'],
    [4, 'Wednesday'],
    [5, 'Thursday'],
    [6, 'Friday'],
    [7, 'Saturday'],
    [1, 'Sunday'],
];

const WORKDAY_NAMES = 'Monday, Tuesday, Wednesday, Thursday, Friday';

const TIME_UNITS: Record<number, string> = {1: 'minute', 2: 'hour', 3: 'day', 4: 'month'};

type ParametersType = Record<string, unknown>;
type TitlesByNameType = Map<string, string>;

export interface StepTextPartI {
    /** Whether it stands for data of another step. */
    reference: boolean;
    text: string;
}

export interface StepSummaryI {
    label: string;
    text: string;
}

interface ConditionI {
    operation?: string;
    type?: string;
    value1?: unknown;
    value2?: unknown;
}

const getReferenceName = (reference: string) => /^[A-Za-z][\w-]*/.exec(reference.trim())?.[0];

const getReferenceText = (reference: string, titlesByName: TitlesByNameType) => {
    const name = getReferenceName(reference);
    const lastPathPart = [...reference.matchAll(REFERENCE_PATH_PATTERN)].at(-1);

    return lastPathPart?.[1] ?? lastPathPart?.[2] ?? (name && titlesByName.get(name)) ?? reference;
};

/** Splits a text so that its data pills can stand out, named in a way people read. */
export function getTextParts(text: string, titlesByName: TitlesByNameType): StepTextPartI[] {
    return text
        .split(REFERENCE_PATTERN)
        .map((part, partIndex) =>
            partIndex % 2 === 1
                ? {reference: true, text: getReferenceText(part, titlesByName)}
                : {reference: false, text: part}
        )
        .filter((part) => part.text);
}

/** The steps whose data a value uses, in the order it mentions them. */
export function getReferencedNames(value: unknown, titlesByName: TitlesByNameType): string[] {
    const names = new Set<string>();

    const collectNames = (node: unknown) => {
        if (typeof node === 'string') {
            [...node.matchAll(REFERENCE_PATTERN)].forEach(([, reference]) => {
                const name = getReferenceName(reference);

                if (name && titlesByName.has(name)) {
                    names.add(name);
                }
            });
        } else if (typeof node === 'object' && node !== null) {
            Object.values(node).forEach(collectNames);
        }
    };

    collectNames(value);

    return [...names];
}

const toPlainText = (text: string, titlesByName: TitlesByNameType) =>
    getTextParts(text.trim().replace(/^=/, ''), titlesByName)
        .map((part) => part.text)
        .join('')
        .trim();

const getConditionText = (condition: ConditionI | null, titlesByName: TitlesByNameType) => {
    if (!condition?.operation) {
        return undefined;
    }

    const getValueText = (value: unknown) => {
        if (value === undefined || value === null || typeof value === 'object') {
            return undefined;
        }

        const text = toPlainText(String(value), titlesByName);
        const literal = typeof value === 'string' && !value.includes('${') && !value.startsWith('=');

        return literal && condition.type === 'string' ? `"${text}"` : text;
    };

    return [
        getValueText(condition.value1),
        OPERATION_TEXTS[condition.operation] ?? humanizeOperationName(condition.operation.toLowerCase()).toLowerCase(),
        condition.operation === 'EMPTY' ? undefined : getValueText(condition.value2),
    ]
        .filter(Boolean)
        .join(' ');
};

const getConditionSummary = (parameters: ParametersType, titlesByName: TitlesByNameType) => {
    if (parameters.rawExpression) {
        return typeof parameters.expression === 'string' ? toPlainText(parameters.expression, titlesByName) : undefined;
    }

    const groups = Array.isArray(parameters.conditions) ? parameters.conditions : [];

    return groups
        .map((group) =>
            (Array.isArray(group) ? group : [])
                .map((condition) => getConditionText(condition, titlesByName))
                .filter(Boolean)
                .join(' and ')
        )
        .filter(Boolean)
        .join(' or ');
};

const getDaysText = (dayOfWeek: unknown) => {
    const days = Array.isArray(dayOfWeek) ? dayOfWeek : [];
    const dayNames = WEEKDAYS.filter(([day]) => days.includes(day)).map(([, dayName]) => dayName);

    if (dayNames.length === 0 || dayNames.length === WEEKDAYS.length) {
        return 'Every day';
    }

    const text = dayNames.join(', ');

    return text === WORKDAY_NAMES ? 'Monday to Friday' : text;
};

const getScheduleTimes = (operationName: string, parameters: ParametersType): string | undefined => {
    const {dayOfMonth, dayOfWeek, expression, hour, interval, minute, timeUnit} = parameters;

    if (operationName === 'cron') {
        return typeof expression === 'string' && expression ? `Cron ${expression}` : undefined;
    }

    if (operationName === 'interval') {
        const unit = TIME_UNITS[timeUnit as number];

        if (!unit || typeof interval !== 'number') {
            return undefined;
        }

        return interval === 1 ? `Every ${unit}` : `Every ${interval} ${unit}s`;
    }

    if (typeof hour !== 'number' || typeof minute !== 'number') {
        return undefined;
    }

    const time = `at ${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}`;

    if (operationName === 'everyDay') {
        return `${getDaysText(dayOfWeek)} ${time}`;
    }

    if (operationName === 'everyWeek') {
        const weekday = WEEKDAYS.find(([day]) => day === dayOfWeek);

        return weekday && `Every ${weekday[1]} ${time}`;
    }

    return operationName === 'everyMonth' && typeof dayOfMonth === 'number'
        ? `Every month on day ${dayOfMonth} ${time}`
        : undefined;
};

/**
 * What a step is set to do, for the steps that are hard to understand without it: when a schedule runs and what a
 * condition checks. Other parameters stay out, since a shared workflow can hold private addresses or keys in them.
 */
export function getStepSummary(
    {parameters, type}: {parameters?: ParametersType | null; type: string},
    titlesByName: TitlesByNameType
): StepSummaryI | undefined {
    const [componentName, , operationName = ''] = type.split('/');

    if (componentName === 'condition') {
        const text = getConditionSummary(parameters ?? {}, titlesByName);

        return text ? {label: 'Condition', text} : undefined;
    }

    if (componentName === 'schedule') {
        const times = getScheduleTimes(operationName, parameters ?? {});
        const timezone = parameters?.timezone;

        return times
            ? {label: 'Schedule', text: typeof timezone === 'string' && timezone ? `${times}, ${timezone}` : times}
            : undefined;
    }

    return undefined;
}
