import invalidateBuildingRules from '@/pages/automation/ai/building-rules/utils/invalidateBuildingRules';
import {
    useCreateBuildingRuleMutation,
    useDeleteBuildingRuleMutation,
    useUpdateBuildingRuleMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';

const useBuildingRuleMutations = () => {
    const queryClient = useQueryClient();

    const options = {
        onSuccess: () => invalidateBuildingRules(queryClient),
    };

    return {
        createBuildingRuleMutation: useCreateBuildingRuleMutation(options),
        deleteBuildingRuleMutation: useDeleteBuildingRuleMutation(options),
        updateBuildingRuleMutation: useUpdateBuildingRuleMutation(options),
    };
};

export default useBuildingRuleMutations;
