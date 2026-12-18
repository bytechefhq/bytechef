export interface ApiCollectionEndpointDataI {
    enabled: boolean;
    httpMethod: string;
    id?: number;
    name?: string;
    path: string;
    workflowLabel?: string;
    workflowUuid?: string;
}

export interface ApiCollectionDataI {
    collectionVersion?: number;
    contextPath?: string;
    description?: string;
    enabled: boolean;
    endpoints: ApiCollectionEndpointDataI[];
    environment?: string;
    id?: number;
    name: string;
    projectName?: string;
    projectVersion?: number;
}

function toRecord(value: unknown): Record<string, unknown> | undefined {
    return value && typeof value === 'object' && !Array.isArray(value) ? (value as Record<string, unknown>) : undefined;
}

function toOptionalNumber(value: unknown): number | undefined {
    return typeof value === 'number' ? value : undefined;
}

function toOptionalString(value: unknown): string | undefined {
    return typeof value === 'string' && value ? value : undefined;
}

function toEndpoint(value: unknown): ApiCollectionEndpointDataI | undefined {
    const endpoint = toRecord(value);

    if (!endpoint) {
        return undefined;
    }

    return {
        enabled: endpoint.enabled === true,
        httpMethod: toOptionalString(endpoint.httpMethod) || 'UNKNOWN',
        id: toOptionalNumber(endpoint.id),
        name: toOptionalString(endpoint.name),
        path: toOptionalString(endpoint.path) || '',
        workflowLabel: toOptionalString(endpoint.workflowLabel),
        workflowUuid: toOptionalString(endpoint.workflowUuid),
    };
}

export function extractApiCollectionData(structuredContent: unknown): ApiCollectionDataI | undefined {
    const apiCollection = toRecord(structuredContent);

    if (!apiCollection || typeof apiCollection.name !== 'string' || !Array.isArray(apiCollection.endpoints)) {
        return undefined;
    }

    return {
        collectionVersion: toOptionalNumber(apiCollection.collectionVersion),
        contextPath: toOptionalString(apiCollection.contextPath),
        description: toOptionalString(apiCollection.description),
        enabled: apiCollection.enabled === true,
        endpoints: apiCollection.endpoints
            .map(toEndpoint)
            .filter((endpoint): endpoint is ApiCollectionEndpointDataI => endpoint !== undefined),
        environment: toOptionalString(apiCollection.environment),
        id: toOptionalNumber(apiCollection.id),
        name: apiCollection.name,
        projectName: toOptionalString(apiCollection.projectName),
        projectVersion: toOptionalNumber(apiCollection.projectVersion),
    };
}
