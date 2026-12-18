import {
    ComponentPoliciesDocument,
    type ComponentPoliciesQuery,
    type ComponentPoliciesQueryVariables,
} from '@/shared/middleware/graphql';
import {fetcher} from '@/shared/middleware/graphqlFetcher';
import {keepPreviousData, useInfiniteQuery} from '@tanstack/react-query';

export const COMPONENT_POLICIES_PAGE_SIZE = 50;

export const COMPONENT_POLICIES_QUERY_KEY = ['ComponentPolicies'] as const;

const useComponentPoliciesInfiniteQuery = (search: string) =>
    useInfiniteQuery({
        getNextPageParam: ({componentPolicies: {number, totalPages}}: ComponentPoliciesQuery) =>
            number + 1 < totalPages ? number + 1 : undefined,
        initialPageParam: 0,
        placeholderData: keepPreviousData,
        queryFn: ({pageParam}) =>
            fetcher<ComponentPoliciesQuery, ComponentPoliciesQueryVariables>(ComponentPoliciesDocument, {
                pageNumber: pageParam,
                pageSize: COMPONENT_POLICIES_PAGE_SIZE,
                search: search || undefined,
            })(),
        queryKey: [...COMPONENT_POLICIES_QUERY_KEY, {search}],
    });

export default useComponentPoliciesInfiniteQuery;
