import {describe, expect, it} from 'vitest';

import {PROTOCOL_VERSION, isEventMessage, isResultMessage} from '../protocol';

const EVENT = {
    kind: 'event',
    nodeId: 3,
    sequence: 1,
    target: {value: 'text'},
    type: 'input',
    version: PROTOCOL_VERSION,
};

const RESULT = {id: 1, kind: 'result', value: {}, version: PROTOCOL_VERSION};

describe('isEventMessage', () => {
    it('accepts an event of every known type', () => {
        expect(isEventMessage(EVENT)).toBe(true);
        expect(isEventMessage({...EVENT, key: 'Enter', shiftKey: true, type: 'keydown'})).toBe(true);
        expect(isEventMessage({...EVENT, detail: {state: 'canceled'}, type: 'file'})).toBe(true);
    });

    it.each([
        ['nothing', undefined],
        ['null', null],
        ['text', 'event'],
        ['another version', {...EVENT, version: 2}],
        ['no version', {...EVENT, version: undefined}],
        ['another kind', {...EVENT, kind: 'result'}],
        ['an unknown event type', {...EVENT, type: 'pointermove'}],
        ['a node id that is not a number', {...EVENT, nodeId: '3'}],
        ['a sequence that is not a number', {...EVENT, sequence: null}],
        ['no target', {...EVENT, target: null}],
        ['a file event without a detail', {...EVENT, type: 'file'}],
        ['a file event with a detail that has no state', {...EVENT, detail: {}, type: 'file'}],
    ])('refuses %s', (name, data) => {
        expect(isEventMessage(data)).toBe(false);
    });
});

describe('isResultMessage', () => {
    it('accepts a value, no value and an error', () => {
        expect(isResultMessage(RESULT)).toBe(true);
        expect(isResultMessage({...RESULT, value: undefined})).toBe(true);
        expect(isResultMessage({...RESULT, error: 'Not found'})).toBe(true);
    });

    it.each([
        ['null', null],
        ['another version', {...RESULT, version: 0}],
        ['another kind', {...RESULT, kind: 'event'}],
        ['an id that is not a number', {...RESULT, id: '1'}],
        ['an error that is not text', {...RESULT, error: {message: 'Not found'}}],
    ])('refuses %s', (name, data) => {
        expect(isResultMessage(data)).toBe(false);
    });
});
