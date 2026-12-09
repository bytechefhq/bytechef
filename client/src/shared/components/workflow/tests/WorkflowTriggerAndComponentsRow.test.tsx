import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import WorkflowTriggerAndComponentsRow from '@/shared/components/workflow/WorkflowTriggerAndComponentsRow';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {useGetComponentDefinitionQueryMock} = vi.hoisted(() => ({
    useGetComponentDefinitionQueryMock: vi.fn(),
}));

vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    useGetComponentDefinitionQuery: useGetComponentDefinitionQueryMock,
}));

const workflowComponentDefinitions = {
    googleMail: {icon: '<svg />', name: 'googleMail', title: 'Gmail'},
    openAi: {icon: '<svg />', name: 'openAi', title: 'OpenAI'},
    slack: {icon: '<svg />', name: 'slack', title: 'Slack'},
};

const renderRow = (
    workflow: Parameters<typeof WorkflowTriggerAndComponentsRow>[0]['workflow'],
    fitToWidth?: boolean,
    truncateTriggerLabel?: boolean
) =>
    render(
        <TooltipProvider>
            <WorkflowTriggerAndComponentsRow
                filteredComponentNames={['googleMail', 'slack', 'openAi']}
                fitToWidth={fitToWidth}
                truncateTriggerLabel={truncateTriggerLabel}
                workflow={workflow}
                workflowComponentDefinitions={workflowComponentDefinitions}
                workflowTaskDispatcherDefinitions={{}}
            />
        </TooltipProvider>
    );

describe('WorkflowTriggerAndComponentsRow', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        useGetComponentDefinitionQueryMock.mockReturnValue({data: undefined});
    });

    it('labels the trigger with the title from its definition', () => {
        useGetComponentDefinitionQueryMock.mockReturnValue({
            data: {triggers: [{description: 'Runs when a new email arrives', name: 'newEmail', title: 'New Email'}]},
        });

        renderRow({
            triggers: [{type: 'googleMail/v1/newEmail'}],
            workflowTriggerComponentNames: ['googleMail'],
        });

        expect(screen.getByText('New Email')).toBeInTheDocument();
    });

    it('falls back to the workflow trigger label when the definition has no matching trigger', () => {
        renderRow({
            triggers: [{label: 'Manual', type: 'manual/v1/manual'}],
            workflowTriggerComponentNames: ['manual'],
        });

        expect(screen.getByText('Manual')).toBeInTheDocument();
    });

    it('names the component when the trigger carries no label of its own', () => {
        renderRow({
            triggers: [{type: 'slack/v1/newMessage'}],
            workflowTriggerComponentNames: ['slack'],
        });

        expect(screen.getByText('Slack')).toBeInTheDocument();
    });

    it('leaves the trigger out of the component icons', () => {
        renderRow({
            triggers: [{label: 'Manual', type: 'manual/v1/manual'}],
            workflowTriggerComponentNames: ['manual'],
        });

        expect(screen.getAllByLabelText('Workflow component icon')).toHaveLength(2);
    });

    it('shows a workflow without a trigger as a manual one, like the editor does', () => {
        renderRow({triggers: [], workflowTriggerComponentNames: []});

        expect(screen.getByText('Manual')).toBeInTheDocument();
        expect(useGetComponentDefinitionQueryMock).toHaveBeenCalledWith(
            {componentName: 'manual', componentVersion: 1},
            true
        );
        expect(screen.getAllByLabelText('Workflow component icon')).toHaveLength(3);
    });

    it('shows a workflow without a trigger as a manual one when the server names its trigger component manual', () => {
        renderRow({triggers: [], workflowTriggerComponentNames: ['manual']});

        expect(screen.getByText('Manual')).toBeInTheDocument();
        expect(useGetComponentDefinitionQueryMock).toHaveBeenCalledWith(
            {componentName: 'manual', componentVersion: 1},
            true
        );
    });

    it('shows no trigger when the workflow does not carry its triggers', () => {
        renderRow({});

        expect(screen.queryByText('Manual')).not.toBeInTheDocument();
        expect(screen.getAllByLabelText('Workflow component icon')).toHaveLength(3);
    });

    it('lets a long trigger label truncate when the row fits to its width', () => {
        renderRow(
            {
                triggers: [{label: 'Auto Respond with HTTP 200 Status', type: 'webhook/v1/autoRespondWithHTTP200'}],
                workflowTriggerComponentNames: ['webhook'],
            },
            true
        );

        const label = screen.getByText('Auto Respond with HTTP 200 Status');

        expect(label).toHaveClass('truncate');
        expect(label.closest('.min-w-0')).not.toBeNull();
    });

    it('shows the full trigger label on hover when the row fits to its width', async () => {
        renderRow(
            {
                triggers: [{label: 'Auto Respond with HTTP 200 Status', type: 'webhook/v1/autoRespondWithHTTP200'}],
                workflowTriggerComponentNames: ['webhook'],
            },
            true
        );

        await userEvent.hover(screen.getByText('Auto Respond with HTTP 200 Status'));

        const tooltip = await screen.findByRole('tooltip');

        expect(tooltip).toHaveTextContent('Auto Respond with HTTP 200 Status');
    });

    it('shows the full trigger label and its description on hover when the row fits to its width', async () => {
        useGetComponentDefinitionQueryMock.mockReturnValue({
            data: {triggers: [{description: 'Runs when a new email arrives', name: 'newEmail', title: 'New Email'}]},
        });

        renderRow(
            {
                triggers: [{type: 'googleMail/v1/newEmail'}],
                workflowTriggerComponentNames: ['googleMail'],
            },
            true
        );

        await userEvent.hover(screen.getByText('New Email'));

        const tooltip = await screen.findByRole('tooltip');

        expect(tooltip).toHaveTextContent('New Email');
        expect(tooltip).toHaveTextContent('Runs when a new email arrives');
    });

    it('truncates a long trigger label and shows it whole on hover when only the label may shrink', async () => {
        renderRow(
            {
                triggers: [{label: 'Auto Respond with HTTP 200 Status', type: 'webhook/v1/autoRespondWithHTTP200'}],
                workflowTriggerComponentNames: ['webhook'],
            },
            false,
            true
        );

        const label = screen.getByText('Auto Respond with HTTP 200 Status');

        expect(label).toHaveClass('truncate');
        expect(label.closest('.min-w-0')).not.toBeNull();

        await userEvent.hover(label);

        const tooltip = await screen.findByRole('tooltip');

        expect(tooltip).toHaveTextContent('Auto Respond with HTTP 200 Status');
    });

    it('keeps the trigger label whole when the row does not fit to its width', () => {
        renderRow({
            triggers: [{label: 'Auto Respond with HTTP 200 Status', type: 'webhook/v1/autoRespondWithHTTP200'}],
            workflowTriggerComponentNames: ['webhook'],
        });

        expect(screen.getByText('Auto Respond with HTTP 200 Status')).not.toHaveClass('truncate');
    });
});
