import {ComponentDefinition} from '@/shared/middleware/platform/configuration';
import {describe, expect, it} from 'vitest';

import {getFilteredClusterElementTypes} from '../clusterElementsUtils';

const aiAgentComponentDefinition = {
    actionClusterElementTypes: {chat: ['MODEL', 'TOOLS', 'TYPING_INDICATORS']},
    clusterElementTypes: [
        {label: 'Model', multipleElements: false, name: 'MODEL'},
        {label: 'Tools', multipleElements: true, name: 'TOOLS'},
        {label: 'Typing Indicators', multipleElements: true, name: 'TYPING_INDICATORS'},
    ],
    name: 'aiAgent',
} as unknown as ComponentDefinition;

describe('getFilteredClusterElementTypes', () => {
    it('hides the typing indicators slot from the canvas', () => {
        const clusterElementTypes = getFilteredClusterElementTypes({
            clusterRootComponentDefinition: aiAgentComponentDefinition,
        });

        expect(clusterElementTypes.map((clusterElementType) => clusterElementType.name)).toEqual(['MODEL', 'TOOLS']);
    });

    it('hides the typing indicators slot when the operation allows it', () => {
        const clusterElementTypes = getFilteredClusterElementTypes({
            clusterRootComponentDefinition: aiAgentComponentDefinition,
            operationName: 'chat',
        });

        expect(clusterElementTypes.map((clusterElementType) => clusterElementType.name)).toEqual(['MODEL', 'TOOLS']);
    });
});
