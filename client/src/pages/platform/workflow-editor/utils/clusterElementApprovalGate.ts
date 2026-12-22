import {ClusterElementItemType, ClusterElementsType} from '@/shared/types';

import {getNestedClusterElements, toClusterElementItems} from '../../cluster-element-editor/utils/clusterElementsUtils';

export type ApprovalGatePlacementType = 'gated' | 'subagent' | 'ungated';

export const APPROVAL_TOOL_GATE_COMPONENT_NAME = 'aiAgentUtils';
export const APPROVAL_TOOL_GATE_COMPONENT_VERSION = 1;
export const APPROVAL_TOOL_GATE_ELEMENT_NAME = 'approvalToolGate';

const SUBAGENT = 'subagent';

const findPlacement = (
    clusterElements: ClusterElementsType | undefined,
    elementName: string,
    placement: ApprovalGatePlacementType
): ApprovalGatePlacementType | undefined => {
    for (const [elementType, elementValue] of Object.entries(clusterElements ?? {})) {
        const typePlacement = elementType === SUBAGENT ? SUBAGENT : placement;

        for (const element of toClusterElementItems(elementValue)) {
            if (element.name === elementName) {
                return typePlacement;
            }

            const isGate = element.type?.split('/')[2] === APPROVAL_TOOL_GATE_ELEMENT_NAME;

            const nestedPlacement = findPlacement(
                getNestedClusterElements(element),
                elementName,
                isGate && typePlacement !== SUBAGENT ? 'gated' : typePlacement
            );

            if (nestedPlacement) {
                return nestedPlacement;
            }
        }
    }

    return undefined;
};

const replaceElement = (
    clusterElements: ClusterElementsType,
    elementName: string,
    getReplacement: (element: ClusterElementItemType) => ClusterElementItemType
): ClusterElementsType => {
    const replace = (element: ClusterElementItemType): ClusterElementItemType => {
        if (element.name === elementName) {
            return getReplacement(element);
        }

        return element.clusterElements
            ? {...element, clusterElements: replaceElement(element.clusterElements, elementName, getReplacement)}
            : element;
    };

    return Object.fromEntries(
        Object.entries(clusterElements).map(([elementType, elementValue]) => [
            elementType,
            Array.isArray(elementValue) ? elementValue.map(replace) : elementValue && replace(elementValue),
        ])
    );
};

export function getApprovalGatePlacement(
    clusterElements: ClusterElementsType | undefined,
    elementName: string
): ApprovalGatePlacementType {
    return findPlacement(clusterElements, elementName, 'ungated') ?? 'ungated';
}

export function wrapInApprovalGate(
    clusterElements: ClusterElementsType,
    elementName: string,
    gate: ClusterElementItemType
): ClusterElementsType {
    return replaceElement(clusterElements, elementName, (element) => ({...gate, clusterElements: {tools: [element]}}));
}

export function updateClusterElementParameters(
    clusterElements: ClusterElementsType,
    elementName: string,
    parameters: NonNullable<ClusterElementItemType['parameters']>
): ClusterElementsType {
    return replaceElement(clusterElements, elementName, (element) => ({...element, parameters}));
}
