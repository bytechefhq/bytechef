import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import {describeTestRunControls} from '@/shared/hooks/tests/describeTestRunControls';
import {Workflow} from '@/shared/middleware/platform/configuration';
import {createTestQueryClientWrapper} from '@/shared/util/test-utils';
import {renderHook} from '@testing-library/react';
import {describe, vi} from 'vitest';

import useWorkflowCodeEditorSheet from '../useWorkflowCodeEditorSheet';

vi.mock('@/pages/platform/workflow-editor/providers/workflowEditorProvider', () => ({
    useWorkflowEditor: () => ({updateWorkflowMutation: undefined}),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useValidateWorkflowQuery: () => ({data: undefined, refetch: vi.fn()}),
}));

describe('useWorkflowCodeEditorSheet', () => {
    describeTestRunControls(() =>
        renderHook(
            () =>
                useWorkflowCodeEditorSheet({
                    invalidateWorkflowQueries: vi.fn(),
                    onSheetOpenClose: vi.fn(),
                    workflow: {
                        definition: '{"tasks": []}',
                        id: useWorkflowDataStore((state) => state.workflow.id),
                    } as Workflow,
                }),
            {wrapper: createTestQueryClientWrapper()}
        )
    );
});
