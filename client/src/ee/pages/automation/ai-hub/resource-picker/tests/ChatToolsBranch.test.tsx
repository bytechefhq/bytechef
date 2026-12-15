import {Command, CommandList} from '@/components/ui/command';
import {aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {MemoryRouter, useLocation} from 'react-router-dom';
import {beforeEach, expect, it, vi} from 'vitest';

import ChatToolsBranch from '../ChatToolsBranch';

const hoisted = vi.hoisted(() => ({
    components: [] as {name: string; title: string}[],
    disabledTools: [] as {componentName: string; id: string; threadId?: string | null; toolName?: string | null}[],
    disabledToolsVariables: undefined as unknown,
    mutate: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAiHubDisabledToolsQuery: (variables: unknown) => {
        hoisted.disabledToolsVariables = variables;

        return {data: {aiHubDisabledTools: hoisted.disabledTools}, error: null, isLoading: false};
    },
    useUpdateAiHubToolEnabledMutation: () => ({mutate: hoisted.mutate}),
}));

vi.mock('@/ee/pages/automation/ai-hub/hooks/useConnectedToolComponents', () => ({
    useConnectedToolComponents: () => ({
        connectedToolComponents: hoisted.components,
        errors: [null, null],
        loading: false,
        toolComponents: hoisted.components,
    }),
}));

const CurrentPath = () => <div data-testid="path">{useLocation().pathname}</div>;

const onClose = vi.fn();

const renderBranch = (search = '') =>
    render(
        <MemoryRouter>
            <Command shouldFilter={false}>
                <CommandList>
                    <ChatToolsBranch onClose={onClose} search={search} workspaceId={7} />
                </CommandList>
            </Command>

            <CurrentPath />
        </MemoryRouter>
    );

const getComponent = (title: string) => screen.getByRole('option', {name: new RegExp(title)});

beforeEach(() => {
    vi.clearAllMocks();

    hoisted.components = [
        {name: 'gmail', title: 'Gmail'},
        {name: 'slack', title: 'Slack'},
    ];
    hoisted.disabledTools = [];

    aiHubStore.setState({chatId: 'thread-1'});
});

it('turns a component off in this chat only', async () => {
    const user = userEvent.setup();

    renderBranch();

    expect(hoisted.disabledToolsVariables).toEqual({threadId: 'thread-1', workspaceId: '7'});
    expect(getComponent('Slack')).toHaveAttribute('aria-checked', 'true');

    await user.click(getComponent('Slack'));

    expect(hoisted.mutate).toHaveBeenCalledWith({
        componentName: 'slack',
        enabled: false,
        threadId: 'thread-1',
        workspaceId: '7',
    });
});

it('turns a component that is off in this chat back on', async () => {
    hoisted.disabledTools = [{componentName: 'slack', id: '1', threadId: 'thread-1'}];

    const user = userEvent.setup();

    renderBranch();

    expect(getComponent('Slack')).toHaveAttribute('aria-checked', 'false');

    await user.click(getComponent('Slack'));

    expect(hoisted.mutate).toHaveBeenCalledWith(expect.objectContaining({componentName: 'slack', enabled: true}));
});

it('locks a component that is off in the settings', async () => {
    hoisted.disabledTools = [{componentName: 'slack', id: '1', threadId: null}];

    renderBranch();

    expect(getComponent('Slack')).toHaveAttribute('aria-disabled', 'true');
    expect(getComponent('Slack')).toHaveTextContent('Off in settings');
    expect(getComponent('Gmail')).toHaveAttribute('aria-disabled', 'false');
});

it('keeps a component on when only one of its tools is off', () => {
    hoisted.disabledTools = [{componentName: 'slack', id: '1', threadId: null, toolName: 'sendMessage'}];

    renderBranch();

    expect(getComponent('Slack')).toHaveAttribute('aria-checked', 'true');
});

it('filters the components by the search', () => {
    renderBranch('gma');

    expect(getComponent('Gmail')).toBeInTheDocument();
    expect(screen.queryByRole('option', {name: /Slack/})).not.toBeInTheDocument();
});

it('opens the Tools settings', async () => {
    hoisted.components = [];

    const user = userEvent.setup();

    renderBranch();

    expect(screen.getByText('No connected component has tools yet.')).toBeInTheDocument();

    await user.click(screen.getByRole('option', {name: 'Manage tools'}));

    expect(onClose).toHaveBeenCalled();
    expect(screen.getByTestId('path')).toHaveTextContent('/automation/settings/ai/hub/tools');
});
