import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {aiHubComposerStore} from '@/ee/pages/automation/ai-hub/composer/stores/useAiHubComposerStore';
import {aiHubRunStateStore} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {aiHubAppSelectionStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubAppSelectionStore';
import {MODE, aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {act, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {FormEventHandler, ReactElement, ReactNode, cloneElement} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AiHubChatComposer from '../AiHubChatComposer';

const {
    canCreateAssetFileRef,
    cancelRunMock,
    chatArtifactsRef,
    composerTextRef,
    currentChatKindRef,
    currentWorkspaceIdRef,
    pushToTalkRef,
    setTextMock,
    startPushToTalkMock,
    stopPushToTalkMock,
    toastErrorMock,
} = vi.hoisted(() => ({
    canCreateAssetFileRef: {current: true},
    cancelRunMock: vi.fn(),
    chatArtifactsRef: {current: [] as Array<{artifactId: string; type: string}>},
    composerTextRef: {current: ''},
    currentChatKindRef: {current: 'STANDARD' as 'STANDARD' | 'WORKFLOW_CHAT'},
    currentWorkspaceIdRef: {current: 3 as number | undefined},
    pushToTalkRef: {
        current: {
            chatId: undefined as string | undefined,
            environmentId: undefined as number | undefined,
            isRecording: false,
            isStarting: false,
            isTranscribing: false,
            onError: undefined as ((error: Error) => void) | undefined,
            onTranscript: undefined as ((text: string) => void) | undefined,
            workspaceId: undefined as number | undefined,
        },
    },
    setTextMock: vi.fn(),
    startPushToTalkMock: vi.fn(),
    stopPushToTalkMock: vi.fn(),
    toastErrorMock: vi.fn(),
}));

vi.mock('sonner', () => ({
    toast: {
        error: toastErrorMock,
    },
}));

vi.mock('@assistant-ui/react', () => ({
    ComposerPrimitive: {
        Cancel: ({children}: {children: ReactElement<{onClick?: () => void}>}) =>
            cloneElement(children, {onClick: cancelRunMock}),
        Input: (props: Record<string, unknown>) => <textarea {...props} />,
        Root: ({children, onSubmit}: {children: ReactNode; onSubmit?: FormEventHandler<HTMLFormElement>}) => (
            <form data-testid="composer-root" onSubmit={onSubmit}>
                {children}
            </form>
        ),
        Send: ({children}: {children: ReactNode}) => <>{children}</>,
    },
    useAui: () => ({
        composer: {
            getState: () => ({text: composerTextRef.current}),
            setText: setTextMock,
        },
        thread: {cancelRun: cancelRunMock},
    }),
}));

vi.mock('@/ee/pages/automation/ai-hub/resource-picker/ResourcePickerMenu', () => ({
    default: ({open, trigger}: {open?: boolean; trigger: ReactNode}) => (
        <div data-open={String(Boolean(open))} data-testid="resource-picker-menu">
            {trigger}
        </div>
    ),
}));

vi.mock('@/ee/pages/automation/ai-hub/chats/hooks/useCurrentAiHubChat', () => ({
    default: () => ({id: 7, kind: currentChatKindRef.current}),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAiHubChatArtifactsByAiHubChatQuery: (
        _variables: unknown,
        options: {enabled: boolean; select: (data: {aiHubChatArtifactsByAiHubChat: unknown[]}) => unknown}
    ) => ({
        data: options.enabled ? options.select({aiHubChatArtifactsByAiHubChat: chatArtifactsRef.current}) : undefined,
    }),
    useAiSkillsQuery: () => ({data: undefined, isLoading: false}),
}));

vi.mock('@/ee/pages/automation/ai-hub/composer/hooks/usePushToTalk', () => ({
    usePushToTalk: ({
        chatId,
        environmentId,
        onError,
        onTranscript,
        workspaceId,
    }: {
        chatId: string | undefined;
        environmentId: number;
        onError?: (error: Error) => void;
        onTranscript: (text: string) => void;
        workspaceId: number | undefined;
    }) => {
        pushToTalkRef.current.chatId = chatId;
        pushToTalkRef.current.environmentId = environmentId;
        pushToTalkRef.current.onError = onError;
        pushToTalkRef.current.onTranscript = onTranscript;
        pushToTalkRef.current.workspaceId = workspaceId;

        return {
            isRecording: pushToTalkRef.current.isRecording,
            isStarting: pushToTalkRef.current.isStarting,
            isTranscribing: pushToTalkRef.current.isTranscribing,
            start: startPushToTalkMock,
            stop: stopPushToTalkMock,
        };
    },
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: () => canCreateAssetFileRef.current,
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: 2}),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number | undefined}) => unknown) =>
        selector({currentWorkspaceId: currentWorkspaceIdRef.current}),
}));

const PENDING_APPROVAL_MESSAGE = {
    content: [
        {
            data: {approvalId: 4, awaitingApproval: true, kind: 'tool-approval-request', toolName: 'deleteWorkflow'},
            type: 'data-tool-approval-request' as const,
        },
    ],
    role: 'assistant' as const,
};

const LEAD_SYNC_TAB = {name: 'Lead Sync', projectId: 'project-9', projectWorkflowId: 42, workflowId: 'wf-3'};

const renderComposer = (modelPicker?: ReactNode) =>
    render(
        <TooltipProvider>
            <AiHubChatComposer modelPicker={modelPicker} />
        </TooltipProvider>
    );

describe('AiHubChatComposer', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        canCreateAssetFileRef.current = true;
        chatArtifactsRef.current = [];
        composerTextRef.current = '';
        currentChatKindRef.current = 'STANDARD';
        currentWorkspaceIdRef.current = 3;
        pushToTalkRef.current = {
            chatId: undefined,
            environmentId: undefined,
            isRecording: false,
            isStarting: false,
            isTranscribing: false,
            onError: undefined,
            onTranscript: undefined,
            workspaceId: undefined,
        };

        aiHubStore.setState({chatId: 'thread-7', messages: [], mode: MODE.BUILD});
        aiHubChatsStore.setState({currentChatId: 7});
        aiHubAppSelectionStore.getState().reset();
        aiHubRunStateStore.setState({runIdByChat: {}, runningByChat: {}});
        aiHubComposerStore.setState({resourcePickerOpen: false});
        aiHubTabsStore.getState().reset();
    });

    it('renders the input, the model picker slot, the mode switch and Send when idle', () => {
        renderComposer(<div data-testid="model-picker" />);

        expect(screen.getByRole('textbox', {name: 'Message input'})).toBeEnabled();
        expect(screen.getByTestId('model-picker')).toBeInTheDocument();
        expect(screen.getByRole('switch', {name: 'Build mode on'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Send message'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Stop generating'})).toBeNull();
    });

    it.each([undefined, 0])('disables the input and Send while the workspace id is %s', (workspaceId) => {
        currentWorkspaceIdRef.current = workspaceId;

        renderComposer();

        expect(screen.getByRole('textbox', {name: 'Message input'})).toBeDisabled();
        expect(screen.getByRole('button', {name: 'Send message'})).toBeDisabled();
    });

    it('switches between Build and Ask mode', () => {
        renderComposer();

        fireEvent.click(screen.getByRole('switch', {name: 'Build mode on'}));

        expect(aiHubStore.getState().mode).toBe(MODE.ASK);

        fireEvent.click(screen.getByRole('switch', {name: 'Build mode off (Ask)'}));

        expect(aiHubStore.getState().mode).toBe(MODE.BUILD);
    });

    it('disables the input and swaps Send for Stop while a turn runs', () => {
        aiHubRunStateStore.setState({runningByChat: {'thread-7': true}});

        renderComposer();

        expect(screen.getByRole('textbox', {name: 'Message input'})).toBeDisabled();
        expect(screen.queryByRole('button', {name: 'Send message'})).toBeNull();
        expect(screen.getByRole('button', {name: 'Stop generating'})).toBeInTheDocument();
    });

    it('re-enables the input once the turn settles', () => {
        aiHubRunStateStore.setState({runningByChat: {'thread-7': true}});

        renderComposer();

        act(() => {
            aiHubRunStateStore.getState().setChatRunning('thread-7', false);
        });

        expect(screen.getByRole('textbox', {name: 'Message input'})).toBeEnabled();
        expect(screen.getByRole('button', {name: 'Send message'})).toBeInTheDocument();
    });

    it('ignores a run of another chat', () => {
        aiHubRunStateStore.setState({runningByChat: {'thread-other': true}});

        renderComposer();

        expect(screen.getByRole('textbox', {name: 'Message input'})).toBeEnabled();
    });

    it('Stop cancels the run through the runtime', () => {
        aiHubRunStateStore.setState({runIdByChat: {'thread-7': 'run-1'}, runningByChat: {'thread-7': true}});

        renderComposer();

        fireEvent.click(screen.getByRole('button', {name: 'Stop generating'}));

        expect(cancelRunMock).toHaveBeenCalledTimes(1);
    });

    it('says that sending withdraws a pending tool approval', () => {
        aiHubStore.setState({messages: [PENDING_APPROVAL_MESSAGE]});

        renderComposer();

        const input = screen.getByRole('textbox', {name: 'Message input'});

        expect(input).toBeEnabled();
        expect(input).toHaveAttribute(
            'placeholder',
            'Approve or reject the tool call above, or send a message to withdraw it...'
        );
    });

    it('uses the default placeholder once the approval has been decided', () => {
        aiHubStore.setState({
            messages: [
                {
                    ...PENDING_APPROVAL_MESSAGE,
                    content: [
                        {
                            ...PENDING_APPROVAL_MESSAGE.content[0],
                            data: {...PENDING_APPROVAL_MESSAGE.content[0].data, resolvedStatus: 'APPROVED'},
                        },
                    ],
                },
            ],
        });

        renderComposer();

        expect(screen.getByRole('textbox', {name: 'Message input'})).toHaveAttribute(
            'placeholder',
            'Send a message...'
        );
    });

    it('clears an unsent draft when the chat changes, but not on first render', () => {
        composerTextRef.current = 'draft';

        renderComposer();

        expect(setTextMock).not.toHaveBeenCalled();

        act(() => {
            aiHubStore.setState({chatId: 'thread-8'});
        });

        expect(setTextMock).toHaveBeenCalledWith('');
    });

    describe('resource references', () => {
        it('renders the "Add resources" button in the footer next to the model picker', () => {
            renderComposer(<div data-testid="model-picker" />);

            expect(screen.getByRole('button', {name: 'Add resources'})).toBeInTheDocument();
        });

        it("opens the resource picker when '@' is typed at a word boundary", () => {
            renderComposer();

            const input = screen.getByRole('textbox', {name: 'Message input'});

            fireEvent.keyDown(input, {key: '@'});

            expect(aiHubComposerStore.getState().resourcePickerOpen).toBe(true);
            expect(screen.getByTestId('resource-picker-menu')).toHaveAttribute('data-open', 'true');
        });

        it("leaves '@' inside a word as ordinary text", () => {
            renderComposer();

            const input = screen.getByRole('textbox', {name: 'Message input'}) as HTMLTextAreaElement;

            fireEvent.change(input, {target: {value: 'support'}});

            input.setSelectionRange(7, 7);

            fireEvent.keyDown(input, {key: '@'});

            expect(aiHubComposerStore.getState().resourcePickerOpen).toBe(false);
        });

        it('shows a chip for each open workflow tab', () => {
            aiHubTabsStore.getState().openWorkflowTab(LEAD_SYNC_TAB);

            renderComposer();

            const chips = screen.getByTestId('reference-chips');

            expect(chips).toHaveTextContent('Workflow:');
            expect(chips).toHaveTextContent('Lead Sync');
        });

        it('shows the selected part of the app in the active tab and removes it', async () => {
            const fetchMock = vi.fn().mockResolvedValue(new Response(null, {status: 204}));

            vi.stubGlobal('fetch', fetchMock);

            const tabId = aiHubTabsStore
                .getState()
                .openResourceTab({kind: 'byteChefApp', name: 'Orders', resourceId: '5'});

            aiHubTabsStore.setState({rightPanelOpen: true});
            aiHubTabsStore.getState().clearContext();
            aiHubAppSelectionStore.getState().setSelection('5', {instanceId: '31', label: 'Button in Card', line: 12});
            aiHubAppSelectionStore.getState().setSelection('6', {instanceId: '32', label: 'Table', line: 3});

            renderComposer();

            expect(screen.getByTestId('reference-chips')).toHaveTextContent('Selected:Button in Card');
            expect(screen.queryByText('Table')).toBeNull();

            act(() => aiHubTabsStore.getState().openWorkflowTab(LEAD_SYNC_TAB));

            expect(screen.queryByText('Button in Card')).toBeNull();

            act(() => aiHubTabsStore.getState().setActiveTab(tabId));

            fireEvent.click(screen.getByRole('button', {name: 'Remove the selected part'}));

            expect(screen.queryByText('Button in Card')).toBeNull();
            expect(fetchMock).toHaveBeenCalledExactlyOnceWith(
                expect.stringContaining('/31/preview-selection'),
                expect.objectContaining({method: 'DELETE'})
            );
            expect(aiHubAppSelectionStore.getState().selections['6']).toBeDefined();
        });

        it('removing the chip of a resource not yet sent closes its tab', () => {
            aiHubTabsStore.getState().openWorkflowTab(LEAD_SYNC_TAB);

            renderComposer();

            fireEvent.click(screen.getByRole('button', {name: 'Remove Lead Sync'}));

            expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
            expect(screen.queryByTestId('reference-chips')).toBeNull();
        });

        it('removing the chip of a recorded artifact takes it out of the context but keeps its tab open', () => {
            chatArtifactsRef.current = [{artifactId: 'wf-3', type: 'WORKFLOW'}];

            aiHubTabsStore.getState().openWorkflowTab(LEAD_SYNC_TAB);

            renderComposer();

            fireEvent.click(screen.getByRole('button', {name: 'Remove Lead Sync'}));

            const {openTabs} = aiHubTabsStore.getState();

            expect(openTabs).toHaveLength(1);
            expect(openTabs[0]).toMatchObject({excludedFromContext: true, name: 'Lead Sync'});
            expect(screen.queryByTestId('reference-chips')).toBeNull();
        });

        it('reopening a removed workflow puts its chip back', () => {
            chatArtifactsRef.current = [{artifactId: 'wf-3', type: 'WORKFLOW'}];

            aiHubTabsStore.getState().openWorkflowTab(LEAD_SYNC_TAB);

            renderComposer();

            fireEvent.click(screen.getByRole('button', {name: 'Remove Lead Sync'}));

            act(() => {
                aiHubTabsStore.getState().openWorkflowTab(LEAD_SYNC_TAB);
            });

            expect(screen.getByTestId('reference-chips')).toHaveTextContent('Lead Sync');
        });
    });

    describe('workflow chat', () => {
        beforeEach(() => {
            currentChatKindRef.current = 'WORKFLOW_CHAT';
        });

        it('hides the resource picker and ignores @ mentions, but keeps the mode switch', () => {
            renderComposer();

            expect(screen.queryByRole('button', {name: 'Add resources'})).toBeNull();
            expect(screen.queryByTestId('resource-picker-menu')).toBeNull();
            expect(screen.getByRole('switch', {name: 'Build mode on'})).toBeInTheDocument();

            fireEvent.keyDown(screen.getByRole('textbox', {name: 'Message input'}), {key: '@'});

            expect(aiHubComposerStore.getState().resourcePickerOpen).toBe(false);
        });

        it('cancels the run once on Stop', () => {
            aiHubRunStateStore.setState({runIdByChat: {'thread-7': 'run-1'}, runningByChat: {'thread-7': true}});

            renderComposer();

            fireEvent.click(screen.getByRole('button', {name: 'Stop generating'}));

            expect(cancelRunMock).toHaveBeenCalledTimes(1);
        });
    });

    describe('push-to-talk', () => {
        it('starts recording when the mic is clicked', () => {
            renderComposer();

            fireEvent.click(screen.getByRole('button', {name: 'Start voice input'}));

            expect(startPushToTalkMock).toHaveBeenCalledTimes(1);
            expect(stopPushToTalkMock).not.toHaveBeenCalled();
        });

        it('stops recording when the mic is clicked while recording', () => {
            pushToTalkRef.current.isRecording = true;

            renderComposer();

            fireEvent.click(screen.getByRole('button', {name: 'Stop voice input'}));

            expect(stopPushToTalkMock).toHaveBeenCalledTimes(1);
            expect(startPushToTalkMock).not.toHaveBeenCalled();
        });

        it('disables the mic while the clip is transcribed', () => {
            pushToTalkRef.current.isTranscribing = true;

            renderComposer();

            expect(screen.getByRole('button', {name: 'Start voice input'})).toBeDisabled();
        });

        it('disables the mic while the browser asks for the microphone', () => {
            pushToTalkRef.current.isStarting = true;

            renderComposer();

            expect(screen.getByRole('button', {name: 'Start voice input'})).toBeDisabled();
        });

        it('transcribes for the current chat, environment and workspace', () => {
            renderComposer();

            expect(pushToTalkRef.current.chatId).toBe('thread-7');
            expect(pushToTalkRef.current.environmentId).toBe(2);
            expect(pushToTalkRef.current.workspaceId).toBe(3);
        });

        it.each([undefined, 0])('disables the mic while the workspace id is %s', (workspaceId) => {
            currentWorkspaceIdRef.current = workspaceId;

            renderComposer();

            expect(screen.getByRole('button', {name: 'Start voice input'})).toBeDisabled();
        });

        it('appends the transcript to the draft', () => {
            composerTextRef.current = 'Build a workflow';

            renderComposer();

            pushToTalkRef.current.onTranscript?.('that syncs leads');

            expect(setTextMock).toHaveBeenCalledWith('Build a workflow that syncs leads');
        });

        it('puts the transcript into an empty draft as is', () => {
            renderComposer();

            pushToTalkRef.current.onTranscript?.('hello');

            expect(setTextMock).toHaveBeenCalledWith('hello');
        });

        it('shows a toast when microphone access is denied', () => {
            renderComposer();

            pushToTalkRef.current.onError?.(new DOMException('Permission denied', 'NotAllowedError'));

            expect(toastErrorMock).toHaveBeenCalledWith(expect.stringContaining('Microphone access was denied'));
        });

        it('shows a toast when the transcription request fails', () => {
            renderComposer();

            pushToTalkRef.current.onError?.(new Error('Transcription failed with status 500'));

            expect(toastErrorMock).toHaveBeenCalledWith('Voice input failed: Transcription failed with status 500');
        });

        it('shows the server message when the speech-to-text key is missing', () => {
            renderComposer();

            pushToTalkRef.current.onError?.(
                new Error('Speech-to-text is unavailable: the OpenAI API key is not configured.')
            );

            expect(toastErrorMock).toHaveBeenCalledWith(
                'Voice input failed: Speech-to-text is unavailable: the OpenAI API key is not configured.'
            );
        });
    });

    describe('file attachments', () => {
        const PNG_FILE = new File(['data'], 'diagram.png', {type: 'image/png'});

        const fetchMock = vi.fn();

        let resolveUpload: (response: Response) => void = () => undefined;

        const finishUpload = () =>
            act(async () =>
                resolveUpload({json: async () => ({id: 5, name: 'diagram.png'}), ok: true, status: 201} as Response)
            );

        const pickFile = () =>
            fireEvent.change(screen.getByLabelText('Files to attach'), {target: {files: [PNG_FILE]}});

        beforeEach(() => {
            applicationInfoStore.setState({assetFile: {enabled: true}});

            fetchMock.mockReset();
            fetchMock.mockReturnValue(
                new Promise<Response>((resolve) => {
                    resolveUpload = resolve;
                })
            );

            vi.stubGlobal('fetch', fetchMock);
        });

        afterEach(() => {
            vi.unstubAllGlobals();
        });

        it('adds a picked file to the context and holds the message until the upload is done', async () => {
            renderComposer();

            pickFile();

            expect(screen.getByLabelText('Uploading')).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Send message'})).toBeDisabled();
            expect(fireEvent.submit(screen.getByTestId('composer-root'))).toBe(false);
            expect(aiHubComposerStore.getState().attachmentUploading).toBe(true);

            await finishUpload();

            await waitFor(() => expect(screen.queryByLabelText('Uploading')).toBeNull());

            expect(screen.getByTestId('reference-chips')).toHaveTextContent('File:diagram.png');
            expect(screen.getByRole('button', {name: 'Send message'})).toBeEnabled();
            expect(aiHubComposerStore.getState().attachmentUploading).toBe(false);
        });

        it('uploads files dropped on the composer', () => {
            renderComposer();

            const dataTransfer = {files: [PNG_FILE], types: ['Files']};

            fireEvent.dragEnter(screen.getByTestId('ai-hub-composer-drop-zone'), {dataTransfer});

            expect(screen.getByText('Drop files to attach')).toBeInTheDocument();

            fireEvent.drop(screen.getByTestId('ai-hub-composer-drop-zone'), {dataTransfer});

            expect(screen.queryByText('Drop files to attach')).toBeNull();
            expect(fetchMock).toHaveBeenCalledTimes(1);
        });

        it('uploads a pasted image but leaves pasted text that also carries an image alone', () => {
            renderComposer();

            const input = screen.getByRole('textbox', {name: 'Message input'});

            fireEvent.paste(input, {clipboardData: {files: [PNG_FILE], getData: () => 'A1 B1'}});

            expect(fetchMock).not.toHaveBeenCalled();

            fireEvent.paste(input, {clipboardData: {files: [PNG_FILE], getData: () => ''}});

            expect(fetchMock).toHaveBeenCalledTimes(1);
        });

        it('drops a running upload when another chat opens', async () => {
            aiHubStore.setState({chatId: 'thread-1'});

            renderComposer();

            pickFile();

            act(() => aiHubStore.setState({chatId: 'thread-2'}));

            expect(screen.queryByLabelText('Uploading')).toBeNull();

            await finishUpload();

            expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
        });

        it.each([
            ['asset files are turned off', false, 'STANDARD' as const, true],
            ['the chat runs a workflow', true, 'WORKFLOW_CHAT' as const, true],
            ['the user may not create files', true, 'STANDARD' as const, false],
        ])('offers no attachments when %s', (_description, enabled, chatKind, canCreateAssetFile) => {
            canCreateAssetFileRef.current = canCreateAssetFile;
            applicationInfoStore.setState({assetFile: {enabled}});
            currentChatKindRef.current = chatKind;

            renderComposer();

            fireEvent.drop(screen.getByTestId('ai-hub-composer-drop-zone'), {
                dataTransfer: {files: [PNG_FILE], types: ['Files']},
            });

            expect(screen.queryByRole('button', {name: 'Attach files'})).toBeNull();
            expect(fetchMock).not.toHaveBeenCalled();
        });
    });
});
