import {QueryClient} from '@tanstack/react-query';

const QUERY_KEYS = ['buildingRuleGroups', 'buildingRules'];

const invalidateBuildingRules = (queryClient: QueryClient) =>
    Promise.all(QUERY_KEYS.map((queryKey) => queryClient.invalidateQueries({queryKey: [queryKey]})));

export default invalidateBuildingRules;
