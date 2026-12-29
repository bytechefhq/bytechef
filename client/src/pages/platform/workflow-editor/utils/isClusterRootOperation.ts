interface ClusterRootOperationComponentDefinitionI {
    actionClusterElementTypes?: Record<string, string[]>;
    clusterRoot?: boolean;
}

export default function isClusterRootOperation(
    componentDefinition: ClusterRootOperationComponentDefinitionI,
    operationName?: string
): boolean {
    if (!componentDefinition.clusterRoot) {
        return false;
    }

    if (!operationName || !componentDefinition.actionClusterElementTypes) {
        return true;
    }

    const clusterElementTypeNames = componentDefinition.actionClusterElementTypes[operationName];

    return !clusterElementTypeNames || clusterElementTypeNames.length > 0;
}
