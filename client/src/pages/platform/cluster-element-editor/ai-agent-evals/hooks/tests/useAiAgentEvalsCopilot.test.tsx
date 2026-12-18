import useAiAgentEvalsCopilot from '@/pages/platform/cluster-element-editor/ai-agent-evals/hooks/useAiAgentEvalsCopilot';
import {useAiAgentEvalsStore} from '@/pages/platform/cluster-element-editor/ai-agent-evals/stores/useAiAgentEvalsStore';
import useWorkflowDataStore, {WorkflowDataType} from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import useCopilotStateContributorRegistry from '@/shared/components/copilot/stores/useCopilotStateContributorRegistry';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import useCopilotToolResultHandlerRegistry from '@/shared/components/copilot/stores/useCopilotToolResultHandlerRegistry';
import {Workflow} from '@/shared/middleware/platform/configuration';
import {NodeDataType} from '@/shared/types';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, renderHook} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const editorContext = {mode: MODE.BUILD, parameters: {}, source: Source.WORKFLOW_EDITOR};
const editorMessages = [{content: 'editor conversation', role: 'user' as const}];

const queryClient = new QueryClient();

const wrapper = ({children}: {children: ReactNode}) => (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
);

const setEvalsPanelOpen = (open: boolean) => act(() => useAiAgentEvalsStore.getState().setEvalsPanelOpen(open));

describe('useAiAgentEvalsCopilot', () => {
    beforeEach(() => {
        vi.restoreAllMocks();

        useAiAgentEvalsStore.setState({
            evalsPanelOpen: false,
            evalsTab: 'tests',
            selectedRunId: null,
            selectedTestId: null,
        });
        useCopilotStore.setState({context: editorContext, conversationStack: [], messages: editorMessages});
        useWorkflowDataStore.setState({workflow: {id: 'workflow-1'} as Workflow & WorkflowDataType});
        useWorkflowEditorStore.setState({
            rootClusterElementNodeData: {
                componentName: 'aiAgent',
                name: 'aiAgent_1',
                workflowNodeName: 'aiAgent_1',
            } as NodeDataType,
        });
    });

    it('leaves the editor conversation alone while the evals panel is closed', () => {
        renderHook(() => useAiAgentEvalsCopilot(), {wrapper});

        expect(useCopilotStore.getState().context).toEqual(editorContext);
        expect(useCopilotStore.getState().messages).toEqual(editorMessages);
    });

    it('starts an evals conversation for the agent and restores the editor conversation on close', () => {
        renderHook(() => useAiAgentEvalsCopilot(), {wrapper});

        setEvalsPanelOpen(true);

        expect(useCopilotStore.getState().messages).toEqual([]);
        expect(useCopilotStore.getState().context).toMatchObject({
            mode: MODE.ASK,
            parameters: {workflowId: 'workflow-1', workflowNodeName: 'aiAgent_1'},
            source: Source.AI_AGENT_EVAL,
        });

        setEvalsPanelOpen(false);

        expect(useCopilotStore.getState().context).toEqual(editorContext);
        expect(useCopilotStore.getState().messages).toEqual(editorMessages);
        expect(useCopilotStore.getState().conversationStack).toHaveLength(0);
    });

    it('restores the editor conversation on unmount', () => {
        const {unmount} = renderHook(() => useAiAgentEvalsCopilot(), {wrapper});

        setEvalsPanelOpen(true);

        unmount();

        expect(useCopilotStore.getState().context).toEqual(editorContext);
    });

    it('sends what the user is looking at with every message', () => {
        renderHook(() => useAiAgentEvalsCopilot(), {wrapper});

        setEvalsPanelOpen(true);

        act(() => useAiAgentEvalsStore.setState({evalsTab: 'runs', selectedRunId: '7', selectedTestId: '3'}));

        expect(useCopilotStateContributorRegistry.getState().contribute()).toEqual({
            evalsTab: 'runs',
            selectedRunId: '7',
            selectedTestId: '3',
        });

        setEvalsPanelOpen(false);

        expect(useCopilotStateContributorRegistry.getState().contribute()).toEqual({});
    });

    it('refreshes the evals after a Copilot turn', () => {
        const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

        renderHook(() => useAiAgentEvalsCopilot(), {wrapper});

        setEvalsPanelOpen(true);

        useCopilotPostTurnRegistry.getState().runFor(Source.AI_AGENT_EVAL);

        expect(invalidateQueriesSpy.mock.calls.map(([filters]) => filters?.queryKey?.[0])).toEqual([
            'aiAgentEvalRun',
            'aiAgentEvalRuns',
            'aiAgentEvalTest',
            'aiAgentEvalTests',
            'aiAgentJudges',
        ]);
    });

    it('clears the selection when the Copilot deletes the selected test', () => {
        renderHook(() => useAiAgentEvalsCopilot(), {wrapper});

        setEvalsPanelOpen(true);

        act(() => useAiAgentEvalsStore.setState({selectedRunId: '7', selectedTestId: '3'}));

        const {runFor} = useCopilotToolResultHandlerRegistry.getState();

        act(() => runFor('deleteAiAgentEvalItem', JSON.stringify({deleted: true, id: 3, kind: 'SCENARIO'})));

        expect(useAiAgentEvalsStore.getState().selectedTestId).toBe('3');

        act(() => runFor('deleteAiAgentEvalItem', JSON.stringify({deleted: true, id: 3, kind: 'TEST'})));

        expect(useAiAgentEvalsStore.getState().selectedRunId).toBeNull();
        expect(useAiAgentEvalsStore.getState().selectedTestId).toBeNull();
    });
});
