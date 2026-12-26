import {BASE_PATH} from '@/shared/middleware/platform/workflow/test/runtime';
import {act, renderHook, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useProjectHeader} from '../useProjectHeader';

// ---- Test doubles and module mocks ----

// Create spies in a hoisted block so they are available to vi.mock factories (which are hoisted too)
const hoisted = vi.hoisted(() => {
    return {
        analyticsSpies: {
            captureProjectPublished: vi.fn(),
            captureProjectWorkflowTested: vi.fn(),
        },
        chatSpies: {
            chatTriggerName: undefined as string | undefined,
            endChatTestSession: vi.fn(),
            startChatTestSession: vi.fn(),
            workflowTestChatPanelOpen: false,
        },
        editorSpies: {
            removeWorkflowTestNodeState: vi.fn(),
            resetWorkflowTestNodeStates: vi.fn(),
            setShowBottomPanelOpen: vi.fn(),
            setWorkflowIsRunning: vi.fn(),
            setWorkflowTestExecution: vi.fn(),
            showBottomPanel: false,
            workflowIsRunning: false,
            workflowTestExecution: undefined as unknown,
            workflowTestNodeStates: {},
        },
        navigate: vi.fn(),
        nodePanelSpies: {
            setCurrentNode: vi.fn(),
            setWorkflowNodeDetailsPanelOpen: vi.fn(),
        },
        publishMutate: vi.fn(),
    } as const;
});

// Mutable query results so individual tests can control project/workflow data
const queryMocks = vi.hoisted(() => ({
    apps: [] as {id: string; projectId: string}[],
    lastPublishedProjectWorkflowsQuery: {data: undefined} as {data?: {workflowUuid?: string}[]},
    projectQuery: {data: {id: 42}} as {
        data?: {id: number; lastProjectVersion?: number; lastPublishedDate?: Date; unpublishedChanges?: boolean};
    },
    projectVersionWorkflowsQueryArguments: [] as unknown[],
    projectWorkflowsQuery: {data: []} as {data?: {version?: number; workflowUuid?: string}[]},
    workspaceProjectsQuery: {data: undefined} as {data?: {id: number; projectWorkflowIds?: number[]}[]},
}));

// Mocks for Zustand stores used inside the hook
vi.mock('@/pages/platform/workflow-editor/stores/useWorkflowDataStore', () => {
    const state = {setProjectName: vi.fn(), workflow: {id: 'wf-1'}};
    return {default: (selector?: (s: typeof state) => unknown) => (selector ? selector(state) : state)};
});

vi.mock('@/shared/stores/useEnvironmentStore', () => {
    const state = {currentEnvironmentId: 1};
    return {useEnvironmentStore: (selector: (s: typeof state) => unknown) => selector(state)};
});

vi.mock('@/pages/platform/workflow-editor/stores/useWorkflowEditorStore', () => {
    const useWorkflowEditorStore = (selector: (s: typeof hoisted.editorSpies) => unknown) =>
        selector(hoisted.editorSpies);

    useWorkflowEditorStore.getState = () => hoisted.editorSpies;

    return {
        __esModule: true,
        __spies: hoisted.editorSpies,
        default: useWorkflowEditorStore,
    };
});

vi.mock('@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore', () => {
    return {
        __esModule: true,
        __spies: hoisted.nodePanelSpies,
        default: (selector: (s: typeof hoisted.nodePanelSpies) => unknown) => selector(hoisted.nodePanelSpies),
    };
});

vi.mock('@/pages/platform/workflow-editor/stores/useWorkflowTestChatStore', () => {
    return {
        __esModule: true,
        __spies: hoisted.chatSpies,
        default: Object.assign((selector: (s: typeof hoisted.chatSpies) => unknown) => selector(hoisted.chatSpies), {
            getState: () => hoisted.chatSpies,
        }),
    };
});

vi.mock('@/pages/platform/workflow-editor/utils/startChatTestSession', () => ({
    default: () => hoisted.chatSpies.startChatTestSession('trigger_1'),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => {
    const state = {currentWorkspaceId: 'ws-1'};
    return {useWorkspaceStore: (selector: (s: typeof state) => unknown) => selector(state)};
});

// Analytics hook
vi.mock('@/shared/hooks/useAnalytics', () => ({useAnalytics: () => hoisted.analyticsSpies}));

// Toast (unused in these tests but required)
vi.mock('sonner', () => ({toast: vi.fn()}));

vi.mock('@/pages/automation/apps/hooks/useWorkspaceApps', () => ({
    default: () => ({apps: queryMocks.apps, appsEnabled: true}),
}));

// React Router hooks used inside the hook
vi.mock('react-router-dom', () => ({
    useLoaderData: () => ({}),
    useNavigate: () => hoisted.navigate,
    useSearchParams: () => [new URLSearchParams(''), vi.fn()],
}));

// Queries and mutations used by the hook
vi.mock('@/shared/queries/automation/projects.queries', () => ({
    ProjectKeys: {filteredProjects: (_: unknown) => ['filtered', _], project: (_: number) => ['project', _]},
    useGetProjectQuery: () => queryMocks.projectQuery,
    useGetWorkspaceProjectsQuery: () => queryMocks.workspaceProjectsQuery,
}));
vi.mock('@/shared/queries/automation/projectWorkflows.queries', () => ({
    useGetProjectVersionWorkflowsQuery: (...queryArguments: unknown[]) => {
        queryMocks.projectVersionWorkflowsQueryArguments = queryArguments;

        return queryMocks.lastPublishedProjectWorkflowsQuery;
    },
    useGetProjectWorkflowsQuery: () => queryMocks.projectWorkflowsQuery,
}));
vi.mock('@/shared/mutations/automation/projects.mutations', () => ({
    usePublishProjectMutation: () => ({isPending: false, mutate: hoisted.publishMutate}),
}));

// react-query client (prevent the need for a Provider in tests)
vi.mock('@tanstack/react-query', () => ({
    useQueryClient: () => ({invalidateQueries: vi.fn()}),
}));

// ProjectVersionKeys used in publish success path
vi.mock('@/shared/queries/automation/projectVersions.queries', () => ({
    ProjectVersionKeys: {projectProjectVersions: (_: number) => ['projectVersions', _]},
}));

// Stream request builder for Run
const streamRequest = {
    init: {headers: {'Content-Type': 'application/json'}, method: 'POST'} as RequestInit,
    url: '/sse/start',
};
vi.mock('@/shared/util/testWorkflow-utils', () => ({
    getTestWorkflowAttachRequest: vi.fn((params: {jobId: string}) => ({
        init: {
            credentials: 'include',
            headers: {Accept: 'text/event-stream'},
            method: 'GET',
        },
        url: `${BASE_PATH}/workflow-tests/${params.jobId}/attach`,
    })),
    getTestWorkflowStreamPostRequest: vi.fn(() => streamRequest),
}));

// WorkflowTestExecution model helper used in result handler – return input as-is for tests
vi.mock('@/shared/middleware/platform/workflow/test/models/WorkflowTestExecution', () => ({
    WorkflowTestExecutionFromJSON: (x: unknown) => x,
}));

// ---- Mock useSSE to capture requests and provide controllable handlers ----
import type {SSERequestType, UseSSEOptionsType, UseSSEResultType} from '@/shared/hooks/useSSE';

const latest = {
    close: vi.fn(),
    handlers: undefined as UseSSEOptionsType['eventHandlers'],
    req: null as SSERequestType,
};

vi.mock('@/shared/hooks/useSSE', async () => {
    const actual: Record<string, unknown> = await vi.importActual('@/shared/hooks/useSSE');
    return {
        __esModule: true,
        ...actual,
        useSSE: (req: SSERequestType, options: UseSSEOptionsType = {}): UseSSEResultType => {
            latest.req = req;
            latest.handlers = options.eventHandlers;
            return {close: latest.close, connectionState: 'CONNECTED', data: null, error: null, errorStatus: null};
        },
    };
});

// ---- Helpers ----
import type {PanelImperativeHandle} from 'react-resizable-panels';

type PanelRefType = {
    current: PanelImperativeHandle;
};

function makePanelRef(getSizeReturn = 0): PanelRefType {
    const handle: PanelImperativeHandle = {
        collapse: vi.fn(),
        expand: vi.fn(),
        getSize: vi.fn().mockReturnValue({asPercentage: getSizeReturn, inPixels: 0}),
        isCollapsed: vi.fn().mockReturnValue(false),
        resize: vi.fn(),
    };
    return {current: handle};
}

describe('useProjectHeader', () => {
    const originalFetch = global.fetch;

    function resetIfMock(obj: Record<string, unknown>) {
        Object.values(obj).forEach((v) => {
            const maybeMock = v as {mockReset?: () => void; mockClear?: () => void} | undefined;
            maybeMock?.mockReset?.();
            maybeMock?.mockClear?.();
        });
    }

    beforeEach(() => {
        // Clean localStorage before every test
        localStorage.clear();
        // Reset spies
        resetIfMock(hoisted.editorSpies as unknown as Record<string, unknown>);
        resetIfMock(hoisted.nodePanelSpies as unknown as Record<string, unknown>);
        resetIfMock(hoisted.chatSpies as unknown as Record<string, unknown>);
        hoisted.navigate.mockReset();
        queryMocks.apps = [];
        queryMocks.workspaceProjectsQuery = {data: undefined};

        const chatState = hoisted.chatSpies as {chatTriggerName?: string; workflowTestChatPanelOpen: boolean};

        chatState.chatTriggerName = undefined;
        chatState.workflowTestChatPanelOpen = false;

        const editorState = hoisted.editorSpies as {workflowIsRunning: boolean};

        editorState.workflowIsRunning = false;

        hoisted.chatSpies.endChatTestSession.mockImplementation(() => {
            chatState.chatTriggerName = undefined;
            chatState.workflowTestChatPanelOpen = false;
        });
        hoisted.chatSpies.startChatTestSession.mockImplementation((chatTriggerName: string) => {
            chatState.chatTriggerName = chatTriggerName;
            chatState.workflowTestChatPanelOpen = true;
        });
        resetIfMock(hoisted.analyticsSpies as unknown as Record<string, unknown>);
        latest.req = null;
        latest.handlers = undefined;
        latest.close.mockReset();
        document.cookie = '';

        queryMocks.lastPublishedProjectWorkflowsQuery = {data: undefined};
        queryMocks.projectQuery = {data: {id: 42}};
        queryMocks.projectVersionWorkflowsQueryArguments = [];
        queryMocks.projectWorkflowsQuery = {data: []};
    });

    afterEach(() => {
        global.fetch = originalFetch;
    });

    it('reattaches on mount using saved jobId and processes start/result', async () => {
        const jobId = '123';
        const storageKey = `bytechef.workflow-test-run.wf-1:1`;
        localStorage.setItem(storageKey, jobId);

        const panelRef = makePanelRef(0);

        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: panelRef, chatTrigger: false, projectId: 42})
        );

        // useSSE should be called with attach request for the saved jobId
        await waitFor(() => {
            const req = latest.req as NonNullable<SSERequestType>;
            expect(req && req.url).toBe(`${BASE_PATH}/workflow-tests/${jobId}/attach`);
            const init = req.init as RequestInit;
            expect(init.method).toBe('GET');
            expect((init.headers as Record<string, string>)['Accept']).toBe('text/event-stream');
            expect(init.credentials).toBe('include');
        });

        // Simulate start -> persist jobId
        act(() => latest.handlers?.start?.({jobId}));
        expect(localStorage.getItem(storageKey)).toBe(jobId);

        // Simulate result -> stop running, set execution, clear jobId and resize panel if closed
        act(() => latest.handlers?.result?.({ok: true}));
        await waitFor(() => expect(hoisted.editorSpies.setWorkflowIsRunning).toHaveBeenCalledWith(false));
        expect(hoisted.editorSpies.setWorkflowTestExecution).toHaveBeenCalled();
        expect(panelRef.current.resize).toHaveBeenCalledWith(350);
        expect(localStorage.getItem(storageKey)).toBeNull();

        // Expose returned API just to avoid unused warning
        expect(typeof result.current.handleRunClick).toBe('function');
    });

    it('handleStopClick posts to stop endpoint with XSRF and clears jobId', async () => {
        const jobId = '555';
        const storageKey = `bytechef.workflow-test-run.wf-1:1`;

        // Render hook and simulate a running stream with a jobId via start
        const panelRef = makePanelRef(0);
        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: panelRef, chatTrigger: false, projectId: 42})
        );
        act(() => latest.handlers?.start?.({jobId}));
        localStorage.setItem(storageKey, jobId);

        // Mock fetch and cookie
        document.cookie = 'XSRF-TOKEN=token123';
        const fetchSpy = vi.fn<typeof fetch>().mockResolvedValue(new Response(null, {status: 200}));
        (globalThis as unknown as {fetch: typeof fetch}).fetch = fetchSpy;

        // Call stop
        const stopCloseBefore = latest.close.mock.calls.length;
        act(() => {
            result.current.handleStopClick();
        });

        // Should call close and POST to stop endpoint
        expect(latest.close.mock.calls.length).toBeGreaterThanOrEqual(stopCloseBefore + 1);

        await waitFor(() => {
            expect(fetchSpy).toHaveBeenCalled();
            const call = fetchSpy.mock.calls[0] as [string, RequestInit];
            const [url, init] = call;
            expect(url).toBe(`${BASE_PATH}/workflow-tests/${jobId}/stop`);
            expect(init.method).toBe('POST');
        });

        // JobId cleared from storage
        await waitFor(() => expect(localStorage.getItem(storageKey)).toBeNull());
    });

    it('handleRunClick opens panel, tracks analytics and starts stream via builder', async () => {
        const panelRef = makePanelRef(0);
        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: panelRef, chatTrigger: false, projectId: 42})
        );

        act(() => {
            result.current.handleRunClick();
        });

        // Panel opened and resized
        expect(hoisted.editorSpies.setShowBottomPanelOpen).toHaveBeenCalledWith(true);
        expect(panelRef.current.resize).toHaveBeenCalledWith(350);
        // Execution cleared and analytics tracked
        expect(hoisted.editorSpies.setWorkflowTestExecution).toHaveBeenCalledWith(undefined);
        expect(hoisted.analyticsSpies.captureProjectWorkflowTested).toHaveBeenCalled();

        // useSSE should be called with the request produced by the builder
        await waitFor(() => {
            const req = latest.req as NonNullable<SSERequestType>;
            expect(req && req.url).toBe(streamRequest.url);
        });
    });

    it('does not stop workflow execution when node details panel is open (fix for issue #3851)', async () => {
        const panelRef = makePanelRef(0);
        const {rerender, result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: panelRef, chatTrigger: false, projectId: 42})
        );

        // Start workflow execution
        act(() => {
            result.current.handleRunClick();
        });

        // Verify workflow started
        expect(hoisted.editorSpies.setWorkflowIsRunning).toHaveBeenCalledWith(true);
        expect(hoisted.analyticsSpies.captureProjectWorkflowTested).toHaveBeenCalled();

        // Clear the mock to check if handleStopClick is called
        hoisted.editorSpies.setWorkflowIsRunning.mockClear();

        // Re-render - even if node details panel were open, workflow should NOT stop
        // This tests the fix for issue #3851 where opening the node details panel
        // would automatically stop the workflow execution
        rerender();

        // Wait a bit to ensure the effect doesn't trigger
        await new Promise((resolve) => setTimeout(resolve, 100));

        // Workflow should still be running - setWorkflowIsRunning(false) should NOT have been called
        expect(hoisted.editorSpies.setWorkflowIsRunning).not.toHaveBeenCalledWith(false);
        expect(latest.close).not.toHaveBeenCalled();
    });

    it('stops workflow execution in chat mode when chat panel is closed', async () => {
        const panelRef = makePanelRef(0);
        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: panelRef, chatTrigger: true, projectId: 42})
        );

        // Start workflow execution via chat
        act(() => {
            result.current.handleRunClick();
        });

        // Verify chat panel was opened
        expect(hoisted.chatSpies.startChatTestSession).toHaveBeenCalledWith('trigger_1');

        // Clear mocks
        hoisted.editorSpies.setWorkflowIsRunning.mockClear();
        latest.close.mockClear();

        // Manually call handleStopClick to simulate what happens when chat panel closes
        // In a real scenario, the effect would trigger when workflowTestChatPanelOpen becomes false
        act(() => {
            result.current.handleStopClick();
        });

        // Verify workflow stopped
        expect(hoisted.editorSpies.setWorkflowIsRunning).toHaveBeenCalledWith(false);
        expect(latest.close).toHaveBeenCalled();
    });

    it('closes the chat panel when a chat test session is stopped', () => {
        const panelRef = makePanelRef(0);
        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: panelRef, chatTrigger: true, projectId: 42})
        );

        act(() => {
            result.current.handleRunClick();
        });

        expect(hoisted.chatSpies.startChatTestSession).toHaveBeenCalled();

        act(() => {
            result.current.handleStopClick();
        });

        expect(hoisted.chatSpies.endChatTestSession).toHaveBeenCalled();
        expect(panelRef.current.resize).toHaveBeenCalledWith(0);
    });

    it('does not stop a test run when chat mode turns on while it runs', () => {
        const panelRef = makePanelRef(0);
        const editorState = hoisted.editorSpies as unknown as {workflowIsRunning?: boolean};

        const {rerender, result} = renderHook(
            (props: {chatTrigger: boolean}) =>
                useProjectHeader({bottomResizablePanelRef: panelRef, chatTrigger: props.chatTrigger, projectId: 42}),
            {initialProps: {chatTrigger: false}}
        );

        act(() => {
            result.current.handleRunClick();
        });

        editorState.workflowIsRunning = true;
        hoisted.editorSpies.setWorkflowIsRunning.mockClear();
        latest.close.mockClear();

        try {
            rerender({chatTrigger: true});

            expect(latest.close).not.toHaveBeenCalled();
            expect(hoisted.editorSpies.setWorkflowIsRunning).not.toHaveBeenCalledWith(false);
            expect(hoisted.chatSpies.endChatTestSession).not.toHaveBeenCalled();
        } finally {
            delete editorState.workflowIsRunning;
        }
    });

    it('stops the chat test session when the chat panel closes', () => {
        const panelRef = makePanelRef(0);
        const chatState = hoisted.chatSpies as unknown as {workflowTestChatPanelOpen: boolean};
        const editorState = hoisted.editorSpies as unknown as {workflowIsRunning?: boolean};

        const {rerender, result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: panelRef, chatTrigger: true, projectId: 42})
        );

        try {
            act(() => {
                result.current.handleRunClick();
            });

            chatState.workflowTestChatPanelOpen = true;
            editorState.workflowIsRunning = true;

            rerender();

            hoisted.editorSpies.setWorkflowIsRunning.mockClear();
            latest.close.mockClear();

            chatState.workflowTestChatPanelOpen = false;

            rerender();

            expect(hoisted.editorSpies.setWorkflowIsRunning).toHaveBeenCalledWith(false);
            expect(latest.close).toHaveBeenCalled();
        } finally {
            chatState.workflowTestChatPanelOpen = false;
            delete editorState.workflowIsRunning;
        }
    });

    it('publishes with the app keys the publisher acknowledged and hands a refusal to the caller', () => {
        const onError = vi.fn();
        const onSuccess = vi.fn();

        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: makePanelRef(0), chatTrigger: false, projectId: 42})
        );

        result.current.handlePublishProjectSubmit({
            acknowledgedContentKeys: ['app:u5:outdated'],
            acknowledgedUnreadKeys: ['app:u5:unread:1'],
            description: 'Release',
            onError,
            onSuccess,
        });

        expect(hoisted.publishMutate).toHaveBeenLastCalledWith(
            {
                id: 42,
                publishProjectRequest: {
                    acknowledgedContentKeys: ['app:u5:outdated'],
                    acknowledgedUnreadKeys: ['app:u5:unread:1'],
                    description: 'Release',
                },
            },
            {onError, onSuccess}
        );
    });

    it('publishes without app keys when no app needed one', () => {
        const onSuccess = vi.fn();

        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: makePanelRef(0), chatTrigger: false, projectId: 42})
        );

        result.current.handlePublishProjectSubmit({description: 'Release', onSuccess});

        expect(hoisted.publishMutate).toHaveBeenLastCalledWith(
            {id: 42, publishProjectRequest: {description: 'Release'}},
            expect.objectContaining({onSuccess})
        );
    });

    it('reports unpublished changes when the project has never been published', () => {
        queryMocks.projectQuery = {data: {id: 42}};
        queryMocks.projectWorkflowsQuery = {data: [{version: 1}]};

        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: makePanelRef(0), chatTrigger: false, projectId: 42})
        );

        expect(result.current.hasUnpublishedChanges).toBe(true);
    });

    it('reports no unpublished changes when every workflow is still at the version set by publishing', () => {
        queryMocks.projectQuery = {data: {id: 42, lastPublishedDate: new Date()}};
        queryMocks.projectWorkflowsQuery = {data: [{version: 1}, {version: 1}]};

        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: makePanelRef(0), chatTrigger: false, projectId: 42})
        );

        expect(result.current.hasUnpublishedChanges).toBe(false);
    });

    it('follows the server when it reports that the draft matches the last published version', () => {
        queryMocks.projectQuery = {data: {id: 42, lastPublishedDate: new Date(), unpublishedChanges: false}};
        queryMocks.projectWorkflowsQuery = {data: [{version: 1}, {version: 2}]};

        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: makePanelRef(0), chatTrigger: false, projectId: 42})
        );

        expect(result.current.hasUnpublishedChanges).toBe(false);
    });

    it('reports unpublished changes when any workflow was edited after publishing', () => {
        queryMocks.projectQuery = {data: {id: 42, lastPublishedDate: new Date()}};
        queryMocks.projectWorkflowsQuery = {data: [{version: 1}, {version: 2}]};

        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: makePanelRef(0), chatTrigger: false, projectId: 42})
        );

        expect(result.current.hasUnpublishedChanges).toBe(true);
    });

    it('requests the workflows of the version before the draft once the project has been published', () => {
        queryMocks.projectQuery = {data: {id: 42, lastProjectVersion: 4, lastPublishedDate: new Date()}};

        renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: makePanelRef(0), chatTrigger: false, projectId: 42})
        );

        expect(queryMocks.projectVersionWorkflowsQueryArguments).toEqual([42, 3, false, true]);
    });

    it('reports no unpublished changes when the draft has the same workflows as the last published version', () => {
        queryMocks.lastPublishedProjectWorkflowsQuery = {data: [{workflowUuid: 'a'}, {workflowUuid: 'b'}]};
        queryMocks.projectQuery = {data: {id: 42, lastProjectVersion: 4, lastPublishedDate: new Date()}};
        queryMocks.projectWorkflowsQuery = {
            data: [
                {version: 1, workflowUuid: 'b'},
                {version: 1, workflowUuid: 'a'},
            ],
        };

        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: makePanelRef(0), chatTrigger: false, projectId: 42})
        );

        expect(result.current.hasUnpublishedChanges).toBe(false);
    });

    it('reports unpublished changes when a workflow was deleted after publishing', () => {
        queryMocks.lastPublishedProjectWorkflowsQuery = {data: [{workflowUuid: 'a'}, {workflowUuid: 'b'}]};
        queryMocks.projectQuery = {data: {id: 42, lastProjectVersion: 4, lastPublishedDate: new Date()}};
        queryMocks.projectWorkflowsQuery = {data: [{version: 1, workflowUuid: 'a'}]};

        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: makePanelRef(0), chatTrigger: false, projectId: 42})
        );

        expect(result.current.hasUnpublishedChanges).toBe(true);
    });

    it('reports unpublished changes when a workflow was added after publishing', () => {
        queryMocks.lastPublishedProjectWorkflowsQuery = {data: [{workflowUuid: 'a'}]};
        queryMocks.projectQuery = {data: {id: 42, lastProjectVersion: 4, lastPublishedDate: new Date()}};
        queryMocks.projectWorkflowsQuery = {
            data: [
                {version: 1, workflowUuid: 'a'},
                {version: 1, workflowUuid: 'c'},
            ],
        };

        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: makePanelRef(0), chatTrigger: false, projectId: 42})
        );

        expect(result.current.hasUnpublishedChanges).toBe(true);
    });

    it('reports unpublished changes when a workflow was replaced by another one after publishing', () => {
        queryMocks.lastPublishedProjectWorkflowsQuery = {data: [{workflowUuid: 'a'}, {workflowUuid: 'b'}]};
        queryMocks.projectQuery = {data: {id: 42, lastProjectVersion: 4, lastPublishedDate: new Date()}};
        queryMocks.projectWorkflowsQuery = {
            data: [
                {version: 1, workflowUuid: 'a'},
                {version: 1, workflowUuid: 'c'},
            ],
        };

        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: makePanelRef(0), chatTrigger: false, projectId: 42})
        );

        expect(result.current.hasUnpublishedChanges).toBe(true);
    });

    it('clears the test output and the node colors of the last run when switching to another workflow', () => {
        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: makePanelRef(0), chatTrigger: false, projectId: 42})
        );

        act(() => {
            result.current.handleProjectWorkflowValueChange(7);
        });

        expect(hoisted.editorSpies.setWorkflowTestExecution).toHaveBeenCalledWith(undefined);
        expect(hoisted.editorSpies.resetWorkflowTestNodeStates).toHaveBeenCalledWith(undefined);
    });

    it('keeps the test output and the node colors of a running test run when switching to another workflow', () => {
        (hoisted.editorSpies as {workflowIsRunning: boolean}).workflowIsRunning = true;

        const panelRef = makePanelRef(350);

        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: panelRef, chatTrigger: false, projectId: 42})
        );

        act(() => {
            result.current.handleProjectWorkflowValueChange(7);
        });

        expect(hoisted.editorSpies.setWorkflowTestExecution).not.toHaveBeenCalled();
        expect(hoisted.editorSpies.resetWorkflowTestNodeStates).not.toHaveBeenCalled();
        expect(hoisted.nodePanelSpies.setCurrentNode).not.toHaveBeenCalled();
        expect(hoisted.editorSpies.setShowBottomPanelOpen).not.toHaveBeenCalledWith(false);
        expect(panelRef.current?.resize).not.toHaveBeenCalledWith(0);
    });

    it('opens the first workflow of the selected project', () => {
        queryMocks.workspaceProjectsQuery = {
            data: [
                {id: 42, projectWorkflowIds: [7]},
                {id: 43, projectWorkflowIds: [31, 32]},
            ],
        };

        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: makePanelRef(0), chatTrigger: false, projectId: 42})
        );

        act(() => {
            result.current.handleProjectValueChange(43);
        });

        expect(hoisted.navigate).toHaveBeenCalledWith('/automation/projects/43/project-workflows/31?');
    });

    it('stays on the current workflow when the current project or a project without workflows is selected', () => {
        queryMocks.workspaceProjectsQuery = {
            data: [
                {id: 42, projectWorkflowIds: [7]},
                {id: 44, projectWorkflowIds: []},
            ],
        };

        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: makePanelRef(0), chatTrigger: false, projectId: 42})
        );

        act(() => {
            result.current.handleProjectValueChange(42);
            result.current.handleProjectValueChange(44);
        });

        expect(hoisted.navigate).not.toHaveBeenCalled();
    });

    it('opens the first app of a selected project that has only apps', () => {
        queryMocks.apps = [
            {id: '5', projectId: '44'},
            {id: '6', projectId: '44'},
        ];
        queryMocks.workspaceProjectsQuery = {
            data: [
                {id: 42, projectWorkflowIds: [7]},
                {id: 44, projectWorkflowIds: []},
            ],
        };

        const {result} = renderHook(() =>
            useProjectHeader({bottomResizablePanelRef: makePanelRef(0), chatTrigger: false, projectId: 42})
        );

        act(() => {
            result.current.handleProjectValueChange(44);
        });

        expect(hoisted.navigate).toHaveBeenCalledWith('/automation/projects/44/apps/5');
    });
});
