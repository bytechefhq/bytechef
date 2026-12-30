import {ComponentDefinition} from '@/shared/middleware/platform/configuration';
import {ClusterElementsType, NestedClusterRootComponentDefinitionType} from '@/shared/types';
import {Node} from '@xyflow/react';

import {isAgentGraph} from './agentGraph';
import {createMultipleElementsNode, createPlaceholderNode, createSingleElementsNode} from './clusterElementsNodesUtils';
import {
    convertNameToCamelCase,
    getFilteredClusterElementTypes,
    isPlainObject,
    toClusterElementItems,
} from './clusterElementsUtils';

interface CreateClusterElementNodesProps {
    clusterElements: ClusterElementsType;
    clusterRootId: string;
    currentRootComponentDefinition: ComponentDefinition | NestedClusterRootComponentDefinitionType;
    nestedClusterRootElementType?: string;
    nestedClusterRootsDefinitions: Record<string, NestedClusterRootComponentDefinitionType>;
    operationName?: string;
    topLevelClusterRootId?: string;
}

export default function createClusterElementNodes({
    clusterElements,
    clusterRootId,
    currentRootComponentDefinition,
    nestedClusterRootElementType,
    nestedClusterRootsDefinitions,
    operationName = '',
    topLevelClusterRootId = clusterRootId,
}: CreateClusterElementNodesProps) {
    if (!currentRootComponentDefinition || !currentRootComponentDefinition.clusterElementTypes || !clusterElements) {
        return [];
    }

    const createdNodes: Node[] = [];

    const nestedClusterRootRequirementMet =
        nestedClusterRootElementType &&
        nestedClusterRootsDefinitions &&
        Object.keys(nestedClusterRootsDefinitions).length > 0;

    const filteredClusterElementTypes = getFilteredClusterElementTypes({
        clusterRootComponentDefinition: currentRootComponentDefinition,
        currentClusterElementsType: nestedClusterRootElementType,
        isNestedClusterRoot: !!nestedClusterRootRequirementMet,
        operationName,
    });

    const parentClusterRootElementsTypeCount = filteredClusterElementTypes.length;

    filteredClusterElementTypes.forEach((clusterElementType, clusterElementTypeIndex) => {
        const clusterElementTypeName = convertNameToCamelCase(clusterElementType.name || '');
        const clusterElementTypeLabel = clusterElementType.label || '';
        const clusterElementTypeRequired = !!clusterElementType.required;
        const isMultipleClusterElementsNode = clusterElementType.multipleElements;
        const clusterElementValue = clusterElements[clusterElementTypeName];

        if (isMultipleClusterElementsNode) {
            const multipleClusterElementValues = toClusterElementItems(clusterElementValue);

            if (multipleClusterElementValues.length) {
                multipleClusterElementValues.forEach((element) => {
                    const filteredClusterElementTypes = getFilteredClusterElementTypes({
                        clusterRootComponentDefinition: nestedClusterRootsDefinitions[element.type?.split('/')[0]],
                        currentClusterElementsType: element.type?.split('/')[2] || '',
                        isNestedClusterRoot: true,
                    });

                    const isNestedClusterRoot = filteredClusterElementTypes.length > 0;

                    // Create the multiple element node
                    const multipleElementsNode = createMultipleElementsNode({
                        clusterElementTypeIndex,
                        clusterElementTypeName,
                        clusterRootId,
                        currentNestedRootElementTypesCount: isNestedClusterRoot
                            ? filteredClusterElementTypes.length
                            : undefined,
                        element,
                        isMultipleClusterElementsNode,
                        parentClusterRootElementsTypeCount,
                    });

                    // Set root parent/child relationship
                    multipleElementsNode.data.parentClusterRootId = clusterRootId;
                    multipleElementsNode.data.topLevelClusterRootId = topLevelClusterRootId;
                    multipleElementsNode.data.isNestedClusterRoot = isNestedClusterRoot;

                    if (clusterElementTypeName === 'agents' && nestedClusterRootElementType) {
                        const [componentName] = element.type.split('/');

                        if (isAgentGraph(componentName, nestedClusterRootElementType)) {
                            multipleElementsNode.data.agentGraphName = clusterRootId;
                        }
                    }

                    createdNodes.push(multipleElementsNode);

                    // Process nested roots
                    if (isNestedClusterRoot) {
                        const componentName = element.type?.split('/')[0];

                        const nestedClusterRootDefinition = nestedClusterRootsDefinitions[componentName];

                        if (nestedClusterRootDefinition) {
                            const nestedClusterElementNodes = createClusterElementNodes({
                                clusterElements: element.clusterElements ?? {},
                                clusterRootId: element.name,
                                currentRootComponentDefinition: nestedClusterRootDefinition,
                                nestedClusterRootElementType: element.type?.split('/')[2] || clusterElementTypeName,
                                nestedClusterRootsDefinitions,
                                topLevelClusterRootId,
                            });

                            createdNodes.push(...nestedClusterElementNodes);
                        }
                    }
                });
            }

            // Always add placeholders for multiple elements nodes
            const placeholderNode = createPlaceholderNode({
                clusterElementTypeIndex,
                clusterElementTypeLabel,
                clusterElementTypeName,
                clusterElementTypeRequired,
                clusterRootId,
                isMultipleClusterElementsNode,
                parentClusterRootElementsTypeCount,
            });

            createdNodes.push(placeholderNode);
        } else {
            if (clusterElementValue && isPlainObject(clusterElementValue)) {
                const filteredClusterElementTypes = getFilteredClusterElementTypes({
                    clusterRootComponentDefinition:
                        nestedClusterRootsDefinitions[clusterElementValue.type?.split('/')[0]],
                    currentClusterElementsType: clusterElementValue.type?.split('/')[2] || '',
                    isNestedClusterRoot: true,
                });

                const isNestedClusterRoot = filteredClusterElementTypes.length > 0;

                // Create the single element node
                const singleElementNode = createSingleElementsNode({
                    clusterElementItem: clusterElementValue,
                    clusterElementTypeIndex,
                    clusterElementTypeLabel,
                    clusterElementTypeName,
                    clusterElementTypeRequired,
                    clusterRootId,
                    currentNestedRootElementTypesCount: isNestedClusterRoot
                        ? filteredClusterElementTypes.length
                        : undefined,
                    parentClusterRootElementsTypeCount,
                });

                // Set root parent/child relationship
                singleElementNode.data.parentClusterRootId = clusterRootId;
                singleElementNode.data.topLevelClusterRootId = topLevelClusterRootId;
                singleElementNode.data.isNestedClusterRoot = isNestedClusterRoot;

                createdNodes.push(singleElementNode);

                // Process nested roots
                if (isNestedClusterRoot) {
                    const componentName = clusterElementValue.type?.split('/')[0];

                    const nestedClusterRootDefinition = nestedClusterRootsDefinitions[componentName];

                    if (nestedClusterRootDefinition) {
                        const nestedClusterElementNodes = createClusterElementNodes({
                            clusterElements: clusterElementValue.clusterElements ?? {},
                            clusterRootId: clusterElementValue.name,
                            currentRootComponentDefinition: nestedClusterRootDefinition,
                            nestedClusterRootElementType:
                                clusterElementValue.type?.split('/')[2] || clusterElementTypeName,
                            nestedClusterRootsDefinitions,
                            topLevelClusterRootId,
                        });

                        createdNodes.push(...nestedClusterElementNodes);
                    }
                }
            } else {
                const placeholderNode = createPlaceholderNode({
                    clusterElementTypeIndex,
                    clusterElementTypeLabel,
                    clusterElementTypeName,
                    clusterElementTypeRequired,
                    clusterRootId,
                    parentClusterRootElementsTypeCount,
                });

                createdNodes.push(placeholderNode);
            }
        }
    });

    return createdNodes;
}
