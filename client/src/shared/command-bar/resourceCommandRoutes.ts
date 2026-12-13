import {type CommandContextI, type ReplayableCommandActionType} from '@/shared/command-bar/types';
import {SearchAssetType} from '@/shared/middleware/graphql';
import {toRedesignedListPath} from '@/shared/navigation/automationNavigation';

const REDESIGNED_LISTS_FEATURE_FLAG = 'ff-7980';

export interface SearchResultRouteInputI {
    collectionId?: string;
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
        case SearchAssetType.ApiCollection:
            return `${listPath('/automation/api-platform/api-collections')}?apiCollectionId=${result.id}`;
        case SearchAssetType.ApiEndpoint:
            return result.collectionId
                ? `${listPath('/automation/api-platform/api-collections')}?apiCollectionId=${result.collectionId}&apiEndpointId=${result.id}`
                : listPath('/automation/api-platform/api-collections');
        case SearchAssetType.AssetFile:
            return `/automation/asset-files/${result.id}`;
        case SearchAssetType.Connection:
            return `${listPath('/automation/connections')}?connectionId=${result.id}`;
        case SearchAssetType.DataTable:
            return `/automation/datatables/${result.id}`;
        case SearchAssetType.Deployment:
            return `${listPath('/automation/deployments')}?projectDeploymentId=${result.id}`;
        case SearchAssetType.KnowledgeBase:
            return `${listPath('/automation/knowledge-bases')}/${result.id}`;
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
