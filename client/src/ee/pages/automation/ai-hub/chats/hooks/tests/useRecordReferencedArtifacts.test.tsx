import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, renderHook} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {capturedOptions, useGeneratedRecordMutation} = vi.hoisted(() => ({
    capturedOptions: {current: undefined as {onSuccess?: () => void} | undefined},
    useGeneratedRecordMutation: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => {
    const actual = await importOriginal<typeof import('@/shared/middleware/graphql')>();

    return {
        ...actual,
        useRecordReferencedAiHubChatArtifactMutation: useGeneratedRecordMutation,
    };
});

const {default: useRecordReferencedArtifacts} = await import('../useRecordReferencedArtifacts');

const mutateSpy = vi.fn();

const workflowTab = {
    id: 'tab-1',
    kind: 'workflow' as const,
    name: 'Lead Scoring',
    projectId: '5',
    projectWorkflowId: 12,
    workflowId: 'wf-1',
};

const wrap = (queryClient: QueryClient) => {
    const Wrapper = ({children}: {children: ReactNode}) => (
        <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
    );

    return Wrapper;
};

beforeEach(() => {
    mutateSpy.mockReset();
    useGeneratedRecordMutation.mockReset();

    useGeneratedRecordMutation.mockImplementation((options: {onSuccess?: () => void}) => {
        capturedOptions.current = options;

        return {
            isError: false,
            isIdle: true,
            isPending: false,
            isSuccess: false,
            mutate: mutateSpy,
            mutateAsync: vi.fn(),
            reset: vi.fn(),
            status: 'idle',
        };
    });

    aiHubTabsStore.setState({
        activeChatId: undefined,
        activeTabId: undefined,
        openTabs: [],
        rightPanelOpen: false,
        snapshotsByChatId: {},
    });
});

const renderRecorder = (queryClient = new QueryClient()) =>
    renderHook(() => useRecordReferencedArtifacts(), {wrapper: wrap(queryClient)}).result;

describe('useRecordReferencedArtifacts', () => {
    it('records nothing until it is called, however many tabs are open', () => {
        aiHubTabsStore.setState({openTabs: [workflowTab]});

        renderRecorder();

        expect(mutateSpy).not.toHaveBeenCalled();
    });

    it('records an in-context workflow tab as a WORKFLOW reference with its project metadata', () => {
        aiHubTabsStore.setState({openTabs: [workflowTab]});

        const result = renderRecorder();

        act(() => result.current(10, 1));

        expect(mutateSpy).toHaveBeenCalledTimes(1);
        expect(mutateSpy).toHaveBeenCalledWith({
            input: {
                artifactId: 'wf-1',
                artifactName: 'Lead Scoring',
                chatId: '10',
                metadataJson: JSON.stringify({projectId: '5', projectWorkflowId: 12}),
                type: 'WORKFLOW',
                workspaceId: '1',
            },
        });
    });

    it('records an in-context data table tab as a DATA_TABLE reference with its environment', () => {
        aiHubTabsStore.setState({
            openTabs: [{dataTableId: '5', environmentId: 1, id: 'tab-2', kind: 'dataTable', name: 'orders'}],
        });

        const result = renderRecorder();

        act(() => result.current(10, 1));

        expect(mutateSpy).toHaveBeenCalledWith({
            input: {
                artifactId: '5',
                artifactName: 'orders',
                chatId: '10',
                metadataJson: JSON.stringify({environmentId: 1}),
                type: 'DATA_TABLE',
                workspaceId: '1',
            },
        });
    });

    it('skips a tab removed from the context', () => {
        aiHubTabsStore.setState({openTabs: [{...workflowTab, excludedFromContext: true}]});

        const result = renderRecorder();

        act(() => result.current(10, 1));

        expect(mutateSpy).not.toHaveBeenCalled();
    });

    it('records a tab once per chat across sends', () => {
        aiHubTabsStore.setState({openTabs: [workflowTab]});

        const result = renderRecorder();

        act(() => result.current(10, 1));
        act(() => result.current(10, 1));

        expect(mutateSpy).toHaveBeenCalledTimes(1);

        act(() => result.current(20, 1));

        expect(mutateSpy).toHaveBeenCalledTimes(2);
        expect(mutateSpy).toHaveBeenLastCalledWith({input: expect.objectContaining({chatId: '20'})});
    });

    it('records a tab added to the context after an earlier send', () => {
        aiHubTabsStore.setState({openTabs: [workflowTab]});

        const result = renderRecorder();

        act(() => result.current(10, 1));

        aiHubTabsStore.setState({
            openTabs: [workflowTab, {...workflowTab, id: 'tab-2', name: 'Other', projectId: '6', workflowId: 'wf-9'}],
        });

        act(() => result.current(10, 1));

        expect(mutateSpy).toHaveBeenCalledTimes(2);
        expect(mutateSpy).toHaveBeenLastCalledWith({input: expect.objectContaining({artifactId: 'wf-9'})});
    });

    it('invalidates the artifact queries after a successful record', () => {
        const queryClient = new QueryClient();

        const invalidateSpy = vi.spyOn(queryClient, 'invalidateQueries');

        renderRecorder(queryClient);

        act(() => {
            capturedOptions.current?.onSuccess?.();
        });

        expect(invalidateSpy).toHaveBeenCalledWith({queryKey: ['aiHubChatArtifactsByAiHubChat']});
    });
});
