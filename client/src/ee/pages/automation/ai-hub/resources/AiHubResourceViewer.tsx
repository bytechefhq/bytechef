import AiHubA2aServerViewer from '@/ee/pages/automation/ai-hub/resources/AiHubA2aServerViewer';
import AiHubApiCollectionViewer from '@/ee/pages/automation/ai-hub/resources/AiHubApiCollectionViewer';
import AiHubApiConnectorViewer from '@/ee/pages/automation/ai-hub/resources/AiHubApiConnectorViewer';
import AiHubByteChefAppViewer from '@/ee/pages/automation/ai-hub/resources/AiHubByteChefAppViewer';
import AiHubComponentRuleViewer from '@/ee/pages/automation/ai-hub/resources/AiHubComponentRuleViewer';
import AiHubDataSyncViewer from '@/ee/pages/automation/ai-hub/resources/AiHubDataSyncViewer';
import AiHubFileViewer from '@/ee/pages/automation/ai-hub/resources/AiHubFileViewer';
import AiHubKnowledgeBaseViewer from '@/ee/pages/automation/ai-hub/resources/AiHubKnowledgeBaseViewer';
import AiHubMcpServerViewer from '@/ee/pages/automation/ai-hub/resources/AiHubMcpServerViewer';
import AiHubProjectDeploymentViewer from '@/ee/pages/automation/ai-hub/resources/AiHubProjectDeploymentViewer';
import AiHubProjectViewer from '@/ee/pages/automation/ai-hub/resources/AiHubProjectViewer';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import AiHubWorkflowExecutionViewer from '@/ee/pages/automation/ai-hub/resources/AiHubWorkflowExecutionViewer';
import {
    AiHubResourceTabI,
    AiHubResourceTabKindType,
    useAiHubTabsStore,
} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {ComponentType} from 'react';

const RESOURCE_VIEWERS: Record<AiHubResourceTabKindType, ComponentType<AiHubResourceViewerProps>> = {
    a2aServer: AiHubA2aServerViewer,
    apiCollection: AiHubApiCollectionViewer,
    apiConnector: AiHubApiConnectorViewer,
    byteChefApp: AiHubByteChefAppViewer,
    componentRule: AiHubComponentRuleViewer,
    dataSync: AiHubDataSyncViewer,
    file: AiHubFileViewer,
    knowledgeBase: AiHubKnowledgeBaseViewer,
    mcpServer: AiHubMcpServerViewer,
    project: AiHubProjectViewer,
    projectDeployment: AiHubProjectDeploymentViewer,
    workflowExecution: AiHubWorkflowExecutionViewer,
};

const AiHubResourceViewer = ({tab}: {tab: AiHubResourceTabI}) => {
    const closeTab = useAiHubTabsStore((state) => state.closeTab);

    const Viewer = RESOURCE_VIEWERS[tab.kind];

    return <Viewer onClose={() => closeTab(tab.id)} resourceId={tab.resourceId} />;
};

export default AiHubResourceViewer;
