import IntegrationInstanceConfigurationList from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-list/IntegrationInstanceConfigurationList';
import {Integration, IntegrationInstanceConfiguration} from '@/ee/shared/middleware/embedded/configuration';
import {LIST_ARRIVAL_ATTRIBUTE} from '@/shared/hooks/useListArrival';
import {render, screen} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

vi.mock('@/shared/middleware/graphql', () => ({
    useMcpIntegrationInstanceConfigurationsQuery: () => ({data: undefined}),
}));

vi.mock(
    '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-list/IntegrationInstanceConfigurationListItem',
    () => ({
        default: ({integrationInstanceConfiguration}: {integrationInstanceConfiguration: {name: string}}) => (
            <div>{`${integrationInstanceConfiguration.name} header`}</div>
        ),
    })
);

vi.mock(
    '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-workflow-list/IntegrationInstanceConfigurationWorkflowList',
    () => ({
        default: ({
            integrationInstanceConfigurationId,
            showOpenInIntegration,
        }: {
            integrationInstanceConfigurationId: number;
            showOpenInIntegration?: boolean;
        }) => (
            <div>{`Workflows of ${integrationInstanceConfigurationId}${showOpenInIntegration ? ' with open links' : ''}`}</div>
        ),
    })
);

const integration = {componentName: 'asana', id: 1, multipleInstances: false, name: 'Asana'} as Integration;

const integrationInstanceConfigurations = [
    {environmentId: 0, id: 11, integrationId: 1, integrationVersion: 1, name: 'First'},
    {environmentId: 0, id: 12, integrationId: 1, integrationVersion: 1, name: 'Second'},
] as IntegrationInstanceConfiguration[];

const renderList = (expandAll?: boolean, showOpenInIntegration?: boolean, arrivedConfigurationId?: string) =>
    render(
        <IntegrationInstanceConfigurationList
            arrivedConfigurationId={arrivedConfigurationId}
            expandAll={expandAll}
            integration={integration}
            integrationInstanceConfigurations={integrationInstanceConfigurations}
            showOpenInIntegration={showOpenInIntegration}
            tags={[]}
        />
    );

describe('IntegrationInstanceConfigurationList', () => {
    it('keeps every instance configuration collapsed by default', () => {
        renderList();

        expect(screen.getByText('First header')).toBeInTheDocument();
        expect(screen.queryByText(/Workflows of/)).not.toBeInTheDocument();
    });

    it('expands every instance configuration when asked to expand all', () => {
        renderList(true);

        expect(screen.getByText('Workflows of 11')).toBeInTheDocument();
        expect(screen.getByText('Workflows of 12')).toBeInTheDocument();
    });

    it('passes the open-in-integration links down to the workflows', () => {
        renderList(true, true);

        expect(screen.getByText('Workflows of 11 with open links')).toBeInTheDocument();
    });

    it('expands and marks only the instance configuration the Command Bar picked', () => {
        const {container} = renderList(false, false, '12');

        expect(screen.getByText('Workflows of 12')).toBeInTheDocument();
        expect(screen.queryByText('Workflows of 11')).not.toBeInTheDocument();
        expect(container.querySelectorAll(`[${LIST_ARRIVAL_ATTRIBUTE}]`)).toHaveLength(1);
    });

    it('opens an instance configuration that arrives after the list rendered', () => {
        const {rerender} = renderList();

        rerender(
            <IntegrationInstanceConfigurationList
                arrivedConfigurationId="11"
                integration={integration}
                integrationInstanceConfigurations={integrationInstanceConfigurations}
                tags={[]}
            />
        );

        expect(screen.getByText('Workflows of 11')).toBeInTheDocument();
    });
});
