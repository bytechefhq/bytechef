import {render, screen} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import AutomationProjectConfigurationDialogWorkflowsStep from '../AutomationProjectConfigurationDialogWorkflowsStep';
import {ConfigurationDialogWorkflowI} from '../automationProjectConfigurationDialog-utils';

vi.mock('../AutomationProjectConfigurationDialogWorkflowsStepItem', () => ({
    default: ({workflow}: {workflow: ConfigurationDialogWorkflowI}) => <div>{`workflow:${workflow.label}`}</div>,
}));

describe('AutomationProjectConfigurationDialogWorkflowsStep', () => {
    it('lists workflows alphabetically by label', () => {
        const workflows: ConfigurationDialogWorkflowI[] = [
            {enabled: true, label: 'Setup leads sheet', workflowUuid: 'setup-uuid'},
            {enabled: true, label: 'Connection check', workflowUuid: 'connection-uuid'},
            {enabled: true, label: 'archive old leads', workflowUuid: 'archive-uuid'},
        ];

        render(
            <AutomationProjectConfigurationDialogWorkflowsStep
                isLoading={false}
                onWorkflowDraftChange={vi.fn()}
                workflowDrafts={{}}
                workflows={workflows}
            />
        );

        const renderedLabels = screen.getAllByText(/^workflow:/).map((element) => element.textContent);

        expect(renderedLabels).toEqual([
            'workflow:archive old leads',
            'workflow:Connection check',
            'workflow:Setup leads sheet',
        ]);
    });

    it('hides workflows whose label does not contain the filter query, ignoring case, but keeps them mounted', () => {
        const workflows: ConfigurationDialogWorkflowI[] = [
            {enabled: true, label: 'HNB FI CSV', workflowUuid: 'fetch-uuid'},
            {enabled: true, label: 'Auto Respond', workflowUuid: 'respond-uuid'},
        ];

        render(
            <AutomationProjectConfigurationDialogWorkflowsStep
                filterQuery="  hnb fi "
                isLoading={false}
                onWorkflowDraftChange={vi.fn()}
                workflowDrafts={{}}
                workflows={workflows}
            />
        );

        expect(screen.getByText('workflow:HNB FI CSV')).toBeVisible();
        expect(screen.getByText('workflow:Auto Respond')).not.toBeVisible();
        expect(screen.queryByText(/No workflow matches/)).not.toBeInTheDocument();
    });

    it('tells the user when no workflow matches the filter query', () => {
        const workflows: ConfigurationDialogWorkflowI[] = [
            {enabled: true, label: 'Auto Respond', workflowUuid: 'respond-uuid'},
        ];

        render(
            <AutomationProjectConfigurationDialogWorkflowsStep
                filterQuery="invoice"
                isLoading={false}
                onWorkflowDraftChange={vi.fn()}
                workflowDrafts={{}}
                workflows={workflows}
            />
        );

        expect(screen.getByText('No workflow matches "invoice".')).toBeInTheDocument();
        expect(screen.getByText('workflow:Auto Respond')).not.toBeVisible();
    });
});
