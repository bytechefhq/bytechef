import {
    ApiCollection,
    ApiCollectionApi,
    GetWorkspaceApiCollectionsRequest,
} from '@/ee/shared/middleware/automation/api-platform';

/* eslint-disable sort-keys */
import {useQuery} from '@tanstack/react-query';

export const ApiCollectionKeys = {
    filteredProjectDeployments: (filters: {
        id?: number;
        environmentId?: number;
        projectId?: number;
        tagId?: number;
    }) => [...ApiCollectionKeys.apiCollections, filters],
    apiCollections: ['apiCollections'] as const,
};

export const useGetApiCollectionQuery = (id: number) =>
    useQuery<ApiCollection, Error>({
        queryKey: [...ApiCollectionKeys.apiCollections, id],
        queryFn: () => new ApiCollectionApi().getApiCollection({id}),
    });

export const useGetApiCollectionsQuery = (request: GetWorkspaceApiCollectionsRequest, enabled?: boolean) =>
    useQuery<ApiCollection[], Error>({
        queryKey: ApiCollectionKeys.filteredProjectDeployments(request),
        queryFn: () => new ApiCollectionApi().getWorkspaceApiCollections(request),
        enabled: enabled === undefined ? true : enabled,
    });
