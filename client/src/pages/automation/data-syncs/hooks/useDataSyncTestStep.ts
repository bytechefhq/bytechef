import {DATA_SYNC_TASK_NODE_NAME} from '@/pages/automation/data-syncs/utils/dataSyncElements';
import savePendingDataSyncChanges from '@/pages/automation/data-syncs/utils/savePendingDataSyncChanges';
import {ResponseError} from '@/shared/middleware/platform/configuration';
import {useSaveWorkflowNodeTestOutputMutation} from '@/shared/mutations/platform/workflowNodeTestOutputs.mutations';
import {
    WorkflowNodeOutputKeys,
    useGetWorkflowNodeOutputQuery,
} from '@/shared/queries/platform/workflowNodeOutputs.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {readProblemDetail} from '@/shared/util/problem-detail-utils';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback, useMemo, useState} from 'react';

const DEFAULT_TEST_ERROR_MESSAGE = 'Check your source, destination, and connection configurations.';

const UNSAVED_CHANGES_ERROR_MESSAGE = "Your latest changes couldn't be saved, so the test didn't run.";

async function resolveTestErrorMessage(error: unknown): Promise<string> {
    if (error instanceof ResponseError) {
        const problemDetail = await readProblemDetail(error.response);

        return problemDetail?.detail || problemDetail?.title || DEFAULT_TEST_ERROR_MESSAGE;
    }

    return DEFAULT_TEST_ERROR_MESSAGE;
}

interface UseDataSyncTestStepProps {
    dataSyncId: string;
    draftWorkflowId: string;
}

export default function useDataSyncTestStep({dataSyncId, draftWorkflowId}: UseDataSyncTestStepProps) {
    const [savingPendingChanges, setSavingPendingChanges] = useState(false);
    const [saveError, setSaveError] = useState<Error | null>(null);
    const [testErrorMessage, setTestErrorMessage] = useState(DEFAULT_TEST_ERROR_MESSAGE);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const queryClient = useQueryClient();

    const invalidateNodeOutputs = useCallback(() => {
        void queryClient.invalidateQueries({
            queryKey: [...WorkflowNodeOutputKeys.workflowNodeOutputs, draftWorkflowId],
        });
    }, [draftWorkflowId, queryClient]);

    const saveWorkflowNodeTestOutputMutation = useSaveWorkflowNodeTestOutputMutation({
        onError: async (error) => setTestErrorMessage(await resolveTestErrorMessage(error)),
        onSuccess: invalidateNodeOutputs,
    });

    const {data: workflowNodeOutput, isFetching: outputFetching} = useGetWorkflowNodeOutputQuery(
        {
            environmentId: currentEnvironmentId,
            id: draftWorkflowId,
            workflowNodeName: DATA_SYNC_TASK_NODE_NAME,
        },
        !!draftWorkflowId
    );

    const handleTestClick = useCallback(async () => {
        if (!draftWorkflowId) {
            return;
        }

        setSaveError(null);
        setSavingPendingChanges(true);

        const saved = await savePendingDataSyncChanges(queryClient, dataSyncId);

        setSavingPendingChanges(false);

        if (!saved) {
            setTestErrorMessage(UNSAVED_CHANGES_ERROR_MESSAGE);
            setSaveError(new Error(UNSAVED_CHANGES_ERROR_MESSAGE));

            return;
        }

        saveWorkflowNodeTestOutputMutation.mutate({
            environmentId: currentEnvironmentId,
            id: draftWorkflowId,
            workflowNodeName: DATA_SYNC_TASK_NODE_NAME,
        });
    }, [currentEnvironmentId, dataSyncId, draftWorkflowId, queryClient, saveWorkflowNodeTestOutputMutation]);

    const {outputSchema, sampleOutput} =
        workflowNodeOutput?.outputResponse || workflowNodeOutput?.variableOutputResponse || {};

    const hasItems = useMemo(
        () => Boolean(outputSchema && 'items' in outputSchema && outputSchema.items),
        [outputSchema]
    );

    const hasProperties = useMemo(
        () => Boolean(outputSchema && 'properties' in outputSchema && outputSchema.properties),
        [outputSchema]
    );

    return {
        handleTestClick,
        hasItems,
        hasProperties,
        outputFetching,
        outputSchema,
        rootWorkflowNodeName: DATA_SYNC_TASK_NODE_NAME,
        sampleOutput,
        testError: saveError ?? saveWorkflowNodeTestOutputMutation.error,
        testErrorMessage,
        testing: savingPendingChanges || saveWorkflowNodeTestOutputMutation.isPending,
    };
}
