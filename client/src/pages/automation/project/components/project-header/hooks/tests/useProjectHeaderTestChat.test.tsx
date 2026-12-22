import {WorkflowTestChatRuntimeProvider} from '@/pages/platform/workflow-editor/components/workflow-test-chat/runtime-providers/WorkflowTestChatRuntimeProvider';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowTestChatStore from '@/pages/platform/workflow-editor/stores/useWorkflowTestChatStore';
import {createTestRunServer} from '@/shared/hooks/tests/createTestRunServer';
import {useWorkflowTestRunGuard} from '@/shared/hooks/useWorkflowTestRunGuard';
import {BASE_PATH} from '@/shared/middleware/platform/workflow/test';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {clearWorkflowTestRunStops} from '@/shared/util/stopWorkflowTestRun';
import {createTestQueryClientWrapper} from '@/shared/util/test-utils';
import {AppendMessage, useExternalStoreRuntime} from '@assistant-ui/react';
import {act, cleanup, render, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {toast} from 'sonner';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useProjectHeader} from '../useProjectHeader';

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({captureProjectPublished: vi.fn(), captureProjectWorkflowTested: vi.fn()}),
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    ProjectKeys: {},
    useGetProjectQuery: () => ({data: {id: 42}}),
    useGetWorkspaceProjectsQuery: () => ({data: []}),
}));

vi.mock('@/shared/queries/automation/projectWorkflows.queries', () => ({
    useGetProjectVersionWorkflowsQuery: () => ({data: []}),
    useGetProjectWorkflowsQuery: () => ({data: []}),
}));

vi.mock('@/shared/mutations/automation/projects.mutations', () => ({
    usePublishProjectMutation: () => ({isPending: false, mutate: vi.fn()}),
}));

vi.mock('@assistant-ui/react', () => ({
    AssistantRuntimeProvider: ({children}: {children: ReactNode}) => children,
    AuiConfig: vi.fn(() => ({})),
    CompositeAttachmentAdapter: vi.fn(),
    SimpleImageAttachmentAdapter: vi.fn(),
    SimpleTextAttachmentAdapter: vi.fn(),
    Suggestions: vi.fn(),
    useExternalStoreRuntime: vi.fn(() => ({})),
}));

vi.mock('react-router-dom', () => ({
    useBlocker: () => ({state: 'unblocked'}),
    useLoaderData: () => undefined,
    useNavigate: () => vi.fn(),
    useSearchParams: () => [new URLSearchParams('')],
}));

vi.mock('sonner', () => ({toast: {error: vi.fn()}}));

const JOB_ID = '9007199254740993';
const PERSISTED_JOB_ID_KEY = 'bytechef.workflow-test-run.workflow-1:1';

const getPersistedRunKeys = () =>
    Object.keys(localStorage).filter((key) => key.startsWith('bytechef.workflow-test-run.'));

describe('useProjectHeader with a test chat', () => {
    let header: ReturnType<typeof useProjectHeader>;
    let runGuard: ReturnType<typeof useWorkflowTestRunGuard>;
    let server: ReturnType<typeof createTestRunServer>;

    const Header = () => {
        header = useProjectHeader({bottomResizablePanelRef: {current: null}, chatTrigger: true, projectId: 42});

        return null;
    };

    const Chat = () => {
        const chatPanelOpen = useWorkflowTestChatStore((state) => state.workflowTestChatPanelOpen);

        return chatPanelOpen && <WorkflowTestChatRuntimeProvider>chat</WorkflowTestChatRuntimeProvider>;
    };

    const Page = () => {
        runGuard = useWorkflowTestRunGuard(
            useWorkflowDataStore((state) => state.workflow.id),
            1
        );

        return (
            <>
                <Header />

                <Chat />
            </>
        );
    };

    const renderPage = () => render(<Page />, {wrapper: createTestQueryClientWrapper()});

    const startChatRun = async (page = renderPage()) => {
        await act(async () => header.handleRunClick());

        const {onNew} = vi.mocked(useExternalStoreRuntime).mock.lastCall![0] as unknown as {
            onNew: (message: AppendMessage) => Promise<void>;
        };

        await act(async () => onNew({content: [{text: 'Send it', type: 'text'}]} as unknown as AppendMessage));
        await act(async () => server.send('start', {jobId: JOB_ID}));

        await waitFor(() => expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBe(JOB_ID));

        return page;
    };

    beforeEach(() => {
        clearWorkflowTestRunStops();

        localStorage.clear();

        environmentStore.setState({currentEnvironmentId: 1});
        useWorkflowDataStore.setState({
            workflow: {id: 'workflow-1', nodeNames: [], triggers: [{name: 'chat_1', type: 'chat/v1/newChatRequest'}]},
        });
        useWorkflowEditorStore.setState({workflowIsRunning: false, workflowTestExecution: undefined});
        useWorkflowTestChatStore.setState({
            chatTriggerName: undefined,
            messages: [],
            workflowTestChatPanelOpen: false,
        });

        server = createTestRunServer();

        vi.stubGlobal('fetch', vi.fn(server.fetch));
    });

    afterEach(async () => {
        vi.useRealTimers();

        await act(async () => cleanup());

        vi.unstubAllGlobals();
        vi.clearAllMocks();
    });

    it.each([
        ['Stop is clicked', async () => header.handleStopClick()],
        [
            'the chat panel is closed',
            async () => useWorkflowTestChatStore.getState().setWorkflowTestChatPanelOpen(false),
        ],
        ['the page is left', async (page: ReturnType<typeof render>) => page.unmount()],
        [
            'the page is left after the confirmation',
            async (page: ReturnType<typeof render>) => {
                await runGuard.confirmLeave();

                page.unmount();
            },
        ],
    ])('sends one stop request when %s', async (_, endRun) => {
        const page = await startChatRun();

        await act(async () => endRun(page));

        await waitFor(() => expect(server.stoppedUrls).toEqual([`${BASE_PATH}/workflow-tests/${JOB_ID}/stop`]));
        await waitFor(() => expect(localStorage.getItem(PERSISTED_JOB_ID_KEY)).toBeNull());
        expect(server.streamRequests).toHaveLength(1);
        expect(server.streamRequests[0].disconnected).toBe(true);
        expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(false);
        expect(toast.error).not.toHaveBeenCalled();
    });

    it('shows no late message once the leave is confirmed', async () => {
        await startChatRun();

        await act(async () => runGuard.confirmLeave());

        const {messages} = useWorkflowTestChatStore.getState();

        await act(async () => {
            server.send('stream', 'Late text');
            server.send('result', {job: {outputs: {message: 'Late result'}, status: 'COMPLETED'}});
        });

        expect(useWorkflowTestChatStore.getState().messages).toEqual(messages);
        expect(useWorkflowEditorStore.getState().workflowTestExecution).toBeUndefined();
        expect(server.stoppedUrls).toHaveLength(1);
    });

    it('sends one stop request when the workflow id changes', async () => {
        const page = await startChatRun();

        await act(async () => useWorkflowDataStore.setState({workflow: {id: 'workflow-2', nodeNames: []}}));

        await waitFor(() => expect(server.stoppedUrls).toHaveLength(1));

        page.unmount();

        expect(server.stoppedUrls).toHaveLength(1);
        expect(getPersistedRunKeys()).toEqual([]);
    });

    it('reports a failed stop request once', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => undefined);
        server.failStops(new TypeError('Failed to fetch'));

        await startChatRun();

        vi.useFakeTimers();

        await act(async () => useWorkflowDataStore.setState({workflow: {id: 'workflow-2', nodeNames: []}}));

        expect(toast.error).not.toHaveBeenCalled();

        await act(async () => vi.advanceTimersByTimeAsync(60000));

        expect(server.stoppedUrls).toHaveLength(4);
        expect(toast.error).toHaveBeenCalledOnce();
    });

    it('stops a lost run that the header attached to before the chat starts the next one', async () => {
        localStorage.setItem(PERSISTED_JOB_ID_KEY, '42');

        const page = renderPage();

        await waitFor(() => expect(server.streamRequests).toHaveLength(1));
        await act(async () => server.breakStream());
        await waitFor(() => expect(useWorkflowEditorStore.getState().workflowIsRunning).toBe(false));

        await startChatRun(page);

        expect(server.stoppedUrls).toEqual([`${BASE_PATH}/workflow-tests/42/stop`]);
    });
});
