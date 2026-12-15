import AgentScheduleCard from '@/pages/automation/agents/components/detail/AgentScheduleCard';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, fireEvent, render, screen, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {addAgentChannelMutate, deleteAgentChannelMutate, updateAgentChannelMutate} = vi.hoisted(() => ({
    addAgentChannelMutate: vi.fn(),
    deleteAgentChannelMutate: vi.fn(),
    updateAgentChannelMutate: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useAddAiAgentChannelMutation: () => ({isPending: false, mutate: addAgentChannelMutate}),
    useDeleteAiAgentChannelMutation: () => ({isPending: false, mutate: deleteAgentChannelMutate}),
    useUpdateAiAgentChannelMutation: () => ({isPending: false, mutate: updateAgentChannelMutate}),
}));

const scheduleChannel = {
    channelType: 'schedule',
    connectionId: null,
    id: 'schedule-1',
    parameters: {expression: '0 9 * * *', prompt: 'Summarize yesterday', timezone: 'UTC'},
    position: 0,
};

const slackChannel = {
    channelType: 'slack',
    connectionId: null,
    id: 'slack-1',
    parameters: {},
    position: 1,
};

const wrap = (ui: ReactNode) => {
    const queryClient = new QueryClient({defaultOptions: {mutations: {retry: false}, queries: {retry: false}}});

    return render(<QueryClientProvider client={queryClient}>{ui}</QueryClientProvider>);
};

beforeEach(() => {
    addAgentChannelMutate.mockReset();
    deleteAgentChannelMutate.mockReset();
    updateAgentChannelMutate.mockReset();
});

describe('AgentScheduleCard', () => {
    it('shows the empty state when the agent has no schedule channels', () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentScheduleCard agentId="agent-1" channels={[slackChannel] as any} />);

        expect(screen.getByText(/no schedules yet/i)).toBeInTheDocument();
    });

    it('adds a schedule channel with the values entered in the dialog', async () => {
        wrap(<AgentScheduleCard agentId="agent-1" channels={[]} />);

        await userEvent.click(screen.getByRole('button', {name: 'Add schedule'}));

        fireEvent.change(screen.getByLabelText('Name'), {target: {value: 'Daily digest'}});
        fireEvent.change(screen.getByLabelText('Time'), {target: {value: '09:00'}});
        fireEvent.change(screen.getByLabelText('Prompt'), {target: {value: 'Summarise yesterday'}});
        await userEvent.click(screen.getByRole('button', {name: 'Add'}));

        expect(addAgentChannelMutate).toHaveBeenCalledWith(
            {
                input: {
                    agentId: 'agent-1',
                    channelType: 'schedule',
                    parameters: {
                        expression: '0 9 * * ?',
                        frequencyKind: 'DAILY',
                        name: 'Daily digest',
                        prompt: 'Summarise yesterday',
                        timeOfDay: '09:00',
                        timezone: 'UTC',
                    },
                },
            },
            {onSuccess: expect.any(Function)}
        );
    });

    it('refuses to save a schedule with a blank prompt', async () => {
        wrap(<AgentScheduleCard agentId="agent-1" channels={[]} />);

        await userEvent.click(screen.getByRole('button', {name: 'Add schedule'}));

        fireEvent.change(screen.getByLabelText('Name'), {target: {value: 'Daily digest'}});
        fireEvent.change(screen.getByLabelText('Time'), {target: {value: '09:00'}});
        fireEvent.change(screen.getByLabelText('Prompt'), {target: {value: '   '}});
        await userEvent.click(screen.getByRole('button', {name: 'Add'}));

        expect(await screen.findByText('Prompt is required')).toBeInTheDocument();
        expect(addAgentChannelMutate).not.toHaveBeenCalled();
    });

    it('keeps the dialog with the entered prompt open until the schedule is saved', async () => {
        wrap(<AgentScheduleCard agentId="agent-1" channels={[]} />);

        await userEvent.click(screen.getByRole('button', {name: 'Add schedule'}));

        fireEvent.change(screen.getByLabelText('Time'), {target: {value: '09:00'}});
        fireEvent.change(screen.getByLabelText('Prompt'), {target: {value: 'Summarise yesterday'}});
        await userEvent.click(screen.getByRole('button', {name: 'Add'}));

        expect(screen.getByLabelText('Prompt')).toHaveValue('Summarise yesterday');

        const [, {onSuccess}] = addAgentChannelMutate.mock.calls[0];

        act(() => onSuccess());

        expect(screen.queryByLabelText('Prompt')).not.toBeInTheDocument();
    });

    it('preserves the other parameters when one field is edited', async () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentScheduleCard agentId="agent-1" channels={[scheduleChannel] as any} />);

        await userEvent.click(screen.getByRole('button', {name: /edit/i}));

        fireEvent.change(screen.getByLabelText('Cron expression'), {target: {value: '0 8 * * ?'}});
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(updateAgentChannelMutate).toHaveBeenCalledWith(
            {
                input: {
                    id: 'schedule-1',
                    parameters: {
                        cronExpression: '0 8 * * ?',
                        expression: '0 8 * * ?',
                        frequencyKind: 'CUSTOM_CRON',
                        name: '',
                        prompt: 'Summarize yesterday',
                        timezone: 'UTC',
                    },
                },
            },
            {onSuccess: expect.any(Function)}
        );
    });

    it('refuses a cron expression the scheduler cannot run and explains it while it is typed', async () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentScheduleCard agentId="agent-1" channels={[scheduleChannel] as any} />);

        await userEvent.click(screen.getByRole('button', {name: /edit/i}));

        fireEvent.change(screen.getByLabelText('Cron expression'), {target: {value: '* * * * *'}});

        expect(screen.getByText(/must be \?, for example "\* \* \* \* \?"/)).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(updateAgentChannelMutate).not.toHaveBeenCalled();

        fireEvent.change(screen.getByLabelText('Cron expression'), {target: {value: '* * * * ?'}});

        expect(screen.queryByText(/must be \?, for example/)).not.toBeInTheDocument();
    });

    it('deletes a schedule channel', async () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentScheduleCard agentId="agent-1" channels={[scheduleChannel] as any} />);

        const scheduleRow = screen.getByRole('listitem', {name: 'Schedule'});

        await userEvent.click(within(scheduleRow).getByRole('button', {name: /delete/i}));

        expect(deleteAgentChannelMutate).toHaveBeenCalledWith({id: 'schedule-1'});
    });

    it('ignores channels that are not schedules', () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentScheduleCard agentId="agent-1" channels={[scheduleChannel, slackChannel] as any} />);

        expect(screen.getAllByRole('listitem')).toHaveLength(1);
    });

    it('renders a picker-built schedule in words rather than as its cron expression', () => {
        const channel = {
            ...scheduleChannel,
            parameters: {
                expression: '38 17 * * ?',
                frequencyKind: 'DAILY',
                name: 'Scheduled2',
                prompt: 'Summarize',
                timeOfDay: '17:38',
                timezone: 'UTC',
            },
        };

        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentScheduleCard agentId="agent-1" channels={[channel] as any} />);

        expect(screen.getByText('Daily at 17:38')).toBeInTheDocument();
        expect(screen.queryByText('38 17 * * ?')).not.toBeInTheDocument();
    });

    it('appends the timezone when it is not UTC, since a bare time is ambiguous', () => {
        const channel = {
            ...scheduleChannel,
            parameters: {
                expression: '38 17 * * ?',
                frequencyKind: 'DAILY',
                name: 'Scheduled2',
                timeOfDay: '17:38',
                timezone: 'Europe/Zagreb',
            },
        };

        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentScheduleCard agentId="agent-1" channels={[channel] as any} />);

        expect(screen.getByText('Daily at 17:38 (Europe/Zagreb)')).toBeInTheDocument();
    });

    it('falls back to the raw expression for a hand-written cron', () => {
        const channel = {
            ...scheduleChannel,
            parameters: {expression: '*/5 8-17 * * MON-FRI', name: 'Scheduled2', timezone: 'UTC'},
        };

        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentScheduleCard agentId="agent-1" channels={[channel] as any} />);

        expect(screen.getByText('*/5 8-17 * * MON-FRI')).toBeInTheDocument();
    });
});
