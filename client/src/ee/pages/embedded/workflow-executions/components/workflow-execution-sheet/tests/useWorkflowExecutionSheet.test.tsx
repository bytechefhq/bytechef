import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {act, renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useWorkflowExecutionSheetStore from '../../../stores/useWorkflowExecutionSheetStore';
import useWorkflowExecutionSheet from '../hooks/useWorkflowExecutionSheet';

const {executionQueryMock} = vi.hoisted(() => ({executionQueryMock: vi.fn()}));

vi.mock('@/ee/shared/queries/embedded/workflowExecutions.queries', () => ({
    useGetIntegrationWorkflowExecutionQuery: executionQueryMock,
}));

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    useApplicationInfoStore: (selector: (state: unknown) => unknown) => selector({ai: {copilot: {enabled: true}}}),
}));

const originalContext = {mode: MODE.BUILD, parameters: {workflowId: 'w0'}, source: Source.WORKFLOW_EDITOR_EMBEDDED};

describe('embedded useWorkflowExecutionSheet', () => {
    beforeEach(() => {
        executionQueryMock.mockReset();
        executionQueryMock.mockReturnValue({data: undefined, isLoading: true});

        useWorkflowExecutionSheetStore.setState({workflowExecutionId: 0, workflowExecutionSheetOpen: true});

        useCopilotStore.setState({
            context: originalContext,
            conversationStack: [],
            messages: [{content: 'editor conversation', role: 'user'}],
        });
    });

    it('fetches the open execution', () => {
        useWorkflowExecutionSheetStore.setState({workflowExecutionId: 5});

        const {result} = renderHook(() => useWorkflowExecutionSheet());

        expect(executionQueryMock).toHaveBeenCalledWith({id: 5}, true);
        expect(result.current.copilotEnabled).toBe(true);
        expect(result.current.workflowExecutionLoading).toBe(true);
    });

    it('closes the sheet when the open state is toggled', () => {
        const {result} = renderHook(() => useWorkflowExecutionSheet());

        act(() => result.current.handleOpenChange());

        expect(useWorkflowExecutionSheetStore.getState().workflowExecutionSheetOpen).toBe(false);
    });

    describe('copilot conversation', () => {
        const openCopilot = () => {
            executionQueryMock.mockReturnValue({
                data: {integrationInstanceConfiguration: {environmentId: 2}, job: {workflowId: 'workflow-9'}},
                isLoading: false,
            });
            useWorkflowExecutionSheetStore.setState({workflowExecutionId: 5});

            const hook = renderHook(() => useWorkflowExecutionSheet());

            act(() => hook.result.current.handleCopilotClick());

            return hook;
        };

        it('saves the current conversation and starts an execution-scoped one when the copilot opens', () => {
            const {result} = openCopilot();

            const state = useCopilotStore.getState();

            expect(result.current.copilotPanelOpen).toBe(true);
            expect(state.conversationStack).toHaveLength(1);
            expect(state.messages).toEqual([]);
            expect(state.context).toEqual({
                environmentId: 2,
                mode: MODE.ASK,
                parameters: {workflowExecutionId: 5, workflowId: 'workflow-9'},
                source: Source.WORKFLOW_EXECUTION_EMBEDDED,
            });
        });

        it('ignores a repeated open while the copilot is open', () => {
            const {result} = openCopilot();

            act(() => useCopilotStore.getState().addMessage({content: 'execution question', id: 'm1', role: 'user'}));

            act(() => result.current.handleCopilotClick());

            const state = useCopilotStore.getState();

            expect(state.conversationStack).toHaveLength(1);
            expect(state.messages).toEqual([{content: 'execution question', id: 'm1', role: 'user'}]);

            act(() => result.current.handleCopilotClose());

            expect(useCopilotStore.getState().conversationStack).toHaveLength(0);
            expect(useCopilotStore.getState().context).toEqual(originalContext);
            expect(useCopilotStore.getState().messages).toEqual([{content: 'editor conversation', role: 'user'}]);
        });

        it('opens a fresh execution conversation after the copilot was closed', () => {
            const {result} = openCopilot();

            act(() => result.current.handleCopilotClose());
            act(() => result.current.handleCopilotClick());

            expect(result.current.copilotPanelOpen).toBe(true);
            expect(useCopilotStore.getState().conversationStack).toHaveLength(1);
            expect(useCopilotStore.getState().messages).toEqual([]);
        });

        it('restores the saved conversation when the copilot closes', () => {
            const {result} = openCopilot();

            act(() => result.current.handleCopilotClose());

            const state = useCopilotStore.getState();

            expect(result.current.copilotPanelOpen).toBe(false);
            expect(state.conversationStack).toHaveLength(0);
            expect(state.context).toEqual(originalContext);
            expect(state.messages).toEqual([{content: 'editor conversation', role: 'user'}]);
        });

        it('restores the saved conversation when the page is left with the copilot open', () => {
            const {unmount} = openCopilot();

            unmount();

            const state = useCopilotStore.getState();

            expect(state.conversationStack).toHaveLength(0);
            expect(state.context).toEqual(originalContext);
            expect(state.messages).toEqual([{content: 'editor conversation', role: 'user'}]);
        });

        it('restores the saved conversation and closes the copilot when the sheet closes', () => {
            const {result} = openCopilot();

            act(() => result.current.handleOpenChange());

            expect(result.current.copilotPanelOpen).toBe(false);
            expect(useCopilotStore.getState().context).toEqual(originalContext);
            expect(useWorkflowExecutionSheetStore.getState().workflowExecutionSheetOpen).toBe(false);
        });
    });
});
