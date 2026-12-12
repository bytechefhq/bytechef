import {describe, expect, it} from 'vitest';

import {isMustNotContain, isMustNotMatch, toJsonSchemaText} from '../judgeConfigurationUtils';

describe('judgeConfigurationUtils', () => {
    it.each([
        [{mode: 'MUST_NOT_CONTAIN'}, true],
        [{mode: 'MUST_CONTAIN', mustNotContain: true}, false],
        [{mustNotContain: true}, true],
        [{}, false],
    ])('reads whether %j must not contain its text', (configuration, expected) => {
        expect(isMustNotContain(configuration)).toBe(expected);
    });

    it.each([
        [{mode: 'MUST_NOT_MATCH'}, true],
        [{mode: 'MUST_MATCH', mustNotMatch: true}, false],
        [{mustNotMatch: true}, true],
        [{}, false],
    ])('reads whether %j must not match its pattern', (configuration, expected) => {
        expect(isMustNotMatch(configuration)).toBe(expected);
    });

    it.each([
        [undefined, ''],
        ['{"type":"object"}', '{"type":"object"}'],
        [{type: 'object'}, '{\n  "type": "object"\n}'],
    ])('shows the schema %j as text', (schema, expected) => {
        expect(toJsonSchemaText(schema)).toBe(expected);
    });
});
