import VariablesContent from '@/ee/shared/components/variables/VariablesContent';
import {
    SimpleMutationProps,
    VariableFormValuesI,
    VariablesProvider,
} from '@/ee/shared/components/variables/providers/variablesProvider';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {
    useCreateEmbeddedVariableMutation,
    useDeleteEmbeddedVariableMutation,
    useEmbeddedVariablesQuery,
    useUpdateEmbeddedVariableMutation,
} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';

const Variables = () => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const queryClient = useQueryClient();

    const canManage = useIsTenantAdmin();

    const environmentId = `${currentEnvironmentId}`;

    const invalidateEmbeddedVariables = () => {
        void queryClient.invalidateQueries({queryKey: ['embeddedVariables']});
    };

    return (
        <VariablesProvider
            value={{
                canManage,
                useCreateVariableMutation: (props?: SimpleMutationProps) => {
                    const createEmbeddedVariableMutation = useCreateEmbeddedVariableMutation({
                        onError: (error) => props?.onError?.(error as Error),
                        onSuccess: (data) => {
                            invalidateEmbeddedVariables();

                            props?.onSuccess?.(data.createEmbeddedVariable);
                        },
                    });

                    return {
                        isPending: createEmbeddedVariableMutation.isPending,
                        mutate: (input: VariableFormValuesI) => {
                            createEmbeddedVariableMutation.mutate({environmentId, input});
                        },
                    };
                },

                useDeleteVariableMutation: (props?: SimpleMutationProps) => {
                    const deleteEmbeddedVariableMutation = useDeleteEmbeddedVariableMutation({
                        onError: (error) => props?.onError?.(error as Error),
                        onSuccess: (data) => {
                            invalidateEmbeddedVariables();

                            props?.onSuccess?.(data.deleteEmbeddedVariable);
                        },
                    });

                    return {
                        isPending: deleteEmbeddedVariableMutation.isPending,
                        mutate: ({id}: {id: string}) => {
                            deleteEmbeddedVariableMutation.mutate({environmentId, id});
                        },
                    };
                },

                useUpdateVariableMutation: (props?: SimpleMutationProps) => {
                    const updateEmbeddedVariableMutation = useUpdateEmbeddedVariableMutation({
                        onError: (error) => props?.onError?.(error as Error),
                        onSuccess: (data) => {
                            invalidateEmbeddedVariables();

                            props?.onSuccess?.(data.updateEmbeddedVariable);
                        },
                    });

                    return {
                        isPending: updateEmbeddedVariableMutation.isPending,
                        mutate: ({id, name, value}: {id: string} & VariableFormValuesI) => {
                            updateEmbeddedVariableMutation.mutate({environmentId, id, input: {name, value}});
                        },
                    };
                },

                useVariablesQuery: () => {
                    const {
                        data: {embeddedVariables} = {},
                        error,
                        isLoading,
                    } = useEmbeddedVariablesQuery({environmentId});

                    return {
                        data: embeddedVariables,
                        error: error as Error | null,
                        isLoading,
                    };
                },
            }}
        >
            <VariablesContent
                description="Reusable values every integration workflow can reference as ${vars.NAME}."
                title="Variables"
            />
        </VariablesProvider>
    );
};

export default Variables;
