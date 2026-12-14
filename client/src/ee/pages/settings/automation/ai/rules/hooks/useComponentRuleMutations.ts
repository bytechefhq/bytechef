import {type ComponentRuleItemType} from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleList';
import {
    type ComponentRulesQuery,
    useDeleteComponentRuleMutation,
    useSaveComponentRuleMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';

interface UseComponentRuleMutationsProps {
    onDeleteSettled: () => void;
    workspaceId: string | null;
}

const useComponentRuleMutations = ({onDeleteSettled, workspaceId}: UseComponentRuleMutationsProps) => {
    const queryClient = useQueryClient();

    const componentRulesQueryKey = ['ComponentRules', {componentName: undefined, workspaceId}];

    const deleteComponentRuleMutation = useDeleteComponentRuleMutation({
        onSettled: () => {
            onDeleteSettled();

            void queryClient.invalidateQueries({queryKey: ['ComponentRules']});
        },
    });

    const saveComponentRuleMutation = useSaveComponentRuleMutation<unknown, {previous?: ComponentRulesQuery}>({
        onError: (_error, _variables, context) => {
            if (context?.previous) {
                queryClient.setQueryData(componentRulesQueryKey, context.previous);
            }
        },
        onMutate: async ({enabled, id}) => {
            await queryClient.cancelQueries({queryKey: componentRulesQueryKey});

            const previous = queryClient.getQueryData<ComponentRulesQuery>(componentRulesQueryKey);

            queryClient.setQueryData<ComponentRulesQuery>(componentRulesQueryKey, (current) =>
                current
                    ? {
                          componentRules: current.componentRules.map((componentRule) =>
                              componentRule.id === id ? {...componentRule, enabled} : componentRule
                          ),
                      }
                    : current
            );

            return {previous};
        },
        onSettled: () => {
            void queryClient.invalidateQueries({queryKey: ['ComponentRules']});
        },
    });

    const deleteComponentRule = (componentRule: ComponentRuleItemType) =>
        deleteComponentRuleMutation.mutate({id: componentRule.id});

    const setComponentRuleEnabled = (componentRule: ComponentRuleItemType, enabled: boolean) =>
        saveComponentRuleMutation.mutate({
            approvalChannels: componentRule.approvalChannels,
            componentName: componentRule.componentName,
            condition: componentRule.condition,
            description: componentRule.description,
            enabled,
            id: componentRule.id,
            phase: componentRule.phase,
            ruleAction: componentRule.ruleAction,
            strict: componentRule.strict,
            toolName: componentRule.toolName,
            workspaceId: componentRule.workspaceId,
        });

    return {deleteComponentRule, deletePending: deleteComponentRuleMutation.isPending, setComponentRuleEnabled};
};

export default useComponentRuleMutations;
