import {AiDefaultModelQuery, AiProviderCatalogQuery} from '@/shared/middleware/graphql';

export interface AiHubProviderNoticeI {
    description: string;
    title?: string;
}

interface GetAiHubProviderNoticeProps {
    aiProviderCatalog: AiProviderCatalogQuery['aiProviderCatalog'] | undefined;
    continuingChat?: boolean;
    defaultModelData: AiDefaultModelQuery | undefined;
}

const OLLAMA_COMPONENT_NAME = 'ollama';

export default function getAiHubProviderNotice({
    aiProviderCatalog,
    continuingChat = false,
    defaultModelData,
}: GetAiHubProviderNoticeProps): AiHubProviderNoticeI | undefined {
    if (aiProviderCatalog == null) {
        return undefined;
    }

    const enabledProviders = aiProviderCatalog.filter((provider) => provider.enabled);

    if (enabledProviders.length === 0) {
        return {
            description: `Basil needs a model from an AI provider, such as OpenAI or Anthropic, to answer questions and build workflows. Set one up for this environment before you ${continuingChat ? 'continue this chat' : 'start chatting'}.`,
        };
    }

    if (defaultModelData == null || defaultModelData.aiDefaultModel != null) {
        return undefined;
    }

    const ollamaEnabled = enabledProviders.some((provider) => provider.componentName === OLLAMA_COMPONENT_NAME);

    return {
        description: ollamaEnabled
            ? 'Ollama is turned on, but it has no chat model downloaded. Download one, for example with ollama pull qwen3:8b, or add a key for another provider such as Anthropic or OpenAI.'
            : 'The AI providers turned on for this environment have no chat model Basil can use. Add a key for a provider such as Anthropic or OpenAI.',
        title: 'No chat model available',
    };
}
