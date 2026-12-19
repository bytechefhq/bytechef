import {ReasoningEffort} from '@/shared/middleware/graphql';
import {beforeEach, describe, expect, it} from 'vitest';

import {readLastUsedModel, writeLastUsedModel, writeLastUsedReasoningEffort} from './lastUsedModel';

describe('lastUsedModel', () => {
    beforeEach(() => {
        localStorage.clear();
    });

    it('returns null when nothing stored', () => {
        expect(readLastUsedModel(42)).toBeNull();
    });

    it('round-trips a written selection per workspace', () => {
        writeLastUsedModel(42, 'ai.provider.openAi', 'gpt-4o');

        expect(readLastUsedModel(42)).toEqual({model: 'gpt-4o', provider: 'ai.provider.openAi', reasoningEffort: null});
        expect(readLastUsedModel(43)).toBeNull();
    });

    it('clears when provider or model is null', () => {
        writeLastUsedModel(42, 'ai.provider.openAi', 'gpt-4o');
        writeLastUsedModel(42, null, null);

        expect(readLastUsedModel(42)).toBeNull();
    });

    it('round-trips the reasoning effort with the model', () => {
        writeLastUsedModel(42, 'ai.provider.anthropic', 'claude-opus-5-5', ReasoningEffort.High);

        expect(readLastUsedModel(42)?.reasoningEffort).toBe('HIGH');
    });

    it('updates only the reasoning effort of the stored model', () => {
        writeLastUsedModel(42, 'ai.provider.anthropic', 'claude-opus-5-5', ReasoningEffort.High);
        writeLastUsedReasoningEffort(42, ReasoningEffort.Low);

        expect(readLastUsedModel(42)).toEqual({
            model: 'claude-opus-5-5',
            provider: 'ai.provider.anthropic',
            reasoningEffort: 'LOW',
        });
    });

    it('stores the reasoning effort without a model when none is stored', () => {
        writeLastUsedReasoningEffort(42, ReasoningEffort.Extra);

        expect(readLastUsedModel(42)).toEqual({model: null, provider: null, reasoningEffort: 'EXTRA'});
    });

    it('keeps the reasoning effort when the model is cleared', () => {
        writeLastUsedModel(42, 'ai.provider.openAi', 'gpt-4o', ReasoningEffort.High);
        writeLastUsedModel(42, null, null, ReasoningEffort.High);

        expect(readLastUsedModel(42)).toEqual({model: null, provider: null, reasoningEffort: 'HIGH'});
    });

    it('ignores an unknown stored reasoning effort', () => {
        localStorage.setItem(
            'bytechef.modelPicker.lastUsed.42',
            JSON.stringify({model: 'gpt-4o', provider: 'ai.provider.openAi', reasoningEffort: 'TURBO'})
        );

        expect(readLastUsedModel(42)?.reasoningEffort).toBeNull();
    });
});
