import AgentSettingsCard from '@/pages/automation/agents/components/detail/AgentSettingsCard';
import {aiAgentChannelDefinitionsQueryResult} from '@/pages/automation/agents/hooks/aiAgentChannelDefinitions.fixture';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

interface StartedSaveI {
    finish: () => Promise<void>;
    name: string;
}

const hoisted = vi.hoisted(() => ({startedSaves: [] as StartedSaveI[]}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({useHasWorkspaceScope: () => true}));

vi.mock('@/shared/middleware/graphql', async () => {
    const {useMutation} = await import('@tanstack/react-query');

    const createMutationHook = (name: string) => (options: object) =>
        useMutation({
            mutationFn: () =>
                new Promise((resolve) => {
                    hoisted.startedSaves.push({finish: () => act(async () => resolve(true)), name});
                }),
            ...options,
        });

    return {
        AiAgentRespondentPlace: {Bytechef: 'BYTECHEF'},
        AiAgentRespondentsProblem: {NobodyCanAnswer: 'NOBODY_CAN_ANSWER', Unreadable: 'UNREADABLE'},
        useAddAiAgentElementMutation: createMutationHook('add'),
        useAiAgentChannelDefinitionsQuery: () => aiAgentChannelDefinitionsQueryResult(),
        useDeleteAiAgentElementMutation: createMutationHook('delete'),
        useUpdateAiAgentElementMutation: createMutationHook('update'),
        useUpdateAiAgentRespondentsMutation: createMutationHook('respondents'),
        useUpdateAiAgentSettingsMutation: createMutationHook('settings'),
    };
});

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: () => ({data: []}),
}));

const getStartedNames = () => hoisted.startedSaves.map(({name}) => name);

beforeEach(() => {
    hoisted.startedSaves = [];
});

describe('agent mutation order', () => {
    it.each([
        ['Thinking', 'settings'],
        ['Tool approval', 'add'],
        ['Chat memory', 'add'],
    ])('saves the list before the click on %s that ended the typing', async (switchName, mutationName) => {
        const user = userEvent.setup();

        render(
            <QueryClientProvider client={new QueryClient()}>
                <AgentSettingsCard
                    agentId="agent-1"
                    channels={[]}
                    elements={[
                        {
                            connectionId: null,
                            id: 'approval-tool-1',
                            kind: 'APPROVAL_TOOL',
                            parameters: {},
                            position: 0,
                            referenceId: null,
                        },
                    ]}
                    externalChangeRevision={0}
                    respondents={[]}
                    settings={null}
                />
            </QueryClientProvider>
        );

        await user.click(screen.getByRole('button', {name: 'Add person'}));
        await user.type(screen.getByLabelText('Email of person 1'), 'ana@example.com');
        await user.click(screen.getByRole('switch', {name: switchName}));

        expect(getStartedNames()).toEqual(['respondents']);

        await hoisted.startedSaves[0].finish();

        expect(getStartedNames()).toEqual(['respondents', mutationName]);
    });
});
