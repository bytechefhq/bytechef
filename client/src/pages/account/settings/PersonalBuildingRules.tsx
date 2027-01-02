import PageLoader from '@/components/PageLoader';
import BuildingRuleSection from '@/pages/automation/ai/building-rules/components/BuildingRuleSection';
import BetaBadge from '@/shared/components/BetaBadge';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {BuildingRuleScope, useUserBuildingRuleGroupQuery} from '@/shared/middleware/graphql';

const PersonalBuildingRules = () => {
    const {data, error, isLoading} = useUserBuildingRuleGroupQuery();

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle
                    description="Standing rules the assistants follow when they build workflows and agents for you."
                    position="main"
                    title={
                        <span className="flex items-center gap-2">
                            Building Rules
                            <BetaBadge />
                        </span>
                    }
                />
            }
            leftSidebarOpen={false}
        >
            <PageLoader errors={[error]} loading={isLoading}>
                <div className="flex w-full flex-1 flex-col gap-8 px-4 py-2 3xl:mx-auto 3xl:w-4/5">
                    <BuildingRuleSection
                        description="Only you see these rules. They apply in every workspace."
                        group={data?.userBuildingRuleGroup}
                        scope={BuildingRuleScope.User}
                        title="Personal"
                    />
                </div>
            </PageLoader>
        </LayoutContainer>
    );
};

export default PersonalBuildingRules;
