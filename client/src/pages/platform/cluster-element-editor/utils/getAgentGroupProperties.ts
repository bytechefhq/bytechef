import {ClusterElementsType, NodeDataType, PropertyAllType} from '@/shared/types';

import {SPRING_AGENT_COMPONENT_NAME} from './agentGraph';
import {getClusterElementByName, toClusterElementItems} from './clusterElementsUtils';

const AGENT_NAME_PROPERTIES = new Set(['from', 'startNode', 'to']);

/**
 * The fields of a graph or a conditional that hold the name of one of its agents, as a list of these agents. The server
 * defines them as texts, because it does not know the agents.
 */
export default function getAgentGroupProperties(
    properties: PropertyAllType[] | undefined,
    currentNode: NodeDataType | undefined,
    rootClusterElements: ClusterElementsType | undefined
): PropertyAllType[] | undefined {
    if (
        !properties ||
        !rootClusterElements ||
        !currentNode?.clusterElementType ||
        currentNode.componentName !== SPRING_AGENT_COMPONENT_NAME
    ) {
        return properties;
    }

    const group = getClusterElementByName(rootClusterElements, currentNode.workflowNodeName);

    const agents = toClusterElementItems(group?.clusterElements?.agents);

    if (!agents.length) {
        return properties;
    }

    const options = agents.map(({label, name}) => ({
        label: label && label !== name ? `${label} (${name})` : name,
        value: name,
    }));

    const addOptions = (property: PropertyAllType): PropertyAllType => {
        if (property.name && AGENT_NAME_PROPERTIES.has(property.name)) {
            return {...property, controlType: 'SELECT', options} as PropertyAllType;
        }

        return {
            ...property,
            ...(property.items && {items: (property.items as PropertyAllType[]).map(addOptions)}),
            ...(property.properties && {properties: property.properties.map(addOptions)}),
        } as PropertyAllType;
    };

    return properties.map(addOptions);
}
