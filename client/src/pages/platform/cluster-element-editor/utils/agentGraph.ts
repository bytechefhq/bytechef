import {ClusterElementItemType, ClusterElementsType, GraphTransitionType} from '@/shared/types';

import {removeTransitionsForNode} from '../../workflow-editor/utils/graph/graphTransitionMutations';
import {isPlainObject} from './clusterElementsUtils';

export const SPRING_AGENT_COMPONENT_NAME = 'springAgent';

export function isAgentGraph(componentName: string, elementName: string): boolean {
    return componentName === SPRING_AGENT_COMPONENT_NAME && elementName === 'graph';
}

/**
 * Removes what a graph or a conditional says about an agent that is deleted. Any other element is returned as it is.
 */
export function removeAgentFromGroup(element: ClusterElementItemType, agentName: string): ClusterElementItemType {
    const [componentName] = element.type.split('/');

    if (componentName !== SPRING_AGENT_COMPONENT_NAME || !element.parameters) {
        return element;
    }

    const parameters = {...element.parameters};

    if (Array.isArray(parameters.transitions)) {
        parameters.transitions = removeTransitionsForNode(parameters.transitions.filter(Boolean), agentName);
    }

    if (Array.isArray(parameters.branches)) {
        parameters.branches = parameters.branches.filter((branch) => branch?.to !== agentName);
    }

    if (parameters.startNode === agentName) {
        delete parameters.startNode;
    }

    return {...element, parameters};
}

/**
 * Changes the transitions of the graph with the given name, at any depth. The same object is returned if nothing
 * changes.
 */
export function updateGraphTransitions(
    clusterElements: ClusterElementsType,
    graphName: string,
    mutate: (transitions: GraphTransitionType[]) => GraphTransitionType[]
): ClusterElementsType {
    const updateElement = (element: ClusterElementItemType): ClusterElementItemType => {
        if (element.name === graphName) {
            const transitions: GraphTransitionType[] = element.parameters?.transitions ?? [];
            const updatedTransitions = mutate(transitions);

            return updatedTransitions === transitions
                ? element
                : {...element, parameters: {...element.parameters, transitions: updatedTransitions}};
        }

        if (!element.clusterElements) {
            return element;
        }

        const updatedClusterElements = updateGraphTransitions(element.clusterElements, graphName, mutate);

        return updatedClusterElements === element.clusterElements
            ? element
            : {...element, clusterElements: updatedClusterElements};
    };

    let changed = false;

    const updatedEntries = Object.entries(clusterElements).map(([elementType, elementValue]) => {
        if (Array.isArray(elementValue)) {
            const updatedElements = elementValue.map(updateElement);

            if (updatedElements.every((updatedElement, index) => updatedElement === elementValue[index])) {
                return [elementType, elementValue];
            }

            changed = true;

            return [elementType, updatedElements];
        }

        if (isPlainObject(elementValue)) {
            const updatedElement = updateElement(elementValue as ClusterElementItemType);

            changed = changed || updatedElement !== elementValue;

            return [elementType, updatedElement];
        }

        return [elementType, elementValue];
    });

    return changed ? Object.fromEntries(updatedEntries) : clusterElements;
}
