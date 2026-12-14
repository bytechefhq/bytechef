import {parseJson} from '@/shared/components/ai-chat/messages/toToolResultDataPart';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import useCopilotStateContributorRegistry from '@/shared/components/copilot/stores/useCopilotStateContributorRegistry';
import {
    type ComponentRuleLevelType,
    MODE,
    Source,
    useCopilotStore,
} from '@/shared/components/copilot/stores/useCopilotStore';
import useCopilotToolResultHandlerRegistry from '@/shared/components/copilot/stores/useCopilotToolResultHandlerRegistry';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useCallback, useEffect, useRef, useState} from 'react';

const APPLIED_MESSAGE = '✓ Applied the condition to the rule editor.';
const PROPOSE_TOOL_NAME = 'proposeComponentRuleCondition';

interface UseComponentRuleCopilotParamsI {
    componentName: string;
    currentCondition: string;
    onConditionGenerated: (condition: string) => void;
    ruleLevel?: ComponentRuleLevelType;
    toolName?: string;
    workspaceId?: number;
}

interface UseComponentRuleCopilotResultI {
    copilotEnabled: boolean;
    copilotPanelOpen: boolean;
    handleCopilotClose: () => void;
    openCopilot: () => void;
}

const useComponentRuleCopilot = ({
    componentName,
    currentCondition,
    onConditionGenerated,
    ruleLevel,
    toolName,
    workspaceId,
}: UseComponentRuleCopilotParamsI): UseComponentRuleCopilotResultI => {
    const [copilotPanelOpen, setCopilotPanelOpen] = useState(false);

    const conversationTokenRef = useRef<string | null>(null);
    const pendingAppliedRef = useRef<boolean>(false);

    const ai = useApplicationInfoStore((state) => state.ai);

    const copilotEnabled = ai.copilot.enabled;

    const openCopilot = useCallback(() => {
        if (conversationTokenRef.current !== null) {
            return;
        }

        const {context, generateConversationId, resetMessages, saveConversationState, setContext} =
            useCopilotStore.getState();

        conversationTokenRef.current = saveConversationState();

        resetMessages();
        generateConversationId();

        setContext({
            ...context,
            mode: MODE.ASK,
            parameters: {componentName, ruleLevel, toolName},
            source: Source.COMPONENT_RULE,
        });

        setCopilotPanelOpen(true);
    }, [componentName, ruleLevel, toolName]);

    const handleCopilotClose = useCallback(() => {
        if (conversationTokenRef.current === null) {
            return;
        }

        useCopilotStore.getState().restoreConversationState(conversationTokenRef.current);

        conversationTokenRef.current = null;

        setCopilotPanelOpen(false);
    }, []);

    useEffect(() => {
        if (!copilotPanelOpen) {
            return;
        }

        const unregisterContributor = useCopilotStateContributorRegistry.getState().register(() => ({
            componentName,
            currentCondition,
            toolName,
            workspaceId,
        }));

        const unregisterToolResult = useCopilotToolResultHandlerRegistry
            .getState()
            .register(PROPOSE_TOOL_NAME, (content) => {
                const result = parseJson<{condition?: string; valid?: boolean}>(content, `${PROPOSE_TOOL_NAME} result`);

                if (result?.valid !== true || !result.condition) {
                    return;
                }

                pendingAppliedRef.current = true;

                onConditionGenerated(result.condition);
            });

        const unregisterPostTurn = useCopilotPostTurnRegistry.getState().register(Source.COMPONENT_RULE, () => {
            if (!pendingAppliedRef.current) {
                return;
            }

            pendingAppliedRef.current = false;

            useCopilotStore.getState().addMessage({content: APPLIED_MESSAGE, role: 'assistant'});
        });

        return () => {
            unregisterContributor();
            unregisterToolResult();
            unregisterPostTurn();
        };
    }, [componentName, copilotPanelOpen, currentCondition, onConditionGenerated, toolName, workspaceId]);

    useEffect(
        () => () => {
            useCopilotStore.getState().restoreConversationState(conversationTokenRef.current);

            conversationTokenRef.current = null;
        },
        []
    );

    return {copilotEnabled, copilotPanelOpen, handleCopilotClose, openCopilot};
};

export default useComponentRuleCopilot;
