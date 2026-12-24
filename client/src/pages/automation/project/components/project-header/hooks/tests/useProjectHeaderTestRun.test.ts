import {describeLostTestRun} from '@/shared/hooks/tests/describeLostTestRun';
import {describeTestRunControls} from '@/shared/hooks/tests/describeTestRunControls';
import {describeTestRunGuard} from '@/shared/hooks/tests/describeTestRunGuard';
import {createTestQueryClientWrapper} from '@/shared/util/test-utils';
import {renderHook} from '@testing-library/react';
import {RefObject} from 'react';
import {PanelImperativeHandle} from 'react-resizable-panels';
import {describe, vi} from 'vitest';

import {useProjectHeader} from '../useProjectHeader';

const blocker = vi.hoisted(() => ({proceed: vi.fn(), reset: vi.fn(), state: 'unblocked'}));

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({captureProjectPublished: vi.fn(), captureProjectWorkflowTested: vi.fn()}),
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    ProjectKeys: {},
    useGetProjectQuery: () => ({data: {id: 42}}),
    useGetWorkspaceProjectsQuery: () => ({data: []}),
}));

vi.mock('@/shared/queries/automation/projectWorkflows.queries', () => ({
    useGetProjectVersionWorkflowsQuery: () => ({data: []}),
    useGetProjectWorkflowsQuery: () => ({data: []}),
}));

vi.mock('@/shared/mutations/automation/projects.mutations', () => ({
    usePublishProjectMutation: () => ({isPending: false, mutate: vi.fn()}),
}));

vi.mock('react-router-dom', () => ({
    useBlocker: () => ({...blocker}),
    useLoaderData: () => undefined,
    useNavigate: () => vi.fn(),
    useSearchParams: () => [new URLSearchParams('')],
}));

const useHeader = (bottomResizablePanelRef: RefObject<PanelImperativeHandle | null> = {current: null}) =>
    useProjectHeader({bottomResizablePanelRef, projectId: 42});

const renderHeader = () => renderHook(() => useHeader(), {wrapper: createTestQueryClientWrapper()});

describe('useProjectHeader', () => {
    describeTestRunControls(renderHeader);
    describeLostTestRun(renderHeader);
    describeTestRunGuard(useHeader, blocker);
});
