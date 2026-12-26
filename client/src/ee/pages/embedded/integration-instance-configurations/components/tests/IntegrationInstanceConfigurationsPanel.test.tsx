import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import IntegrationInstanceConfigurationsPanel from '@/ee/pages/embedded/integration-instance-configurations/components/IntegrationInstanceConfigurationsPanel';
import {Integration, IntegrationInstanceConfiguration} from '@/ee/shared/middleware/embedded/configuration';
import {fireEvent, render, screen, within} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const ALL_SCOPES = ['INTEGRATION_INSTANCE_CONFIGURATION_CREATE', 'INTEGRATION_PUBLISH', 'WORKFLOW_EDIT'];

const hoisted = vi.hoisted(() => ({
    error: null as Error | null,
    grantedScopes: new Set<string>(),
    integrationInstanceConfigurations: [] as IntegrationInstanceConfiguration[] | undefined,
    isLoading: false,
    queryRequests: [] as Array<{enabled?: boolean; filters: unknown}>,
    refetch: vi.fn(),
}));

vi.mock('@/ee/shared/queries/embedded/integrationInstanceConfigurations.queries', () => ({
    useGetIntegrationInstanceConfigurationsQuery: (filters: unknown, enabled?: boolean) => {
        hoisted.queryRequests.push({enabled, filters});

        return {
            data: hoisted.integrationInstanceConfigurations,
            error: hoisted.error,
            isLoading: hoisted.isLoading,
            refetch: hoisted.refetch,
        };
    },
}));

vi.mock('@/shared/hooks/useHasEmbeddedScope', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/hooks/useHasEmbeddedScope')>()),
    useHasEmbeddedScope: (scope: string) => hoisted.grantedScopes.has(scope),
}));

vi.mock('@/ee/shared/queries/embedded/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({data: []}),
}));

vi.mock('@/ee/shared/queries/embedded/integrationInstanceConfigurationTags.queries', () => ({
    useGetIntegrationInstanceConfigurationTagsQuery: () => ({data: []}),
}));

vi.mock('@/shared/queries/platform/taskDispatcherDefinitions.queries', () => ({
    useGetTaskDispatcherDefinitionsQuery: () => ({data: []}),
}));

vi.mock(
    '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-list/IntegrationInstanceConfigurationList',
    () => ({
        default: ({
            expandAll,
            integrationInstanceConfigurations,
            showOpenInIntegration,
        }: {
            expandAll?: boolean;
            integrationInstanceConfigurations: IntegrationInstanceConfiguration[];
            showOpenInIntegration?: boolean;
        }) => (
            <ul
                data-expand-all={String(!!expandAll)}
                data-show-open-in-integration={String(!!showOpenInIntegration)}
                data-testid="integration-instance-configuration-list"
            >
                {integrationInstanceConfigurations.map((integrationInstanceConfiguration) => (
                    <li key={integrationInstanceConfiguration.id}>{integrationInstanceConfiguration.name}</li>
                ))}
            </ul>
        ),
    })
);

vi.mock(
    '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-dialog/IntegrationInstanceConfigurationDialog',
    () => ({
        default: ({
            integrationInstanceConfiguration,
            triggerNode,
        }: {
            integrationInstanceConfiguration: IntegrationInstanceConfiguration;
            triggerNode: React.ReactNode;
        }) => (
            <>
                {triggerNode}

                <span>{`Configuration dialog for integration ${integrationInstanceConfiguration.integrationId} in environment ${integrationInstanceConfiguration.environmentId}`}</span>
            </>
        ),
    })
);

vi.mock('@/ee/pages/embedded/integrations/components/IntegrationPublishDialog', () => ({
    default: ({integration}: {integration: Integration}) => (
        <div>{`Publish dialog for integration ${integration.id}`}</div>
    ),
}));

const integration = {
    componentName: 'asana',
    id: 7,
    lastIntegrationVersion: 2,
    lastPublishedDate: new Date(),
    multipleInstances: false,
    name: 'Asana',
} as Integration;

const renderPanel = (integrationOverrides: Partial<Integration> = {}) =>
    render(
        <TooltipProvider>
            <IntegrationInstanceConfigurationsPanel enabled integration={{...integration, ...integrationOverrides}} />
        </TooltipProvider>
    );

describe('IntegrationInstanceConfigurationsPanel', () => {
    beforeEach(() => {
        hoisted.error = null;
        hoisted.grantedScopes = new Set(ALL_SCOPES);
        hoisted.integrationInstanceConfigurations = [];
        hoisted.isLoading = false;
        hoisted.queryRequests = [];
        hoisted.refetch.mockReset();
    });

    it("loads only the integration's Development instance configurations", () => {
        renderPanel();

        expect(hoisted.queryRequests[0]).toEqual({enabled: true, filters: {environmentId: 0, integrationId: 7}});
    });

    it('lists the instance configurations sorted by name, expanded and with workflow links', () => {
        hoisted.integrationInstanceConfigurations = [
            {environmentId: 0, id: 2, integrationId: 7, integrationVersion: 1, name: 'Zeta'},
            {environmentId: 0, id: 1, integrationId: 7, integrationVersion: 1, name: 'Alpha'},
        ] as IntegrationInstanceConfiguration[];

        renderPanel();

        const list = screen.getByTestId('integration-instance-configuration-list');

        expect(list).toHaveAttribute('data-expand-all', 'true');
        expect(list).toHaveAttribute('data-show-open-in-integration', 'true');
        expect(list).toHaveTextContent('AlphaZeta');
    });

    it('hands the sorted configurations to a custom renderer instead of the list', () => {
        hoisted.integrationInstanceConfigurations = [
            {environmentId: 0, id: 2, integrationId: 7, integrationVersion: 1, name: 'Zeta'},
            {environmentId: 0, id: 1, integrationId: 7, integrationVersion: 1, name: 'Alpha'},
        ] as IntegrationInstanceConfiguration[];

        render(
            <TooltipProvider>
                <IntegrationInstanceConfigurationsPanel
                    enabled
                    integration={integration}
                    renderConfigurations={(configurations) => (
                        <p>{configurations.map((configuration) => configuration.name).join(', ')}</p>
                    )}
                />
            </TooltipProvider>
        );

        expect(screen.getByText('Alpha, Zeta')).toBeInTheDocument();
        expect(screen.queryByTestId('integration-instance-configuration-list')).not.toBeInTheDocument();
    });

    it('offers creating a Development configuration when there is none and the integration is published', () => {
        renderPanel();

        expect(screen.getByText('No configurations in Development')).toBeInTheDocument();
        expect(screen.getByText('Configuration dialog for integration 7 in environment 0')).toBeInTheDocument();
    });

    it('does not offer creating a configuration to a member who may not create one', () => {
        hoisted.grantedScopes.delete('INTEGRATION_INSTANCE_CONFIGURATION_CREATE');

        renderPanel();

        expect(screen.getByText('No configurations in Development')).toBeInTheDocument();
        expect(screen.queryByText(/Configuration dialog/)).not.toBeInTheDocument();
    });

    it('asks to publish the integration first when it has workflows but no published version', () => {
        renderPanel({integrationWorkflowIds: [1], lastPublishedDate: undefined});

        expect(screen.getByText('Publish the integration to configure it')).toBeInTheDocument();
        expect(screen.queryByText(/Configuration dialog/)).not.toBeInTheDocument();
    });

    it('opens the publish dialog from the empty state of an unpublished integration', () => {
        renderPanel({integrationWorkflowIds: [3], lastPublishedDate: undefined});

        expect(screen.queryByText('Publish dialog for integration 7')).not.toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: 'Publish'}));

        expect(screen.getByText('Publish dialog for integration 7')).toBeInTheDocument();
    });

    it('does not offer publishing to a member who may not publish the integration', () => {
        hoisted.grantedScopes.delete('INTEGRATION_PUBLISH');

        renderPanel({integrationWorkflowIds: [3], lastPublishedDate: undefined});

        expect(screen.getByText('Publish the integration to configure it')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Publish'})).not.toBeInTheDocument();
    });

    it('offers creating a configuration of an unpublished integration without workflows', () => {
        renderPanel({integrationWorkflowIds: [], lastPublishedDate: undefined});

        expect(screen.getByText('Configuration dialog for integration 7 in environment 0')).toBeInTheDocument();
        expect(screen.queryByText('Publish the integration to configure it')).not.toBeInTheDocument();
    });

    it('shows one skeleton card with a row per integration workflow while loading', () => {
        hoisted.integrationInstanceConfigurations = undefined;
        hoisted.isLoading = true;

        renderPanel({developmentConfigurationCount: 2, integrationWorkflowIds: [1, 2]});

        expect(screen.getAllByRole('status', {name: 'Loading configurations'})).toHaveLength(1);
        expect(within(screen.getByRole('list', {name: 'Loading workflows'})).getAllByRole('listitem')).toHaveLength(2);
        expect(screen.queryByText('No configurations in Development')).not.toBeInTheDocument();
    });

    it('shows a single skeleton card however many configurations are known', () => {
        hoisted.integrationInstanceConfigurations = undefined;
        hoisted.isLoading = true;

        renderPanel({developmentConfigurationCount: 7});

        expect(screen.getAllByRole('status', {name: 'Loading configurations'})).toHaveLength(1);
    });

    it('shows a skeleton card while loading when the configuration count is unknown', () => {
        hoisted.integrationInstanceConfigurations = undefined;
        hoisted.isLoading = true;

        renderPanel({developmentConfigurationCount: undefined});

        expect(screen.getAllByRole('status', {name: 'Loading configurations'})).toHaveLength(1);
    });

    it('shows no skeleton cards while loading when the integration is known to have no configurations', () => {
        hoisted.integrationInstanceConfigurations = undefined;
        hoisted.isLoading = true;

        renderPanel({developmentConfigurationCount: 0});

        expect(screen.queryByRole('status', {name: 'Loading configurations'})).not.toBeInTheDocument();
        expect(screen.queryByText('No configurations in Development')).not.toBeInTheDocument();
    });

    it('offers a retry when the instance configurations fail to load', () => {
        hoisted.error = new Error('failed');
        hoisted.integrationInstanceConfigurations = undefined;

        renderPanel();

        fireEvent.click(screen.getByRole('button', {name: 'Retry'}));

        expect(hoisted.refetch).toHaveBeenCalled();
    });
});
