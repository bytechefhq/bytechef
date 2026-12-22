import {describeLostTestRun} from '@/shared/hooks/tests/describeLostTestRun';
import {describeTestRunControls} from '@/shared/hooks/tests/describeTestRunControls';
import {describeTestRunGuard} from '@/shared/hooks/tests/describeTestRunGuard';
import {createTestQueryClientWrapper} from '@/shared/util/test-utils';
import {renderHook} from '@testing-library/react';
import {RefObject} from 'react';
import {PanelImperativeHandle} from 'react-resizable-panels';
import {describe, vi} from 'vitest';

import {useAutomationEditorHeader} from '../useAutomationEditorHeader';

const blocker = vi.hoisted(() => ({proceed: vi.fn(), reset: vi.fn(), state: 'unblocked'}));

vi.mock('@/shared/middleware/graphql', () => ({
    useAutomationProjectVersionWorkflowChangesQuery: () => ({data: undefined, refetch: vi.fn()}),
    useAutomationProjectsQuery: () => ({data: {automationProjects: []}}),
    usePublishAutomationProjectMutation: () => ({isPending: false, mutate: vi.fn()}),
}));

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({captureProjectWorkflowTested: vi.fn()}),
}));

vi.mock('react-router-dom', () => ({
    useBlocker: () => ({...blocker}),
    useNavigate: () => vi.fn(),
    useSearchParams: () => [new URLSearchParams('')],
}));

const useHeader = (bottomResizablePanelRef: RefObject<PanelImperativeHandle | null> = {current: null}) =>
    useAutomationEditorHeader({bottomResizablePanelRef, projectId: 'project-1'});

const renderHeader = () => renderHook(() => useHeader(), {wrapper: createTestQueryClientWrapper()});

describe('useAutomationEditorHeader', () => {
    describeTestRunControls(renderHeader);
    describeLostTestRun(renderHeader);
    describeTestRunGuard(useHeader, blocker);
});
