import {describe, expect, it} from 'vitest';

import {toCallRequest} from '../frameCalls';

const toMessage = (fields: Record<string, unknown>) => ({id: 1, kind: 'call', version: 1, ...fields});

const QUERY = {
    conditions: [[{column: 'status', operation: 'EQUALS', value: 'Waiting'}], [{column: 'note', operation: 'EMPTY'}]],
    limit: 20,
    offset: 0,
    sorts: [{column: 'createdAt', direction: 'DESC'}],
};

describe('toCallRequest', () => {
    it.each([
        [{key: 'requests', method: 'list', query: QUERY}],
        [{key: 'requests', method: 'list', query: {}}],
        [{key: 'requests', method: 'insert', values: {amount: 12.5, item: 'Chair', note: null}}],
        [{key: 'requests', method: 'update', rowId: 8, values: {item: 'Desk'}}],
        [{key: 'requests', method: 'delete', rowId: '9007199254740993'}],
        [{input: {amount: 12}, key: 'approve', method: 'runWorkflow'}],
        [{method: 'getRun', runId: 'run-1'}],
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
    ])('refuses a call with %s', (_, fields) => {
        expect(toCallRequest(toMessage(fields))).toBeUndefined();
    });
});
