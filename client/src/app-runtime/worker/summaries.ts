import {callServer} from './calls';
import {toConditions} from './conditions';
import {UNREADABLE_ANSWER_MESSAGE} from './errors';
import {rememberLink, toIdName} from './links';

import type {RowIdType, SummaryFunctionType, SummaryQueryI, SummaryUnitType} from './protocol';

export type SummaryGroupType = Record<string, unknown>;

type GroupColumnType = string | {column: string; unit?: 'day' | 'month' | 'quarter' | 'week' | 'year'};

type GroupColumnsType = NonNullable<SummaryQueryI['groupBy']>;

type MeasureType = 'count' | {average: string} | {max: string} | {min: string} | {sum: string};

export interface SummaryOptionsI {
    filter?: Record<string, unknown>;
    groupBy?: GroupColumnType | GroupColumnType[];
    limit?: number;
    measures: Record<string, MeasureType>;
    sort?: {column: string; direction?: 'asc' | 'desc'};
}

interface SummaryAnswerI {
    groups: {keys: SummaryGroupType; values: SummaryGroupType}[];
    isTruncated: boolean;
    timeZone: string;
}

export interface RememberedSummaryI {
    hasUtcDays: boolean;
    isTruncated: boolean;
    linkColumns: string[];
    query: SummaryQueryI;
}

const FUNCTIONS: Record<string, SummaryFunctionType> = {
    average: 'AVERAGE',
    max: 'MAXIMUM',
    min: 'MINIMUM',
    sum: 'SUM',
};

const GROUP_BY_MESSAGE =
    'groupBy takes a column, {column, unit} or a list of at most two of them, such as ' +
    "[{column: 'created', unit: 'month'}, 'status'].";
const LIMIT_MESSAGE = 'limit must be a whole number from 1 to 500.';
const MAXIMUM_GROUP_COLUMNS = 2;
const MAXIMUM_LIMIT = 500;
const MEASURE_FORMS = "'count' or {average | max | min | sum: column}";
export const NOT_ALL_GROUPS_NOTE = 'Not all groups are shown';
const SORT_MESSAGE = "sort takes {column, direction: 'asc' | 'desc'}, where column names a group column or a measure.";

const UNITS: Record<string, SummaryUnitType> = {
    day: 'DAY',
    month: 'MONTH',
    quarter: 'QUARTER',
    week: 'WEEK',
    year: 'YEAR',
};

export const TIME_ZONE = Intl.DateTimeFormat().resolvedOptions().timeZone;

const UTC = 'UTC';

const rowNotes = new WeakMap<object, string>();
const summariesByGroups = new WeakMap<object, RememberedSummaryI>();

export function findNote(rows: unknown[]): string | undefined {
    const notes = new Set<string>();

    for (const row of rows) {
        const note = rowNotes.get(row as object);

        if (note) {
            notes.add(note);
        }
    }

    return notes.size > 0 ? [...notes].join('. ') : undefined;
}

export function findSummary(groups: unknown[]): RememberedSummaryI | undefined {
    return summariesByGroups.get(groups);
}

export async function loadSummary(key: string, options: SummaryOptionsI) {
    const query = toSummaryQuery(options, TIME_ZONE);

    const answer = (await callServer({key, method: 'summarize', query})) as SummaryAnswerI | null;

    if (!Array.isArray(answer?.groups)) {
        throw new Error(UNREADABLE_ANSWER_MESSAGE);
    }

    const {isTruncated, timeZone} = answer;

    const linkColumns = listLinkColumns(answer, query);

    const groups = toGroups(answer, linkColumns);

    rememberSummary(groups, query, isTruncated, linkColumns, timeZone === UTC && query.timeZone !== UTC);

    return {groups, isTruncated, timeZone};
}

export function refuseFunction(_: string, value: unknown) {
    if (typeof value === 'function' || typeof value === 'symbol') {
        throw new Error('Options cannot hold functions or symbols.');
    }

    return value;
}

export function rememberPartialRows(rows: unknown[], note: string) {
    for (const row of rows) {
        if (typeof row === 'object' && row !== null) {
            rowNotes.set(row, note);
        }
    }
}

export function rememberSummary(
    groups: SummaryGroupType[],
    query: SummaryQueryI,
    isTruncated: boolean,
    linkColumns: string[] = [],
    hasUtcDays = false
) {
    summariesByGroups.set(groups, {hasUtcDays, isTruncated, linkColumns, query});

    if (isTruncated) {
        rememberPartialRows(groups, NOT_ALL_GROUPS_NOTE);
    }
}

export function toSummaryQuery(
    {filter, groupBy, limit, measures, sort}: SummaryOptionsI,
    timeZone: string
): SummaryQueryI {
    const query: SummaryQueryI = {...toConditions(filter), measures: toMeasures(measures)};

    const groupColumns = toGroupColumns(groupBy);

    checkIdNames(groupColumns, query);

    if (groupColumns.length > 0) {
        query.groupBy = groupColumns;
    }

    if (!isMissing(limit)) {
        if (!Number.isInteger(limit) || limit < 1 || limit > MAXIMUM_LIMIT) {
            throw new Error(LIMIT_MESSAGE);
        }

        query.limit = limit;
    }

    if (!isMissing(sort)) {
        query.sorts = [toSort(sort)];
    }

    if (timeZone) {
        query.timeZone = timeZone;
    }

    return query;
}

function checkIdNames(groupColumns: GroupColumnsType, {measures}: SummaryQueryI) {
    const usedNames = [...groupColumns.map(({column}) => column), ...measures.map(({name}) => name)];

    for (const {column} of groupColumns.filter(({unit}) => !unit)) {
        const idName = toIdName(column);

        if (usedNames.includes(idName)) {
            throw new Error(`The name '${idName}' is kept for the id of '${column}'. Use another name.`);
        }
    }
}

function isColumn(value: unknown): value is string {
    return typeof value === 'string' && value.trim() !== '';
}

function isMissing(value: unknown): value is null | undefined {
    return value === undefined || value === null;
}

function listLinkColumns({groups}: SummaryAnswerI, {groupBy = []}: SummaryQueryI) {
    const linkColumns = groupBy.filter(
        ({column, unit}) => !unit && groups.every(({keys}) => typeof keys[column] === 'object')
    );

    return linkColumns.map(({column}) => column);
}

function toGroupColumn(groupColumn: GroupColumnType) {
    const {column, unit, ...unknownOptions} =
        typeof groupColumn === 'string' ? {column: groupColumn} : {unit: undefined, ...groupColumn};

    if (!isColumn(column) || Object.keys(unknownOptions).length > 0) {
        throw new Error(GROUP_BY_MESSAGE);
    }

    if (isMissing(unit)) {
        return {column};
    }

    if (typeof unit !== 'string' || !Object.hasOwn(UNITS, unit)) {
        throw new Error(
            `Unknown unit ${JSON.stringify(unit)} for the column '${column}'. ` +
                "A unit is 'day', 'week', 'month', 'quarter' or 'year'."
        );
    }

    return {column, unit: UNITS[unit]};
}

function toGroupColumns(groupBy: SummaryOptionsI['groupBy'] | null) {
    if (isMissing(groupBy)) {
        return [];
    }

    const groupColumns = Array.isArray(groupBy) ? groupBy : [groupBy];

    if (groupColumns.length > MAXIMUM_GROUP_COLUMNS) {
        throw new Error(GROUP_BY_MESSAGE);
    }

    return groupColumns.map(toGroupColumn);
}

function toGroups({groups}: SummaryAnswerI, linkColumns: string[]) {
    return groups.map(({keys, values}) => {
        const group = {...keys, ...values};

        for (const column of linkColumns) {
            const link = keys[column] as {id: RowIdType; label: string} | null;

            group[column] = link && link.label;
            group[toIdName(column)] = link && link.id;

            if (link) {
                rememberLink(column, link);
            }
        }

        return group;
    });
}

function toMeasure(name: string, measure: unknown) {
    if (name.trim() === '') {
        throw new Error("A measure needs a name, such as {total: 'count'}.");
    }

    if (measure === 'count') {
        return {function: 'COUNT' as const, name};
    }

    const entries = typeof measure === 'object' && measure !== null ? Object.entries(measure) : [];

    const [[functionName, column] = ['', '']] = entries;

    if (entries.length !== 1 || !Object.hasOwn(FUNCTIONS, functionName) || !isColumn(column)) {
        throw new Error(`The measure '${name}' must be ${MEASURE_FORMS}, not ${JSON.stringify(measure)}.`);
    }

    return {column, function: FUNCTIONS[functionName], name};
}

function toMeasures(measures: unknown) {
    const isObject = typeof measures === 'object' && measures !== null && !Array.isArray(measures);

    const entries = isObject ? Object.entries(measures) : [];

    if (entries.length === 0) {
        throw new Error(
            `measures must name at least one measure, such as {total: 'count'}. A measure is ${MEASURE_FORMS}.`
        );
    }

    return entries.map(([name, measure]) => toMeasure(name, measure));
}

function toSort({column, direction}: NonNullable<SummaryOptionsI['sort']>) {
    if (!isColumn(column) || !(isMissing(direction) || direction === 'asc' || direction === 'desc')) {
        throw new Error(SORT_MESSAGE);
    }

    return {column, direction: direction === 'desc' ? ('DESC' as const) : ('ASC' as const)};
}
