import {type SelectedPartI, describePart} from '@/app-runtime/viewer/selection';
import {hasPendingToolApproval} from '@/ee/pages/automation/ai-hub/chats/pendingToolApproval';
import removeAppSelection from '@/ee/pages/automation/ai-hub/resources/removeAppSelection';
import {
    isChatRunning,
    useAiHubRunStateStore,
} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {
    type AiHubAppSelectionI,
    aiHubAppSelectionStore,
    useAiHubAppSelectionStore,
} from '@/ee/pages/automation/ai-hub/stores/useAiHubAppSelectionStore';
import {aiHubStore, useAiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {type RefObject, useEffect, useRef} from 'react';

interface UseAppSelectionProps {
    appId: string;
    frameKey: string;
    frameRef: RefObject<HTMLIFrameElement | null>;
    instanceId: string;
}

interface UsedSelectionI {
    chatId?: string;
    selection?: AiHubAppSelectionI;
}

const isTexts = (value: unknown): value is string[] =>
    Array.isArray(value) && value.every((item) => typeof item === 'string');

const isSelectedPart = (value: unknown): value is SelectedPartI => {
    if (typeof value !== 'object' || value === null) {
        return false;
    }

    const {column, line, names, parents} = value as Record<string, unknown>;

    return (
        typeof line === 'number' &&
        isTexts(names) &&
        isTexts(parents) &&
        (column === undefined || typeof column === 'string')
    );
};

const useAppSelection = ({appId, frameKey, frameRef, instanceId}: UseAppSelectionProps) => {
    const chatId = useAiHubStore((state) => state.chatId);
    const running = useAiHubRunStateStore((state) => isChatRunning(state, chatId));
    const selection = useAiHubAppSelectionStore((state) => state.selections[appId]);

    const previousSelectionRef = useRef(selection);
    const usedSelectionRef = useRef<UsedSelectionI>({});

    useEffect(() => {
        const handleMessage = ({data, origin, source}: MessageEvent) => {
            if (origin !== window.location.origin || !source || source !== frameRef.current?.contentWindow) {
                return;
            }

            if (data?.kind !== 'appSelection' || data.instanceId !== instanceId) {
                return;
            }

            const part: unknown = data.selection;

            aiHubAppSelectionStore
                .getState()
                .setSelection(appId, isSelectedPart(part) ? {instanceId, label: describePart(part)} : undefined);
        };

        window.addEventListener('message', handleMessage);

        return () => window.removeEventListener('message', handleMessage);
    }, [appId, frameRef, instanceId]);

    useEffect(
        () => () => {
            void removeAppSelection(appId);
        },
        [appId, frameKey]
    );

    useEffect(() => {
        if (previousSelectionRef.current && !selection) {
            frameRef.current?.contentWindow?.postMessage({kind: 'forgetAppSelection'}, window.location.origin);
        }

        previousSelectionRef.current = selection;
    }, [frameRef, selection]);

    useEffect(() => {
        const currentSelection = aiHubAppSelectionStore.getState().selections[appId];

        if (running) {
            usedSelectionRef.current = {chatId, selection: currentSelection};

            return;
        }

        const {chatId: usedChatId, selection: usedSelection} = usedSelectionRef.current;

        if (!usedSelection || usedChatId !== chatId || hasPendingToolApproval(aiHubStore.getState().messages)) {
            return;
        }

        usedSelectionRef.current = {};

        if (usedSelection === currentSelection) {
            void removeAppSelection(appId);
        }
    }, [appId, chatId, running]);
};

export default useAppSelection;
