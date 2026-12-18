import {describe, expect, it} from 'vitest';

import getAiHubProviderNotice from '../getAiHubProviderNotice';

const provider = (componentName: string, enabled: boolean) => ({
    componentName,
    enabled,
    icon: null,
    key: `ai.provider.${componentName}`,
    models: [],
    name: componentName,
    reasoningEffortLevels: [],
    supportsModelById: false,
});

const DEFAULT_MODEL = {aiDefaultModel: {model: 'claude-sonnet-4-6', provider: 'ai.provider.anthropic'}};

describe('getAiHubProviderNotice', () => {
    it('says nothing until the catalog has loaded', () => {
        expect(getAiHubProviderNotice({aiProviderCatalog: undefined, defaultModelData: undefined})).toBeUndefined();
    });

    it('asks for a provider when none is turned on', () => {
        const notice = getAiHubProviderNotice({
            aiProviderCatalog: [provider('anthropic', false)],
            defaultModelData: DEFAULT_MODEL,
        });

        expect(notice?.title).toBeUndefined();
        expect(notice?.description).toContain('before you start chatting');
    });

    it('words the no-provider notice for a chat that is already open', () => {
        const notice = getAiHubProviderNotice({
            aiProviderCatalog: [],
            continuingChat: true,
            defaultModelData: undefined,
        });

        expect(notice?.description).toContain('before you continue this chat');
    });

    it('says nothing when a provider has a chat model', () => {
        expect(
            getAiHubProviderNotice({aiProviderCatalog: [provider('anthropic', true)], defaultModelData: DEFAULT_MODEL})
        ).toBeUndefined();
    });

    it('says nothing while the default model is unknown', () => {
        expect(
            getAiHubProviderNotice({aiProviderCatalog: [provider('ollama', true)], defaultModelData: undefined})
        ).toBeUndefined();
    });

    it('asks for a chat model when Ollama is on but has none', () => {
        const notice = getAiHubProviderNotice({
            aiProviderCatalog: [provider('ollama', true)],
            defaultModelData: {aiDefaultModel: null},
        });

        expect(notice?.title).toBe('No chat model available');
        expect(notice?.description).toContain('ollama pull qwen3:8b');
    });

    it('asks for another provider when the enabled ones have no chat model and none is Ollama', () => {
        const notice = getAiHubProviderNotice({
            aiProviderCatalog: [provider('anthropic', true)],
            defaultModelData: {aiDefaultModel: null},
        });

        expect(notice?.title).toBe('No chat model available');
        expect(notice?.description).not.toContain('Ollama');
    });
});
