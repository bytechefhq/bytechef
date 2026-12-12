import {useAiAgentEvalsStore} from '@/pages/platform/cluster-element-editor/ai-agent-evals/stores/useAiAgentEvalsStore';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {parseJson} from '@/shared/components/ai-chat/messages/toToolResultDataPart';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import useCopilotStateContributorRegistry from '@/shared/components/copilot/stores/useCopilotStateContributorRegistry';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import useCopilotToolResultHandlerRegistry from '@/shared/components/copilot/stores/useCopilotToolResultHandlerRegistry';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect} from 'react';

const DELETE_TOOL_NAME = 'deleteAiAgentEvalItem';
const EVALS_QUERY_KEYS = [
    'aiAgentEvalRun',
    'aiAgentEvalRuns',
    'aiAgentEvalTest',
    'aiAgentEvalTests',
    'aiAgentJudges',
] as const;

export default function useAiAgentEvalsCopilot() {
    const evalsPanelOpen = useAiAgentEvalsStore((state) => state.evalsPanelOpen);
    const workflowId = useWorkflowDataStore((state) => state.workflow.id);
    const workflowNodeName = useWorkflowEditorStore((state) => state.rootClusterElementNodeData?.workflowNodeName);

    const queryClient = useQueryClient();

    useEffect(() => {
        if (!evalsPanelOpen || !workflowId || !workflowNodeName) {
            return;
        }

        const {context, generateConversationId, resetMessages, saveConversationState, setContext} =
            useCopilotStore.getState();

        const conversationToken = saveConversationState();

        resetMessages();
        generateConversationId();

        setContext({
            ...context,
            mode: MODE.ASK,
            parameters: {workflowId, workflowNodeName},
            source: Source.AI_AGENT_EVAL,
            workflowExecutionError: undefined,
        });

        return () => useCopilotStore.getState().restoreConversationState(conversationToken);
    }, [evalsPanelOpen, workflowId, workflowNodeName]);

    useEffect(() => {
        if (!evalsPanelOpen) {
            return;
        }

        const unregisterContributor = useCopilotStateContributorRegistry.getState().register(() => {
            const {evalsTab, selectedRunId, selectedTestId} = useAiAgentEvalsStore.getState();

            return {
                evalsTab,
                selectedRunId: selectedRunId ?? undefined,
                selectedTestId: selectedTestId ?? undefined,
            };
        });

        const unregisterToolResult = useCopilotToolResultHandlerRegistry
            .getState()
            .register(DELETE_TOOL_NAME, (content) => {
                const result = parseJson<{deleted?: boolean; id?: number; kind?: string}>(
                    content,
                    `${DELETE_TOOL_NAME} result`
                );

                const {selectedTestId, setSelectedRunId, setSelectedTestId} = useAiAgentEvalsStore.getState();

                if (result?.deleted && result.kind === 'TEST' && String(result.id) === selectedTestId) {
                    setSelectedRunId(null);
                    setSelectedTestId(null);
                }
            });

        const unregisterPostTurn = useCopilotPostTurnRegistry.getState().register(Source.AI_AGENT_EVAL, () => {
            EVALS_QUERY_KEYS.forEach((queryKey) => {
                void queryClient.invalidateQueries({queryKey: [queryKey]});
            });
        });

        return () => {
            unregisterContributor();
            unregisterToolResult();
            unregisterPostTurn();
        };
    }, [evalsPanelOpen, queryClient]);
}
