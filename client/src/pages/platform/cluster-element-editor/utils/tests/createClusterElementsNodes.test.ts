import {ComponentDefinition} from '@/shared/middleware/platform/configuration';
import {describe, expect, it} from 'vitest';

import createClusterElementNodes from '../createClusterElementsNodes';

const aiAgentComponentDefinition = {
    clusterElementTypes: [{key: 'rag', label: 'RAG', multipleElements: true, name: 'RAG'}],
    name: 'aiAgent',
} as unknown as ComponentDefinition;

describe('createClusterElementNodes', () => {
    it('should create a node for a legacy single element of a repeatable cluster element type', () => {
        const nodes = createClusterElementNodes({
            clusterElements: {rag: {name: 'questionAnswerRag_1', type: 'questionAnswerRag/v1/rag'}},
            clusterRootId: 'aiAgent_1',
            currentRootComponentDefinition: aiAgentComponentDefinition,
            nestedClusterRootsDefinitions: {},
        });

        expect(nodes.map((node) => node.id)).toContain('questionAnswerRag_1');
        expect(nodes.filter((node) => node.type === 'placeholder')).toHaveLength(1);
    });
});
