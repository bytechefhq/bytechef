import PageLoader from '@/components/PageLoader';
import {BuildingRuleScope, useOrganizationBuildingRuleGroupQuery} from '@/shared/middleware/graphql';

import BuildingRuleSection from './components/BuildingRuleSection';
import BuildingRuleSuggestionsSwitch from './components/BuildingRuleSuggestionsSwitch';

const OrganizationBuildingRules = () => {
    const {data, error, isLoading} = useOrganizationBuildingRuleGroupQuery();

    return (
        <PageLoader errors={[error]} loading={isLoading}>
            <div className="flex w-full flex-1 flex-col gap-8 px-4 py-2 3xl:mx-auto 3xl:w-4/5">
                <BuildingRuleSuggestionsSwitch />

                <BuildingRuleSection
                    description="For everybody in every workspace."
                    group={data?.organizationBuildingRuleGroup}
                    scope={BuildingRuleScope.Organization}
                    title="Organization"
                />
            </div>
        </PageLoader>
    );
};

export default OrganizationBuildingRules;
