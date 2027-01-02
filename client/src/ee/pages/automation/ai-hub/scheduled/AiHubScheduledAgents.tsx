import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import PageLoader from '@/components/PageLoader';
import AiHubChatsSidebar from '@/ee/pages/automation/ai-hub/chats/AiHubChatsSidebar';
import AgentDialog from '@/pages/automation/agents/components/AgentDialog';
import AgentList from '@/pages/automation/agents/components/agent-list/AgentList';
import useAgents from '@/pages/automation/agents/hooks/useAgents';
import isScheduledAgent from '@/pages/automation/agents/utils/isScheduledAgent';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {AiAgent} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {CalendarClockIcon} from 'lucide-react';
import {useMemo} from 'react';
import {Navigate} from 'react-router-dom';

const SCHEDULED_PATH = '/automation/ai-hub/scheduled';

const AiHubScheduledAgents = () => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const {agents, agentsError, agentsIsLoading} = useAgents();

    const scheduledAgents = useMemo(() => agents.filter((agent) => isScheduledAgent(agent)), [agents]);
    const newTaskDialog = (
        <AgentDialog createdRedirectPath={SCHEDULED_PATH} scheduleRequired triggerNode={<Button label="New Task" />} />
    );

    if (currentEnvironmentId !== DEVELOPMENT_ENVIRONMENT) {
        return <Navigate replace to="/automation/ai-hub" />;
    }

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle
                    description="Run agents on a schedule or whenever you need them."
                    position="main"
                    right={scheduledAgents.length > 0 && newTaskDialog}
                    title="Scheduled Tasks"
                />
            }
            leftSidebarBody={<AiHubChatsSidebar />}
            leftSidebarHeader={<Header position="sidebar" title="AI Hub" />}
            leftSidebarWidth="64"
        >
            <PageLoader errors={[agentsError]} loading={agentsIsLoading}>
                {scheduledAgents.length > 0 ? (
                    <AgentList agents={scheduledAgents as AiAgent[]} />
                ) : (
                    <EmptyList
                        button={newTaskDialog}
                        icon={<CalendarClockIcon className="size-24 text-stroke-neutral-tertiary" />}
                        message="A scheduled task runs an agent on its own, on a schedule you set."
                        title="No scheduled tasks"
                    />
                )}
            </PageLoader>
        </LayoutContainer>
    );
};

export default AiHubScheduledAgents;
