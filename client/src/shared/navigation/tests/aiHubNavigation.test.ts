import {describe, expect, it} from 'vitest';

import {getAiHubPrompt} from '../aiHubNavigation';

describe('getAiHubPrompt', () => {
    it('reads the prompt from the router state', () => {
        expect(getAiHubPrompt({aiHubPrompt: 'Build a workflow'})).toBe('Build a workflow');
    });

    it('ignores a missing, blank or non-string prompt', () => {
        expect(getAiHubPrompt(null)).toBeUndefined();
        expect(getAiHubPrompt(undefined)).toBeUndefined();
        expect(getAiHubPrompt('Build a workflow')).toBeUndefined();
        expect(getAiHubPrompt({aiHubPrompt: '   '})).toBeUndefined();
        expect(getAiHubPrompt({aiHubPrompt: 42})).toBeUndefined();
    });
});
