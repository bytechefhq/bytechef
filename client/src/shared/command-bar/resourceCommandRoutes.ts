import {type CommandContextI, type ReplayableCommandActionType} from '@/shared/command-bar/types';
import {EmbeddedSearchAssetType, SearchAssetType} from '@/shared/middleware/graphql';
import {toRedesignedListPath} from '@/shared/navigation/automationNavigation';
import {toRedesignedEmbeddedListPath} from '@/shared/navigation/embeddedNavigation';

const REDESIGNED_LISTS_FEATURE_FLAG = 'ff-7980';

export interface SearchResultRouteInputI {
    id: string;
    knowledgeBaseId?: string;
    projectId?: string;
    projectWorkflowId?: string;
    type: SearchAssetType;
}

export const isRedesignedListsEnabled = (context: CommandContextI): boolean =>
    context.isFeatureEnabled(REDESIGNED_LISTS_FEATURE_FLAG);

export const buildSearchResultRoute = (
    result: SearchResultRouteInputI,
    redesignedListsEnabled = false
): string | undefined => {
    const listPath = (path: string) => (redesignedListsEnabled ? toRedesignedListPath(path) : path);
    const type = result.type;

    switch (type) {
        case SearchAssetType.AiAgent:
            return result.projectId ? `/automation/projects/${result.projectId}/agents/${result.id}` : undefined;
        case SearchAssetType.ApiCollection:
            return `${listPath('/automation/api-platform/api-collections')}?apiCollectionId=${result.id}`;
        case SearchAssetType.A2AServer:
            return `${listPath('/automation/a2a-servers')}?a2aServerId=${result.id}`;
        case SearchAssetType.ApiEndpoint:
            return undefined;
        case SearchAssetType.AssetFile:
            return `/automation/asset-files/${result.id}`;
        case SearchAssetType.Connection:
            return `${listPath('/automation/connections')}?connectionId=${result.id}`;
        case SearchAssetType.DataSync:
            return result.projectId ? `/automation/projects/${result.projectId}/data-syncs/${result.id}` : undefined;
        case SearchAssetType.DataTable:
            return `/automation/datatables/${result.id}`;
        case SearchAssetType.Deployment:
            return `${listPath('/automation/deployments')}?projectDeploymentId=${result.id}`;
        case SearchAssetType.KnowledgeBase:
            return `${listPath('/automation/knowledge-bases')}/${result.id}`;
        case SearchAssetType.McpServer:
            return `${listPath('/automation/mcp-servers')}?mcpServerId=${result.id}`;
        case SearchAssetType.KnowledgeBaseDocument:
            return result.knowledgeBaseId
                ? `${listPath('/automation/knowledge-bases')}/${result.knowledgeBaseId}`
                : undefined;
        case SearchAssetType.Project:
            return result.projectWorkflowId
                ? `/automation/projects/${result.id}/project-workflows/${result.projectWorkflowId}`
                : listPath('/automation/projects');
        case SearchAssetType.Workflow:
            return result.projectId
                ? `/automation/projects/${result.projectId}/project-workflows/${result.id}`
                : undefined;
        default: {
            const unhandledType: never = type;

            return unhandledType;
        }
    }
};

export function buildSearchResultActions(
    result: SearchResultRouteInputI,
    redesignedListsEnabled = false
): ReplayableCommandActionType[] {
    const to = buildSearchResultRoute(result, redesignedListsEnabled);

    if (!to) {
        return [];
    }

    return [{to, type: 'navigate'}];
}

export interface EmbeddedSearchResultRouteInputI {
    codeWorkflow?: boolean;
    id: string;
    integrationId?: string;
    projectId?: string;
    type: EmbeddedSearchAssetType;
    workflowUuid?: string;
}

export const buildEmbeddedSearchResultRoute = (
    result: EmbeddedSearchResultRouteInputI,
    redesignedListsEnabled = false,
    developmentEnvironment = false
): string => {
    const listPath = (path: string) => (redesignedListsEnabled ? toRedesignedEmbeddedListPath(path) : path);
    const type = result.type;

    switch (type) {
        case EmbeddedSearchAssetType.AutomationProject:
            return `${listPath('/embedded/automations')}?projectId=${result.id}`;
        case EmbeddedSearchAssetType.AutomationProjectConfiguration:
            return developmentEnvironment
                ? `${listPath('/embedded/automations')}?projectId=${result.projectId}&tab=configurations`
                : `/embedded/automation-configurations?projectId=${result.projectId}`;
        case EmbeddedSearchAssetType.AutomationWorkflow:
            return result.codeWorkflow
                ? `${listPath('/embedded/automations')}?projectId=${result.projectId}`
                : `/embedded/automations/${result.workflowUuid}/editor`;
        case EmbeddedSearchAssetType.ConnectedUser:
            return `${listPath('/embedded/connected-users')}?connectedUserId=${result.id}`;
        case EmbeddedSearchAssetType.Connection:
            return `${listPath('/embedded/connections')}?connectionId=${result.id}`;
        case EmbeddedSearchAssetType.Integration:
            return `${listPath('/embedded/integrations')}?integrationId=${result.id}`;
        case EmbeddedSearchAssetType.IntegrationInstanceConfiguration:
            if (developmentEnvironment && result.integrationId) {
                return `${listPath('/embedded/integrations')}?integrationId=${result.integrationId}&tab=configurations`;
            }

            return `${listPath('/embedded/configurations')}?integrationInstanceConfigurationId=${result.id}`;
        case EmbeddedSearchAssetType.IntegrationWorkflow:
            return result.codeWorkflow
                ? `${listPath('/embedded/integrations')}?integrationId=${result.integrationId}`
                : `/embedded/integrations/${result.integrationId}/integration-workflows/${result.id}`;
        case EmbeddedSearchAssetType.McpServer:
            return `${listPath('/embedded/mcp-servers')}?mcpServerId=${result.id}`;
        default: {
            const unhandledType: never = type;

            return unhandledType;
        }
    }
};
