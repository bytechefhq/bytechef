import {type ReplayableCommandActionType} from '@/shared/command-bar/types';
import {SearchAssetType} from '@/shared/middleware/graphql';

export interface SearchResultRouteInputI {
    id: string;
    knowledgeBaseId?: string;
    projectId?: string;
    projectWorkflowId?: string;
    type: SearchAssetType;
}

export const buildSearchResultRoute = (result: SearchResultRouteInputI): string | undefined => {
    const type = result.type;

    switch (type) {
        case SearchAssetType.ApiCollection:
        case SearchAssetType.ApiEndpoint:
            return '/automation/api-platform/api-collections';
        case SearchAssetType.Connection:
            return '/automation/connections';
        case SearchAssetType.DataTable:
            return `/automation/datatables/${result.id}`;
        case SearchAssetType.Deployment:
            return '/automation/deployments';
        case SearchAssetType.KnowledgeBase:
            return `/automation/knowledge-bases/${result.id}`;
        case SearchAssetType.KnowledgeBaseDocument:
            return result.knowledgeBaseId ? `/automation/knowledge-bases/${result.knowledgeBaseId}` : undefined;
        case SearchAssetType.Project:
            return result.projectWorkflowId
                ? `/automation/projects/${result.id}/project-workflows/${result.projectWorkflowId}`
                : '/automation/projects';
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

export function buildSearchResultActions(result: SearchResultRouteInputI): ReplayableCommandActionType[] {
    const to = buildSearchResultRoute(result);

    if (!to) {
        return [];
    }

    return [{to, type: 'navigate'}];
}
