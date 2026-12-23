import {
    AGENT_GROUP_WIDTH,
    ROOT_CLUSTER_HANDLE_EDGE_BUFFER_RATIO,
    ROOT_CLUSTER_HANDLE_STEP,
    ROOT_CLUSTER_MIN_HANDLE_SPACING,
    ROOT_CLUSTER_WIDTH,
} from '@/shared/constants';
import {ClusterElementType, ComponentDefinition, WorkflowTask} from '@/shared/middleware/platform/configuration';
import {
    ClusterElementItemType,
    ClusterElementsType,
    NestedClusterRootComponentDefinitionType,
    WorkflowNodeType,
} from '@/shared/types';

interface InitializeClusterElementsObjectProps {
    clusterElementsData: ClusterElementsType;
    mainClusterRootTask: WorkflowTask;
    mainClusterRootComponentDefinition: ComponentDefinition;
}

export function initializeClusterElementsObject({
    clusterElementsData,
    mainClusterRootComponentDefinition,
    mainClusterRootTask,
}: InitializeClusterElementsObjectProps) {
    const clusterElements: ClusterElementsType = {};

    if (!mainClusterRootComponentDefinition.clusterElementTypes) {
        return clusterElements;
    }

    const mainClusterRootType = mainClusterRootTask.type?.split('/')[2];

    const filteredClusterElementTypes = (() => {
        if (
            mainClusterRootComponentDefinition.actionClusterElementTypes &&
            Object.keys(mainClusterRootComponentDefinition.actionClusterElementTypes).length > 0 &&
            mainClusterRootType
        ) {
            return mainClusterRootComponentDefinition.actionClusterElementTypes[mainClusterRootType] || [];
        } else {
            return mainClusterRootComponentDefinition.clusterElementTypes.map((type) => type.name);
        }
    })();

    mainClusterRootComponentDefinition.clusterElementTypes.forEach((elementType) => {
        const matchingType = filteredClusterElementTypes.some((type) => {
            return type === elementType.name;
        });

        if (!matchingType) {
            return;
        }

        const clusterElementType = convertNameToCamelCase(elementType.name || '');

        const elementData = clusterElementsData?.[clusterElementType];

        if (elementType.multipleElements) {
            clusterElements[clusterElementType] = toClusterElementItems(elementData).map((element) => ({
                clusterElements: element.clusterElements,
                label: element.label,
                metadata: element.metadata,
                name: element.name,
                parameters: element.parameters || {},
                type: element.type,
            }));
        } else {
            if (elementData && isPlainObject(elementData)) {
                clusterElements[clusterElementType] = {
                    clusterElements: elementData.clusterElements,
                    label: elementData.label,
                    metadata: elementData.metadata,
                    name: elementData.name,
                    parameters: elementData.parameters || {},
                    type: elementData.type,
                };
            } else {
                clusterElements[clusterElementType] = null;
            }
        }
    });

    return clusterElements;
}

interface AddElementToClusterRootProps {
    clusterElementTypeLabel: string;
    clusterElementValue: ClusterElementItemType;
    clusterElements: ClusterElementsType;
    isMultipleElements: boolean;
}

export function addElementToClusterRoot({
    clusterElementTypeLabel,
    clusterElementValue,
    clusterElements,
    isMultipleElements,
}: AddElementToClusterRootProps) {
    if (isMultipleElements) {
        return {
            ...clusterElements,
            [clusterElementTypeLabel]: [
                ...toClusterElementItems(clusterElements[clusterElementTypeLabel]),
                clusterElementValue,
            ],
        };
    } else {
        return {
            ...clusterElements,
            [clusterElementTypeLabel]: clusterElementValue,
        };
    }
}

export function getTypeSegments(type: string = ''): {componentName: string; version: number; operationName: string} {
    const segments = type.split('/');

    return {
        componentName: segments[0] || '',
        operationName: segments[2] || '',
        version: +(segments[1] || '').replace('v', '') || 1,
    };
}

export function extractClusterElementComponentOperations(
    clusterElements: ClusterElementsType,
    existingClusterElementsOperations: WorkflowNodeType[] = []
): WorkflowNodeType[] {
    if (!clusterElements) {
        return existingClusterElementsOperations;
    }

    const processClusterElement = (
        collectedOperations: WorkflowNodeType[],
        element: ClusterElementItemType
    ): WorkflowNodeType[] => {
        if (!element) {
            return collectedOperations;
        }

        const {componentName, operationName, version} = getTypeSegments(element.type);

        // Add the current element's operation to the collectedOperations
        collectedOperations.push({
            name: componentName,
            operationName,
            version,
            workflowNodeName: element.name || '',
        });

        // Process nested cluster elements
        if (element.clusterElements) {
            return extractClusterElementComponentOperations(element.clusterElements, collectedOperations);
        }

        return collectedOperations;
    };

    // Process all elements in the clusterElements object
    return Object.values(clusterElements).reduce((collectedOperations, element) => {
        if (Array.isArray(element)) {
            return element.reduce(
                (operations: WorkflowNodeType[], clusterElement: ClusterElementItemType) =>
                    processClusterElement(operations, clusterElement),
                collectedOperations
            );
        } else if (element && isPlainObject(element)) {
            return processClusterElement(collectedOperations, element);
        }

        return collectedOperations;
    }, existingClusterElementsOperations);
}

export function getNestedClusterElements(element: unknown): ClusterElementsType | undefined {
    if (!isPlainObject(element)) {
        return undefined;
    }

    const {clusterElements, extensions} = element as {
        clusterElements?: ClusterElementsType;
        extensions?: {clusterElements?: ClusterElementsType};
    };

    return clusterElements || extensions?.clusterElements;
}

export function extractClusterElementIcons(
    clusterElements: ClusterElementsType,
    collectedIcons: Array<{icon: string; label: string}> = []
): Array<{icon: string; label: string}> {
    if (!clusterElements) {
        console.error('Cluster elements not found');

        return collectedIcons;
    }

    const processClusterElement = (element: ClusterElementItemType) => {
        if (!element) {
            console.error('Cluster element not found');

            return;
        }

        const {componentName} = getTypeSegments(element.type);

        collectedIcons.push({
            icon: `/icons/${componentName}.svg`,
            label: element.label || componentName || '',
        });

        const nestedClusterElements = getNestedClusterElements(element);

        if (nestedClusterElements) {
            extractClusterElementIcons(nestedClusterElements, collectedIcons);
        }
    };

    Object.values(clusterElements).forEach((element) => {
        if (Array.isArray(element)) {
            element.forEach(processClusterElement);
        } else if (isPlainObject(element)) {
            processClusterElement(element);
        }
    });

    return collectedIcons;
}

export function getClusterElementByName(clusterElements: ClusterElementsType, elementName: string) {
    if (!clusterElements) {
        console.error('Cluster elements not found');

        return undefined;
    }

    const elements = Object.values(clusterElements);
    let matchingElement: ClusterElementItemType | undefined;

    elements.forEach((element) => {
        if (matchingElement) {
            return;
        }

        if (Array.isArray(element)) {
            element.forEach((element) => {
                if (matchingElement) {
                    return;
                }

                if (element.name === elementName) {
                    matchingElement = element;

                    return;
                }

                if (element.clusterElements) {
                    const matchingNestedElement = getClusterElementByName(element.clusterElements, elementName);

                    if (matchingNestedElement) {
                        matchingElement = matchingNestedElement;
                    }
                }
            });
        } else if (isPlainObject(element)) {
            if (matchingElement) {
                return;
            }

            if (element.name === elementName) {
                matchingElement = element as ClusterElementItemType;

                return;
            }

            if (element.clusterElements) {
                const matchingNestedElement = getClusterElementByName(element.clusterElements, elementName);

                if (matchingNestedElement) {
                    matchingElement = matchingNestedElement;
                }
            }
        }
    });

    return matchingElement;
}

const CANVAS_HIDDEN_CLUSTER_ELEMENT_TYPE_NAMES = ['TYPING_INDICATORS'];

interface GetFilteredClusterElementTypesProps {
    clusterRootComponentDefinition: ComponentDefinition | NestedClusterRootComponentDefinitionType;
    currentClusterElementsType?: string;
    isNestedClusterRoot?: boolean;
    operationName?: string;
}

export function getFilteredClusterElementTypes({
    clusterRootComponentDefinition,
    currentClusterElementsType,
    isNestedClusterRoot,
    operationName,
}: GetFilteredClusterElementTypesProps): ClusterElementType[] {
    if (!clusterRootComponentDefinition || !clusterRootComponentDefinition.clusterElementTypes) {
        return [];
    }

    const canvasClusterElementTypes = clusterRootComponentDefinition.clusterElementTypes.filter(
        (elementType) => !CANVAS_HIDDEN_CLUSTER_ELEMENT_TYPE_NAMES.includes(elementType.name || '')
    );

    if (isNestedClusterRoot) {
        return canvasClusterElementTypes.filter((elementType) => {
            if (!currentClusterElementsType) {
                return true;
            }

            const elementTypes = clusterRootComponentDefinition.clusterElementClusterElementTypes;

            if (!elementTypes || Object.keys(elementTypes).length === 0) {
                return true;
            }

            const nestedClusterRootElementTypes = elementTypes[currentClusterElementsType || ''];

            if (!nestedClusterRootElementTypes) {
                return true;
            }

            return nestedClusterRootElementTypes.includes(elementType.name || '');
        });
    } else if (operationName) {
        return canvasClusterElementTypes.filter((elementType) => {
            const actionTypes = clusterRootComponentDefinition.actionClusterElementTypes;

            if (!actionTypes || Object.keys(actionTypes).length === 0) {
                return true;
            }

            const operationElementTypes = actionTypes[operationName];

            if (!operationElementTypes) {
                return true;
            }

            return operationElementTypes.includes(elementType.name || '');
        });
    }

    return canvasClusterElementTypes;
}

/**
 * The width of the box that holds elements of this type. Only an agent step holds nothing but agents or guardrails.
 */
export function calculateParentNodeWidth(handleCount: number, childClusterElementType?: string): number {
    const isAgentStep = childClusterElementType === 'agents' || childClusterElementType === 'guardrails';

    return calculateNodeWidth(handleCount, isAgentStep ? 'agents' : undefined);
}

/**
 * A group of agents, such as a conditional, and the guardrail step have a single handle and a short text, so their box
 * is narrower.
 */
export function calculateNodeWidth(handleCount: number, clusterElementType?: string): number {
    if (handleCount === 1 && clusterElementType === 'agents') {
        return AGENT_GROUP_WIDTH;
    }

    const baseWidth = ROOT_CLUSTER_WIDTH;
    const handleStep = ROOT_CLUSTER_HANDLE_STEP;

    const minimumWidth =
        handleCount > 1
            ? ((handleCount - 1) * ROOT_CLUSTER_MIN_HANDLE_SPACING) / (1 - 2 * ROOT_CLUSTER_HANDLE_EDGE_BUFFER_RATIO)
            : 0;

    if (!handleCount || handleCount <= 4) {
        return Math.max(baseWidth, minimumWidth);
    }

    return Math.max(baseWidth + (handleCount - 4) * handleStep, minimumWidth);
}

interface GetHandlePositionProps {
    handlesCount: number;
    index: number;
    nodeWidth: number;
}

export function getHandlePosition({handlesCount, index, nodeWidth}: GetHandlePositionProps): number {
    const nodeEdgeBuffer = nodeWidth * ROOT_CLUSTER_HANDLE_EDGE_BUFFER_RATIO;

    const usableNodeWidth = nodeWidth - nodeEdgeBuffer * 2;

    if (handlesCount === 1) {
        return nodeWidth / 2;
    }

    const stepWidth = usableNodeWidth / (handlesCount - 1);

    const handlePosition = nodeEdgeBuffer + stepWidth * index;

    return handlePosition;
}

export function convertNameToCamelCase(typeName: string): string {
    let convertedTypeName = typeName.toLowerCase();

    if (typeName.includes('_')) {
        const [firstWord, ...remainingWords] = typeName.toLowerCase().split('_');

        const capitalizedWords = remainingWords.map((word) => word.charAt(0).toUpperCase() + word.slice(1));

        convertedTypeName = `${firstWord}${capitalizedWords.join('')}`;
    }

    return convertedTypeName;
}

export function convertNameToSnakeCase(type: string): string {
    return type.replace(/[A-Z]/g, (letter) => `_${letter.toLowerCase()}`).toUpperCase();
}

export function getClusterElementsLabel(clusterElementType: string) {
    clusterElementType = clusterElementType.replace(/([a-z])([A-Z])/g, '$1 $2');

    return clusterElementType.charAt(0).toUpperCase() + clusterElementType.slice(1);
}

export function isPlainObject(value: unknown): value is Record<string, unknown> {
    return typeof value === 'object' && value !== null && !Array.isArray(value);
}

export function toClusterElementItems(value: unknown): ClusterElementItemType[] {
    if (Array.isArray(value)) {
        return value;
    }

    if (isPlainObject(value)) {
        return [value as ClusterElementItemType];
    }

    return [];
}
