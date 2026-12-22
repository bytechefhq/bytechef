import {describeStopBeforeStart} from '@/shared/hooks/tests/describeStopBeforeStart';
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

const WORKFLOW = {definition: '{"tasks": []}', id: 'workflow-1'} as Workflow;

describe('useWorkflowCodeEditorSheet', () => {
    describeStopBeforeStart(() =>
        renderHook(
            () =>
                useWorkflowCodeEditorSheet({
                    invalidateWorkflowQueries: vi.fn(),
                    onSheetOpenClose: vi.fn(),
                    workflow: WORKFLOW,
                }),
            {wrapper: createTestQueryClientWrapper()}
        )
    );
});
