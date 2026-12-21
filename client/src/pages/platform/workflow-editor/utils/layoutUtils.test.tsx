import {
    CLUSTER_ELEMENT_NODE_WIDTH,
    CLUSTER_ROOT_NODE_WIDTH,
    GRAPH_TRANSITION_EDGE_TYPE,
    NODE_HEIGHT,
    NODE_WIDTH,
    PLACEHOLDER_NODE_HEIGHT,
    ROOT_CLUSTER_WIDTH,
} from '@/shared/constants';
import {WorkflowTask} from '@/shared/middleware/platform/configuration';
import {
    BranchChildTasksType,
    ConditionChildTasksType,
    EachChildTasksType,
    ForkJoinChildTasksType,
    GraphChildTasksType,
    LoopChildTasksType,
    MapChildTasksType,
    OnErrorChildTasksType,
    ParallelChildTasksType,
} from '@/shared/types';
import {Edge, Node} from '@xyflow/react';
import {describe, expect, it} from 'vitest';

import {calculateNodeWidth} from '../../cluster-element-editor/utils/clusterElementsUtils';
import {
    CLUSTER_ELEMENT_GAP,
    CLUSTER_ELEMENT_LABEL_PADDING,
    CLUSTER_ELEMENT_OVERLAP_PADDING,
    CLUSTER_ROOT_GAP,
    calculateNodeHeight,
    collectTaskDispatcherData,
    filterAndDedupeLayoutEdges,
    getClusterElementsLayoutElements,
    getLayoutNodeSize,
} from './layoutUtils';

// Type for test tasks with potentially malformed parameters
type TestTaskType = Omit<WorkflowTask, 'parameters'> & {
    parameters?: {
        caseFalse?: unknown;
        caseTrue?: unknown;
        branches?: unknown;
        iteratee?: unknown;
        tasks?: unknown;
    };
};

describe('calculateNodeHeight', () => {
    it('should return NODE_HEIGHT for regular workflow nodes', () => {
        const node: Node = {data: {}, id: 'node_1', position: {x: 0, y: 0}, type: 'workflow'};

        expect(calculateNodeHeight(node)).toBe(NODE_HEIGHT);
    });

    it('should return NODE_HEIGHT for cluster root nodes', () => {
        const node: Node = {data: {clusterRoot: true}, id: 'aiAgent_1', position: {x: 0, y: 0}, type: 'clusterRoot'};

        expect(calculateNodeHeight(node)).toBe(NODE_HEIGHT);
    });

    it('should return 0 for top ghost nodes', () => {
        const node: Node = {
            data: {taskDispatcherId: 'each_1'},
            id: 'each_1-each-top-ghost',
            position: {x: 0, y: 0},
            type: 'taskDispatcherTopGhostNode',
        };

        expect(calculateNodeHeight(node)).toBe(0);
    });

    it('should return 0 for bottom ghost nodes', () => {
        const node: Node = {
            data: {taskDispatcherId: 'each_1'},
            id: 'each_1-each-bottom-ghost',
            position: {x: 0, y: 0},
            type: 'taskDispatcherBottomGhostNode',
        };

        expect(calculateNodeHeight(node)).toBe(0);
    });

    it('should return PLACEHOLDER_NODE_HEIGHT for left ghost nodes', () => {
        const node: Node = {
            data: {taskDispatcherId: 'each_1'},
            id: 'each_1-taskDispatcher-left-ghost',
            position: {x: 0, y: 0},
            type: 'taskDispatcherLeftGhostNode',
        };

        expect(calculateNodeHeight(node)).toBe(PLACEHOLDER_NODE_HEIGHT);
    });

    it('should return PLACEHOLDER_NODE_HEIGHT for placeholder nodes', () => {
        const node: Node = {data: {}, id: 'placeholder_1', position: {x: 0, y: 0}, type: 'placeholder'};

        expect(calculateNodeHeight(node)).toBe(PLACEHOLDER_NODE_HEIGHT);
    });
});

describe('getLayoutNodeSize', () => {
    const regularNode: Node = {data: {}, id: 'logger_1', position: {x: 0, y: 0}, type: 'workflow'};

    const clusterRootWithElements: Node = {
        data: {clusterElements: {channel: {name: 'slack'}}, clusterRoot: true},
        id: 'approval_1',
        position: {x: 0, y: 0},
        type: 'clusterRoot',
    };

    const clusterRootWithoutElements: Node = {
        data: {clusterElements: {channel: null}, clusterRoot: true},
        id: 'approval_2',
        position: {x: 0, y: 0},
        type: 'clusterRoot',
    };

    it('should reserve NODE_WIDTH for a regular node in TB', () => {
        expect(getLayoutNodeSize(regularNode, 'TB').width).toBe(NODE_WIDTH);
    });

    it('should reserve the cluster-root width for a configured cluster root in TB', () => {
        expect(getLayoutNodeSize(clusterRootWithElements, 'TB').width).toBe(CLUSTER_ROOT_NODE_WIDTH);
        expect(CLUSTER_ROOT_NODE_WIDTH).toBeGreaterThan(NODE_WIDTH);
    });

    it('should reserve NODE_WIDTH for an unconfigured cluster root in TB', () => {
        expect(getLayoutNodeSize(clusterRootWithoutElements, 'TB').width).toBe(NODE_WIDTH);
    });

    it('should preserve the LR cluster-root width reservation (292)', () => {
        expect(getLayoutNodeSize(clusterRootWithElements, 'LR').width).toBe(292);
    });
});

describe('collectTaskDispatcherData', () => {
    it('should handle non-array caseFalse parameter without throwing error', () => {
        const task: TestTaskType = {
            name: 'test-condition',
            parameters: {
                caseFalse: 'not-an-array', // This should not cause an error
                caseTrue: [{name: 'task1'}, {name: 'task2'}],
            },
            type: 'condition/v1',
        };

        const branchChildTasks: BranchChildTasksType = {};
        const conditionChildTasks: ConditionChildTasksType = {};
        const eachChildTasks: EachChildTasksType = {};
        const forkJoinChildTasks: ForkJoinChildTasksType = {};
        const graphChildTasks: GraphChildTasksType = {};
        const loopChildTasks: LoopChildTasksType = {};
        const mapChildTasks: MapChildTasksType = {};
        const onErrorChildTasks: OnErrorChildTasksType = {};
        const parallelChildTasks: ParallelChildTasksType = {};

        // This should not throw an error
        expect(() => {
            collectTaskDispatcherData({
                branchChildTasks,
                conditionChildTasks,
                eachChildTasks,
                forkJoinChildTasks,
                graphChildTasks,
                loopChildTasks,
                mapChildTasks,
                onErrorChildTasks,
                parallelChildTasks,
                task,
            });
        }).not.toThrow();

        // Should create empty array for caseFalse since it's not an array
        expect(conditionChildTasks['test-condition'].caseFalse).toEqual([]);
        expect(conditionChildTasks['test-condition'].caseTrue).toEqual(['task1', 'task2']);
    });

    it('should handle non-array caseTrue parameter without throwing error', () => {
        const task: TestTaskType = {
            name: 'test-condition',
            parameters: {
                caseFalse: [{name: 'task1'}, {name: 'task2'}],
                caseTrue: {not: 'an-array'}, // This should not cause an error
            },
            type: 'condition/v1',
        };

        const branchChildTasks: BranchChildTasksType = {};
        const conditionChildTasks: ConditionChildTasksType = {};
        const eachChildTasks: EachChildTasksType = {};
        const forkJoinChildTasks: ForkJoinChildTasksType = {};
        const graphChildTasks: GraphChildTasksType = {};
        const loopChildTasks: LoopChildTasksType = {};
        const mapChildTasks: MapChildTasksType = {};
        const onErrorChildTasks: OnErrorChildTasksType = {};
        const parallelChildTasks: ParallelChildTasksType = {};

        // This should not throw an error
        expect(() => {
            collectTaskDispatcherData({
                branchChildTasks,
                conditionChildTasks,
                eachChildTasks,
                forkJoinChildTasks,
                graphChildTasks,
                loopChildTasks,
                mapChildTasks,
                onErrorChildTasks,
                parallelChildTasks,
                task,
            });
        }).not.toThrow();

        // Should create empty array for caseTrue since it's not an array
        expect(conditionChildTasks['test-condition'].caseFalse).toEqual(['task1', 'task2']);
        expect(conditionChildTasks['test-condition'].caseTrue).toEqual([]);
    });

    it('should handle valid array parameters correctly', () => {
        const task: WorkflowTask = {
            name: 'test-condition',
            parameters: {
                caseFalse: [{name: 'task1'}, {name: 'task2'}],
                caseTrue: [{name: 'task3'}, {name: 'task4'}],
            },
            type: 'condition/v1',
        };

        const branchChildTasks: BranchChildTasksType = {};
        const conditionChildTasks: ConditionChildTasksType = {};
        const eachChildTasks: EachChildTasksType = {};
        const forkJoinChildTasks: ForkJoinChildTasksType = {};
        const graphChildTasks: GraphChildTasksType = {};
        const loopChildTasks: LoopChildTasksType = {};
        const mapChildTasks: MapChildTasksType = {};
        const onErrorChildTasks: OnErrorChildTasksType = {};
        const parallelChildTasks: ParallelChildTasksType = {};

        collectTaskDispatcherData({
            branchChildTasks,
            conditionChildTasks,
            eachChildTasks,
            forkJoinChildTasks,
            graphChildTasks,
            loopChildTasks,
            mapChildTasks,
            onErrorChildTasks,
            parallelChildTasks,
            task,
        });

        expect(conditionChildTasks['test-condition'].caseFalse).toEqual(['task1', 'task2']);
        expect(conditionChildTasks['test-condition'].caseTrue).toEqual(['task3', 'task4']);

        // Additional assertions to ensure other collections are not affected
        expect(branchChildTasks).toEqual({});
        expect(eachChildTasks).toEqual({});
        expect(forkJoinChildTasks).toEqual({});
        expect(loopChildTasks).toEqual({});
        expect(mapChildTasks).toEqual({});
        expect(onErrorChildTasks).toEqual({});
        expect(parallelChildTasks).toEqual({});
    });

    it('should handle valid array parameters for fork-join correctly', () => {
        const task: WorkflowTask = {
            name: 'test-fork-join',
            parameters: {
                branches: [
                    [{name: 'task1'}, {name: 'task2'}], // First branch
                    [{name: 'task3'}, {name: 'task4'}], // Second branch
                ],
            },
            type: 'fork-join/v1',
        };

        const branchChildTasks: BranchChildTasksType = {};
        const conditionChildTasks: ConditionChildTasksType = {};
        const eachChildTasks: EachChildTasksType = {};
        const forkJoinChildTasks: ForkJoinChildTasksType = {};
        const graphChildTasks: GraphChildTasksType = {};
        const loopChildTasks: LoopChildTasksType = {};
        const mapChildTasks: MapChildTasksType = {};
        const onErrorChildTasks: OnErrorChildTasksType = {};
        const parallelChildTasks: ParallelChildTasksType = {};

        collectTaskDispatcherData({
            branchChildTasks,
            conditionChildTasks,
            eachChildTasks,
            forkJoinChildTasks,
            graphChildTasks,
            loopChildTasks,
            mapChildTasks,
            onErrorChildTasks,
            parallelChildTasks,
            task,
        });

        // Should preserve the array-of-arrays structure (each branch is separate)
        expect(forkJoinChildTasks['test-fork-join'].branches).toEqual([
            ['task1', 'task2'],
            ['task3', 'task4'],
        ]);
    });

    it('should handle fork-join with empty branches', () => {
        const task: WorkflowTask = {
            name: 'test-fork-join-empty',
            parameters: {
                branches: [],
            },
            type: 'fork-join/v1',
        };

        const branchChildTasks: BranchChildTasksType = {};
        const conditionChildTasks: ConditionChildTasksType = {};
        const eachChildTasks: EachChildTasksType = {};
        const forkJoinChildTasks: ForkJoinChildTasksType = {};
        const graphChildTasks: GraphChildTasksType = {};
        const loopChildTasks: LoopChildTasksType = {};
        const mapChildTasks: MapChildTasksType = {};
        const onErrorChildTasks: OnErrorChildTasksType = {};
        const parallelChildTasks: ParallelChildTasksType = {};

        collectTaskDispatcherData({
            branchChildTasks,
            conditionChildTasks,
            eachChildTasks,
            forkJoinChildTasks,
            graphChildTasks,
            loopChildTasks,
            mapChildTasks,
            onErrorChildTasks,
            parallelChildTasks,
            task,
        });

        expect(forkJoinChildTasks['test-fork-join-empty'].branches).toEqual([]);
    });

    it('should handle fork-join with single empty branch', () => {
        const task: WorkflowTask = {
            name: 'test-fork-join-single-empty',
            parameters: {
                branches: [[]],
            },
            type: 'fork-join/v1',
        };

        const branchChildTasks: BranchChildTasksType = {};
        const conditionChildTasks: ConditionChildTasksType = {};
        const eachChildTasks: EachChildTasksType = {};
        const forkJoinChildTasks: ForkJoinChildTasksType = {};
        const graphChildTasks: GraphChildTasksType = {};
        const loopChildTasks: LoopChildTasksType = {};
        const mapChildTasks: MapChildTasksType = {};
        const onErrorChildTasks: OnErrorChildTasksType = {};
        const parallelChildTasks: ParallelChildTasksType = {};

        collectTaskDispatcherData({
            branchChildTasks,
            conditionChildTasks,
            eachChildTasks,
            forkJoinChildTasks,
            graphChildTasks,
            loopChildTasks,
            mapChildTasks,
            onErrorChildTasks,
            parallelChildTasks,
            task,
        });

        expect(forkJoinChildTasks['test-fork-join-single-empty'].branches).toEqual([[]]);
    });

    it('should handle fork-join with malformed branch data', () => {
        const task: TestTaskType = {
            name: 'test-fork-join-malformed',
            parameters: {
                branches: [
                    [{name: 'task1'}, {name: 'task2'}], // Valid branch
                    'not-an-array', // Malformed branch
                    [{name: 'task3'}], // Valid branch
                ],
            },
            type: 'fork-join/v1',
        };

        const branchChildTasks: BranchChildTasksType = {};
        const conditionChildTasks: ConditionChildTasksType = {};
        const eachChildTasks: EachChildTasksType = {};
        const forkJoinChildTasks: ForkJoinChildTasksType = {};
        const graphChildTasks: GraphChildTasksType = {};
        const loopChildTasks: LoopChildTasksType = {};
        const mapChildTasks: MapChildTasksType = {};
        const onErrorChildTasks: OnErrorChildTasksType = {};
        const parallelChildTasks: ParallelChildTasksType = {};

        collectTaskDispatcherData({
            branchChildTasks,
            conditionChildTasks,
            eachChildTasks,
            forkJoinChildTasks,
            graphChildTasks,
            loopChildTasks,
            mapChildTasks,
            onErrorChildTasks,
            parallelChildTasks,
            task,
        });

        // Should handle malformed branches gracefully
        expect(forkJoinChildTasks['test-fork-join-malformed'].branches).toEqual([['task1', 'task2'], [], ['task3']]);
    });

    it('should handle non-array parameters for other task types', () => {
        const loopTask: TestTaskType = {
            name: 'test-loop',
            parameters: {
                iteratee: 'not-an-array', // This should not cause an error
            },
            type: 'loop/v1',
        };

        const parallelTask: TestTaskType = {
            name: 'test-parallel',
            parameters: {
                tasks: {not: 'an-array'}, // This should not cause an error
            },
            type: 'parallel/v1',
        };

        const forkJoinTask: TestTaskType = {
            name: 'test-fork-join',
            parameters: {
                branches: 'not-an-array', // This should not cause an error
            },
            type: 'fork-join/v1',
        };

        const branchChildTasks: BranchChildTasksType = {};
        const conditionChildTasks: ConditionChildTasksType = {};
        const eachChildTasks: EachChildTasksType = {};
        const forkJoinChildTasks: ForkJoinChildTasksType = {};
        const graphChildTasks: GraphChildTasksType = {};
        const loopChildTasks: LoopChildTasksType = {};
        const mapChildTasks: MapChildTasksType = {};
        const onErrorChildTasks: OnErrorChildTasksType = {};
        const parallelChildTasks: ParallelChildTasksType = {};

        // These should not throw errors
        expect(() => {
            collectTaskDispatcherData({
                branchChildTasks,
                conditionChildTasks,
                eachChildTasks,
                forkJoinChildTasks,
                graphChildTasks,
                loopChildTasks,
                mapChildTasks,
                onErrorChildTasks,
                parallelChildTasks,
                task: loopTask,
            });
        }).not.toThrow();

        expect(() => {
            collectTaskDispatcherData({
                branchChildTasks,
                conditionChildTasks,
                eachChildTasks,
                forkJoinChildTasks,
                graphChildTasks,
                loopChildTasks,
                mapChildTasks,
                onErrorChildTasks,
                parallelChildTasks,
                task: parallelTask,
            });
        }).not.toThrow();

        expect(() => {
            collectTaskDispatcherData({
                branchChildTasks,
                conditionChildTasks,
                eachChildTasks,
                forkJoinChildTasks,
                graphChildTasks,
                loopChildTasks,
                mapChildTasks,
                onErrorChildTasks,
                parallelChildTasks,
                task: forkJoinTask,
            });
        }).not.toThrow();

        // Should create empty arrays for non-array parameters
        expect(loopChildTasks['test-loop'].iteratee).toEqual([]);
        expect(parallelChildTasks['test-parallel'].tasks).toEqual([]);
        expect(forkJoinChildTasks['test-fork-join'].branches).toEqual([]);
    });
});

describe('cluster element spacing', () => {
    it('should produce a horizontal gap that exceeds the overlap resolution threshold', () => {
        const horizontalGap = CLUSTER_ELEMENT_NODE_WIDTH + CLUSTER_ELEMENT_GAP;
        const overlapMinDistance =
            CLUSTER_ELEMENT_NODE_WIDTH + CLUSTER_ELEMENT_LABEL_PADDING * 2 + CLUSTER_ELEMENT_OVERLAP_PADDING;

        expect(horizontalGap).toBeGreaterThan(overlapMinDistance);
    });

    it('should have a gap of 142px center-to-center between cluster elements', () => {
        const horizontalGap = CLUSTER_ELEMENT_NODE_WIDTH + CLUSTER_ELEMENT_GAP;

        expect(horizontalGap).toBe(142);
    });
});

describe('cluster root spacing', () => {
    it('should produce a uniform gap that exceeds the overlap resolution threshold', () => {
        const clusterRootHorizontalGap = ROOT_CLUSTER_WIDTH + CLUSTER_ROOT_GAP;
        const overlapMinDistance = ROOT_CLUSTER_WIDTH + CLUSTER_ELEMENT_OVERLAP_PADDING;

        expect(clusterRootHorizontalGap).toBeGreaterThan(overlapMinDistance);
    });

    it('should have a gap of 320px center-to-center between cluster root children', () => {
        const clusterRootHorizontalGap = ROOT_CLUSTER_WIDTH + CLUSTER_ROOT_GAP;

        expect(clusterRootHorizontalGap).toBe(320);
    });

    it('should use CLUSTER_ROOT_GAP as overlap resolution minimum between cluster roots', () => {
        expect(CLUSTER_ROOT_GAP).toBeGreaterThanOrEqual(CLUSTER_ELEMENT_OVERLAP_PADDING);
    });
});

describe('getClusterElementsLayoutElements new node positioning with moved siblings', () => {
    const canvasWidth = 1200;
    const horizontalGap = CLUSTER_ELEMENT_NODE_WIDTH + CLUSTER_ELEMENT_GAP;
    const childBaseY = 160 + PLACEHOLDER_NODE_HEIGHT + NODE_HEIGHT / 4;

    function makeRootNode(): Node {
        return {
            data: {
                clusterElementTypesCount: 1,
                clusterElements: {typeA: []},
            },
            id: 'root',
            position: {x: 0, y: 0},
            type: 'clusterRoot',
        };
    }

    function makeChildNode(nodeId: string, overrides: {metadata?: Record<string, unknown>} = {}): Node {
        return {
            data: {
                clusterElementType: 'typeA',
                clusterElementTypeIndex: 0,
                isNestedClusterRoot: false,
                metadata: overrides.metadata || {},
                parentClusterRootElementsTypeCount: 1,
            },
            id: nodeId,
            parentId: 'root',
            position: {x: 0, y: 0},
            type: 'workflow',
        };
    }

    it('should place a new node next to the actual rightmost sibling, not the default position', () => {
        // Sibling at index 0 has been manually moved far to the left (saved position)
        // Sibling at index 1 has been manually moved far to the left (saved position)
        // New node (index 2) should be placed relative to the actual rightmost sibling
        const movedX = 50;

        const nodes: Node[] = [
            makeRootNode(),
            makeChildNode('child-0', {metadata: {ui: {nodePosition: {x: movedX, y: childBaseY}}}}),
            makeChildNode('child-1', {metadata: {ui: {nodePosition: {x: movedX + horizontalGap, y: childBaseY}}}}),
            makeChildNode('child-2'), // New node, no saved position
        ];

        const result = getClusterElementsLayoutElements({canvasHeight: 800, canvasWidth, edges: [], nodes});
        const newNode = result.nodes.find((node) => node.id === 'child-2');
        const secondSibling = result.nodes.find((node) => node.id === 'child-1');

        expect(newNode).toBeDefined();
        expect(secondSibling).toBeDefined();

        // New node should be placed one horizontalGap to the right of the rightmost sibling
        expect(newNode!.position.x).toBe(secondSibling!.position.x + horizontalGap);
    });

    it('should place a new node next to a sibling moved to the left', () => {
        // Only one existing sibling, moved far to the left
        const movedX = -200;

        const nodes: Node[] = [
            makeRootNode(),
            makeChildNode('child-0', {metadata: {ui: {nodePosition: {x: movedX, y: childBaseY}}}}),
            makeChildNode('child-1'), // New node
        ];

        const result = getClusterElementsLayoutElements({canvasHeight: 800, canvasWidth, edges: [], nodes});
        const newNode = result.nodes.find((node) => node.id === 'child-1');

        expect(newNode).toBeDefined();

        // Should be placed relative to the moved sibling, not the default position
        expect(newNode!.position.x).toBe(movedX + horizontalGap);
    });

    it('should use the default position when no siblings have saved positions', () => {
        const nodes: Node[] = [makeRootNode(), makeChildNode('child-0'), makeChildNode('child-1')];

        const result = getClusterElementsLayoutElements({canvasHeight: 800, canvasWidth, edges: [], nodes});
        const firstNode = result.nodes.find((node) => node.id === 'child-0');
        const secondNode = result.nodes.find((node) => node.id === 'child-1');

        expect(firstNode).toBeDefined();
        expect(secondNode).toBeDefined();

        // Second node should be one gap away from the first
        expect(secondNode!.position.x).toBe(firstNode!.position.x + horizontalGap);
    });
});

describe('getClusterElementsLayoutElements cross-subtree overlap', () => {
    const canvasWidth = 1200;
    const childBaseY = 160 + PLACEHOLDER_NODE_HEIGHT + NODE_HEIGHT / 4;

    function buildTwoNestedRootsWithChildren(): Node[] {
        const nestedRoot = (nodeId: string): Node => ({
            data: {
                clusterElementType: 'tools',
                clusterElementTypeIndex: 0,
                clusterElementTypesCount: 2,
                isNestedClusterRoot: true,
                metadata: {},
                parentClusterRootElementsTypeCount: 1,
            },
            id: nodeId,
            parentId: 'root',
            position: {x: 0, y: 0},
            type: 'workflow',
        });

        const grandChild = (nodeId: string, parentId: string): Node => ({
            data: {
                clusterElementType: 'tools',
                clusterElementTypeIndex: 0,
                isNestedClusterRoot: false,
                metadata: {},
                parentClusterRootElementsTypeCount: 2,
            },
            id: nodeId,
            parentId,
            position: {x: 0, y: 0},
            type: 'workflow',
        });

        return [
            {
                data: {clusterElementTypesCount: 1, clusterElements: {tools: []}},
                id: 'root',
                position: {x: 0, y: 0},
                type: 'clusterRoot',
            },
            nestedRoot('taskTool'),
            nestedRoot('approvalGateTool'),
            grandChild('subagentTool', 'taskTool'),
            grandChild('gatedTool', 'approvalGateTool'),
        ];
    }

    it('separates children that belong to different nested roots', () => {
        const result = getClusterElementsLayoutElements({
            canvasHeight: 800,
            canvasWidth,
            edges: [],
            nodes: buildTwoNestedRootsWithChildren(),
        });

        const absoluteX = (nodeId: string): number => {
            let node = result.nodes.find((candidate) => candidate.id === nodeId);
            let x = 0;

            while (node) {
                x += node.position.x;

                node = node.parentId ? result.nodes.find((candidate) => candidate.id === node!.parentId) : undefined;
            }

            return x;
        };

        const subagentX = absoluteX('subagentTool');
        const gatedToolX = absoluteX('gatedTool');

        const leftX = Math.min(subagentX, gatedToolX);
        const rightX = Math.max(subagentX, gatedToolX);

        expect(rightX - leftX).toBeGreaterThanOrEqual(CLUSTER_ELEMENT_NODE_WIDTH);
    });

    it('keeps both grandchildren on the same row', () => {
        const result = getClusterElementsLayoutElements({
            canvasHeight: 800,
            canvasWidth,
            edges: [],
            nodes: buildTwoNestedRootsWithChildren(),
        });

        const subagent = result.nodes.find((node) => node.id === 'subagentTool');
        const gatedTool = result.nodes.find((node) => node.id === 'gatedTool');

        expect(subagent!.position.y).toBe(childBaseY);
        expect(gatedTool!.position.y).toBe(childBaseY);
    });

    it('puts the children of nested roots on the nested child row and keeps direct children on the main row', () => {
        const result = getClusterElementsLayoutElements({
            canvasHeight: 800,
            canvasWidth,
            childRowY: 100,
            edges: [],
            nestedChildRowY: 116,
            nodes: buildTwoNestedRootsWithChildren(),
        });

        const positionYById = new Map(result.nodes.map((node) => [node.id, node.position.y] as const));

        expect(positionYById.get('taskTool')).toBe(100);
        expect(positionYById.get('approvalGateTool')).toBe(100);
        expect(positionYById.get('subagentTool')).toBe(116);
        expect(positionYById.get('gatedTool')).toBe(116);
    });
});

describe('getClusterElementsLayoutElements circles beside cards', () => {
    const regularChild = (nodeId: string, parentId: string, typeIndex: number): Node => ({
        data: {
            clusterElementType: typeIndex === 0 ? 'model' : 'tools',
            clusterElementTypeIndex: typeIndex,
            isNestedClusterRoot: false,
            metadata: {},
            parentClusterRootElementsTypeCount: 2,
        },
        id: nodeId,
        parentId,
        position: {x: 0, y: 0},
        type: 'workflow',
    });

    const nestedRootChild = (nodeId: string): Node => ({
        data: {
            clusterElementType: 'tools',
            clusterElementTypeIndex: 1,
            clusterElementTypesCount: 1,
            isNestedClusterRoot: true,
            metadata: {},
            parentClusterRootElementsTypeCount: 2,
        },
        id: nodeId,
        parentId: 'root',
        position: {x: 0, y: 0},
        type: 'workflow',
    });

    const rootNode: Node = {
        data: {clusterElementTypesCount: 2, clusterElements: {}},
        id: 'root',
        position: {x: 0, y: 0},
        type: 'clusterRoot',
    };

    function layOut(nodes: Node[]): Map<string, number> {
        const result = getClusterElementsLayoutElements({
            canvasHeight: 800,
            canvasWidth: 1200,
            childRowY: 100,
            circleBesideCardOffsetY: 10,
            edges: [],
            nestedChildRowY: 116,
            nodes,
        });

        return new Map(result.nodes.map((node) => [node.id, node.position.y] as const));
    }

    it('moves a circle down by the offset when a card shares its row', () => {
        const positionYById = layOut([rootNode, regularChild('model_1', 'root', 0), nestedRootChild('gate_1')]);

        expect(positionYById.get('model_1')).toBe(110);
        expect(positionYById.get('gate_1')).toBe(100);
    });

    it('keeps circles on the row when no card shares it', () => {
        const positionYById = layOut([rootNode, regularChild('model_1', 'root', 0), regularChild('tool_1', 'root', 1)]);

        expect(positionYById.get('model_1')).toBe(100);
        expect(positionYById.get('tool_1')).toBe(100);
    });
});

describe('getClusterElementsLayoutElements sibling spacing after a cross-subtree shift', () => {
    function buildAgentWithNeighbouringSubtrees(): Node[] {
        const element = (
            id: string,
            parentId: string,
            clusterElementType: string,
            clusterElementTypeIndex: number,
            parentClusterRootElementsTypeCount: number,
            ownTypes?: number
        ): Node => ({
            data: {
                clusterElementType,
                clusterElementTypeIndex,
                ...(ownTypes ? {clusterElementTypesCount: ownTypes} : {}),
                isNestedClusterRoot: !!ownTypes,
                metadata: {},
                parentClusterRootElementsTypeCount,
            },
            id,
            parentId,
            position: {x: 0, y: 0},
            type: 'workflow',
        });

        return [
            {
                data: {clusterElementTypesCount: 5, clusterElements: {chatMemory: {}, rag: []}},
                id: 'aiAgent_2',
                position: {x: 0, y: 0},
                type: 'workflow',
            },
            element('anthropic_5', 'aiAgent_2', 'model', 0, 5),
            element('vectorStoreChatMemory_2', 'aiAgent_2', 'chatMemory', 1, 5, 1),
            element('pinecone_3', 'vectorStoreChatMemory_2', 'vectorStore', 0, 1, 1),
            element('modularRag_2', 'aiAgent_2', 'rag', 2, 5, 5),
            element('documentJoiner_2', 'modularRag_2', 'documentJoiner', 0, 5),
            element('vectorStoreDocumentRetriever_2', 'modularRag_2', 'documentRetriever', 1, 5, 1),
            element('queryAugmenter_2', 'modularRag_2', 'queryAugmenter', 2, 5, 1),
            element('queryExpander_2', 'modularRag_2', 'queryExpander', 3, 5, 1),
        ];
    }

    function layOutAgent() {
        const result = getClusterElementsLayoutElements({
            canvasHeight: 900,
            canvasWidth: 1900,
            edges: [],
            nodes: buildAgentWithNeighbouringSubtrees(),
        });

        const absolutePoint = (nodeId: string): {x: number; y: number} => {
            let node = result.nodes.find((candidate) => candidate.id === nodeId);
            let x = 0;
            let y = 0;

            while (node) {
                x += node.position.x;
                y += node.position.y;

                node = node.parentId ? result.nodes.find((candidate) => candidate.id === node!.parentId) : undefined;
            }

            return {x, y};
        };

        const nodeWidth = (nodeId: string): number => {
            const node = result.nodes.find((candidate) => candidate.id === nodeId)!;

            return node.data.clusterElementTypesCount
                ? calculateNodeWidth(node.data.clusterElementTypesCount as number) || ROOT_CLUSTER_WIDTH
                : CLUSTER_ELEMENT_NODE_WIDTH;
        };

        return {absolutePoint, nodeWidth, result};
    }

    it('does not stack two children of the same cluster root on top of each other', () => {
        const {absolutePoint, nodeWidth} = layOutAgent();

        const joiner = {id: 'documentJoiner_2', x: absolutePoint('documentJoiner_2').x};
        const retriever = {id: 'vectorStoreDocumentRetriever_2', x: absolutePoint('vectorStoreDocumentRetriever_2').x};

        const [left, right] = joiner.x <= retriever.x ? [joiner, retriever] : [retriever, joiner];

        expect(right.x).toBeGreaterThanOrEqual(left.x + nodeWidth(left.id));
    });

    it('leaves no overlapping pair anywhere on the canvas', () => {
        const {absolutePoint, nodeWidth, result} = layOutAgent();

        const rows = new Map<number, Array<{id: string; x: number}>>();

        for (const node of result.nodes) {
            const {x, y} = absolutePoint(node.id);
            const row = Math.round(y);

            if (!rows.has(row)) {
                rows.set(row, []);
            }

            rows.get(row)!.push({id: node.id, x});
        }

        const overlaps: string[] = [];

        for (const rowEntries of rows.values()) {
            const sorted = [...rowEntries].sort((entryA, entryB) => entryA.x - entryB.x);

            for (let index = 1; index < sorted.length; index++) {
                const previous = sorted[index - 1];

                if (sorted[index].x < previous.x + nodeWidth(previous.id)) {
                    overlaps.push(`${previous.id} / ${sorted[index].id}`);
                }
            }
        }

        expect(overlaps).toEqual([]);
    });
});

describe('getClusterElementsLayoutElements rows of user-positioned elements', () => {
    const nestedRootIds = ['firstTool', 'secondTool', 'thirdTool'];

    function buildRootWithThreeNestedRoots(savedPositions: Record<string, {x: number; y: number}> = {}): Node[] {
        const savedMetadata = (nodeId: string) =>
            savedPositions[nodeId] ? {ui: {nodePosition: savedPositions[nodeId]}} : {};

        const nestedRoot = (nodeId: string): Node => ({
            data: {
                clusterElementType: 'tools',
                clusterElementTypeIndex: 0,
                clusterElementTypesCount: 1,
                isNestedClusterRoot: true,
                metadata: savedMetadata(nodeId),
                parentClusterRootElementsTypeCount: 1,
            },
            id: nodeId,
            parentId: 'root',
            position: {x: 0, y: 0},
            type: 'workflow',
        });

        const child = (parentId: string): Node => {
            const nodeId = `${parentId}Child`;

            return {
                data: {
                    clusterElementType: 'tools',
                    clusterElementTypeIndex: 0,
                    isNestedClusterRoot: false,
                    metadata: savedMetadata(nodeId),
                    parentClusterRootElementsTypeCount: 1,
                },
                id: nodeId,
                parentId,
                position: {x: 0, y: 0},
                type: 'workflow',
            };
        };

        return [
            {
                data: {clusterElementTypesCount: 1, clusterElements: {tools: []}},
                id: 'root',
                position: {x: 0, y: 0},
                type: 'clusterRoot',
            },
            ...nestedRootIds.map(nestedRoot),
            ...nestedRootIds.map(child),
        ];
    }

    function layOut(nodes: Node[]) {
        const result = getClusterElementsLayoutElements({canvasHeight: 800, canvasWidth: 1600, edges: [], nodes});

        const absolutePoint = (nodeId: string): {x: number; y: number} => {
            let node = result.nodes.find((candidate) => candidate.id === nodeId);
            let x = 0;
            let y = 0;

            while (node) {
                x += node.position.x;
                y += node.position.y;

                node = node.parentId ? result.nodes.find((candidate) => candidate.id === node!.parentId) : undefined;
            }

            return {x, y};
        };

        return {absolutePoint};
    }

    function layOutWithChildrenAt(absoluteTargets: Record<string, {x: number; y: number}>) {
        const {absolutePoint: unpinnedAbsolutePoint} = layOut(buildRootWithThreeNestedRoots());

        const savedChildPositions = Object.fromEntries(
            Object.entries(absoluteTargets).map(([childId, target]) => {
                const parentPoint = unpinnedAbsolutePoint(childId.replace(/Child$/, ''));

                return [childId, {x: target.x - parentPoint.x, y: target.y - parentPoint.y}];
            })
        );

        return layOut(buildRootWithThreeNestedRoots(savedChildPositions));
    }

    it('separates a chain of vertically overlapping elements whose ends do not overlap each other', () => {
        const rowHeight = NODE_HEIGHT + 40;

        const {absolutePoint} = layOutWithChildrenAt({
            firstToolChild: {x: 0, y: 600},
            secondToolChild: {x: 400, y: 600 + rowHeight - 10},
            thirdToolChild: {x: 400, y: 600 + 2 * (rowHeight - 10)},
        });

        const secondX = absolutePoint('secondToolChild').x;
        const thirdX = absolutePoint('thirdToolChild').x;

        expect(Math.abs(thirdX - secondX)).toBeGreaterThanOrEqual(CLUSTER_ELEMENT_NODE_WIDTH);
    });

    it('moves a child positioned above its parent together with the parent before comparing it', () => {
        const layOutNodes = (nodes: Node[]) =>
            getClusterElementsLayoutElements({canvasHeight: 800, canvasWidth: 1600, edges: [], nodes}).nodes;

        const relativePosition = (nodes: Node[], nodeId: string) => nodes.find((node) => node.id === nodeId)!.position;

        const firstToolPosition = relativePosition(layOutNodes(buildRootWithThreeNestedRoots()), 'firstTool');

        const secondToolShiftedPosition = relativePosition(
            layOutNodes(buildRootWithThreeNestedRoots({secondTool: firstToolPosition})),
            'secondTool'
        );

        const childOffsetY = -6 * NODE_HEIGHT;

        const {absolutePoint} = layOut(
            buildRootWithThreeNestedRoots({
                firstToolChild: {x: 0, y: childOffsetY},
                secondTool: firstToolPosition,
                secondToolChild: {x: firstToolPosition.x - secondToolShiftedPosition.x, y: childOffsetY},
            })
        );

        expect(secondToolShiftedPosition.x).toBeGreaterThan(firstToolPosition.x + CLUSTER_ELEMENT_NODE_WIDTH);
        expect(absolutePoint('secondToolChild').y).toBe(absolutePoint('firstToolChild').y);
        expect(Math.abs(absolutePoint('secondToolChild').x - absolutePoint('firstToolChild').x)).toBeGreaterThanOrEqual(
            CLUSTER_ELEMENT_NODE_WIDTH
        );
    });

    it('does not move an element away from one in the same chain that it does not overlap vertically', () => {
        const rowHeight = NODE_HEIGHT + 40;

        const {absolutePoint} = layOutWithChildrenAt({
            firstToolChild: {x: 0, y: 600},
            secondToolChild: {x: 800, y: 600 + rowHeight - 10},
            thirdToolChild: {x: 0, y: 600 + 2 * (rowHeight - 10)},
        });

        expect(absolutePoint('thirdToolChild').x).toBe(absolutePoint('firstToolChild').x);
    });
});

describe('filterAndDedupeLayoutEdges', () => {
    const makeWorkflowNode = (id: string): Node => ({
        data: {componentName: 'mailchimp'},
        id,
        position: {x: 0, y: 0},
        type: 'workflow',
    });

    it('should keep a graphTransition edge alongside its source member structural edge', () => {
        const nodes: Node[] = [makeWorkflowNode('taskA'), makeWorkflowNode('taskB'), makeWorkflowNode('taskC')];

        const edges: Edge[] = [
            {id: 'taskA=>taskB', source: 'taskA', target: 'taskB', type: 'workflow'},
            {
                id: 'graph_1-transition-0-1',
                source: 'taskA',
                sourceHandle: 'taskA-graph-transition-source',
                target: 'taskC',
                targetHandle: 'taskC-graph-transition-target',
                type: GRAPH_TRANSITION_EDGE_TYPE,
            },
        ];

        const result = filterAndDedupeLayoutEdges(nodes, edges);

        const structuralEdge = result.find((edge) => edge.type === 'workflow');
        const transitionEdge = result.find((edge) => edge.type === GRAPH_TRANSITION_EDGE_TYPE);

        expect(structuralEdge).toBeDefined();
        expect(structuralEdge!.target).toBe('taskB');
        expect(transitionEdge).toBeDefined();
        expect(transitionEdge!.target).toBe('taskC');
    });

    it('should still dedupe an exact-duplicate graphTransition edge by endpoint+handle key', () => {
        const nodes: Node[] = [makeWorkflowNode('taskA'), makeWorkflowNode('taskC')];

        const duplicateTransitionEdge: Edge = {
            id: 'graph_1-transition-0-1',
            source: 'taskA',
            sourceHandle: 'taskA-graph-transition-source',
            target: 'taskC',
            targetHandle: 'taskC-graph-transition-target',
            type: GRAPH_TRANSITION_EDGE_TYPE,
        };

        const result = filterAndDedupeLayoutEdges(nodes, [duplicateTransitionEdge, {...duplicateTransitionEdge}]);

        expect(result.filter((edge) => edge.type === GRAPH_TRANSITION_EDGE_TYPE)).toHaveLength(1);
    });

    it('should still drop a graphTransition edge that references a node no longer in the layout', () => {
        const nodes: Node[] = [makeWorkflowNode('taskA')];

        const edges: Edge[] = [
            {
                id: 'graph_1-transition-0-1',
                source: 'taskA',
                target: 'deletedTask',
                type: GRAPH_TRANSITION_EDGE_TYPE,
            },
        ];

        expect(filterAndDedupeLayoutEdges(nodes, edges)).toEqual([]);
    });
});
