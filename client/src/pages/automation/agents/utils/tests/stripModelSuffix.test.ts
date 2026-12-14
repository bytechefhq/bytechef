import {describe, expect, it} from 'vitest';

import stripModelSuffix from '../stripModelSuffix';

describe('stripModelSuffix', () => {
    it.each([
        ['OpenAI Model', 'OpenAI'],
        ['Azure OpenAI Model', 'Azure OpenAI'],
        ['Anthropic   Model', 'Anthropic'],
        ['Mistral\tModel', 'Mistral'],
        ['Ollama \n Model', 'Ollama'],
        [' Model', ''],
    ])('strips the whitespace-separated Model suffix from %j', (title, expected) => {
        expect(stripModelSuffix(title)).toBe(expected);
    });

    it.each([
        'OpenAI',
        'OpenAIModel',
        'Model',
        'OpenAI Model ',
        'OpenAI model',
        'Model Provider',
        '',
        `${' '.repeat(10000)}x`,
    ])('leaves %j unchanged', (title) => {
        expect(stripModelSuffix(title)).toBe(title);
    });

    it('matches what the previous regular expression produced', () => {
        const titles = ['OpenAI Model', 'OpenAIModel', 'A  Model', 'Model', ' Model', 'A Model Model', 'A Model'];

        for (const title of titles) {
            expect(stripModelSuffix(title)).toBe(title.replace(/\s+Model$/, ''));
        }
    });
});
