import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, resetAll, screen} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import Components from './Components';

const hoisted = vi.hoisted(() => ({
    isTenantAdmin: true,
    mockIsFeatureFlagEnabled: vi.fn(),
    mockUseApiConnectorsQuery: vi.fn(),
    mockUseCustomComponentsQuery: vi.fn(),
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({
    useIsTenantAdmin: () => hoisted.isTenantAdmin,
}));

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql');

    return {
        ...actual,
        useApiConnectorsQuery: hoisted.mockUseApiConnectorsQuery,
        useCustomComponentsQuery: hoisted.mockUseCustomComponentsQuery,
    };
});

vi.mock('@/shared/stores/useFeatureFlagsStore', () => ({
    useFeatureFlagsStore: () => hoisted.mockIsFeatureFlagEnabled,
}));

vi.mock('@/ee/pages/settings/platform/api-connectors/components/ApiConnectorEndpointDetailPanel', () => ({
    default: () => <div data-testid="endpoint-detail-panel" />,
}));

const renderComponents = (tab: 'api-connectors' | 'custom') =>
    render(
        <TooltipProvider>
            <MemoryRouter initialEntries={[`/settings/components/${tab}`]}>
                <Components tab={tab} />
            </MemoryRouter>
        </TooltipProvider>
    );

const enableFlags = (...flags: string[]) =>
    hoisted.mockIsFeatureFlagEnabled.mockImplementation((flag: string) => flags.includes(flag));

beforeEach(() => {
    hoisted.isTenantAdmin = true;
    hoisted.mockIsFeatureFlagEnabled.mockReturnValue(true);
    hoisted.mockUseApiConnectorsQuery.mockReturnValue({data: {apiConnectors: []}, error: null, isLoading: false});
    hoisted.mockUseCustomComponentsQuery.mockReturnValue({data: {customComponents: []}, error: null, isLoading: false});
});

afterEach(() => {
    resetAll();
});

describe('Components', () => {
    it('renders both tabs when the API connectors feature flag is enabled', () => {
        renderComponents('custom');

        expect(screen.getByRole('tab', {name: 'Component Visibility'})).toBeInTheDocument();
        expect(screen.getByRole('tab', {name: 'Custom Components'})).toBeInTheDocument();
        expect(screen.getByRole('tab', {name: 'API Connectors'})).toBeInTheDocument();
    });

    it('hides the API Connectors tab when the API connectors feature flag is disabled', () => {
        hoisted.mockIsFeatureFlagEnabled.mockReturnValue(false);

        renderComponents('custom');

        expect(screen.getByRole('tab', {name: 'Custom Components'})).toBeInTheDocument();
        expect(screen.queryByRole('tab', {name: 'API Connectors'})).not.toBeInTheDocument();
    });

    it('hides the API Connectors tab from a user who is not a tenant admin', () => {
        hoisted.isTenantAdmin = false;

        renderComponents('custom');

        expect(screen.getByRole('tab', {name: 'Custom Components'})).toBeInTheDocument();
        expect(screen.queryByRole('tab', {name: 'API Connectors'})).not.toBeInTheDocument();
    });

    it('shows the custom components empty state on the custom tab', () => {
        renderComponents('custom');

        expect(screen.getByText('No Custom Components')).toBeInTheDocument();
    });

    it('shows the API connectors empty state and endpoint panel on the api-connectors tab', () => {
        renderComponents('api-connectors');

        expect(screen.getByText('No API Connectors')).toBeInTheDocument();
        expect(screen.getByTestId('endpoint-detail-panel')).toBeInTheDocument();
    });

    it('renders the shared New Component menu in the header', () => {
        renderComponents('custom');

        expect(screen.getAllByRole('button', {name: /New Component/})).not.toHaveLength(0);
    });

    it('renders the redesigned lists in the tabs when the redesigned lists flag is enabled', () => {
        enableFlags('ff-207', 'ff-7980');
        hoisted.mockUseCustomComponentsQuery.mockReturnValue({data: undefined, error: null, isLoading: true});

        renderComponents('custom');

        expect(screen.getByLabelText('Loading custom components')).toBeInTheDocument();
        expect(hoisted.mockUseCustomComponentsQuery).toHaveBeenCalledWith(undefined, {enabled: false});
    });

    it('renders the redesigned API connectors list in its tab when the redesigned lists flag is enabled', () => {
        enableFlags('ff-207', 'ff-7980');
        hoisted.mockUseApiConnectorsQuery.mockReturnValue({data: undefined, error: null, isLoading: true});

        renderComponents('api-connectors');

        expect(screen.getByLabelText('Loading API connectors')).toBeInTheDocument();
        expect(screen.getByTestId('endpoint-detail-panel')).toBeInTheDocument();
    });

    it('keeps the current lists when the redesigned lists flag is disabled', () => {
        enableFlags('ff-207');

        renderComponents('custom');

        expect(screen.getByText('No Custom Components')).toBeInTheDocument();
        expect(hoisted.mockUseCustomComponentsQuery).toHaveBeenCalledWith(undefined, {enabled: true});
    });
});
