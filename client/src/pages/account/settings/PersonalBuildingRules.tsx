import BuildingRules from '@/pages/automation/ai/building-rules/BuildingRules';
import BetaBadge from '@/shared/components/BetaBadge';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';

const PersonalBuildingRules = () => {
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
            <BuildingRules level="personal" />
        </LayoutContainer>
    );
};

export default PersonalBuildingRules;
