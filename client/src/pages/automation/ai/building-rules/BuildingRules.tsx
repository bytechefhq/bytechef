import PageLoader from '@/components/PageLoader';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {BuildingRuleScope, useBuildingRuleGroupsQuery} from '@/shared/middleware/graphql';
import {
    ORGANIZATION_BUILDING_RULES_SETTINGS_PATH,
    PERSONAL_BUILDING_RULES_SETTINGS_PATH,
} from '@/shared/navigation/settingsPaths';
import {Link} from 'react-router-dom';

import BuildingRuleProjectSection from './components/BuildingRuleProjectSection';
import BuildingRuleSection from './components/BuildingRuleSection';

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

    const organizationGroup = getGroup(BuildingRuleScope.Organization);

    return (
        <PageLoader errors={[error]} loading={isLoading || workspaceId === undefined}>
            {workspaceId !== undefined && (
                <div className="flex w-full flex-1 flex-col gap-8 px-4 py-2 3xl:mx-auto 3xl:w-4/5">
                    <p className="text-sm text-muted-foreground">
                        {'Rules only for you are in '}

                        <Link className="underline" to={PERSONAL_BUILDING_RULES_SETTINGS_PATH}>
                            your account
                        </Link>

                        {'.'}
                    </p>

                    <BuildingRuleSection
                        description="For everybody who builds in this workspace. Workspace admins can change them."
                        group={getGroup(BuildingRuleScope.Workspace)}
                        scope={BuildingRuleScope.Workspace}
                        title="Workspace"
                        workspaceId={workspaceId}
                    />

                    <BuildingRuleProjectSection key={workspaceId} workspaceId={workspaceId} />

                    <BuildingRuleSection
                        actions={
                            tenantAdmin && (
                                <Link className="text-sm underline" to={ORGANIZATION_BUILDING_RULES_SETTINGS_PATH}>
                                    Change in the organization settings
                                </Link>
                            )
                        }
                        description="For everybody in every workspace. Organization admins change them in the organization settings."
                        group={organizationGroup && {...organizationGroup, editable: false}}
                        scope={BuildingRuleScope.Organization}
                        title="Organization"
                    />
                </div>
            )}
        </PageLoader>
    );
};

export default BuildingRules;
