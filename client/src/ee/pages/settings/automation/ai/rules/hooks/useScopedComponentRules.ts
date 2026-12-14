import {type ComponentRuleItemType} from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleList';
import {useComponentRulesQuery} from '@/shared/middleware/graphql';
import {useMemo} from 'react';

const EMPTY_COMPONENT_RULES: ComponentRuleItemType[] = [];

const useScopedComponentRules = (workspaceId: string | null) => {
    const {data, error, isLoading} = useComponentRulesQuery({componentName: undefined, workspaceId});

    const componentRules = useMemo(() => {
        const allComponentRules = data?.componentRules ?? EMPTY_COMPONENT_RULES;

        return workspaceId === null
            ? allComponentRules.filter((componentRule) => componentRule.workspaceId == null)
            : allComponentRules;
    }, [data?.componentRules, workspaceId]);

    return {componentRules, error, isLoading};
};

export default useScopedComponentRules;
