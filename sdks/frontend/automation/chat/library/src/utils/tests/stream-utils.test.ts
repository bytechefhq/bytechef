import {describe, expect, it} from 'vitest';

import {extractStreamChunk} from '@/utils/stream-utils';

describe('extractStreamChunk', () => {
    it.each<[unknown, string]>([
        ['2026', '2026'],
        ['1.50', '1.50'],
        [' 2024', ' 2024'],
        ['true', 'true'],
        ['null', 'null'],
        ['"quoted"', '"quoted"'],
        ['""', '""'],
        ['"\\n"', '"\\n"'],
        ['[]', '[]'],
        ['{}', '{}'],
        ['[1, 2]', '[1, 2]'],
        ['{"name":"Ana"}', '{"name":"Ana"}'],
        ['Hello', 'Hello'],
        ['{"text":"Hello"}', '{"text":"Hello"}'],
        ['{"message":{"id":1}}', '{"message":{"id":1}}'],
        [{text: 'Hello'}, 'Hello'],
        [42, '42'],
        [0, '0'],
        [false, 'false'],
        [null, ''],
        [undefined, ''],
        [{}, ''],
        [{text: 12345}, '12345'],
        [{delta: 'Hello'}, 'Hello'],
        [{token: 'Hello'}, 'Hello'],
        [{message: 'Hello'}, 'Hello'],
        [{content: [{text: 'Hello'}]}, 'Hello'],
        [{content: 'Hello'}, 'Hello'],
    ])('gives the text of %j', (data, expected) => {
        expect(extractStreamChunk(data)).toBe(expected);
    });
});
