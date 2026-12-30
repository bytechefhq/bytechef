import AgentScheduleQuestionChannelField, {
    QuestionChannelI,
} from '@/pages/automation/agents/components/detail/AgentScheduleQuestionChannelField';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {beforeAll, beforeEach, describe, expect, it, vi} from 'vitest';

beforeAll(() => {
    Element.prototype.hasPointerCapture = vi.fn(() => false);
    Element.prototype.scrollIntoView = vi.fn();
    Element.prototype.setPointerCapture = vi.fn();
    Element.prototype.releasePointerCapture = vi.fn();
});

const {submittedValues} = vi.hoisted(() => ({
    submittedValues: {current: {connectionId: null as string | null, parameters: {} as object}},
}));

vi.mock('@/shared/components/component-config/ComponentConfigDialog', () => ({
    default: ({
        onClose,
        onSubmit,
        picker,
        target,
    }: {
        onClose: () => void;
        onSubmit: (values: {connectionId: string | null; parameters: object}) => void;
        picker?: ReactNode;
        target?: {clusterElementName: string; componentName: string; componentVersion: number} | null;
    }) => (
        <div>
            {picker}

            {target && (
                <span data-testid="component-config-target">
                    {`${target.componentName}/v${target.componentVersion}/${target.clusterElementName}`}
                </span>
            )}

            <button onClick={() => onSubmit(submittedValues.current)} type="button">
                Save channel
            </button>

            <button onClick={onClose} type="button">
                Cancel channel
            </button>
        </div>
    ),
}));

const {workspaceState} = vi.hoisted(() => ({workspaceState: {currentWorkspaceId: 7 as number | undefined}}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: vi.fn((selector) => selector(workspaceState)),
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({
        data: [
            {name: 'infobip', title: 'Infobip', version: 1},
            {name: 'twilio', title: 'Twilio', version: 1},
        ],
    }),
}));

vi.mock('@/shared/queries/platform/clusterElementDefinitions.queries', () => ({
    useGetRootComponentClusterElementDefinitions: () => ({
        data: [
            {componentName: 'chat', componentVersion: 1, name: 'chatApprovalChannel', title: 'Chat'},
            {componentName: 'slack', componentVersion: 2, name: 'slackApprovalChannel', title: 'Slack'},
            {componentName: 'email', componentVersion: 1, name: 'emailApprovalChannel', title: 'Email'},
            {componentName: 'twilio', componentVersion: 1, name: 'smsApprovalChannel', title: 'SMS'},
            {componentName: 'infobip', componentVersion: 1, name: 'smsApprovalChannel', title: 'SMS'},
        ],
    }),
}));

const slackQuestionChannel: QuestionChannelI = {
    clusterElementName: 'slackApprovalChannel',
    componentName: 'slack',
    componentVersion: 2,
    connectionId: '7',
    parameters: {channel: 'C1'},
};

beforeEach(() => {
    submittedValues.current = {connectionId: null, parameters: {}};
    workspaceState.currentWorkspaceId = 7;
});

describe('AgentScheduleQuestionChannelField', () => {
    it('says the agent does not ask questions when no channel is chosen', () => {
        render(<AgentScheduleQuestionChannelField onChange={vi.fn()} questionChannel={null} />);

        expect(screen.getByRole('button', {name: 'Choose a channel'})).toBeInTheDocument();
        expect(screen.getByText('The agent does not ask questions in scheduled runs.')).toBeInTheDocument();
    });

    it('opens no channel dialog while no workspace is set', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        workspaceState.currentWorkspaceId = undefined;

        render(<AgentScheduleQuestionChannelField onChange={vi.fn()} questionChannel={null} />);

        await user.click(screen.getByRole('button', {name: 'Choose a channel'}));

        expect(screen.queryByRole('combobox', {name: 'Channel'})).not.toBeInTheDocument();
    });

    it('offers every approval channel except chat, with the provider of channels that share a title', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        render(<AgentScheduleQuestionChannelField onChange={vi.fn()} questionChannel={null} />);

        await user.click(screen.getByRole('button', {name: 'Choose a channel'}));
        await user.click(screen.getByRole('combobox', {name: 'Channel'}));

        expect(screen.getAllByRole('option').map((option) => option.textContent)).toEqual([
            'Email',
            'Infobip (SMS)',
            'Slack',
            'Twilio (SMS)',
        ]);
    });

    it('reports the chosen channel with its connection and parameters', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});
        const onChange = vi.fn();

        submittedValues.current = {connectionId: '7', parameters: {channel: 'C1'}};

        render(<AgentScheduleQuestionChannelField onChange={onChange} questionChannel={null} />);

        await user.click(screen.getByRole('button', {name: 'Choose a channel'}));
        await user.click(screen.getByRole('combobox', {name: 'Channel'}));
        await user.click(screen.getByRole('option', {name: 'Slack'}));
        await user.click(screen.getByRole('button', {name: 'Save channel'}));

        expect(onChange).toHaveBeenCalledWith(slackQuestionChannel);
    });

    it('shows the chosen channel with the wait it implies', () => {
        render(<AgentScheduleQuestionChannelField onChange={vi.fn()} questionChannel={slackQuestionChannel} />);

        expect(screen.getByText('Slack')).toBeInTheDocument();
        expect(
            screen.getByText('If the agent needs an answer, it asks here and the run waits up to 24 hours.')
        ).toBeInTheDocument();
    });

    it('edits the connection and parameters of the chosen channel', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});
        const onChange = vi.fn();

        submittedValues.current = {connectionId: '9', parameters: {channel: 'C2'}};

        render(<AgentScheduleQuestionChannelField onChange={onChange} questionChannel={slackQuestionChannel} />);

        await user.click(screen.getByRole('button', {name: 'Edit Slack channel'}));

        expect(screen.getByTestId('component-config-target')).toHaveTextContent('slack/v2/slackApprovalChannel');

        await user.click(screen.getByRole('button', {name: 'Save channel'}));

        expect(onChange).toHaveBeenCalledWith({
            ...slackQuestionChannel,
            connectionId: '9',
            parameters: {channel: 'C2'},
        });
    });

    it('removes the chosen channel', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});
        const onChange = vi.fn();

        render(<AgentScheduleQuestionChannelField onChange={onChange} questionChannel={slackQuestionChannel} />);

        await user.click(screen.getByRole('button', {name: 'Remove Slack channel'}));

        expect(onChange).toHaveBeenCalledWith(null);
    });
});
