import PageLoader from '@/components/PageLoader';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {BuildingRuleScope, useBuildingRuleGroupsQuery} from '@/shared/middleware/graphql';

import BuildingRuleProjectSection from './components/BuildingRuleProjectSection';
import BuildingRuleSection from './components/BuildingRuleSection';
import BuildingRuleSuggestionsSwitch from './components/BuildingRuleSuggestionsSwitch';

const BuildingRules = () => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const tenantAdmin = useIsTenantAdmin();

    const workspaceId = currentWorkspaceId?.toString();

    const {data, error, isLoading} = useBuildingRuleGroupsQuery(
        {workspaceId: workspaceId ?? ''},
        {enabled: workspaceId !== undefined}
    );

    const getGroup = (scope: BuildingRuleScope) =>
        data?.buildingRuleGroups.find((buildingRuleGroup) => buildingRuleGroup.scope === scope);

    return (
        <PageLoader errors={[error]} loading={isLoading || workspaceId === undefined}>
            {workspaceId !== undefined && (
                <div className="flex w-full flex-1 flex-col gap-8 px-4 py-2 3xl:mx-auto 3xl:w-4/5">
                    {tenantAdmin && <BuildingRuleSuggestionsSwitch />}

                    <BuildingRuleSection
                        description="Only you see these rules. They apply in every workspace."
                        group={getGroup(BuildingRuleScope.User)}
                        scope={BuildingRuleScope.User}
                        title="Personal"
                    />

                    <BuildingRuleProjectSection key={workspaceId} workspaceId={workspaceId} />

                    <BuildingRuleSection
                        description="For everybody who builds in this workspace. Workspace admins can change them."
                        group={getGroup(BuildingRuleScope.Workspace)}
                        scope={BuildingRuleScope.Workspace}
                        title="Workspace"
                        workspaceId={workspaceId}
                    />

                    <BuildingRuleSection
                        description="For everybody in every workspace. Organization admins can change them."
                        group={getGroup(BuildingRuleScope.Organization)}
                        scope={BuildingRuleScope.Organization}
                        title="Organization"
                    />
                </div>
            )}
        </PageLoader>
    );
};

export default BuildingRules;
