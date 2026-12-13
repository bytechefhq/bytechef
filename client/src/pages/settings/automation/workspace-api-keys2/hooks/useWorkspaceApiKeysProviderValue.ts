import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {ApiKeysProviderStateI} from '@/shared/components/api-keys/providers/apiKeysProvider';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useLoadWorkspaceScopes} from '@/shared/hooks/useLoadWorkspaceScopes';
import {
    ApiKey,
    useCreateWorkspaceApiKeyMutation,
    useDeleteWorkspaceApiKeyMutation,
    useUpdateWorkspaceApiKeyMutation,
    useWorkspaceApiKeysQuery,
} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {QueryClient, UseMutationResult, UseQueryResult, useQueryClient} from '@tanstack/react-query';

const WORKSPACE_API_KEYS_QUERY_KEY = ['workspaceApiKeys'];

interface MutationCallbackPropsI<ResultType> {
    onError?: (error: Error) => void;
    onSuccess?: (result: ResultType) => void;
}

const getMutationCallbacks = <DataType, ResultType>(
    queryClient: QueryClient,
    getResult: (data: DataType) => ResultType,
    props?: MutationCallbackPropsI<ResultType>
) => ({
    onError: (error: unknown) => props?.onError?.(error as Error),
    onSuccess: (data: DataType) => {
        void queryClient.invalidateQueries({queryKey: WORKSPACE_API_KEYS_QUERY_KEY});

        props?.onSuccess?.(getResult(data));
    },
});

const useWorkspaceApiKeysProviderValue = (): ApiKeysProviderStateI => {
    const environmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const queryClient = useQueryClient();

    const {loading: scopesLoading} = useLoadWorkspaceScopes(workspaceId);

    const canCreate = useHasWorkspaceScope(workspaceId, 'API_KEY_CREATE');
    const canManage = useHasWorkspaceScope(workspaceId, 'API_KEY_DELETE');
    const canView = useHasWorkspaceScope(workspaceId, 'API_KEY_VIEW');

    return {
        permissions: {canCreate, canManage, canView, loading: scopesLoading},
        useApiKeysQuery: () => {
            const {data, error, isLoading} = useWorkspaceApiKeysQuery(
                {environmentId: `${environmentId}`, workspaceId: `${workspaceId}`},
                {enabled: canView}
            );

            return {data: data?.workspaceApiKeys, error, isLoading} as UseQueryResult<ApiKey[], Error>;
        },
        useCreateApiKeyMutation: (props) => {
            const {mutate} = useCreateWorkspaceApiKeyMutation(
                getMutationCallbacks(queryClient, (data) => data.createWorkspaceApiKey, props)
            );

            return {
                mutate: (apiKey: ApiKey) => mutate({environmentId, name: apiKey.name!, workspaceId: workspaceId!}),
            } as unknown as UseMutationResult<unknown, Error>;
        },
        useDeleteApiKeyMutation: (props) => {
            const {isPending, mutate} = useDeleteWorkspaceApiKeyMutation(
                getMutationCallbacks(queryClient, (data) => data.deleteWorkspaceApiKey, props)
            );

            return {
                isPending,
                mutate: ({apiKeyId}: {apiKeyId: string}) => mutate({apiKeyId}),
            } as unknown as UseMutationResult<unknown, Error>;
        },
        useUpdateApiKeyMutation: (props) => {
            const {mutate} = useUpdateWorkspaceApiKeyMutation(
                getMutationCallbacks(queryClient, (data) => data.updateWorkspaceApiKey, props)
            );

            return {
                mutate: (apiKey: ApiKey) => mutate({apiKeyId: apiKey.id!, name: apiKey.name!}),
            } as unknown as UseMutationResult<unknown, Error>;
        },
    };
};

export default useWorkspaceApiKeysProviderValue;
