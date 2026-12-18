import {Workflow} from '@/shared/middleware/platform/configuration';
import {render, screen, within} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import WorkflowTemplatePreview from '../WorkflowTemplatePreview';

const {useComponentDefinitionsMock, useTaskDispatcherDefinitionsMock} = vi.hoisted(() => ({
    useComponentDefinitionsMock: vi.fn(),
    useTaskDispatcherDefinitionsMock: vi.fn(),
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: useComponentDefinitionsMock,
}));

vi.mock('@/shared/queries/platform/taskDispatcherDefinitions.queries', () => ({
    useGetTaskDispatcherDefinitionsQuery: useTaskDispatcherDefinitionsMock,
}));

const workflow = {
    label: 'Sync contacts',
    tasks: [
        {
            name: 'condition_1',
            parameters: {caseFalse: [], caseTrue: [{name: 'slack_1', type: 'slack/v1/sendMessage'}]},
            type: 'condition/v1',
        },
    ],
    triggers: [],
} as Workflow;

describe('WorkflowTemplatePreview', () => {
    beforeEach(() => {
        useComponentDefinitionsMock.mockReturnValue({
            data: [{name: 'slack', title: 'Slack'}],
            error: null,
            isLoading: false,
        });

        useTaskDispatcherDefinitionsMock.mockReturnValue({
            data: [{name: 'condition', title: 'If/Else'}],
            error: null,
            isLoading: false,
        });
    });

    it('draws the steps of the workflow with the titles of their apps and the paths between them', () => {
        render(<WorkflowTemplatePreview workflow={workflow} />);

        const preview = screen.getByRole('region', {name: 'Steps of Sync contacts'});

        expect(
            within(preview)
                .getAllByRole('listitem')
                .map((step) => step.textContent)
        ).toEqual(['ManualTrigger', 'If/Else', 'Send messageSlack']);

        expect(within(preview).getByText('True')).toBeInTheDocument();
        expect(within(preview).getByText('False')).toBeInTheDocument();
    });

    it('draws only the trigger of a workflow without steps', () => {
        render(<WorkflowTemplatePreview workflow={{...workflow, tasks: []}} />);

        expect(screen.getAllByRole('listitem')).toHaveLength(1);
    });

    it('draws nothing while the definitions are still loading', () => {
        useComponentDefinitionsMock.mockReturnValue({data: undefined, error: null, isLoading: true});

        render(<WorkflowTemplatePreview workflow={workflow} />);

        expect(screen.queryByRole('region')).not.toBeInTheDocument();
    });

    it('draws nothing when the definitions could not be loaded', () => {
        useTaskDispatcherDefinitionsMock.mockReturnValue({
            data: undefined,
            error: new Error('Server unavailable'),
            isLoading: false,
        });

        render(<WorkflowTemplatePreview workflow={workflow} />);

        expect(screen.queryByRole('region')).not.toBeInTheDocument();
    });
});
