import {readLastUsedModel, writeLastUsedModel} from '@/shared/components/ai/model-picker/lastUsedModel';
import {AiProviderCatalogQuery, ReasoningEffort} from '@/shared/middleware/graphql';

interface RememberedModelI {
    model: string | null;
    provider: string | null;
    reasoningEffort?: ReasoningEffort | null;
}

const isAvailableModel = (
    providerCatalog: AiProviderCatalogQuery['aiProviderCatalog'],
    providerKey: string,
    modelName: string
): boolean => {
    const provider = providerCatalog.find((candidate) => candidate?.key === providerKey);

    if (provider == null || !provider.enabled) {
        return false;
    }

    return provider.supportsModelById || provider.models.some((model) => model.name === modelName);
};

export const resolveSelectedReasoningEffort = (
    selection: {reasoningEffort?: ReasoningEffort | null} | null | undefined,
    shownSelection: {reasoningEffort?: ReasoningEffort | null} | null | undefined
): ReasoningEffort | null => {
    if (selection?.reasoningEffort !== undefined) {
        return selection.reasoningEffort;
    }

    return shownSelection?.reasoningEffort ?? null;
};

export const findAvailableRememberedModel = (
    workspaceId: number | null | undefined,
    providerCatalog: AiProviderCatalogQuery['aiProviderCatalog'] | undefined
): RememberedModelI | null => {
    if (workspaceId == null || providerCatalog == null) {
        return null;
    }

    const lastUsedModel = readLastUsedModel(workspaceId);

    if (lastUsedModel == null || lastUsedModel.provider == null || lastUsedModel.model == null) {
        return lastUsedModel;
    }

    if (!isAvailableModel(providerCatalog, lastUsedModel.provider, lastUsedModel.model)) {
        return lastUsedModel.reasoningEffort == null
            ? null
            : {model: null, provider: null, reasoningEffort: lastUsedModel.reasoningEffort};
    }

    return lastUsedModel;
};

export const resolveRememberedModel = (
    workspaceId: number | null | undefined,
    providerCatalog: AiProviderCatalogQuery['aiProviderCatalog'] | undefined
): RememberedModelI | null => {
    const availableRememberedModel = findAvailableRememberedModel(workspaceId, providerCatalog);

    if (availableRememberedModel?.model == null && workspaceId != null && providerCatalog != null) {
        writeLastUsedModel(workspaceId, null, null, availableRememberedModel?.reasoningEffort ?? null);
    }

    return availableRememberedModel;
};
