import PageLoader from '@/components/PageLoader';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {BuildingRuleScope, useBuildingRuleOwnersQuery, useBuildingRulesQuery} from '@/shared/middleware/graphql';
import {useState} from 'react';

import BuildingRuleForm from './components/BuildingRuleForm';
import BuildingRuleItem from './components/BuildingRuleItem';
import BuildingRuleSuggestionsSwitch from './components/BuildingRuleSuggestionsSwitch';
import useBuildingRuleMutations from './hooks/useBuildingRuleMutations';
import {
    BUILDING_RULE_SCOPE_LABELS,
    BuildingRuleOwnerType,
    getBuildingRuleOwnerKey,
    toBuildingRuleInput,
} from './utils/buildingRuleOwners';

const ALL = 'all';

const SCOPES = [
    BuildingRuleScope.User,
    BuildingRuleScope.Project,
    BuildingRuleScope.Workspace,
    BuildingRuleScope.Organization,
];

const BuildingRules = () => {
    const [scopeFilter, setScopeFilter] = useState<string>(ALL);
    const [workspaceFilter, setWorkspaceFilter] = useState<string>(ALL);

    const tenantAdmin = useIsTenantAdmin();

    const {data: rulesData, error: rulesError, isLoading: rulesLoading} = useBuildingRulesQuery();
    const {data: ownersData, error: ownersError, isLoading: ownersLoading} = useBuildingRuleOwnersQuery();

    const {createBuildingRuleMutation} = useBuildingRuleMutations();

    const buildingRules = rulesData?.buildingRules ?? [];
    const owners = ownersData?.buildingRuleOwners ?? [];

    const workspaceNames = new Map<string, string>();
    const ruleCounts: Record<string, number> = {};

    [...owners, ...buildingRules].forEach(({workspaceId, workspaceName}) => {
        if (workspaceId && workspaceName) {
            workspaceNames.set(workspaceId, workspaceName);
        }
    });

    buildingRules.forEach((buildingRule) => {
        const ownerKey = getBuildingRuleOwnerKey(buildingRule);

        ruleCounts[ownerKey] = (ruleCounts[ownerKey] ?? 0) + 1;
    });

    const withWorkspace = workspaceNames.size > 1;

    const visibleBuildingRules = buildingRules.filter(
        ({scope, workspaceId}) =>
            (scopeFilter === ALL || scope === scopeFilter) &&
            (workspaceFilter === ALL || !workspaceId || workspaceId === workspaceFilter)
    );

    const handleCreate = async (owner: BuildingRuleOwnerType, text: string) => {
        await createBuildingRuleMutation.mutateAsync({input: toBuildingRuleInput(owner, text)});

        setScopeFilter(ALL);
        setWorkspaceFilter(ALL);
    };

    return (
        <PageLoader errors={[rulesError, ownersError]} loading={rulesLoading || ownersLoading}>
            <div className="flex w-full flex-1 flex-col gap-6 px-4 py-2 3xl:mx-auto 3xl:w-4/5">
                {tenantAdmin && <BuildingRuleSuggestionsSwitch />}

                {owners.length > 0 && (
                    <BuildingRuleForm
                        label="New rule"
                        onSubmit={handleCreate}
                        owners={owners}
                        pending={createBuildingRuleMutation.isPending}
                        ruleCounts={ruleCounts}
                        submitLabel="Add rule"
                        withWorkspace={withWorkspace}
                    />
                )}

                <section aria-label="Rules" className="flex flex-col gap-3">
                    <div className="flex flex-wrap items-center gap-2">
                        <Select onValueChange={setScopeFilter} value={scopeFilter}>
                            <SelectTrigger aria-label="Filter by scope" className="w-48">
                                <SelectValue />
                            </SelectTrigger>

                            <SelectContent>
                                <SelectItem value={ALL}>All scopes</SelectItem>

                                {SCOPES.map((scope) => (
                                    <SelectItem key={scope} value={scope}>
                                        {BUILDING_RULE_SCOPE_LABELS[scope]}
                                    </SelectItem>
                                ))}
                            </SelectContent>
                        </Select>

                        {withWorkspace && (
                            <Select onValueChange={setWorkspaceFilter} value={workspaceFilter}>
                                <SelectTrigger aria-label="Filter by workspace" className="w-48">
                                    <SelectValue />
                                </SelectTrigger>

                                <SelectContent>
                                    <SelectItem value={ALL}>All workspaces</SelectItem>

                                    {[...workspaceNames].map(([workspaceId, workspaceName]) => (
                                        <SelectItem key={workspaceId} value={workspaceId}>
                                            {workspaceName}
                                        </SelectItem>
                                    ))}
                                </SelectContent>
                            </Select>
                        )}

                        <span aria-live="polite" className="text-sm text-muted-foreground">
                            {visibleBuildingRules.length === 1 ? '1 rule' : `${visibleBuildingRules.length} rules`}
                        </span>
                    </div>

                    {visibleBuildingRules.length > 0 ? (
                        <ul className="divide-y rounded-md border">
                            {visibleBuildingRules.map((buildingRule) => (
                                <BuildingRuleItem
                                    buildingRule={buildingRule}
                                    key={buildingRule.id}
                                    owners={owners}
                                    ruleCounts={ruleCounts}
                                    withWorkspace={withWorkspace}
                                />
                            ))}
                        </ul>
                    ) : (
                        <p className="text-sm text-muted-foreground">
                            {buildingRules.length > 0 ? 'No rules match these filters.' : 'No rules yet.'}
                        </p>
                    )}
                </section>
            </div>
        </PageLoader>
    );
};

export default BuildingRules;
