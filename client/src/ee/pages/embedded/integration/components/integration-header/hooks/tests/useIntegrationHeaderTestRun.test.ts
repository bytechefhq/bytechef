import {describeLostTestRun} from '@/shared/hooks/tests/describeLostTestRun';
import {describeTestRunControls} from '@/shared/hooks/tests/describeTestRunControls';
import {createTestQueryClientWrapper} from '@/shared/util/test-utils';
import {renderHook} from '@testing-library/react';
import {describe, vi} from 'vitest';

import {useIntegrationHeader} from '../useIntegrationHeader';

vi.mock('@/ee/shared/queries/embedded/integrations.queries', () => ({
    IntegrationKeys: {},
    useGetIntegrationQuery: () => ({data: {id: 5}}),
    useGetIntegrationsQuery: () => ({data: []}),
}));

vi.mock('@/ee/shared/queries/embedded/integrationWorkflows.queries', () => ({
    useGetIntegrationVersionWorkflowsQuery: () => ({data: []}),
    useGetIntegrationWorkflowsQuery: () => ({data: []}),
}));

vi.mock('@/ee/shared/mutations/embedded/integrations.mutations', () => ({
    usePublishIntegrationMutation: () => ({isPending: false, mutate: vi.fn()}),
}));

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({captureIntegrationPublished: vi.fn(), captureIntegrationWorkflowTested: vi.fn()}),
}));

vi.mock('react-router-dom', () => ({
    useLoaderData: () => undefined,
    useNavigate: () => vi.fn(),
    useSearchParams: () => [new URLSearchParams('')],
}));

describe('useIntegrationHeader', () => {
    describeTestRunControls(() =>
        renderHook(() => useIntegrationHeader({bottomResizablePanelRef: {current: null}, integrationId: 5}), {
            wrapper: createTestQueryClientWrapper(),
        })
    );
    describeLostTestRun(() =>
        renderHook(() => useIntegrationHeader({bottomResizablePanelRef: {current: null}, integrationId: 5}), {
            wrapper: createTestQueryClientWrapper(),
        })
    );
});
