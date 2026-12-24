import {isLinkValue, toSentValue} from './links';

import type {ConditionI, FilterOperationType} from './protocol';

const FILTER_OPERATIONS: Record<string, FilterOperationType> = {
    contains: 'CONTAINS_IGNORE_CASE',
    gt: 'GREATER',
    gte: 'GREATER_EQUALS',
    lt: 'LESS',
    lte: 'LESS_EQUALS',
    ne: 'NOT_EQUALS',
};

export function toConditions(filter?: Record<string, unknown> | null) {
    const conditions = Object.entries(filter || {}).flatMap(([column, test]) => toColumnConditions(column, test));

    return conditions.length > 0 ? {conditions: [conditions]} : {};
}

function isWithoutValue(value: unknown) {
    return value === undefined || value === null || (typeof value === 'string' && value.trim() === '');
}

function toColumnConditions(column: string, test: unknown): ConditionI[] {
    if (typeof test !== 'object' || test === null || isLinkValue(test)) {
        return [
            isWithoutValue(test)
                ? {column, operation: 'EMPTY'}
                : {column, operation: 'EQUALS', value: toSentValue(test)},
        ];
    }

    return Object.entries(test).flatMap(([name, value]): ConditionI[] => {
        if (!Object.hasOwn(FILTER_OPERATIONS, name)) {
            throw new Error(`Unknown filter operation '${name}' for the column '${column}'.`);
        }

        if (isWithoutValue(value)) {
            return name === 'ne' ? [{column, operation: 'NOT_EMPTY'}] : [];
        }

        return [{column, operation: FILTER_OPERATIONS[name], value: toSentValue(value)}];
    });
}
