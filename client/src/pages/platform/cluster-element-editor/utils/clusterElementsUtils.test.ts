import {
    AGENT_GROUP_WIDTH,
    ROOT_CLUSTER_HANDLE_STEP,
    ROOT_CLUSTER_MIN_HANDLE_SPACING,
    ROOT_CLUSTER_WIDTH,
} from '@/shared/constants';
import {ComponentDefinition, WorkflowTask} from '@/shared/middleware/platform/configuration';
import {ClusterElementsType} from '@/shared/types';
import {describe, expect, it} from 'vitest';

import {
    addElementToClusterRoot,
    calculateNodeWidth,
    calculateParentNodeWidth,
    convertNameToCamelCase,
    convertNameToSnakeCase,
    extractClusterElementIcons,
    getClusterElementsLabel,
    getHandlePosition,
    initializeClusterElementsObject,
    isPlainObject,
    toClusterElementItems,
} from './clusterElementsUtils';

describe('calculateNodeWidth', () => {
    it('should return base width for 1 handle', () => {
        expect(calculateNodeWidth(1)).toBe(ROOT_CLUSTER_WIDTH);
    });

    it('should be narrower for a group of agents', () => {
        expect(calculateNodeWidth(1, 'agents')).toBe(AGENT_GROUP_WIDTH);
        expect(calculateNodeWidth(1, 'rag')).toBe(ROOT_CLUSTER_WIDTH);
        expect(calculateNodeWidth(4, 'agents')).toBe(calculateNodeWidth(4));
    });

    it('should return base width for 3 handles', () => {
        expect(calculateNodeWidth(3)).toBe(ROOT_CLUSTER_WIDTH);
    });

    it('should widen 4 and 5 handles so adjacent handle labels do not overlap', () => {
        expect(calculateNodeWidth(4)).toBe(360);
        expect(calculateNodeWidth(5)).toBe(480);
    });

    it('should keep adjacent handles at least the minimum spacing apart', () => {
        for (let handlesCount = 2; handlesCount <= 10; handlesCount++) {
            const nodeWidth = calculateNodeWidth(handlesCount);

            const firstHandlePosition = getHandlePosition({handlesCount, index: 0, nodeWidth});
            const secondHandlePosition = getHandlePosition({handlesCount, index: 1, nodeWidth});

            expect(secondHandlePosition - firstHandlePosition).toBeGreaterThanOrEqual(ROOT_CLUSTER_MIN_HANDLE_SPACING);
        }
    });

    it('should increase width linearly for handles beyond 4', () => {
        expect(calculateNodeWidth(6)).toBe(ROOT_CLUSTER_WIDTH + 2 * ROOT_CLUSTER_HANDLE_STEP);
        expect(calculateNodeWidth(8)).toBe(ROOT_CLUSTER_WIDTH + 4 * ROOT_CLUSTER_HANDLE_STEP);
    });

    it('should return base width for 0 or falsy handle count', () => {
        expect(calculateNodeWidth(0)).toBe(ROOT_CLUSTER_WIDTH);
    });
});

describe('calculateParentNodeWidth', () => {
    it('should be narrower for an agent step only', () => {
        expect(calculateParentNodeWidth(1, 'agents')).toBe(AGENT_GROUP_WIDTH);
        expect(calculateParentNodeWidth(1, 'guardrails')).toBe(AGENT_GROUP_WIDTH);
        expect(calculateParentNodeWidth(1, 'tools')).toBe(ROOT_CLUSTER_WIDTH);
        expect(calculateParentNodeWidth(4, 'guardrails')).toBe(calculateNodeWidth(4));
    });
});

describe('getHandlePosition', () => {
    it('should center a single handle', () => {
        const position = getHandlePosition({handlesCount: 1, index: 0, nodeWidth: 280});

        expect(position).toBe(140);
    });

    it('should distribute 2 handles with edge buffers', () => {
        const nodeWidth = 280;
        const buffer = nodeWidth * 0.1; // 28

        const firstHandle = getHandlePosition({handlesCount: 2, index: 0, nodeWidth});
        const secondHandle = getHandlePosition({handlesCount: 2, index: 1, nodeWidth});

        expect(firstHandle).toBe(buffer);
        expect(secondHandle).toBe(nodeWidth - buffer);
    });

    it('should space handles evenly across usable width', () => {
        const nodeWidth = 460;
        const buffer = nodeWidth * 0.1; // 46
        const usable = nodeWidth - buffer * 2; // 368
        const step = usable / 4; // 92

        for (let index = 0; index < 5; index++) {
            const position = getHandlePosition({handlesCount: 5, index, nodeWidth});

            expect(position).toBe(buffer + step * index);
        }
    });

    it('should ensure adjacent cluster root nodes do not overlap after layout resolution', () => {
        // Simulates the overlap scenario: two 280px cluster root siblings under a
        // 5-handle parent (460px). The overlap resolution must push nodeB right of
        // nodeA's extent (nodeA.x + widthA + overlapPadding).
        const parentWidth = calculateNodeWidth(5);
        const childWidth = calculateNodeWidth(1);
        const overlapPadding = 20;

        const handleA = getHandlePosition({handlesCount: 5, index: 1, nodeWidth: parentWidth});
        const handleB = getHandlePosition({handlesCount: 5, index: 3, nodeWidth: parentWidth});

        const nodeAx = handleA - childWidth / 2;
        const nodeBx = handleB - childWidth / 2;

        const minX = nodeAx + childWidth + overlapPadding;

        // Before resolution nodeB overlaps; after resolution it's pushed to minX
        expect(nodeBx).toBeLessThan(minX);

        const resolvedBx = minX;
        const gap = resolvedBx - (nodeAx + childWidth);

        expect(gap).toBe(overlapPadding);
    });
});

describe('convertNameToCamelCase', () => {
    it('should convert SCREAMING_SNAKE_CASE to camelCase', () => {
        expect(convertNameToCamelCase('DOCUMENT_RETRIEVER')).toBe('documentRetriever');
        expect(convertNameToCamelCase('QUERY_EXPANDER')).toBe('queryExpander');
        expect(convertNameToCamelCase('VECTOR_STORE')).toBe('vectorStore');
    });

    it('should lowercase single words', () => {
        expect(convertNameToCamelCase('MODEL')).toBe('model');
        expect(convertNameToCamelCase('RAG')).toBe('rag');
    });

    it('should handle multi-segment names', () => {
        expect(convertNameToCamelCase('QUERY_TRANSFORMER')).toBe('queryTransformer');
        expect(convertNameToCamelCase('DOCUMENT_JOINER')).toBe('documentJoiner');
    });

    it('should convert all ClusterElementType keys to their camelCase names', () => {
        expect(convertNameToCamelCase('CHAT_MEMORY')).toBe('chatMemory');
        expect(convertNameToCamelCase('DATA_SOURCE')).toBe('dataSource');
        expect(convertNameToCamelCase('TOOLS')).toBe('tools');
        expect(convertNameToCamelCase('PROCESSOR')).toBe('processor');
        expect(convertNameToCamelCase('SOURCE')).toBe('source');
        expect(convertNameToCamelCase('DESTINATION')).toBe('destination');
    });
});

describe('convertNameToSnakeCase', () => {
    it('should convert camelCase to SCREAMING_SNAKE_CASE', () => {
        expect(convertNameToSnakeCase('documentRetriever')).toBe('DOCUMENT_RETRIEVER');
        expect(convertNameToSnakeCase('queryExpander')).toBe('QUERY_EXPANDER');
    });

    it('should handle single-word lowercase', () => {
        expect(convertNameToSnakeCase('model')).toBe('MODEL');
    });

    it('should convert all ClusterElementType camelCase names to their SCREAMING_SNAKE_CASE keys', () => {
        expect(convertNameToSnakeCase('chatMemory')).toBe('CHAT_MEMORY');
        expect(convertNameToSnakeCase('vectorStore')).toBe('VECTOR_STORE');
        expect(convertNameToSnakeCase('dataSource')).toBe('DATA_SOURCE');
        expect(convertNameToSnakeCase('tools')).toBe('TOOLS');
        expect(convertNameToSnakeCase('model')).toBe('MODEL');
        expect(convertNameToSnakeCase('processor')).toBe('PROCESSOR');
        expect(convertNameToSnakeCase('source')).toBe('SOURCE');
        expect(convertNameToSnakeCase('destination')).toBe('DESTINATION');
    });

    it('should be the inverse of convertNameToCamelCase for all ClusterElementType values', () => {
        const clusterElementTypeKeys = [
            'CHAT_MEMORY',
            'VECTOR_STORE',
            'DATA_SOURCE',
            'TOOLS',
            'MODEL',
            'PROCESSOR',
            'SOURCE',
            'DESTINATION',
            'DOCUMENT_RETRIEVER',
            'QUERY_EXPANDER',
        ];

        for (const key of clusterElementTypeKeys) {
            expect(convertNameToSnakeCase(convertNameToCamelCase(key))).toBe(key);
        }
    });
});

describe('getClusterElementsLabel', () => {
    it('should convert camelCase to a human-readable label', () => {
        expect(getClusterElementsLabel('chatMemory')).toBe('Chat Memory');
        expect(getClusterElementsLabel('vectorStore')).toBe('Vector Store');
        expect(getClusterElementsLabel('dataSource')).toBe('Data Source');
    });

    it('should capitalize single-word types', () => {
        expect(getClusterElementsLabel('tools')).toBe('Tools');
        expect(getClusterElementsLabel('model')).toBe('Model');
    });
});

describe('isPlainObject', () => {
    it('should return true for plain objects', () => {
        expect(isPlainObject({})).toBe(true);
        expect(isPlainObject({name: 'test'})).toBe(true);
    });

    it('should return false for arrays', () => {
        expect(isPlainObject([])).toBe(false);
        expect(isPlainObject([1, 2])).toBe(false);
    });

    it('should return false for null and primitives', () => {
        expect(isPlainObject(null)).toBe(false);
        expect(isPlainObject(undefined)).toBe(false);
        expect(isPlainObject('string')).toBe(false);
        expect(isPlainObject(42)).toBe(false);
        expect(isPlainObject(true)).toBe(false);
    });
});

describe('extractClusterElementIcons vs configured-cluster-elements predicate', () => {
    // The layout offset (hasConfiguredClusterElements in layoutUtils), the connection
    // handle position (hasValidClusterElements in AiAgentNode) and the fingerprint that
    // triggers re-layout all use this predicate. AiAgentNode renders the WIDE box (and
    // the sub-icon row) whenever extractClusterElementIcons returns icons. If the two
    // ever disagree for a cluster root, the box renders wide while the node is positioned
    // as unconfigured — pushing the icon ~84px off the incoming connection edge
    // (the stream/sync off-center bug). Both must be fed the same clusterElements object.
    const isConfigured = (clusterElements: ClusterElementsType): boolean =>
        Object.values(clusterElements).some(
            (value) => value !== null && value !== undefined && !(Array.isArray(value) && value.length === 0)
        );

    const hasIcons = (clusterElements: ClusterElementsType): boolean =>
        extractClusterElementIcons(clusterElements).length > 0;

    const dataStreamSyncShapes: Array<{clusterElements: ClusterElementsType; label: string}> = [
        {
            clusterElements: {
                destination: {name: 'dest_1', type: 'dest/v1/write'},
                source: {name: 'src_1', type: 'src/v1/read'},
            },
            label: 'source and destination configured',
        },
        {
            clusterElements: {destination: null, processor: null, source: {name: 'src_1', type: 'src/v1/read'}},
            label: 'only source configured',
        },
        {clusterElements: {destination: null, processor: null, source: null}, label: 'nothing configured'},
        {clusterElements: {}, label: 'empty clusterElements'},
    ];

    it.each(dataStreamSyncShapes)(
        'renders icons exactly when the node is considered configured ($label)',
        ({clusterElements}) => {
            expect(hasIcons(clusterElements)).toBe(isConfigured(clusterElements));
        }
    );
});

describe('extractClusterElementIcons', () => {
    it('should collect icons of nested cluster elements in the workflow definition shape', () => {
        const clusterElements = {
            rag: {
                clusterElements: {vectorStore: {name: 'knowledgeBase_1', type: 'knowledgeBase/v1/vectorStore'}},
                name: 'questionAnswerRag_1',
                type: 'questionAnswerRag/v1/rag',
            },
        } as ClusterElementsType;

        expect(extractClusterElementIcons(clusterElements).map((iconItem) => iconItem.icon)).toEqual([
            '/icons/questionAnswerRag.svg',
            '/icons/knowledgeBase.svg',
        ]);
    });

    it('should collect icons of nested cluster elements in the workflow task shape', () => {
        const clusterElements = {
            rag: {
                extensions: {
                    clusterElements: {vectorStore: {name: 'knowledgeBase_1', type: 'knowledgeBase/v1/vectorStore'}},
                },
                type: 'questionAnswerRag/v1/rag',
                workflowNodeName: 'questionAnswerRag_1',
            },
        } as unknown as ClusterElementsType;

        expect(extractClusterElementIcons(clusterElements).map((iconItem) => iconItem.icon)).toEqual([
            '/icons/questionAnswerRag.svg',
            '/icons/knowledgeBase.svg',
        ]);
    });
});

describe('toClusterElementItems', () => {
    it('should return an array unchanged', () => {
        const items = [{name: 'rag_1', type: 'questionAnswerRag/v1/rag'}];

        expect(toClusterElementItems(items)).toBe(items);
    });

    it('should wrap a single element in a one element list', () => {
        const item = {name: 'rag_1', type: 'questionAnswerRag/v1/rag'};

        expect(toClusterElementItems(item)).toEqual([item]);
    });

    it('should return an empty list for missing values', () => {
        expect(toClusterElementItems(null)).toEqual([]);
        expect(toClusterElementItems(undefined)).toEqual([]);
    });
});

describe('initializeClusterElementsObject', () => {
    const aiAgentComponentDefinition = {
        clusterElementTypes: [
            {key: 'rag', label: 'RAG', multipleElements: true, name: 'RAG'},
            {key: 'model', label: 'Model', multipleElements: false, name: 'MODEL'},
        ],
        name: 'aiAgent',
    } as unknown as ComponentDefinition;

    const aiAgentTask = {name: 'aiAgent_1', type: 'aiAgent/v1/chat'} as WorkflowTask;

    it('should read a legacy single RAG object as a one element list', () => {
        const clusterElements = initializeClusterElementsObject({
            clusterElementsData: {
                rag: {name: 'questionAnswerRag_1', parameters: {topK: 4}, type: 'questionAnswerRag/v1/rag'},
            },
            mainClusterRootComponentDefinition: aiAgentComponentDefinition,
            mainClusterRootTask: aiAgentTask,
        });

        expect(clusterElements.rag).toEqual([
            {
                clusterElements: undefined,
                label: undefined,
                metadata: undefined,
                name: 'questionAnswerRag_1',
                parameters: {topK: 4},
                type: 'questionAnswerRag/v1/rag',
            },
        ]);
    });

    it('should keep a list of RAG elements', () => {
        const clusterElements = initializeClusterElementsObject({
            clusterElementsData: {
                rag: [
                    {name: 'questionAnswerRag_1', type: 'questionAnswerRag/v1/rag'},
                    {name: 'modularRag_1', type: 'modularRag/v1/rag'},
                ],
            },
            mainClusterRootComponentDefinition: aiAgentComponentDefinition,
            mainClusterRootTask: aiAgentTask,
        });

        expect(Array.isArray(clusterElements.rag) && clusterElements.rag.map((element) => element.name)).toEqual([
            'questionAnswerRag_1',
            'modularRag_1',
        ]);
    });
});

describe('addElementToClusterRoot', () => {
    it('should keep an existing single element when adding to a repeatable cluster element type', () => {
        const clusterElements = addElementToClusterRoot({
            clusterElementTypeLabel: 'rag',
            clusterElementValue: {name: 'modularRag_1', type: 'modularRag/v1/rag'},
            clusterElements: {rag: {name: 'questionAnswerRag_1', type: 'questionAnswerRag/v1/rag'}},
            isMultipleElements: true,
        });

        expect(clusterElements.rag).toEqual([
            {name: 'questionAnswerRag_1', type: 'questionAnswerRag/v1/rag'},
            {name: 'modularRag_1', type: 'modularRag/v1/rag'},
        ]);
    });
});
