import {describe, expect, it} from 'vitest';

import {toCallRequest} from '../frameCalls';

const toMessage = (fields: Record<string, unknown>) => ({id: 1, kind: 'call', version: 1, ...fields});

const QUERY = {
    conditions: [[{column: 'status', operation: 'EQUALS', value: 'Waiting'}], [{column: 'note', operation: 'EMPTY'}]],
    limit: 20,
    offset: 0,
    sorts: [{column: 'createdAt', direction: 'DESC'}],
};

const SUMMARY_QUERY = {
    conditions: [[{column: 'status', operation: 'EQUALS', value: 'Waiting'}]],
    groupBy: [{column: 'status'}, {column: 'createdAt', unit: 'MONTH'}],
    limit: 20,
    measures: [
        {function: 'COUNT', name: 'requests'},
        {column: 'amount', function: 'SUM', name: 'total'},
        {column: 'amount', function: 'AVERAGE', name: 'average'},
        {column: 'amount', function: 'MINIMUM', name: 'lowest'},
        {column: 'amount', function: 'MAXIMUM', name: 'highest'},
    ],
    sorts: [{column: 'total', direction: 'DESC'}],
    timeZone: 'Europe/Zagreb',
};

const OPTIONS_CALL = {column: 'customer', key: 'requests', limit: 50, method: 'options', offset: 0, search: 'ana'};

const toSummary = (query: Record<string, unknown>) => ({
    key: 'requests',
    method: 'summarize',
    query: {measures: [{function: 'COUNT', name: 'requests'}], ...query},
});

describe('toCallRequest', () => {
    it.each([
        [{key: 'requests', method: 'list', query: QUERY}],
        [{key: 'requests', method: 'list', query: {}}],
        [{key: 'requests', method: 'insert', values: {amount: 12.5, item: 'Chair', note: null}}],
        [{key: 'requests', method: 'update', rowId: 8, values: {item: 'Desk'}}],
        [{key: 'requests', method: 'delete', rowId: '9007199254740993'}],
        [{input: {amount: 12}, key: 'approve', method: 'runWorkflow'}],
        [{method: 'getRun', runId: 'run-1'}],
        [{key: 'requests', method: 'summarize', query: SUMMARY_QUERY}],
        [toSummary({})],
        [OPTIONS_CALL],
        [{...OPTIONS_CALL, search: ''}],
        [toSummary({groupBy: ['DAY', 'WEEK', 'QUARTER', 'YEAR'].map((unit) => ({column: 'createdAt', unit}))})],
    ])('takes the call %j as the runtime sends it, without its message fields', (call) => {
        const message = toMessage(call);

        expect(toCallRequest(message)).toEqual(call);
        expect(toCallRequest(message)).not.toBe(message);
    });

    it.each([
        ['no method', {key: 'requests'}],
        ['an unknown method', {key: 'requests', method: 'drop'}],
        ['an inherited method name', {key: 'requests', method: 'constructor'}],
        ['a method that is no text', {key: 'requests', method: ['list']}],
        ['no key', {method: 'list', query: {}}],
        ['an empty key', {key: '', method: 'list', query: {}}],
        ['a key that is no text', {key: 7, method: 'list', query: {}}],
        ['a very long key', {key: 'x'.repeat(1001), method: 'list', query: {}}],
        ['a key for getRun', {key: 'requests', method: 'getRun', runId: 'run-1'}],
        ['a run id that is no text', {method: 'getRun', runId: 7}],
        ['an empty run id', {method: 'getRun', runId: ''}],
        ['values for list', {key: 'requests', method: 'list', query: {}, values: {}}],
        ['an instance id', {instanceId: 9, key: 'requests', method: 'list', query: {}}],
        ['a URL', {key: 'requests', method: 'list', query: {}, url: '/api/users'}],
        ['a query that is a list', {key: 'requests', method: 'list', query: []}],
        ['an unknown query field', {key: 'requests', method: 'list', query: {select: ['*']}}],
        ['a limit that is text', {key: 'requests', method: 'list', query: {limit: '20'}}],
        ['a limit that is no whole number', {key: 'requests', method: 'list', query: {limit: 1.5}}],
        ['conditions that are no list of lists', {key: 'requests', method: 'list', query: {conditions: [{}]}}],
        [
            'an unknown filter operation',
            {key: 'requests', method: 'list', query: {conditions: [[{column: 'a', operation: 'RAW', value: 1}]]}},
        ],
        [
            'an unknown condition field',
            {
                key: 'requests',
                method: 'list',
                query: {conditions: [[{column: 'a', operation: 'EQUALS', sql: '1', value: 1}]]},
            },
        ],
        [
            'an unknown sort direction',
            {key: 'requests', method: 'list', query: {sorts: [{column: 'a', direction: 'desc'}]}},
        ],
        ['no values for insert', {key: 'requests', method: 'insert'}],
        ['values that are a list', {key: 'requests', method: 'insert', values: []}],
        ['values that are null', {key: 'requests', method: 'insert', values: null}],
        ['a row id that is a fraction', {key: 'requests', method: 'delete', rowId: 1.5}],
        ['a row id that is no number', {key: 'requests', method: 'delete', rowId: '1 OR 1=1'}],
        ['a row id that is an object', {key: 'requests', method: 'delete', rowId: {}}],
        ['a negative row id text', {key: 'requests', method: 'delete', rowId: '-1'}],
        ['input that is text', {input: 'x', key: 'approve', method: 'runWorkflow'}],
        ['no input', {key: 'approve', method: 'runWorkflow'}],
        ['a condition without a column', {key: 'requests', method: 'list', query: {conditions: [[{}]]}}],
        ['a sort without a direction', {key: 'requests', method: 'list', query: {sorts: [{column: 'a'}]}}],
        ['groupBy in a list call', {key: 'requests', method: 'list', query: {groupBy: [{column: 'a'}]}}],
        ['measures in a list call', {key: 'requests', method: 'list', query: {measures: []}}],
        ['no query for summarize', {key: 'requests', method: 'summarize'}],
        ['a summary without measures', {key: 'requests', method: 'summarize', query: {groupBy: [{column: 'a'}]}}],
        ['an offset in a summary', toSummary({offset: 0})],
        ['an unknown summary field', toSummary({having: []})],
        ['measures that are no list', toSummary({measures: {function: 'COUNT', name: 'a'}})],
        ['an unknown function', toSummary({measures: [{column: 'a', function: 'MEDIAN', name: 'a'}]})],
        ['a measure without a function', toSummary({measures: [{name: 'a'}]})],
        ['a measure without a name', toSummary({measures: [{function: 'COUNT'}]})],
        ['a measure column that is no text', toSummary({measures: [{column: 7, function: 'SUM', name: 'a'}]})],
        ['an unknown measure field', toSummary({measures: [{function: 'COUNT', name: 'a', sql: '1'}]})],
        ['an unknown unit', toSummary({groupBy: [{column: 'createdAt', unit: 'HOUR'}]})],
        ['a group without a column', toSummary({groupBy: [{unit: 'DAY'}]})],
        ['an unknown group field', toSummary({groupBy: [{column: 'a', sql: '1'}]})],
        ['a summary limit that is text', toSummary({limit: '20'})],
        ['a summary sort without a column', toSummary({sorts: [{direction: 'ASC'}]})],
        [
            'a measure column that is undefined',
            toSummary({measures: [{column: undefined, function: 'COUNT', name: 'a'}]}),
        ],
        ['a unit that is undefined', toSummary({groupBy: [{column: 'createdAt', unit: undefined}]})],
        ['a hole in the measures', toSummary({measures: new Array(1)})],
        ['a hole in the conditions', {key: 'requests', method: 'list', query: {conditions: [new Array(1)]}}],
        ['a time zone that is no text', toSummary({timeZone: 2})],
        ['no column for options', {key: 'requests', limit: 50, method: 'options', offset: 0, search: ''}],
        ['no key for options', {column: 'customer', limit: 50, method: 'options', offset: 0, search: ''}],
        ['an empty column for options', {...OPTIONS_CALL, column: ''}],
        ['a search that is no text', {...OPTIONS_CALL, search: {contains: 'ana'}}],
        ['a search that is null', {...OPTIONS_CALL, search: null}],
        ['a limit of options that is text', {...OPTIONS_CALL, limit: '50'}],
        ['an offset that is no whole number', {...OPTIONS_CALL, offset: 0.5}],
        ['an own label column for options', {...OPTIONS_CALL, labelColumn: 'secret'}],
        ['a query for options', {...OPTIONS_CALL, query: {}}],
        ['a column for list', {column: 'customer', key: 'requests', method: 'list', query: {}}],
    ])('refuses a call with %s', (_, fields) => {
        expect(toCallRequest(toMessage(fields))).toBeUndefined();
    });
});
