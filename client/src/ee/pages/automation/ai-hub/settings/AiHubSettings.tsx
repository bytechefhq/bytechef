import AiHubMemories from '@/ee/pages/automation/ai-hub/settings/AiHubMemories';
import ToolApprovals from '@/ee/pages/automation/ai-hub/settings/ToolApprovals';
import BetaBadge from '@/shared/components/BetaBadge';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';

const AiHubSettings = () => (
    <LayoutContainer
        header={
            <Header
                centerTitle
                position="main"
                title={
                    <span className="flex items-center gap-2">
                        AI Hub
                        <BetaBadge />
                    </span>
                }
            />
        }
        leftSidebarOpen={false}
    >
        <div className="flex w-full flex-col gap-8 self-start pt-2 pb-6">
            <div className="w-full px-4 3xl:mx-auto 3xl:w-4/5">
                <ToolApprovals />
            </div>

            <AiHubMemories />
        </div>
    </LayoutContainer>
);

export default AiHubSettings;
