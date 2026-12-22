import {describeStopBeforeStart} from '@/shared/hooks/tests/describeStopBeforeStart';
import {createTestQueryClientWrapper} from '@/shared/util/test-utils';
import {renderHook} from '@testing-library/react';
import {describe, vi} from 'vitest';

import {useAutomationEditorHeader} from '../useAutomationEditorHeader';

vi.mock('@/shared/middleware/graphql', () => ({
    useAutomationProjectVersionWorkflowChangesQuery: () => ({data: undefined, refetch: vi.fn()}),
    useAutomationProjectsQuery: () => ({data: {automationProjects: []}}),
    usePublishAutomationProjectMutation: () => ({isPending: false, mutate: vi.fn()}),
}));

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({captureProjectWorkflowTested: vi.fn()}),
}));

vi.mock('react-router-dom', () => ({
    useNavigate: () => vi.fn(),
    useSearchParams: () => [new URLSearchParams('')],
}));

describe('useAutomationEditorHeader', () => {
    describeStopBeforeStart(() =>
        renderHook(
            () => useAutomationEditorHeader({bottomResizablePanelRef: {current: null}, projectId: 'project-1'}),
            {wrapper: createTestQueryClientWrapper()}
        )
    );
});
