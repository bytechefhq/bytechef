import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {MODE} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {readLastUsedModel, writeLastUsedModel} from '@/shared/components/ai/model-picker/lastUsedModel';
import {ReasoningEffort} from '@/shared/middleware/graphql';
import {beforeEach, describe, expect, it} from 'vitest';

import {buildStateToSend} from '../AiHubRuntimeProvider';

const anthropicProvider = {
    componentName: 'anthropic',
    enabled: true,
    icon: null,
    key: 'ai.provider.anthropic',
    models: [
        {
            label: 'Claude Opus 5.5',
            name: 'claude-opus-5-5',
            supportsReasoningEffort: true,
            supportsReasoningEffortOff: false,
        },
        {
            label: 'Claude Sonnet 5',
            name: 'claude-sonnet-5',
            supportsReasoningEffort: true,
            supportsReasoningEffortOff: false,
        },
    ],
    name: 'Anthropic',
    reasoningEffortLevels: [ReasoningEffort.Low, ReasoningEffort.Medium, ReasoningEffort.High],
    supportsModelById: false,
};

describe('buildStateToSend reasoning effort', () => {
    beforeEach(() => {
        localStorage.clear();

        aiHubTabsStore.getState().reset();
        aiHubChatsStore.getState().reset();
        aiHubChatsStore.getState().setOwnChatId(5);
        aiHubChatsStore.getState().setCurrentChatId(5);
    });

    it('sends userSelectedReasoningEffort in state', () => {
        aiHubChatsStore.getState().setChatLlmSelection(5, 'ai.provider.anthropic', 'claude-opus-5-5');
        aiHubChatsStore.getState().setChatReasoningEffort(5, ReasoningEffort.High);

        expect(
            buildStateToSend({mode: MODE.BUILD, providerCatalog: [anthropicProvider], workspaceId: 1})
        ).toMatchObject({
            userSelectedLlmModel: 'claude-opus-5-5',
            userSelectedLlmProvider: 'ai.provider.anthropic',
            userSelectedReasoningEffort: 'HIGH',
        });
    });

    it('sends the effort without a selected model', () => {
        aiHubChatsStore.getState().setChatReasoningEffort(5, ReasoningEffort.Low);

        const state = buildStateToSend({mode: MODE.BUILD, providerCatalog: [anthropicProvider], workspaceId: 1});

        expect(state).toMatchObject({userSelectedReasoningEffort: 'LOW'});
        expect(state).not.toHaveProperty('userSelectedLlmModel');
    });

    it('omits it when Default', () => {
        aiHubChatsStore.getState().setChatLlmSelection(5, 'ai.provider.anthropic', 'claude-opus-5-5');
        aiHubChatsStore.getState().setChatReasoningEffort(5, null);

        const state = buildStateToSend({mode: MODE.BUILD, providerCatalog: [anthropicProvider], workspaceId: 1});

        expect(state).not.toHaveProperty('userSelectedReasoningEffort');
    });

    it('sends the remembered effort with the remembered model', () => {
        writeLastUsedModel(1, 'ai.provider.anthropic', 'claude-opus-5-5', ReasoningEffort.Medium);

        expect(
            buildStateToSend({mode: MODE.BUILD, providerCatalog: [anthropicProvider], workspaceId: 1})
        ).toMatchObject({
            userSelectedLlmModel: 'claude-opus-5-5',
            userSelectedReasoningEffort: 'MEDIUM',
        });
    });

    it('sends a remembered effort that has no model', () => {
        writeLastUsedModel(1, null, null, ReasoningEffort.High);

        const state = buildStateToSend({mode: MODE.BUILD, providerCatalog: [anthropicProvider], workspaceId: 1});

        expect(state.userSelectedReasoningEffort).toBe('HIGH');
        expect(state).not.toHaveProperty('userSelectedLlmModel');
    });

    it('keeps the remembered effort when its model is gone', () => {
        writeLastUsedModel(1, 'ai.provider.anthropic', 'claude-retired', ReasoningEffort.High);

        const state = buildStateToSend({mode: MODE.BUILD, providerCatalog: [anthropicProvider], workspaceId: 1});

        expect(state.userSelectedReasoningEffort).toBe('HIGH');
        expect(state).not.toHaveProperty('userSelectedLlmModel');
        expect(readLastUsedModel(1)).toEqual({model: null, provider: null, reasoningEffort: 'HIGH'});
    });

    it('keeps the chat effort when the chat changes model', () => {
        aiHubChatsStore.getState().setChatReasoningEffort(5, ReasoningEffort.High);
        aiHubChatsStore.getState().setChatLlmSelection(5, 'ai.provider.anthropic', 'claude-opus-5-5');

        expect(aiHubChatsStore.getState().chatLlmSelections[5]).toEqual({
            model: 'claude-opus-5-5',
            provider: 'ai.provider.anthropic',
            reasoningEffort: 'HIGH',
        });
    });

    it('switching model keeps the inherited effort', () => {
        writeLastUsedModel(1, 'ai.provider.anthropic', 'claude-opus-5-5', ReasoningEffort.High);

        writeLastUsedModel(1, 'ai.provider.anthropic', 'claude-sonnet-5', ReasoningEffort.High);
        aiHubChatsStore
            .getState()
            .setChatLlmSelection(5, 'ai.provider.anthropic', 'claude-sonnet-5', ReasoningEffort.High);

        expect(
            buildStateToSend({mode: MODE.BUILD, providerCatalog: [anthropicProvider], workspaceId: 1})
        ).toMatchObject({
            userSelectedLlmModel: 'claude-sonnet-5',
            userSelectedReasoningEffort: 'HIGH',
        });
    });

    it('switching the draft model keeps the inherited effort', () => {
        aiHubChatsStore
            .getState()
            .setDraftLlmSelection('ai.provider.anthropic', 'claude-sonnet-5', ReasoningEffort.High);
        aiHubChatsStore.getState().consumeDraftLlmSelection(5);

        expect(
            buildStateToSend({mode: MODE.BUILD, providerCatalog: [anthropicProvider], workspaceId: 1})
        ).toMatchObject({
            userSelectedLlmModel: 'claude-sonnet-5',
            userSelectedReasoningEffort: 'HIGH',
        });
    });
});
