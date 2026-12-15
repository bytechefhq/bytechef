import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {fireEvent, render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useWorkflowExecutionSheetStore from '../../../stores/useWorkflowExecutionSheetStore';
import WorkflowExecutionSheet from '../WorkflowExecutionSheet';

const {applicationInfoState, queryState} = vi.hoisted(() => ({
    applicationInfoState: {copilotEnabled: false},
    queryState: {workflowExecution: undefined as unknown},
}));

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    useApplicationInfoStore: (selector: (state: unknown) => unknown) =>
        selector({ai: {copilot: {enabled: applicationInfoState.copilotEnabled}}}),
}));

vi.mock('@/shared/components/copilot/CopilotPanel', () => ({
    default: ({open}: {open: boolean}) => (open ? <div>Copilot panel</div> : null),
}));

vi.mock('@/ee/shared/queries/embedded/workflowExecutions.queries', () => ({
    useGetIntegrationWorkflowExecutionQuery: () => ({data: queryState.workflowExecution, isLoading: false}),
}));

vi.mock('../WorkflowExecutionDetail', () => ({
    default: ({workflowExecutionId}: {workflowExecutionId: number}) => (
        <div>{`Execution details ${workflowExecutionId}`}</div>
    ),
}));

const renderSheet = (workflowExecution?: object) => {
    queryState.workflowExecution = workflowExecution;

    return render(
        <TooltipProvider>
            <WorkflowExecutionSheet />
        </TooltipProvider>
    );
};

describe('embedded WorkflowExecutionSheet', () => {
    beforeEach(() => {
        applicationInfoState.copilotEnabled = false;
        queryState.workflowExecution = undefined;

        useWorkflowExecutionSheetStore.setState({workflowExecutionId: 1, workflowExecutionSheetOpen: true});
    });

    it('shows the integration version after the workflow in the header', () => {
        renderSheet({
            id: 1,
            integration: {name: 'HubSpot'},
            integrationInstanceConfiguration: {integrationVersion: 2},
            job: {id: '1', status: 'COMPLETED'},
            workflow: {label: 'Sync contacts'},
        });

        expect(document.querySelector('header')).toHaveTextContent('HubSpot /Sync contacts/ V2');
        expect(document.body).toHaveTextContent('Execution details 1');
    });

    it('shows no version when the instance configuration has none', () => {
        renderSheet({
            id: 1,
            integration: {name: 'HubSpot'},
            integrationInstanceConfiguration: {},
            job: {id: '1', status: 'COMPLETED'},
            workflow: {label: 'Sync contacts'},
        });

        expect(document.querySelector('header')).toHaveTextContent('HubSpot /Sync contacts');
        expect(document.querySelector('header')).not.toHaveTextContent('/ V');
    });

    it('hides the Copilot button while the Copilot is disabled', () => {
        renderSheet({id: 1, integration: {name: 'HubSpot'}, job: {id: '1'}, workflow: {label: 'Sync contacts'}});

        expect(screen.queryByRole('button', {name: 'Open Copilot panel'})).not.toBeInTheDocument();
    });

    it('opens the Copilot panel beside the execution', () => {
        applicationInfoState.copilotEnabled = true;

        renderSheet({id: 1, integration: {name: 'HubSpot'}, job: {id: '1'}, workflow: {label: 'Sync contacts'}});

        fireEvent.click(screen.getByRole('button', {name: 'Open Copilot panel'}));

        expect(screen.getByText('Copilot panel')).toBeInTheDocument();
        expect(screen.getByText('Execution details 1')).toBeInTheDocument();
    });

    it('disables the Copilot button when the workflow execution could not be loaded', () => {
        applicationInfoState.copilotEnabled = true;

        renderSheet();

        const copilotButton = screen.getByRole('button', {name: 'Open Copilot panel'});

        expect(copilotButton).toBeDisabled();

        fireEvent.click(copilotButton);

        expect(screen.queryByText('Copilot panel')).not.toBeInTheDocument();
    });

    it('disables the Copilot button while the Copilot panel is open', () => {
        applicationInfoState.copilotEnabled = true;

        renderSheet({id: 1, integration: {name: 'HubSpot'}, job: {id: '1'}, workflow: {label: 'Sync contacts'}});

        const copilotButton = screen.getByRole('button', {name: 'Open Copilot panel'});

        expect(copilotButton).toBeEnabled();

        fireEvent.click(copilotButton);

        expect(copilotButton).toBeDisabled();
    });
});
