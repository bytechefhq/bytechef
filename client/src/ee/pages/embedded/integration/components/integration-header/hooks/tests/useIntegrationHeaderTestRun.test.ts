import {describeLostTestRun} from '@/shared/hooks/tests/describeLostTestRun';
import {describeTestRunControls} from '@/shared/hooks/tests/describeTestRunControls';
import {describeTestRunGuard} from '@/shared/hooks/tests/describeTestRunGuard';
import {createTestQueryClientWrapper} from '@/shared/util/test-utils';
import {renderHook} from '@testing-library/react';
import {RefObject} from 'react';
import {PanelImperativeHandle} from 'react-resizable-panels';
import {describe, vi} from 'vitest';

import {useIntegrationHeader} from '../useIntegrationHeader';

const blocker = vi.hoisted(() => ({proceed: vi.fn(), reset: vi.fn(), state: 'unblocked'}));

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
    useBlocker: () => ({...blocker}),
    useLoaderData: () => undefined,
    useNavigate: () => vi.fn(),
    useSearchParams: () => [new URLSearchParams('')],
}));

const useHeader = (bottomResizablePanelRef: RefObject<PanelImperativeHandle | null> = {current: null}) =>
    useIntegrationHeader({bottomResizablePanelRef, integrationId: 5});

const renderHeader = () => renderHook(() => useHeader(), {wrapper: createTestQueryClientWrapper()});

describe('useIntegrationHeader', () => {
    describeTestRunControls(renderHeader);
    describeLostTestRun(renderHeader);
    describeTestRunGuard(useHeader, blocker);
});
