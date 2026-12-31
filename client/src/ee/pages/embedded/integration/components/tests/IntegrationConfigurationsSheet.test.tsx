import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import IntegrationConfigurationsSheet from '@/ee/pages/embedded/integration/components/IntegrationConfigurationsSheet';
import {Integration, IntegrationInstanceConfiguration} from '@/ee/shared/middleware/embedded/configuration';
import {featureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {NEW_LAYOUT_FEATURE_FLAG, useNewLayoutStore} from '@/shared/stores/useNewLayoutStore';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    configurationsQuery: vi.fn(),
    navigate: vi.fn(),
    panelProps: vi.fn(),
    refetch: vi.fn(),
}));

vi.mock('react-router-dom', async (importOriginal) => ({
    ...(await importOriginal<typeof import('react-router-dom')>()),
    useNavigate: () => hoisted.navigate,
}));

vi.mock('@/ee/shared/queries/embedded/integrationInstanceConfigurations.queries', () => ({
    useGetIntegrationInstanceConfigurationsQuery: (filters: unknown, enabled: boolean) => {
        hoisted.configurationsQuery(filters, enabled);

        return {isFetching: false, refetch: hoisted.refetch};
    },
}));

vi.mock(
    '@/ee/pages/embedded/integration-instance-configurations/components/IntegrationInstanceConfigurationsPanel',
    () => ({
        default: (props: {
            enabled: boolean;
            integration: Integration;
            renderConfigurations?: (configurations: IntegrationInstanceConfiguration[], context: object) => ReactNode;
        }) => {
            hoisted.panelProps(props);

            return (
                <div>
                    <span>{`Configurations of ${props.integration.name}`}</span>

                    {props.renderConfigurations?.(
                        [{id: 1, name: 'Production'} as IntegrationInstanceConfiguration],
                        {}
                    )}
                </div>
            );
        },
    })
);

vi.mock('@/ee/pages/embedded/integrations2/components/IntegrationConfigurationRows', () => ({
    default: ({configurations, embedded}: {configurations: IntegrationInstanceConfiguration[]; embedded?: boolean}) => (
        <ul data-embedded={String(embedded)} data-testid="redesigned-configuration-rows">
            {configurations.map((configuration) => (
                <li key={configuration.id}>{configuration.name}</li>
            ))}
        </ul>
    ),
}));

const onSheetOpenChange = vi.fn();

const integration = {id: 5, name: 'Gmail'} as Integration;

const renderIntegrationConfigurationsSheet = () =>
    render(
        <TooltipProvider>
            <IntegrationConfigurationsSheet integration={integration} onSheetOpenChange={onSheetOpenChange} sheetOpen />
        </TooltipProvider>
    );

describe('IntegrationConfigurationsSheet', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        featureFlagsStore.setState({featureFlags: {[NEW_LAYOUT_FEATURE_FLAG]: false}, loadingFlags: {}});
        useNewLayoutStore.setState({enabled: false, optedOut: false});
    });

    it('leaves the original configuration list in place while the new layout is off', () => {
        renderIntegrationConfigurationsSheet();

        expect(screen.queryByTestId('redesigned-configuration-rows')).not.toBeInTheDocument();
    });

    it('draws the redesigned configuration rows while the new layout is on', () => {
        useNewLayoutStore.setState({enabled: true});

        renderIntegrationConfigurationsSheet();

        const configurationRows = screen.getByTestId('redesigned-configuration-rows');

        expect(configurationRows).toHaveTextContent('Production');
        expect(configurationRows).toHaveAttribute('data-embedded', 'false');
    });

    it('shows the development configurations of the integration', () => {
        renderIntegrationConfigurationsSheet();

        expect(screen.getByText('Integration Configurations')).toBeInTheDocument();
        expect(screen.getByText('Configurations of Gmail')).toBeInTheDocument();
        expect(hoisted.panelProps).toHaveBeenCalledWith({enabled: true, integration});
        expect(hoisted.configurationsQuery).toHaveBeenCalledWith({environmentId: 0, integrationId: 5}, true);
    });

    it('refetches the configurations from the refresh button', async () => {
        renderIntegrationConfigurationsSheet();

        await userEvent.click(screen.getByRole('button', {name: 'Refresh integration configurations'}));

        expect(hoisted.refetch).toHaveBeenCalledTimes(1);
    });

    it('closes from the Close button', async () => {
        renderIntegrationConfigurationsSheet();

        const footerCloseButton = screen
            .getAllByRole('button', {name: 'Close'})
            .find((button) => button.textContent === 'Close');

        await userEvent.click(footerCloseButton!);

        expect(onSheetOpenChange).toHaveBeenCalledWith(false);
        expect(hoisted.navigate).not.toHaveBeenCalled();
    });

    it('offers only Close in the footer, without a link to the configurations page', () => {
        renderIntegrationConfigurationsSheet();

        expect(screen.queryByRole('button', {name: 'Open in Configurations'})).not.toBeInTheDocument();
    });
});
