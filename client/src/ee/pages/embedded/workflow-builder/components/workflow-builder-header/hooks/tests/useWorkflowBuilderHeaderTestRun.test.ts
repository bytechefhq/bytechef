import {describeLostTestRun} from '@/shared/hooks/tests/describeLostTestRun';
import {describeTestRunControls} from '@/shared/hooks/tests/describeTestRunControls';
import {createTestQueryClientWrapper} from '@/shared/util/test-utils';
import {renderHook} from '@testing-library/react';
import {describe, vi} from 'vitest';

import {useWorkflowBuilderHeader} from '../useWorkflowBuilderHeader';

vi.mock('@/ee/shared/mutations/embedded/connectedUserProjectWorkflows.mutations', () => ({
    usePublishConnectedUserProjectWorkflowMutation: () => ({isPending: false, mutate: vi.fn()}),
}));

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({captureProjectPublished: vi.fn(), captureProjectWorkflowTested: vi.fn()}),
}));

vi.mock('react-router-dom', () => ({
    useNavigate: () => vi.fn(),
    useParams: () => ({workflowUuid: 'workflow-uuid'}),
    useSearchParams: () => [new URLSearchParams('')],
}));

const renderHeader = () =>
    renderHook(() => useWorkflowBuilderHeader({bottomResizablePanelRef: {current: null}, projectId: 42}), {
        wrapper: createTestQueryClientWrapper(),
    });

describe('useWorkflowBuilderHeader', () => {
    describeTestRunControls(renderHeader);
    describeLostTestRun(renderHeader);
});
