import type {ReasoningEffort} from '@/shared/middleware/graphql';

/**
 * Per-workspace persistence of the user's last-used (provider, model) selection so a fresh conversation
 * or task seeds the picker with what they last ran, instead of the workspace default. Keyed by workspace;
 * the value is a stable provider key (e.g. "ai.provider.openAi") + model name.
 */
interface LastUsedModelI {
    model: string | null;
    provider: string | null;
    reasoningEffort: ReasoningEffort | null;
}

const REASONING_EFFORTS: readonly `${ReasoningEffort}`[] = ['OFF', 'LOW', 'MEDIUM', 'HIGH', 'EXTRA', 'MAX'];

const storageKey = (workspaceId: number) => `bytechef.modelPicker.lastUsed.${workspaceId}`;

const toReasoningEffort = (value: unknown): ReasoningEffort | null =>
    typeof value === 'string' && (REASONING_EFFORTS as readonly string[]).includes(value)
        ? (value as ReasoningEffort)
        : null;

export const readLastUsedModel = (workspaceId: number): LastUsedModelI | null => {
    const raw = localStorage.getItem(storageKey(workspaceId));

    if (raw == null) {
        return null;
    }

    try {
        const parsed = JSON.parse(raw) as Partial<LastUsedModelI>;
        const reasoningEffort = toReasoningEffort(parsed.reasoningEffort);

        if (parsed.provider == null || parsed.model == null) {
            return reasoningEffort == null ? null : {model: null, provider: null, reasoningEffort};
        }

        return {model: parsed.model, provider: parsed.provider, reasoningEffort};
    } catch {
        return null;
    }
};

export const writeLastUsedModel = (
    workspaceId: number,
    provider: string | null,
    model: string | null,
    reasoningEffort: ReasoningEffort | null = null
): void => {
    if (provider == null || model == null) {
        if (reasoningEffort == null) {
            localStorage.removeItem(storageKey(workspaceId));
        } else {
            localStorage.setItem(
                storageKey(workspaceId),
                JSON.stringify({model: null, provider: null, reasoningEffort})
            );
        }

        return;
    }

    localStorage.setItem(storageKey(workspaceId), JSON.stringify({model, provider, reasoningEffort}));
};

export const writeLastUsedReasoningEffort = (workspaceId: number, reasoningEffort: ReasoningEffort | null): void => {
    const lastUsedModel = readLastUsedModel(workspaceId);

    writeLastUsedModel(workspaceId, lastUsedModel?.provider ?? null, lastUsedModel?.model ?? null, reasoningEffort);
};
