import {isBlank} from './columnValues';
import {createInvalidCallError} from './sampleErrors';

import type {SummaryFunctionType, SummaryUnitType} from '../worker/protocol';

export type SampleFilterOperationType = (typeof FILTER_OPERATIONS)[number];

export interface SampleFilterI {
    column: string;
    operation: SampleFilterOperationType;
    value: unknown;
}

export interface SampleGroupColumnI {
    column: string;
    unit?: SummaryUnitType;
}

export interface SampleMeasureI {
    column?: string;
    function: SummaryFunctionType;
    name: string;
}

export interface SampleSortI {
    column: string;
    direction: 'ASC' | 'DESC';
}

type JsonObjectType = Record<string, unknown>;

const DEFAULT_LIMIT = 50;
const DEFAULT_SUMMARY_LIMIT = 100;
const FILTER_OPERATIONS = [
    'BETWEEN',
    'CONTAINS',
    'CONTAINS_IGNORE_CASE',
    'EMPTY',
    'ENDS_WITH',
    'EQUALS',
    'EQUALS_IGNORE_CASE',
    'GREATER',
    'GREATER_EQUALS',
    'IN',
    'LESS',
    'LESS_EQUALS',
    'NOT_CONTAINS',
    'NOT_EMPTY',
    'NOT_EQUALS',
    'STARTS_WITH',
] as const;
const MAXIMUM_CONDITION_GROUPS = 20;
const MAXIMUM_FILTERS = 100;
const MAXIMUM_FILTER_VALUES = 500;
const MAXIMUM_GROUP_COLUMNS = 2;
const MAXIMUM_INTEGER = 2_147_483_647;
const MAXIMUM_LONG = 9_223_372_036_854_775_807n;
const MAXIMUM_MEASURES = 5;
const MAXIMUM_MEASURE_NAME_LENGTH = 100;
const MAXIMUM_SORTS = 10;
const MAXIMUM_SUMMARY_SORTS = 7;
const ROW_ID_PATTERN = /^-?\d{1,19}$/;
const SUMMARY_FUNCTIONS = ['AVERAGE', 'COUNT', 'MAXIMUM', 'MINIMUM', 'SUM'] as const;
const SUMMARY_UNITS = ['DAY', 'MONTH', 'QUARTER', 'WEEK', 'YEAR'] as const;

export function checkFields(value: JsonObjectType, names: string[]) {
    if (Object.keys(value).some((name) => !names.includes(name))) {
        throw createInvalidCallError('The body has a field that does not belong there');
    }
}

export function readObject(value: unknown, name: string): JsonObjectType {
    if (typeof value !== 'object' || value === null || Array.isArray(value)) {
        throw createInvalidCallError(`'${name}' must be an object`);
    }

    return value as JsonObjectType;
}

export function readOptions(call: JsonObjectType) {
    return {
        column: readText(call, 'column'),
        search: readOptionalText(call, 'search'),
        ...readPage(call),
    };
}

export function readQuery(value: unknown) {
    if (value === undefined) {
        return {conditions: [], limit: DEFAULT_LIMIT, offset: 0, sorts: []};
    }

    const query = readObject(value, 'query');

    checkFields(query, ['conditions', 'limit', 'offset', 'sorts']);

    return {conditions: readConditions(query), sorts: readSorts(query, MAXIMUM_SORTS), ...readPage(query)};
}

export function readRowId(value: unknown) {
    const text = typeof value === 'string' || Number.isInteger(value) ? String(value) : '';

    const rowId = ROW_ID_PATTERN.test(text) ? BigInt(text) : undefined;

    if (rowId === undefined || rowId > MAXIMUM_LONG || rowId < -MAXIMUM_LONG - 1n) {
        throw createInvalidCallError("'rowId' must be a row id");
    }

    return rowId;
}

export function readSummaryQuery(value: unknown) {
    const query = readObject(value, 'query');

    checkFields(query, ['conditions', 'groupBy', 'limit', 'measures', 'sorts', 'timeZone']);

    return {
        conditions: readConditions(query),
        groupColumns: readGroupColumns(query),
        measures: readMeasures(query),
        sorts: readSorts(query, MAXIMUM_SUMMARY_SORTS),
        ...readLimit(query, DEFAULT_SUMMARY_LIMIT),
        timeZone: readOptionalText(query, 'timeZone'),
    };
}

export function readText(value: JsonObjectType, name: string) {
    const text = readField(value, name);

    if (typeof text !== 'string' || isBlank(text) || text.includes('\0')) {
        throw createInvalidCallError(`'${name}' must be text`);
    }

    return text;
}

function fitsOperation(operation: SampleFilterOperationType, value: unknown) {
    switch (operation) {
        case 'BETWEEN':
            return Array.isArray(value) && value.length === 2 && value.every(isSingleValue);
        case 'EMPTY':
        case 'NOT_EMPTY':
            return true;
        case 'IN':
            return Array.isArray(value) && value.length > 0 && value.every(isSingleValue);
        default:
            return isSingleValue(value);
    }
}

function isSingleValue(value: unknown) {
    return typeof value === 'string' ? !isBlank(value) : ['boolean', 'number'].includes(typeof value);
}

function readCondition(value: unknown): SampleFilterI {
    const condition = readObject(value, 'condition');

    checkFields(condition, ['column', 'operation', 'value']);

    const column = readText(condition, 'column');
    const operation = readEnum(condition, 'operation', FILTER_OPERATIONS);
    const filterValue = readField(condition, 'value');

    const isObject = typeof filterValue === 'object' && filterValue !== null;

    if (isObject && Object.keys(filterValue).length > MAXIMUM_FILTER_VALUES) {
        throw createInvalidCallError(`A condition must have at most ${MAXIMUM_FILTER_VALUES} values`);
    }

    if (!fitsOperation(operation, filterValue)) {
        throw createInvalidCallError('A condition has a value that its operation does not take');
    }

    return {column, operation, value: filterValue};
}

function readConditions(query: JsonObjectType) {
    const groups = readList(query, 'conditions');

    if (groups.length > MAXIMUM_CONDITION_GROUPS) {
        throw createInvalidCallError(`'conditions' must have at most ${MAXIMUM_CONDITION_GROUPS} groups`);
    }

    let filterCount = 0;

    return groups.map((group) => {
        if (!Array.isArray(group)) {
            throw createInvalidCallError("'conditions' must be an array");
        }

        filterCount += group.length;

        if (filterCount > MAXIMUM_FILTERS) {
            throw createInvalidCallError(`'conditions' must have at most ${MAXIMUM_FILTERS} filters`);
        }

        return group.map(readCondition);
    });
}

function readEnum<ValueType extends string>(value: JsonObjectType, name: string, choices: readonly ValueType[]) {
    const text = readText(value, name);

    const foundChoice = choices.find((choice) => choice === text);

    if (!foundChoice) {
        throw createInvalidCallError(`'${name}' has an unknown value`);
    }

    return foundChoice;
}

function readField(value: JsonObjectType, name: string) {
    return Object.hasOwn(value, name) ? value[name] : undefined;
}

function readGroupColumns(query: JsonObjectType) {
    const groupColumns = readList(query, 'groupBy');

    if (groupColumns.length > MAXIMUM_GROUP_COLUMNS) {
        throw createInvalidCallError(`'groupBy' must have at most ${MAXIMUM_GROUP_COLUMNS} entries`);
    }

    return groupColumns.map((value): SampleGroupColumnI => {
        const groupColumn = readObject(value, 'group');

        checkFields(groupColumn, ['column', 'unit']);

        const column = readText(groupColumn, 'column');
        const hasUnit = (readField(groupColumn, 'unit') ?? null) !== null;

        return hasUnit ? {column, unit: readEnum(groupColumn, 'unit', SUMMARY_UNITS)} : {column};
    });
}

function readInteger(value: JsonObjectType, name: string, defaultValue: number) {
    const integer = readField(value, name);

    if (integer === undefined) {
        return defaultValue;
    }

    if (typeof integer !== 'number' || !Number.isInteger(integer) || Math.abs(integer) > MAXIMUM_INTEGER) {
        throw createInvalidCallError(`'${name}' must be a whole number`);
    }

    return integer;
}

function readLimit(value: JsonObjectType, defaultLimit: number) {
    return {limit: readInteger(value, 'limit', defaultLimit)};
}

function readList(value: JsonObjectType, name: string): unknown[] {
    const list = readField(value, name);

    if (list === undefined) {
        return [];
    }

    if (!Array.isArray(list)) {
        throw createInvalidCallError(`'${name}' must be an array`);
    }

    return list;
}

function readMeasure(value: unknown): SampleMeasureI {
    const measure = readObject(value, 'measure');

    checkFields(measure, ['column', 'function', 'name']);

    const name = readText(measure, 'name');
    const measureFunction = readEnum(measure, 'function', SUMMARY_FUNCTIONS);
    const column = readOptionalText(measure, 'column');

    const fitsFunction = measureFunction === 'COUNT' ? column === undefined : column !== undefined && !isBlank(column);

    if (name.length > MAXIMUM_MEASURE_NAME_LENGTH || !fitsFunction) {
        throw createInvalidCallError(
            'A measure needs a name of at most 100 characters, and a column unless its function is COUNT'
        );
    }

    return {column, function: measureFunction, name};
}

function readMeasures(query: JsonObjectType) {
    const measures = readList(query, 'measures');

    if (measures.length === 0 || measures.length > MAXIMUM_MEASURES) {
        throw createInvalidCallError(`'measures' must have 1 to ${MAXIMUM_MEASURES} entries`);
    }

    return measures.map(readMeasure);
}

function readOptionalText(value: JsonObjectType, name: string) {
    const text = readField(value, name) ?? undefined;

    if (text !== undefined && typeof text !== 'string') {
        throw createInvalidCallError(`'${name}' must be text`);
    }

    return text;
}

function readPage(value: JsonObjectType) {
    return {...readLimit(value, DEFAULT_LIMIT), offset: readInteger(value, 'offset', 0)};
}

function readSorts(query: JsonObjectType, maximumSorts: number) {
    const sorts = readList(query, 'sorts');

    if (sorts.length > maximumSorts) {
        throw createInvalidCallError(`'sorts' must have at most ${maximumSorts} entries`);
    }

    return sorts.map((value): SampleSortI => {
        const sort = readObject(value, 'sort');

        checkFields(sort, ['column', 'direction']);

        return {column: readText(sort, 'column'), direction: readEnum(sort, 'direction', ['ASC', 'DESC'])};
    });
}
