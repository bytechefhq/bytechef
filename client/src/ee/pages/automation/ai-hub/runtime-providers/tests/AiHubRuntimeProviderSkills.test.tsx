import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {
    type AiHubSelectedSkillI,
    aiHubComposerStore,
} from '@/ee/pages/automation/ai-hub/composer/stores/useAiHubComposerStore';
import {aiHubRunStateStore} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {aiChatToolCallStore} from '@/shared/components/ai-chat/stores/useAiChatToolCallStore';
import {EventType} from '@ag-ui/core';
import {AppendMessage, ThreadMessageLike, useExternalStoreRuntime} from '@assistant-ui/react';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render} from '@testing-library/react';
import {ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {AI_HUB_APPLIED_SKILLS_EVENT_NAME, AiHubRuntimeProvider} from '../AiHubRuntimeProvider';

const hoisted = vi.hoisted(() => ({createChatMock: vi.fn(), setComposerText: vi.fn(), truncateMock: vi.fn()}));

vi.mock('@assistant-ui/react', () => ({
    AssistantRuntimeProvider: ({children}: {children: ReactNode}) => <div>{children}</div>,
    useExternalStoreRuntime: vi.fn(() => ({thread: {composer: {setText: hoisted.setComposerText}}})),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useCreateAiHubChatMutation: () => ({mutateAsync: hoisted.createChatMock}),
    useTruncateAiHubChatMessagesMutation: () => ({mutateAsync: hoisted.truncateMock}),
}));

vi.mock('sonner', () => ({
    toast: {error: vi.fn(), info: vi.fn()},
}));

const PDF_REPORT_SKILL: AiHubSelectedSkillI = {id: '1', name: 'pdf-report'};

const SLIDES_SKILL: AiHubSelectedSkillI = {id: '2', name: 'slides'};

interface SentRunBodyI {
    messages: Array<{content: string; id: string; role: string}>;
    state: {selectedSkillIds?: string[]};
}

let sentRunBodies: SentRunBodyI[] = [];

let skillsPickedWhenRunSent: AiHubSelectedSkillI[][] = [];

function toEventStream(events: Array<Record<string, unknown>>) {
    const body = events.map((event) => `data: ${JSON.stringify(event)}\n\n`).join('');

    return new Response(
        new ReadableStream<Uint8Array>({
            start(controller) {
                controller.enqueue(new TextEncoder().encode(body));
                controller.close();
            },
        }),
        {headers: {'Content-Type': 'text/event-stream'}, status: 200}
    );
}

function respondToRuns(respond: () => Promise<Response>) {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
        if (!String(input).endsWith('/internal/ai/chat/ai_hub')) {
            throw new Error('offline');
        }

        sentRunBodies.push(JSON.parse(String(init?.body)));
        skillsPickedWhenRunSent.push(aiHubComposerStore.getState().selectedSkills);

        return respond();
    });
}

const finishedRun = async () =>
    toEventStream([
        {runId: 'run-1', threadId: 'thread-9', type: EventType.RUN_STARTED},
        {runId: 'run-1', threadId: 'thread-9', type: EventType.RUN_FINISHED},
    ]);

const runApplying = (skills: AiHubSelectedSkillI[]) => async () =>
    toEventStream([
        {runId: 'run-1', threadId: 'thread-9', type: EventType.RUN_STARTED},
        {name: AI_HUB_APPLIED_SKILLS_EVENT_NAME, type: EventType.CUSTOM, value: {skills}},
        {runId: 'run-1', threadId: 'thread-9', type: EventType.RUN_FINISHED},
    ]);

const turnInFlightRun = async () =>
    new Response(JSON.stringify({detail: 'TURN_IN_FLIGHT'}), {
        headers: {'Content-Type': 'application/json'},
        status: 409,
    });

function getRuntimeOptions() {
    return vi.mocked(useExternalStoreRuntime).mock.lastCall![0] as unknown as {
        onEdit: (message: AppendMessage) => Promise<void>;
        onNew: (message: AppendMessage) => Promise<void>;
        onReload: (parentId: string | null) => Promise<void>;
    };
}

const sendMessage = (text: string) =>
    act(async () => {
        await getRuntimeOptions().onNew({content: [{text, type: 'text'}]} as unknown as AppendMessage);
    });

const editMessage = (sourceId: string, text: string) =>
    act(async () => {
        await getRuntimeOptions().onEdit({content: [{text, type: 'text'}], sourceId} as unknown as AppendMessage);
    });

const reloadReply = (parentId: string) =>
    act(async () => {
        await getRuntimeOptions().onReload(parentId);
    });

const renderProvider = () =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <AiHubRuntimeProvider>child</AiHubRuntimeProvider>
        </QueryClientProvider>
    );

const lastUserMessage = () => aiHubStore.getState().messages.findLast((message) => message.role === 'user');

const WORKFLOW_RESOURCE = {id: 'wf-1', kind: 'workflow', name: 'Leads'};

const TRANSCRIPT_WITH_SKILLS: ThreadMessageLike[] = [
    {
        content: 'Report on the leads',
        id: 'event-1',
        metadata: {
            custom: {
                referencedResources: [
                    WORKFLOW_RESOURCE,
                    {...PDF_REPORT_SKILL, kind: 'skill'},
                    {...SLIDES_SKILL, kind: 'skill'},
                ],
            },
        },
        role: 'user',
    },
    {content: 'Here is the report.', id: 'event-2', role: 'assistant'},
];

describe('AiHubRuntimeProvider skills', () => {
    beforeEach(() => {
        sentRunBodies = [];
        skillsPickedWhenRunSent = [];

        useWorkspaceStore.setState({currentWorkspaceId: 1});

        aiHubRunStateStore.getState().reset();
        aiHubTabsStore.getState().reset();
        aiHubChatsStore.getState().reset();
        aiHubChatsStore.getState().setOwnChatId(9);
        aiHubChatsStore.getState().setCurrentChatId(9);
        aiChatToolCallStore.setState({order: [], toolCalls: {}});
        aiHubStore.setState({chatId: 'thread-9', messages: []});
        aiHubComposerStore.setState({selectedSkills: [PDF_REPORT_SKILL]});

        hoisted.createChatMock.mockReset();
        hoisted.setComposerText.mockReset();
        hoisted.truncateMock.mockReset().mockResolvedValue({truncateAiHubChatMessages: 2});

        respondToRuns(finishedRun);
    });

    afterEach(() => {
        useWorkspaceStore.setState({currentWorkspaceId: 1});

        aiHubComposerStore.setState({selectedSkills: []});

        vi.restoreAllMocks();
        vi.clearAllMocks();
    });

    it('sends the picked skill ids in the run state', async () => {
        renderProvider();

        await sendMessage('Make a report');

        expect(sentRunBodies).toHaveLength(1);
        expect(sentRunBodies[0].state.selectedSkillIds).toEqual(['1']);
    });

    it('sends no skill ids when none are picked', async () => {
        aiHubComposerStore.setState({selectedSkills: []});

        renderProvider();

        await sendMessage('Make a report');

        expect(sentRunBodies[0].state.selectedSkillIds).toEqual([]);
    });

    it('adds skill entries to the optimistic user message', async () => {
        renderProvider();

        await sendMessage('Make a report');

        expect(lastUserMessage()).toMatchObject({
            content: 'Make a report',
            metadata: {custom: {referencedResources: [{id: '1', kind: 'skill', name: 'pdf-report'}]}},
        });
    });

    it('clears the picked skills once the turn starts', async () => {
        renderProvider();

        await sendMessage('Make a report');

        expect(skillsPickedWhenRunSent).toEqual([[]]);
        expect(aiHubComposerStore.getState().selectedSkills).toEqual([]);
    });

    it('restores picked skills when the send is rolled back because a turn is in flight', async () => {
        aiHubComposerStore.setState({selectedSkills: [PDF_REPORT_SKILL, SLIDES_SKILL]});

        respondToRuns(turnInFlightRun);

        renderProvider();

        await sendMessage('Make a report');

        expect(hoisted.setComposerText).toHaveBeenCalledWith('Make a report');
        expect(aiHubComposerStore.getState().selectedSkills).toEqual([PDF_REPORT_SKILL, SLIDES_SKILL]);
    });

    it('restores picked skills when the send is rolled back because the workspace is not ready', async () => {
        useWorkspaceStore.setState({currentWorkspaceId: undefined as unknown as number});

        renderProvider();

        await sendMessage('Make a report');

        expect(sentRunBodies).toEqual([]);
        expect(hoisted.setComposerText).toHaveBeenCalledWith('Make a report');
        expect(aiHubComposerStore.getState().selectedSkills).toEqual([PDF_REPORT_SKILL]);
    });

    it('restores picked skills when the chat cannot be created', async () => {
        aiHubChatsStore.getState().reset();

        hoisted.createChatMock.mockRejectedValue(new Error('offline'));

        renderProvider();

        await sendMessage('Make a report');

        expect(sentRunBodies).toEqual([]);
        expect(hoisted.setComposerText).toHaveBeenCalledWith('Make a report');
        expect(aiHubComposerStore.getState().selectedSkills).toEqual([PDF_REPORT_SKILL]);
    });

    it("sends 'Use the selected skill.' for a skill-only turn", async () => {
        renderProvider();

        await sendMessage('Use the selected skill.');

        expect(lastUserMessage()).toMatchObject({
            content: 'Use the selected skill.',
            metadata: {custom: {referencedResources: [{id: '1', kind: 'skill', name: 'pdf-report'}]}},
        });
        expect(sentRunBodies[0].messages.at(-1)).toMatchObject({content: 'Use the selected skill.', role: 'user'});
        expect(sentRunBodies[0].state.selectedSkillIds).toEqual(['1']);
    });

    it("re-sends a reloaded message's own skills", async () => {
        aiHubStore.setState({messages: TRANSCRIPT_WITH_SKILLS});
        aiHubComposerStore.setState({selectedSkills: [{id: '7', name: 'other'}]});

        renderProvider();

        await reloadReply('event-2');

        expect(sentRunBodies[0].state.selectedSkillIds).toEqual(['1', '2']);
        expect(aiHubComposerStore.getState().selectedSkills).toEqual([{id: '7', name: 'other'}]);
    });

    it("re-sends an edited message's own skills", async () => {
        aiHubStore.setState({messages: TRANSCRIPT_WITH_SKILLS});
        aiHubComposerStore.setState({selectedSkills: [{id: '7', name: 'other'}]});

        renderProvider();

        await editMessage('event-1', 'Report on the new leads');

        expect(sentRunBodies[0].state.selectedSkillIds).toEqual(['1', '2']);
        expect(lastUserMessage()).toMatchObject({
            content: 'Report on the new leads',
            metadata: TRANSCRIPT_WITH_SKILLS[0].metadata,
        });
        expect(aiHubComposerStore.getState().selectedSkills).toEqual([{id: '7', name: 'other'}]);
    });

    it("replaces the message's skill badges with the applied-skills event", async () => {
        aiHubStore.setState({messages: TRANSCRIPT_WITH_SKILLS});

        respondToRuns(runApplying([PDF_REPORT_SKILL]));

        renderProvider();

        await reloadReply('event-2');

        expect(lastUserMessage()?.metadata?.custom?.referencedResources).toEqual([
            WORKFLOW_RESOURCE,
            {id: '1', kind: 'skill', name: 'pdf-report'},
        ]);
    });

    it('removes every skill badge when the applied-skills event names none', async () => {
        aiHubComposerStore.setState({selectedSkills: [PDF_REPORT_SKILL, SLIDES_SKILL]});

        respondToRuns(runApplying([]));

        renderProvider();

        await sendMessage('Make a report');

        expect(lastUserMessage()?.metadata?.custom?.referencedResources).toEqual([]);
    });

    it('clears the picked skills when the current chat changes', () => {
        renderProvider();

        act(() => {
            aiHubChatsStore.getState().setOwnChatId(10);
            aiHubChatsStore.getState().setCurrentChatId(10);
        });

        expect(aiHubComposerStore.getState().selectedSkills).toEqual([]);
    });
});
