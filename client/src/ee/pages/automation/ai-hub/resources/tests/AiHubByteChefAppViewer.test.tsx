import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {aiChatToolCallStore} from '@/shared/components/ai-chat/stores/useAiChatToolCallStore';
import {GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {act, cleanup, render, screen, stubMutation, userEvent} from '@/shared/util/test-utils';
import {QueryClient} from '@tanstack/react-query';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {aiHubChatsStore} from '../../chats/stores/useAiHubChatsStore';
import {aiHubRunStateStore} from '../../runtime-providers/stores/useAiHubRunStateStore';
import {aiHubAppSelectionStore} from '../../stores/useAiHubAppSelectionStore';
import {aiHubStore} from '../../stores/useAiHubStore';
import AiHubByteChefAppViewer from '../AiHubByteChefAppViewer';

const ACCEPTED_SHA256 = 'a'.repeat(64);

const table = {
    columns: [
        {name: 'title', type: 'STRING'},
        {name: 'amount', type: 'NUMBER'},
    ],
    key: 'orders',
    links: [],
    operations: ['READ', 'CREATE'],
    ownerColumn: null,
    serverSetColumns: [],
    tableName: 'orders',
    writableColumns: ['title', 'amount'],
};

const plan = {
    description: 'Orders of the shop',
    name: 'Orders',
    screens: ['List'],
    tables: [
        {
            columns: ['title', 'amount'],
            dataTableId: 40,
            key: 'orders',
            links: {},
            newColumns: [],
            newTableName: null,
            operations: ['READ', 'CREATE'],
            ownerColumn: null,
            serverSetValues: {status: {type: 'CONSTANT', value: 'new'}},
            writableColumns: ['title', 'amount'],
        },
    ],
    workflows: [{key: 'notify', projectDeploymentId: 9, purpose: 'Tells the team', workflowUuid: 'workflow-1'}],
};

const workflow = {
    inputSchema: '{"type":"object"}' as string | null,
    key: 'notify',
    name: 'Notify' as string | null,
    outputSchema: null,
};

const builderState = {
    acceptedSourceSha256: ACCEPTED_SHA256 as string | null,
    appId: '5',
    draftAccepted: true,
    missingNeeds: [] as string[],
    name: 'Orders',
    needsAccepted: true,
    pendingWorkflowKeys: [],
    plan: plan as object,
    planSha256: 'p',
    previewInstanceId: '31',
    projectId: '3',
    sourceUndoable: true,
    sourceUnread: false,
    tables: [table],
    workflows: [workflow],
    workflowsDeployed: true,
};

const hoisted = vi.hoisted(() => ({
    useByteChefAppBuilderStateQuery: vi.fn(),
    useByteChefAppSourceDiffQuery: vi.fn(),
    useByteChefAppsQuery: vi.fn(),
    useMyWorkspaceScopesQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useByteChefAppBuilderStateQuery: hoisted.useByteChefAppBuilderStateQuery,
    useByteChefAppSourceDiffQuery: hoisted.useByteChefAppSourceDiffQuery,
    useByteChefAppsQuery: hoisted.useByteChefAppsQuery,
    useMyWorkspaceScopesQuery: hoisted.useMyWorkspaceScopesQuery,
    useUndoByteChefAppSourceMutation: vi.fn(),
}));

vi.mock('@/pages/automation/apps/components/AppDraftPanel', () => ({
    default: ({app, previewAppInstanceId}: {app: Record<string, string>; previewAppInstanceId?: string}) => (
        <div>{`draft of ${app.kind} ${app.id} in ${app.projectId}, ${app.workspaceId}, ${previewAppInstanceId}`}</div>
    ),
}));

vi.mock('@/pages/automation/apps/components/AppNeedsEditor', () => ({
    default: ({app}: {app: Record<string, string>}) => (
        <div>{`needs of ${app.kind} ${app.id} in ${app.projectId}, ${app.workspaceId}`}</div>
    ),
}));

const {useUndoByteChefAppSourceMutation} = await import('@/shared/middleware/graphql');

const undoMutation = stubMutation(vi.mocked(useUndoByteChefAppSourceMutation));

const setState = (state: Partial<typeof builderState>) =>
    hoisted.useByteChefAppBuilderStateQuery.mockReturnValue({
        data: {byteChefAppBuilderState: {...structuredClone(builderState), ...state}},
        error: null,
        failureReason: null,
        isLoading: false,
    });

const setSourceDiff = (sourceDiff: object | null) =>
    hoisted.useByteChefAppSourceDiffQuery.mockReturnValue({
        data: {byteChefAppSourceDiff: sourceDiff},
        error: null,
        isLoading: false,
    });

const setScopes = (myWorkspaceScopes: string[]) =>
    hoisted.useMyWorkspaceScopesQuery.mockReturnValue({data: {myWorkspaceScopes}, error: null, isLoading: false});

const renderViewer = () => {
    const newViewer = () => (
        <TooltipProvider>
            <MemoryRouter>
                <AiHubByteChefAppViewer onClose={vi.fn()} resourceId="5" />
            </MemoryRouter>
        </TooltipProvider>
    );

    const {rerender} = render(newViewer());

    return () => rerender(newViewer());
};

const fetchMock = vi.fn();

const getFrame = () => screen.getByTitle<HTMLIFrameElement>('Preview of Orders');

const BUTTON_PART = {column: 'title', line: 12, names: ['Button'], parents: ['Card']};

const getSelection = () => aiHubAppSelectionStore.getState().selections['5'];

const sendMessage = (data: unknown, init: MessageEventInit = {}) =>
    act(() => {
        window.dispatchEvent(
            new MessageEvent('message', {
                data,
                origin: window.location.origin,
                source: getFrame().contentWindow,
                ...init,
            })
        );
    });

const selectPart = (selection: unknown = BUTTON_PART) =>
    sendMessage({instanceId: '31', kind: 'appSelection', selection});

const BUTTONS_STATE = {isRunning: true, isSelectable: true, isSelecting: false, isStartable: false};

const showButtons = (state: Partial<typeof BUTTONS_STATE> = {}) =>
    sendMessage({instanceId: '31', kind: 'appViewerButtons', state: {...BUTTONS_STATE, ...state}});

const setRunning = (running: boolean, chatId = 'chat-1') =>
    act(() => aiHubRunStateStore.getState().setChatRunning(chatId, running));

const expectSelectionDeleted = () => {
    expect(getSelection()).toBeUndefined();
    expect(fetchMock).toHaveBeenCalledExactlyOnceWith(
        expect.stringContaining('/31/preview-selection'),
        expect.objectContaining({method: 'DELETE'})
    );
};

const expectNoFrame = () => expect(document.querySelector('iframe')).toBeNull();

const expectNoAppRequest = () => {
    for (const [, options] of [
        ...hoisted.useByteChefAppBuilderStateQuery.mock.calls,
        ...hoisted.useByteChefAppSourceDiffQuery.mock.calls,
        ...hoisted.useByteChefAppsQuery.mock.calls,
    ]) {
        expect(options).toMatchObject({enabled: false});
    }
};

describe('AiHubByteChefAppViewer', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        aiChatToolCallStore.getState().reset();
        aiHubAppSelectionStore.getState().reset();
        aiHubChatsStore.getState().reset();
        aiHubRunStateStore.getState().reset();
        aiHubStore.setState({chatId: 'chat-1', messages: []});

        fetchMock.mockResolvedValue(new Response(null, {status: 204}));
        vi.stubGlobal('fetch', fetchMock);
        vi.stubGlobal('location', {...window.location, origin: 'http://localhost:3000'});
        environmentStore.setState({currentEnvironmentId: 0});
        useWorkspaceStore.setState({currentWorkspaceId: 7});

        setState({});
        setSourceDiff(null);
        setScopes(['APP_MANAGE', 'ASSET_FILE_EDIT']);

        hoisted.useByteChefAppsQuery.mockReturnValue({data: undefined, isFetching: false, isLoading: false});
    });

    it('shows the app in the viewer page with what the preview runs on', () => {
        renderViewer();

        expect(getFrame()).toHaveAttribute('src', '/app-viewer.html?instance=31&mode=preview');
        expect(screen.getByRole('heading', {name: 'Orders'})).toBeInTheDocument();
        expect(screen.getByText('Preview · Development')).toBeInTheDocument();
        expect(screen.getByText('Uses real Development data')).toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'Open in full view'})).toHaveAttribute(
            'href',
            '/automation/projects/3/apps/5'
        );
    });

    it('keeps the frame when a refetch brings the same source and needs', () => {
        const rerender = renderViewer();

        const frame = getFrame();

        setState({
            missingNeeds: ['Workflow notify'],
            plan: {
                ...plan,
                description: 'All orders',
                name: 'Shop orders',
                screens: ['List', 'Details'],
                tables: [
                    {
                        ...plan.tables[0],
                        columns: ['amount', 'title'],
                        operations: ['CREATE', 'READ'],
                        writableColumns: ['amount', 'title'],
                    },
                ],
                workflows: [{...plan.workflows[0], purpose: 'Tells everybody'}],
            },
            planSha256: 'q',
            sourceUnread: true,
            tables: [
                {
                    ...table,
                    columns: [...table.columns].reverse(),
                    operations: ['CREATE', 'READ'],
                    tableName: 'shop_orders',
                    writableColumns: ['amount', 'title'],
                },
            ],
            workflows: [{...workflow, name: 'Notify the team'}],
        });
        rerender();

        expect(getFrame()).toBe(frame);
    });

    it.each([
        ['the accepted source', {acceptedSourceSha256: 'b'.repeat(64)}],
        ['the preview', {previewInstanceId: '32'}],
        ['the data table', {plan: {...plan, tables: [{...plan.tables[0], dataTableId: 41}]}}],
        ['a table operation', {plan: {...plan, tables: [{...plan.tables[0], operations: ['READ']}]}}],
        ['the owner column', {plan: {...plan, tables: [{...plan.tables[0], ownerColumn: 'title'}]}}],
        ['a writable column', {plan: {...plan, tables: [{...plan.tables[0], writableColumns: ['title']}]}}],
        ['a value the server sets', {plan: {...plan, tables: [{...plan.tables[0], serverSetValues: {}}]}}],
        ['the type of a column', {tables: [{...table, columns: [table.columns[0]]}]}],
        ['the workflow', {plan: {...plan, workflows: [{...plan.workflows[0], workflowUuid: 'workflow-2'}]}}],
        ['the deployment', {plan: {...plan, workflows: [{...plan.workflows[0], projectDeploymentId: 10}]}}],
        ['the input of a workflow', {workflows: [{...workflow, inputSchema: '{}'}]}],
        ['the agents', {plan: {...plan, agents: [{key: 'helper', projectDeploymentId: null, workflowUuid: 'a-1'}]}}],
        ['the workflow needs', {plan: {...plan, workflows: []}, workflows: []}],
    ])('loads the frame again when %s changes', (_, change) => {
        const rerender = renderViewer();

        const frame = getFrame();

        setState(change);
        rerender();

        expect(getFrame()).not.toBe(frame);
    });

    it('keeps the frame when a deployment is switched off and on', () => {
        const rerender = renderViewer();

        const frame = getFrame();

        setState({workflows: [{...workflow, inputSchema: null, name: null}]});
        rerender();

        expect(getFrame()).toBe(frame);

        setState({});
        rerender();

        expect(getFrame()).toBe(frame);
    });

    it('undoes the shown source and refreshes what shows it', async () => {
        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

        renderViewer();

        await userEvent.click(screen.getByRole('button', {name: 'Undo'}));

        expect(undoMutation.mutate).toHaveBeenCalledWith({appId: '5', expectedSha256: ACCEPTED_SHA256});

        act(() => undoMutation.triggerOnSuccess(undefined, {}));

        for (const queryKey of [['byteChefAppBuilderState'], ['appDraft'], ['byteChefAppSourceDiff'], ['appPreview']]) {
            expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey});
        }

        invalidateQueriesSpy.mockRestore();
    });

    it('reads the app again when the source changed before the undo', () => {
        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

        renderViewer();

        act(() =>
            undoMutation.triggerOnError(
                new GraphQLResponseError('The source changed', {entityClass: 'App', errorKey: 174}),
                {}
            )
        );

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['byteChefAppBuilderState']});

        invalidateQueriesSpy.mockRestore();
    });

    it('cannot undo when there is no earlier source', () => {
        setState({sourceUndoable: false});

        renderViewer();

        expect(screen.getByRole('button', {name: 'Undo'})).toBeDisabled();
    });

    it('cannot undo without the permission to edit files', () => {
        setScopes(['APP_MANAGE']);

        renderViewer();

        expect(screen.getByRole('button', {name: 'Undo'})).toBeDisabled();
        expect(getFrame()).toBeInTheDocument();
    });

    it('cannot undo while this chat builds the screens', () => {
        renderViewer();

        act(() => aiChatToolCallStore.getState().startToolCall('call-1', 'buildByteChefAppUi', 0, 'chat-2'));

        expect(screen.getByRole('button', {name: 'Undo'})).toBeEnabled();

        act(() => aiChatToolCallStore.getState().startToolCall('call-2', 'buildByteChefAppUi', 0, 'chat-1'));

        expect(screen.getByRole('button', {name: 'Undo'})).toBeDisabled();

        act(() => aiChatToolCallStore.getState().completeToolCall('call-2', {}, false));

        expect(screen.getByRole('button', {name: 'Undo'})).toBeEnabled();
    });

    it('shows the draft to accept instead of the preview', () => {
        setState({draftAccepted: false, sourceUndoable: false});
        setSourceDiff({accepted: false});

        renderViewer();

        expect(screen.getByText('draft of BYTECHEF 5 in 3, 7, 31')).toBeInTheDocument();
        expectNoFrame();
    });

    it('shows the draft to accept when only the needs are not accepted', () => {
        setState({needsAccepted: false, sourceUnread: true});

        renderViewer();

        expect(screen.getByText('draft of BYTECHEF 5 in 3, 7, 31')).toBeInTheDocument();
        expect(screen.queryByText(/Nobody has read the source yet/)).not.toBeInTheDocument();
        expectNoFrame();
    });

    it.each([
        ['is loading', {data: undefined, error: null, isLoading: true}],
        ['cannot be read', {data: undefined, error: new Error('no'), isLoading: false}],
        ['is empty, because the file is gone', {data: {byteChefAppSourceDiff: null}, error: null, isLoading: false}],
    ])('never starts an app with a source nobody accepted while the difference %s', (_, sourceDiffResult) => {
        setState({draftAccepted: false, sourceUndoable: false});
        hoisted.useByteChefAppSourceDiffQuery.mockReturnValue(sourceDiffResult);

        renderViewer();

        expect(screen.getByText('draft of BYTECHEF 5 in 3, 7, 31')).toBeInTheDocument();
        expectNoFrame();
    });

    it('shows a first source that nobody accepted yet', () => {
        setState({acceptedSourceSha256: null, draftAccepted: false, needsAccepted: false, sourceUndoable: false});
        setSourceDiff({accepted: false});

        renderViewer();

        expect(screen.getByText('draft of BYTECHEF 5 in 3, 7, 31')).toBeInTheDocument();
        expectNoFrame();
    });

    it.each([
        ['Loading app...', {data: undefined, error: null, isLoading: true}],
        ['Failed to load the app.', {data: undefined, error: new Error('no'), isLoading: false}],
    ])('says "%s" until it knows whether there is a first source', (message, sourceDiffResult) => {
        setState({acceptedSourceSha256: null, draftAccepted: false, needsAccepted: false, sourceUndoable: false});
        hoisted.useByteChefAppSourceDiffQuery.mockReturnValue(sourceDiffResult);

        renderViewer();

        expect(screen.getByText(message)).toBeInTheDocument();
        expectNoFrame();
    });

    it('offers the needs to accept when there is no source yet', () => {
        setState({acceptedSourceSha256: null, draftAccepted: false, needsAccepted: false, sourceUndoable: false});

        renderViewer();

        expect(screen.getByText('needs of BYTECHEF 5 in 3, 7')).toBeInTheDocument();
        expect(screen.queryByText('This app has no screen yet.')).not.toBeInTheDocument();
        expectNoFrame();
    });

    it('says that the app has no screen before the first one', () => {
        setState({acceptedSourceSha256: null, draftAccepted: false, sourceUndoable: false});

        renderViewer();

        expect(screen.getByText('This app has no screen yet.')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Undo'})).toBeDisabled();
        expectNoFrame();
    });

    it('names what the app is missing', () => {
        setState({missingNeeds: ['Workflow notify', 'Table orders']});

        renderViewer();

        expect(screen.getByRole('status')).toHaveTextContent('Workflow notify, Table orders');
        expect(getFrame()).toBeInTheDocument();
    });

    it('keeps the preview when a refresh fails, says so and offers Retry', async () => {
        const refetch = vi.fn();

        hoisted.useByteChefAppBuilderStateQuery.mockReturnValue({
            data: {byteChefAppBuilderState: builderState},
            error: new Error('no'),
            failureReason: null,
            isFetching: false,
            isLoading: false,
            refetch,
        });

        const rerender = renderViewer();

        expect(screen.getByRole('alert')).toHaveTextContent('The app could not be refreshed.');
        expect(getFrame()).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Retry'}));

        expect(refetch).toHaveBeenCalledTimes(1);

        setState({});
        rerender();

        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it('says that nobody read the source yet', () => {
        setState({sourceUnread: true});

        renderViewer();

        expect(screen.getByText(/Nobody has read the source yet/)).toBeInTheDocument();
    });

    it('tells a person who cannot manage apps so, without a request that would fail', () => {
        setScopes(['PROJECT_VIEW']);

        renderViewer();

        expect(screen.getByText('Only app managers can preview an app.')).toBeInTheDocument();
        expectNoFrame();
        expectNoAppRequest();
    });

    it('waits for the permissions before it says anything about them', () => {
        hoisted.useMyWorkspaceScopesQuery.mockReturnValue({data: undefined, error: null, isLoading: true});

        renderViewer();

        expect(screen.getByText('Loading app...')).toBeInTheDocument();
        expectNoAppRequest();
    });

    it('shows no preview outside Development', () => {
        environmentStore.setState({currentEnvironmentId: 2});

        renderViewer();

        expect(screen.getByText('Switch to Development to preview this app.')).toBeInTheDocument();
        expectNoFrame();
        expectNoAppRequest();
    });

    it('shows the buttons of its frame beside Undo and sends the presses', async () => {
        renderViewer();

        expect(screen.queryByRole('button', {name: 'Select'})).not.toBeInTheDocument();

        showButtons();

        const postMessage = vi.spyOn(getFrame().contentWindow!, 'postMessage');

        await userEvent.click(screen.getByRole('button', {name: 'Select'}));
        await userEvent.click(screen.getByRole('button', {name: 'Stop'}));

        expect(postMessage.mock.calls).toEqual(
            ['select', 'stop'].map((button) => [
                {button, instanceId: '31', kind: 'pressAppViewerButton'},
                window.location.origin,
            ])
        );

        showButtons({isSelecting: true});

        expect(screen.getByRole('button', {name: 'Select'})).toHaveAttribute('aria-pressed', 'true');

        showButtons({isRunning: false, isSelectable: false, isStartable: true});

        expect(screen.getByRole('button', {name: 'Start again'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Select'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Stop'})).not.toBeInTheDocument();
    });

    it('believes no buttons of other pages, frames and apps', () => {
        renderViewer();

        const data = {instanceId: '31', kind: 'appViewerButtons', state: BUTTONS_STATE};

        sendMessage(data, {origin: 'null'});
        sendMessage(data, {source: window});
        sendMessage(data, {source: null});
        sendMessage({...data, instanceId: '32'});

        expect(screen.queryByRole('button', {name: 'Select'})).not.toBeInTheDocument();
    });

    it('takes the buttons away with the frame that they belong to', () => {
        const rerender = renderViewer();

        showButtons();

        setState({acceptedSourceSha256: 'b'.repeat(64)});
        rerender();

        expect(screen.queryByRole('button', {name: 'Select'})).not.toBeInTheDocument();

        showButtons();

        setState({draftAccepted: false});
        rerender();

        expect(screen.queryByRole('button', {name: 'Select'})).not.toBeInTheDocument();
    });

    it('takes the focus back only while the frame has it', () => {
        renderViewer();

        showButtons();

        const focusSelect = () => sendMessage({button: 'select', instanceId: '31', kind: 'focusAppViewerButton'});

        focusSelect();

        expect(screen.getByRole('button', {name: 'Select'})).not.toHaveFocus();

        act(() => getFrame().focus());

        act(() => {
            focusSelect();
            showButtons({isSelecting: false});
        });

        expect(screen.getByRole('button', {name: 'Select'})).toHaveFocus();

        act(() => getFrame().focus());

        showButtons({isSelecting: true});

        expect(getFrame()).toHaveFocus();
    });

    it('takes over the part selected in its frame', () => {
        renderViewer();

        selectPart();

        expect(getSelection()).toEqual({instanceId: '31', label: 'Button in Card, column "title"', line: 12});

        selectPart(null);

        expect(getSelection()).toBeUndefined();
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('ignores messages of other pages, frames and apps and of another shape', () => {
        renderViewer();

        const data = {instanceId: '31', kind: 'appSelection', selection: BUTTON_PART};

        sendMessage(data, {origin: 'https://elsewhere.example'});
        sendMessage(data, {source: window});
        sendMessage(data, {source: null});
        sendMessage({...data, instanceId: '32'});
        sendMessage({...data, kind: 'other'});
        selectPart({...BUTTON_PART, names: [{}]});
        selectPart({...BUTTON_PART, column: 7});
        selectPart('Button');

        expect(getSelection()).toBeUndefined();
    });

    it('forgets the selected part when the run that could use it has settled', () => {
        renderViewer();

        const postMessage = vi.spyOn(getFrame().contentWindow!, 'postMessage');

        selectPart();
        setRunning(true);

        expect(getSelection()).toBeDefined();

        setRunning(false);

        expectSelectionDeleted();
        expect(postMessage).toHaveBeenLastCalledWith({kind: 'forgetAppSelection'}, window.location.origin);
    });

    it('keeps a part that was selected during the run', () => {
        renderViewer();

        selectPart();
        setRunning(true);
        selectPart({...BUTTON_PART, line: 20});
        setRunning(false);

        expect(getSelection()).toBeDefined();
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('keeps the selected part while a tool call waits for an approval', () => {
        renderViewer();

        selectPart();
        setRunning(true);

        act(() =>
            aiHubStore.setState({
                messages: [
                    {
                        content: [
                            {data: {approvalId: 1, awaitingApproval: true}, type: 'data-tool-approval-request'},
                        ] as never,
                        role: 'assistant',
                    },
                ],
            })
        );

        setRunning(false);

        expect(getSelection()).toBeDefined();

        act(() => aiHubStore.setState({messages: []}));

        setRunning(true);
        setRunning(false);

        expectSelectionDeleted();
    });

    it('keeps the selected part while a question waits for an answer', () => {
        renderViewer();

        selectPart();
        setRunning(true);

        act(() => aiHubChatsStore.getState().setActivityState('chat-1', 'paused'));

        setRunning(false);

        expect(getSelection()).toBeDefined();
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('keeps the selected part when the run of another chat settles', () => {
        renderViewer();

        selectPart();
        setRunning(true, 'chat-2');
        setRunning(false, 'chat-2');

        expect(getSelection()).toBeDefined();
    });

    it('leaves the stored selection to the frame that loads again', () => {
        const rerender = renderViewer();

        selectPart();
        setRunning(true);
        setState({acceptedSourceSha256: 'b'.repeat(64)});
        rerender();

        const postMessage = vi.spyOn(getFrame().contentWindow!, 'postMessage');

        selectPart(null);

        expect(getSelection()).toBeUndefined();
        expect(postMessage).not.toHaveBeenCalled();
        expect(fetchMock).not.toHaveBeenCalled();

        selectPart();
        setRunning(false);

        expectSelectionDeleted();
    });

    it('removes the selection with the tab, but not from a run that may still need it', () => {
        renderViewer();

        selectPart();
        setRunning(true);
        cleanup();

        expect(getSelection()).toBeUndefined();
        expect(fetchMock).not.toHaveBeenCalled();

        setRunning(false);
        renderViewer();
        selectPart();
        cleanup();

        expectSelectionDeleted();
    });

    it('shows the loading, load error and no longer exists states', () => {
        hoisted.useByteChefAppBuilderStateQuery.mockReturnValue({data: undefined, error: null, isLoading: true});

        const rerender = renderViewer();

        expect(screen.getByText('Loading app...')).toBeInTheDocument();

        hoisted.useByteChefAppBuilderStateQuery.mockReturnValue({
            data: undefined,
            error: new Error('no'),
            isLoading: false,
        });
        hoisted.useByteChefAppsQuery.mockReturnValue({
            data: {byteChefApps: [{appId: '5'}]},
            isFetching: false,
            isLoading: false,
        });
        rerender();

        expect(screen.getByText('Failed to load the app.')).toBeInTheDocument();

        hoisted.useByteChefAppsQuery.mockReturnValue({data: {byteChefApps: []}, isFetching: false, isLoading: false});
        rerender();

        expect(screen.getByText('This app no longer exists. It may have been deleted.')).toBeInTheDocument();
        expectNoFrame();
    });
});
