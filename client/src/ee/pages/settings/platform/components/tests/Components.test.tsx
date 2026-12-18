import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, resetAll, screen} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import Components from '../Components';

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

vi.mock('@/ee/pages/settings/platform/component-policies/components/ComponentVisibilityTab', () => ({
    default: () => null,
}));

vi.mock('@/ee/pages/settings/platform/api-connectors/components/ApiConnectorEndpointDetailPanel', () => ({
    default: () => <div data-testid="endpoint-detail-panel" />,
}));

const renderComponents = (tab: 'api-connectors' | 'component-visibility' | 'custom') =>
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
    it('shows an admin every tab, with Component Visibility and API Connectors marked as beta', () => {
        renderComponents('custom');

        expect(screen.getByRole('tab', {name: 'Component Visibility Beta'})).toBeInTheDocument();
        expect(screen.getByRole('tab', {name: 'Custom Components'})).toBeInTheDocument();
        expect(screen.getByRole('tab', {name: 'API Connectors Beta'})).toBeInTheDocument();
    });

    it('hides the API Connectors tab from a user who is not a tenant admin', () => {
        hoisted.isTenantAdmin = false;

        renderComponents('custom');

        expect(screen.getByRole('tab', {name: 'Custom Components'})).toBeInTheDocument();
        expect(screen.queryByRole('tab', {name: /API Connectors/})).not.toBeInTheDocument();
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

    it('offers no New Component menu on the Component Visibility tab', () => {
        renderComponents('component-visibility');

        expect(screen.queryByRole('button', {name: /New Component/})).not.toBeInTheDocument();
    });

    it('renders the redesigned lists in the tabs when the redesigned lists flag is enabled', () => {
        enableFlags('ff-7980');
        hoisted.mockUseCustomComponentsQuery.mockReturnValue({data: undefined, error: null, isLoading: true});

        renderComponents('custom');

        expect(screen.getByLabelText('Loading custom components')).toBeInTheDocument();
        expect(hoisted.mockUseCustomComponentsQuery).toHaveBeenCalledWith(undefined, {enabled: false});
    });

    it('renders the redesigned API connectors list in its tab when the redesigned lists flag is enabled', () => {
        enableFlags('ff-7980');
        hoisted.mockUseApiConnectorsQuery.mockReturnValue({data: undefined, error: null, isLoading: true});

        renderComponents('api-connectors');

        expect(screen.getByLabelText('Loading API connectors')).toBeInTheDocument();
        expect(screen.getByTestId('endpoint-detail-panel')).toBeInTheDocument();
    });

    it('keeps the current lists when the redesigned lists flag is disabled', () => {
        enableFlags();

        renderComponents('custom');

        expect(screen.getByText('No Custom Components')).toBeInTheDocument();
        expect(hoisted.mockUseCustomComponentsQuery).toHaveBeenCalledWith(undefined, {enabled: true});
    });
});
