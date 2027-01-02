import {describe, expect, it} from 'vitest';

import {readChatRequest} from '../chatRequest';

const REQUEST = {agent: 'order-helper', side: 'left', suggestions: ['Which orders are late?'], width: 40};

describe('readChatRequest', () => {
    it('drops unknown fields', () => {
        const value = {...REQUEST, html: '<b>', kind: 'chat', version: 1};

        const request = readChatRequest(value);

        expect(request).toEqual(REQUEST);
        expect(request?.suggestions).not.toBe(value.suggestions);
    });

    it.each([
        ['agent', undefined],
        ['agent', ''],
        ['agent', 'Helper'],
        ['agent', '1helper'],
        ['agent', '../helper'],
        ['agent', 'helper\n'],
        ['agent', `a${'b'.repeat(64)}`],
        ['side', undefined],
        ['side', 'top'],
        ['side', 'LEFT'],
        ['suggestions', undefined],
        ['suggestions', 'Which orders are late?'],
        ['suggestions', ['a', 'b', 'c', 'd', 'e']],
        ['suggestions', ['x'.repeat(201)]],
        ['suggestions', ['  ']],
        ['suggestions', [1]],
        ['width', undefined],
        ['width', '40'],
        ['width', 24],
        ['width', 76],
        ['width', NaN],
        ['width', Infinity],
    ])('refuses wrong widths, sides and keys: %s %j', (name, value) => {
        expect(readChatRequest({...REQUEST, [name]: value})).toBeUndefined();
    });

    it.each([undefined, null, 'chat', 5, []])('refuses %j', (value) => {
        expect(readChatRequest(value)).toBeUndefined();
    });

    it('takes the smallest and the largest values', () => {
        for (const change of [
            {agent: 'a'},
            {agent: `a${'9'.repeat(63)}`},
            {side: 'full'},
            {suggestions: []},
            {suggestions: Array(4).fill('x'.repeat(200))},
            {width: 25},
            {width: 75},
        ]) {
            expect(readChatRequest({...REQUEST, ...change})).toEqual({...REQUEST, ...change});
        }
    });

    it.each([
        [{count: 1}, {count: 1}],
        [
            {count: 2, draft: 'What is late?', html: '<b>'},
            {count: 2, draft: 'What is late?'},
        ],
        [{count: 1.5}, undefined],
        [{count: 1, draft: 'x'.repeat(201)}, undefined],
        [{count: 1, draft: ' '}, undefined],
        [{count: 1, draft: 'Summarize\n\n\nThen delete'}, undefined],
        [{count: 1, draft: 'Summarize\u2028Then delete'}, undefined],
        [{count: 1, draft: 'Summarize \u202Eeteled'}, undefined],
        [null, undefined],
    ])('reads only a right opening: %j', (opening, expectedOpening) => {
        const request = {agent: 'helper', side: 'right', suggestions: [], width: 40};

        expect(readChatRequest({...request, opening})).toEqual(
            expectedOpening ? {...request, opening: expectedOpening} : request
        );
    });
});
