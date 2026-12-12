import {render, screen} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import IntegrationInstanceConfigurationWorkflowList from '../IntegrationInstanceConfigurationWorkflowList';

vi.mock('@/ee/shared/queries/embedded/integrationWorkflows.queries', () => ({
    useGetIntegrationVersionWorkflowsQuery: () => ({
        data: [{id: 'w1', label: 'Rate Ticket from Email'}],
        isLoading: false,
    }),
}));

vi.mock(
    '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-workflow-list/IntegrationInstanceConfigurationWorkflowListItem',
    () => ({
        default: ({workflow}: {workflow: {label: string}}) => <li>{workflow.label}</li>,
    })
);

const renderList = (hideTitle?: boolean) =>
    render(
        <IntegrationInstanceConfigurationWorkflowList
            componentDefinitions={[]}
            componentName="email"
            hideTitle={hideTitle}
            integrationId={1}
            integrationInstanceConfigurationId={2}
            integrationInstanceConfigurationWorkflows={[{workflowId: 'w1'}]}
            integrationVersion={1}
            taskDispatcherDefinitions={[]}
        />
    );

describe('IntegrationInstanceConfigurationWorkflowList', () => {
    it('titles the configured workflows', () => {
        renderList();

        expect(screen.getByRole('heading', {name: 'Workflows'})).toBeInTheDocument();
        expect(screen.getByText('Rate Ticket from Email')).toBeInTheDocument();
    });

    it('leaves the title out when asked to', () => {
        renderList(true);

        expect(screen.queryByRole('heading', {name: 'Workflows'})).not.toBeInTheDocument();
        expect(screen.getByText('Rate Ticket from Email')).toBeInTheDocument();
    });
});
