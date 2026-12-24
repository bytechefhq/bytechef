import {ComponentDefinition} from '@/shared/middleware/platform/configuration';
import {ClusterElementsType, NestedClusterRootComponentDefinitionType} from '@/shared/types';
import {describe, expect, it} from 'vitest';

import createClusterElementsEdges from '../createClusterElementsEdges';
import createClusterElementNodes from '../createClusterElementsNodes';

const aiAgentComponentDefinition = {
    clusterElementTypes: [
        {key: 'chatMemory', label: 'Memory', multipleElements: false, name: 'CHAT_MEMORY'},
        {key: 'tools', label: 'Tools', multipleElements: true, name: 'TOOLS'},
    ],
    name: 'aiAgent',
} as unknown as ComponentDefinition;

const nestedClusterRootsDefinitions = {
    aiAgentUtils: {
        clusterElementTypes: [{key: 'tools', label: 'Tools', multipleElements: true, name: 'TOOLS'}],
        name: 'aiAgentUtils',
    },
    chatMemory: {
        clusterElementTypes: [{key: 'model', label: 'Model', multipleElements: false, name: 'MODEL'}],
        name: 'chatMemory',
    },
} as unknown as Record<string, NestedClusterRootComponentDefinitionType>;

function createEdgeIds(clusterElements: ClusterElementsType): string[] {
    const nodes = createClusterElementNodes({
        clusterElements,
        clusterRootId: 'agent_1',
        currentRootComponentDefinition: aiAgentComponentDefinition,
        nestedClusterRootsDefinitions,
    });

    return createClusterElementsEdges({
        clusterRootComponentDefinition: aiAgentComponentDefinition,
        clusterRootId: 'agent_1',
        nestedClusterRootsDefinitions,
        nodes,
    }).map((edge) => edge.id);
}

describe('createClusterElementsEdges', () => {
    it('connects the empty slot of a single nested root that has no elements of its own', () => {
        const edgeIds = createEdgeIds({
            chatMemory: {name: 'chatMemory_1', type: 'chatMemory/v1/chatMemory'},
        });

        expect(edgeIds).toContain('chatMemory_1=>chatMemory_1-model-placeholder-0');
    });

    it('connects the empty slot of a nested root among multiple elements that has no elements of its own', () => {
        const edgeIds = createEdgeIds({
            tools: [{name: 'approvalToolGate_1', type: 'aiAgentUtils/v1/approvalToolGate'}],
        });

        expect(edgeIds).toContain('approvalToolGate_1=>approvalToolGate_1-tools-placeholder-0');
    });
});
