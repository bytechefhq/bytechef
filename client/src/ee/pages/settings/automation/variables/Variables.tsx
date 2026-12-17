import VariablesContent from '@/ee/shared/components/variables/VariablesContent';
import {
    SimpleMutationProps,
    VariableFormValuesI,
    VariablesProvider,
} from '@/ee/shared/components/variables/providers/variablesProvider';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {
    useCreateWorkspaceVariableMutation,
    useDeleteWorkspaceVariableMutation,
    useUpdateWorkspaceVariableMutation,
    useWorkspaceVariablesQuery,
} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';

const Variables = () => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const queryClient = useQueryClient();

    const canManage = useHasWorkspaceScope(currentWorkspaceId, 'VARIABLE_MANAGE');

    const environmentId = `${currentEnvironmentId}`;
    const workspaceId = `${currentWorkspaceId}`;

    const invalidateWorkspaceVariables = () => {
        void queryClient.invalidateQueries({queryKey: ['workspaceVariables']});
    };

    return (
        <VariablesProvider
            value={{
                canManage,
                useCreateVariableMutation: (props?: SimpleMutationProps) => {
                    const createWorkspaceVariableMutation = useCreateWorkspaceVariableMutation({
                        onError: (error) => props?.onError?.(error as Error),
                        onSuccess: (data) => {
                            invalidateWorkspaceVariables();

                            props?.onSuccess?.(data.createWorkspaceVariable);
                        },
                    });

                    return {
                        isPending: createWorkspaceVariableMutation.isPending,
                        mutate: (input: VariableFormValuesI) => {
                            createWorkspaceVariableMutation.mutate({environmentId, input, workspaceId});
                        },
                    };
                },

                useDeleteVariableMutation: (props?: SimpleMutationProps) => {
                    const deleteWorkspaceVariableMutation = useDeleteWorkspaceVariableMutation({
                        onError: (error) => props?.onError?.(error as Error),
                        onSuccess: (data) => {
                            invalidateWorkspaceVariables();

                            props?.onSuccess?.(data.deleteWorkspaceVariable);
                        },
                    });

                    return {
                        isPending: deleteWorkspaceVariableMutation.isPending,
                        mutate: ({id}: {id: string}) => {
                            deleteWorkspaceVariableMutation.mutate({environmentId, id, workspaceId});
                        },
                    };
                },

                useUpdateVariableMutation: (props?: SimpleMutationProps) => {
                    const updateWorkspaceVariableMutation = useUpdateWorkspaceVariableMutation({
                        onError: (error) => props?.onError?.(error as Error),
                        onSuccess: (data) => {
                            invalidateWorkspaceVariables();

                            props?.onSuccess?.(data.updateWorkspaceVariable);
                        },
                    });

                    return {
                        isPending: updateWorkspaceVariableMutation.isPending,
                        mutate: ({id, name, value}: {id: string} & VariableFormValuesI) => {
                            updateWorkspaceVariableMutation.mutate({
                                environmentId,
                                id,
                                input: {name, value},
                                workspaceId,
                            });
                        },
                    };
                },

                useVariablesQuery: () => {
                    const {
                        data: {workspaceVariables} = {},
                        error,
                        isLoading,
                    } = useWorkspaceVariablesQuery(
                        {environmentId, workspaceId},
                        {enabled: currentWorkspaceId !== undefined}
                    );

                    return {
                        data: workspaceVariables,
                        error: error as Error | null,
                        isLoading,
                    };
                },
            }}
        >
            <VariablesContent
                description="Reusable values every workflow in this workspace can reference as ${vars.NAME}."
                title="Variables"
            />
        </VariablesProvider>
    );
};

export default Variables;
