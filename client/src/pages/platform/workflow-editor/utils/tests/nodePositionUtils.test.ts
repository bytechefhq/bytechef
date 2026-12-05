import {Node} from '@xyflow/react';
import {describe, expect, it} from 'vitest';

import {applySavedPositions, containsNodePosition, rendersClusterElements} from '../nodePositionUtils';

describe('applySavedPositions', () => {
    it('should override position with saved metadata position', () => {
        const node: Node = {
            data: {componentName: 'httpClient', metadata: {ui: {nodePosition: {x: 999, y: 888}}}},
            id: 'httpClient_1',
            position: {x: 100, y: 200},
            type: 'workflow',
        };
        const allNodes = [node];

        applySavedPositions(allNodes);

        expect(allNodes[0].position).toEqual({x: 999, y: 888});
    });

    it('carries the trailing placeholder by the delta of its pinned predecessor', () => {
        const allNodes: Node[] = [
            {
                data: {componentName: 'httpClient', metadata: {ui: {nodePosition: {x: 400, y: 900}}}},
                id: 'httpClient_1',
                position: {x: 100, y: 200},
                type: 'workflow',
            },
            {data: {label: '+'}, id: 'final', position: {x: 100, y: 320}, type: 'placeholder'},
        ];

        applySavedPositions(allNodes, 'x', 0, {id: 'final', predecessorId: 'httpClient_1'});

        expect(allNodes[1].position).toEqual({x: 400, y: 1020});
    });

    it('carries the trailing placeholder when its predecessor is a pinned dispatcher bottom ghost', () => {
        const allNodes: Node[] = [
            {
                data: {
                    componentName: 'condition',
                    metadata: {ui: {nodePosition: {x: 400, y: 900}}},
                    taskDispatcher: true,
                    taskDispatcherId: 'condition_1',
                },
                id: 'condition_1',
                position: {x: 100, y: 200},
                type: 'workflow',
            },
            {
                data: {taskDispatcherId: 'condition_1'},
                id: 'condition_1-condition-bottom-ghost',
                position: {x: 100, y: 500},
                type: 'taskDispatcherBottomGhostNode',
            },
            {data: {label: '+'}, id: 'final', position: {x: 100, y: 620}, type: 'placeholder'},
        ];

        applySavedPositions(allNodes, 'x', 0, {
            id: 'final',
            predecessorId: 'condition_1-condition-bottom-ghost',
        });

        expect(allNodes[1].position).toEqual({x: 400, y: 1200});
        expect(allNodes[2].position).toEqual({x: 400, y: 1320});
    });

    it('leaves the trailing placeholder alone when its predecessor is not pinned', () => {
        const allNodes: Node[] = [
            {data: {componentName: 'httpClient'}, id: 'httpClient_1', position: {x: 100, y: 200}, type: 'workflow'},
            {data: {label: '+'}, id: 'final', position: {x: 100, y: 320}, type: 'placeholder'},
        ];

        applySavedPositions(allNodes, 'x', 0, {id: 'final', predecessorId: 'httpClient_1'});

        expect(allNodes[1].position).toEqual({x: 100, y: 320});
    });

    it('should fall back to dagre position for undefined axis in saved position (TB mode)', () => {
        const node: Node = {
            data: {componentName: 'httpClient', metadata: {ui: {nodePosition: {x: 500, y: undefined}}}},
            id: 'httpClient_1',
            position: {x: 100, y: 200},
            type: 'workflow',
        };
        const allNodes = [node];

        applySavedPositions(allNodes);

        // x uses saved value, y falls back to dagre position
        expect(allNodes[0].position).toEqual({x: 500, y: 200});
    });

    it('should fall back to dagre position for undefined axis in saved position (LR mode)', () => {
        const node: Node = {
            data: {componentName: 'httpClient', metadata: {ui: {nodePosition: {x: undefined, y: 600}}}},
            id: 'httpClient_1',
            position: {x: 100, y: 200},
            type: 'workflow',
        };
        const allNodes = [node];

        applySavedPositions(allNodes);

        // y uses saved value, x falls back to dagre position
        expect(allNodes[0].position).toEqual({x: 100, y: 600});
    });

    it('should offset ghost nodes when their dispatcher has a saved position', () => {
        const dispatcher: Node = {
            data: {
                componentName: 'condition',
                metadata: {ui: {nodePosition: {x: 500, y: 100}}},
                taskDispatcher: true,
                taskDispatcherId: 'condition_1',
            },
            id: 'condition_1',
            position: {x: 300, y: 100},
            type: 'workflow',
        };
        const topGhost: Node = {
            data: {conditionId: 'condition_1', taskDispatcherId: 'condition_1'},
            id: 'condition_1-top-ghost',
            position: {x: 300, y: 50},
            type: 'taskDispatcherTopGhostNode',
        };
        const allNodes = [dispatcher, topGhost];

        applySavedPositions(allNodes);

        // Dispatcher moved from x=300 to x=500, delta.x = 200
        expect(allNodes[0].position).toEqual({x: 500, y: 100});
        expect(allNodes[1].position).toEqual({x: 500, y: 50});
    });

    it('should not modify nodes without saved positions', () => {
        const node: Node = {
            data: {componentName: 'httpClient'},
            id: 'httpClient_1',
            position: {x: 100, y: 200},
            type: 'workflow',
        };
        const allNodes = [node];

        applySavedPositions(allNodes);

        expect(allNodes[0].position).toEqual({x: 100, y: 200});
    });

    it('should not offset ghost nodes when their dispatcher has no saved position', () => {
        const dispatcher: Node = {
            data: {componentName: 'condition', taskDispatcher: true, taskDispatcherId: 'condition_1'},
            id: 'condition_1',
            position: {x: 300, y: 100},
            type: 'workflow',
        };
        const topGhost: Node = {
            data: {conditionId: 'condition_1', taskDispatcherId: 'condition_1'},
            id: 'condition_1-top-ghost',
            position: {x: 350, y: 50},
            type: 'taskDispatcherTopGhostNode',
        };
        const allNodes = [dispatcher, topGhost];

        applySavedPositions(allNodes);

        expect(allNodes[1].position).toEqual({x: 350, y: 50});
    });

    it('should shift saved position cross-axis in TB mode when panel opens', () => {
        const node: Node = {
            data: {componentName: 'httpClient', metadata: {ui: {nodePosition: {x: 800, y: 300}}}},
            id: 'httpClient_1',
            position: {x: 400, y: 300},
            type: 'workflow',
        };
        const allNodes = [node];

        // Panel opened: canvas narrowed by 460px → centering shift = -230px on x (cross-axis in TB)
        applySavedPositions(allNodes, 'x', -230);

        expect(allNodes[0].position).toEqual({x: 570, y: 300});
    });

    it('should shift saved position cross-axis in LR mode when panel opens', () => {
        const node: Node = {
            data: {componentName: 'httpClient', metadata: {ui: {nodePosition: {x: 200, y: 500}}}},
            id: 'httpClient_1',
            position: {x: 200, y: 300},
            type: 'workflow',
        };
        const allNodes = [node];

        // Panel opened: canvas height changed → centering shift = -100px on y (cross-axis in LR)
        applySavedPositions(allNodes, 'y', -100);

        expect(allNodes[0].position).toEqual({x: 200, y: 400});
    });

    it('should include cross-axis shift in dispatcher delta for ghost offsetting', () => {
        const dispatcher: Node = {
            data: {
                componentName: 'condition',
                metadata: {ui: {nodePosition: {x: 500, y: 100}}},
                taskDispatcher: true,
                taskDispatcherId: 'condition_1',
            },
            id: 'condition_1',
            position: {x: 300, y: 100},
            type: 'workflow',
        };
        const topGhost: Node = {
            data: {conditionId: 'condition_1', taskDispatcherId: 'condition_1'},
            id: 'condition_1-top-ghost',
            position: {x: 300, y: 50},
            type: 'taskDispatcherTopGhostNode',
        };
        const allNodes = [dispatcher, topGhost];

        // Panel opened: centering shift = -100 on x-axis
        const deltas = applySavedPositions(allNodes, 'x', -100);

        // Dispatcher shifted: saved x=500, shift=-100 → x=400. Dagre was x=300, delta.x=100
        expect(allNodes[0].position).toEqual({x: 400, y: 100});
        // Ghost shifted by delta: x=300+100=400, y=50+0=50
        expect(allNodes[1].position).toEqual({x: 400, y: 50});
        // Delta includes centering shift
        expect(deltas.get('condition_1')).toEqual({x: 100, y: 0});
    });

    it('should not shift when crossAxisShift is zero', () => {
        const node: Node = {
            data: {componentName: 'httpClient', metadata: {ui: {nodePosition: {x: 800, y: 300}}}},
            id: 'httpClient_1',
            position: {x: 400, y: 300},
            type: 'workflow',
        };
        const allNodes = [node];

        applySavedPositions(allNodes, 'x', 0);

        expect(allNodes[0].position).toEqual({x: 800, y: 300});
    });

    it('should shift child workflow nodes of a saved dispatcher by the same delta', () => {
        const loopNode: Node = {
            data: {
                componentName: 'loop',
                metadata: {ui: {nodePosition: {x: 300, y: 500}}},
                taskDispatcher: true,
                taskDispatcherId: 'loop_1',
                workflowNodeName: 'loop_1',
            },
            id: 'loop_1',
            position: {x: 400, y: 400},
            type: 'workflow',
        };
        const topGhost: Node = {
            data: {taskDispatcherId: 'loop_1'},
            id: 'loop_1-loop-top-ghost',
            position: {x: 500, y: 400},
            type: 'taskDispatcherTopGhostNode',
        };
        const childNode: Node = {
            data: {
                componentName: 'activeCampaign',
                loopData: {index: 0, loopId: 'loop_1'},
                workflowNodeName: 'activeCampaign_1',
            },
            id: 'activeCampaign_1',
            position: {x: 600, y: 450},
            type: 'workflow',
        };
        const bottomGhost: Node = {
            data: {taskDispatcherId: 'loop_1'},
            id: 'loop_1-loop-bottom-ghost',
            position: {x: 700, y: 400},
            type: 'taskDispatcherBottomGhostNode',
        };
        const allNodes = [loopNode, topGhost, childNode, bottomGhost];

        applySavedPositions(allNodes);

        // Delta: saved(300,500) - dagre(400,400) = (-100, +100)
        // Child should be shifted by same delta
        expect(allNodes[2].position).toEqual({x: 500, y: 550});
        // Ghosts should also be shifted by delta
        expect(allNodes[1].position).toEqual({x: 400, y: 500});
        expect(allNodes[3].position).toEqual({x: 600, y: 500});
    });

    it('should not shift child nodes that have their own saved position', () => {
        const loopNode: Node = {
            data: {
                componentName: 'loop',
                metadata: {ui: {nodePosition: {x: 300, y: 500}}},
                taskDispatcher: true,
                taskDispatcherId: 'loop_1',
                workflowNodeName: 'loop_1',
            },
            id: 'loop_1',
            position: {x: 400, y: 400},
            type: 'workflow',
        };
        const childNode: Node = {
            data: {
                componentName: 'activeCampaign',
                loopData: {index: 0, loopId: 'loop_1'},
                metadata: {ui: {nodePosition: {x: 700, y: 600}}},
                workflowNodeName: 'activeCampaign_1',
            },
            id: 'activeCampaign_1',
            position: {x: 600, y: 450},
            type: 'workflow',
        };
        const allNodes = [loopNode, childNode];

        applySavedPositions(allNodes);

        // Child has its own saved position, should use it instead of delta shift
        expect(allNodes[1].position).toEqual({x: 700, y: 600});
    });

    it('should produce correct screen position when save pre-compensates for cross-axis shift in TB mode', () => {
        // Simulates the drag-stop → save → re-layout round-trip:
        // User drags node to screen position (600, 300) while panel is open (shift = -200).
        // handleNodeDragStop pre-compensates: saves (600 - (-200), 300) = (800, 300).
        // When layout re-runs, applySavedPositions loads (800, 300) + shift (-200) on x → (600, 300).
        const node: Node = {
            data: {componentName: 'httpClient', metadata: {ui: {nodePosition: {x: 800, y: 300}}}},
            id: 'httpClient_1',
            position: {x: 400, y: 300},
            type: 'workflow',
        };
        const allNodes = [node];

        applySavedPositions(allNodes, 'x', -200);

        expect(allNodes[0].position).toEqual({x: 600, y: 300});
    });

    it('should produce correct screen position when save pre-compensates for cross-axis shift in LR mode', () => {
        // User drags node to screen position (200, 450) while panel is open (shift = -150 on y).
        // Pre-compensated save: (200, 450 - (-150)) = (200, 600).
        // Re-layout: applySavedPositions loads (200, 600) + shift (-150) on y → (200, 450).
        const node: Node = {
            data: {componentName: 'httpClient', metadata: {ui: {nodePosition: {x: 200, y: 600}}}},
            id: 'httpClient_1',
            position: {x: 200, y: 300},
            type: 'workflow',
        };
        const allNodes = [node];

        applySavedPositions(allNodes, 'y', -150);

        expect(allNodes[0].position).toEqual({x: 200, y: 450});
    });

    it('should produce correct screen position for dispatcher and children after pre-compensated save', () => {
        // Dispatcher dragged to screen (400, 500) with shift = -100 on x (TB mode).
        // Pre-compensated save: dispatcher (400 - (-100), 500) = (500, 500).
        // Child had saved position, delta-shifted on screen to (550, 550).
        // Pre-compensated save: child (550 - (-100), 550) = (650, 550).
        const loopNode: Node = {
            data: {
                componentName: 'loop',
                metadata: {ui: {nodePosition: {x: 500, y: 500}}},
                taskDispatcher: true,
                taskDispatcherId: 'loop_1',
                workflowNodeName: 'loop_1',
            },
            id: 'loop_1',
            position: {x: 300, y: 400},
            type: 'workflow',
        };
        const childNode: Node = {
            data: {
                componentName: 'activeCampaign',
                loopData: {index: 0, loopId: 'loop_1'},
                metadata: {ui: {nodePosition: {x: 650, y: 550}}},
                workflowNodeName: 'activeCampaign_1',
            },
            id: 'activeCampaign_1',
            position: {x: 450, y: 450},
            type: 'workflow',
        };
        const allNodes = [loopNode, childNode];

        applySavedPositions(allNodes, 'x', -100);

        // Dispatcher: saved (500, 500) + shift (-100) on x → (400, 500)
        expect(allNodes[0].position).toEqual({x: 400, y: 500});
        // Child has own saved position: (650, 550) + shift (-100) on x → (550, 550)
        expect(allNodes[1].position).toEqual({x: 550, y: 550});
    });

    it('should shift nested dispatcher ghosts when parent dispatcher has saved position', () => {
        // condition_2 has a saved position. condition_3 is a child of condition_2.
        // condition_3's ghosts should move with condition_2's delta.
        const condition2: Node = {
            data: {
                componentName: 'condition',
                metadata: {ui: {nodePosition: {x: 2000, y: 644}}},
                taskDispatcher: true,
                taskDispatcherId: 'condition_2',
            },
            id: 'condition_2',
            position: {x: 500, y: 644},
            type: 'workflow',
        };
        const condition2TopGhost: Node = {
            data: {taskDispatcherId: 'condition_2'},
            id: 'condition_2-condition-top-ghost',
            position: {x: 500, y: 700},
            type: 'taskDispatcherTopGhostNode',
        };
        const condition3: Node = {
            data: {
                componentName: 'condition',
                conditionData: {conditionId: 'condition_2'},
                taskDispatcher: true,
                taskDispatcherId: 'condition_3',
            },
            id: 'condition_3',
            position: {x: 500, y: 800},
            type: 'workflow',
        };
        const condition3TopGhost: Node = {
            data: {taskDispatcherId: 'condition_3'},
            id: 'condition_3-condition-top-ghost',
            position: {x: 500, y: 900},
            type: 'taskDispatcherTopGhostNode',
        };
        const condition3BottomGhost: Node = {
            data: {taskDispatcherId: 'condition_3'},
            id: 'condition_3-condition-bottom-ghost',
            position: {x: 500, y: 1000},
            type: 'taskDispatcherBottomGhostNode',
        };
        const allNodes = [condition2, condition2TopGhost, condition3, condition3TopGhost, condition3BottomGhost];

        applySavedPositions(allNodes);

        // Delta is (2000-500, 0) = (1500, 0)
        // condition_2: saved position
        expect(allNodes[0].position).toEqual({x: 2000, y: 644});
        // condition_2 top ghost: shifted by delta
        expect(allNodes[1].position).toEqual({x: 2000, y: 700});
        // condition_3 (child workflow node): shifted by delta
        expect(allNodes[2].position).toEqual({x: 2000, y: 800});
        // condition_3's own ghosts: shifted by delta (propagated through condition_3)
        expect(allNodes[3].position).toEqual({x: 2000, y: 900});
        expect(allNodes[4].position).toEqual({x: 2000, y: 1000});
    });
});

describe('containsNodePosition', () => {
    it('should return true when metadata has nodePosition', () => {
        expect(containsNodePosition({ui: {nodePosition: {x: 100, y: 200}}})).toBe(true);
    });

    it('should return false when metadata is undefined', () => {
        expect(containsNodePosition(undefined)).toBe(false);
    });

    it('should return false when metadata has no ui property', () => {
        expect(containsNodePosition({})).toBe(false);
    });

    it('should return false when ui has no nodePosition', () => {
        expect(containsNodePosition({ui: {}})).toBe(false);
    });

    it('should return false when nodePosition is undefined', () => {
        expect(containsNodePosition({ui: {nodePosition: undefined}})).toBe(false);
    });

    it('should return true when nodePosition has zero coordinates', () => {
        expect(containsNodePosition({ui: {nodePosition: {x: 0, y: 0}}})).toBe(true);
    });
});

describe('applySavedPositions — map dispatcher child shifting', () => {
    it('should shift child workflow nodes of a map dispatcher by the parent delta', () => {
        const mapNode: Node = {
            data: {
                componentName: 'map',
                metadata: {ui: {nodePosition: {x: 500, y: 300}}},
                taskDispatcher: true,
                taskDispatcherId: 'map_1',
                workflowNodeName: 'map_1',
            },
            id: 'map_1',
            position: {x: 300, y: 300},
            type: 'workflow',
        };
        const topGhost: Node = {
            data: {taskDispatcherId: 'map_1'},
            id: 'map_1-map-top-ghost',
            position: {x: 300, y: 250},
            type: 'taskDispatcherTopGhostNode',
        };
        const childNode: Node = {
            data: {
                componentName: 'httpClient',
                mapData: {index: 0, mapId: 'map_1'},
                workflowNodeName: 'httpClient_1',
            },
            id: 'httpClient_1',
            position: {x: 300, y: 400},
            type: 'workflow',
        };
        const bottomGhost: Node = {
            data: {taskDispatcherId: 'map_1'},
            id: 'map_1-map-bottom-ghost',
            position: {x: 300, y: 500},
            type: 'taskDispatcherBottomGhostNode',
        };
        const allNodes = [mapNode, topGhost, childNode, bottomGhost];

        applySavedPositions(allNodes);

        // Delta: saved(500,300) - dagre(300,300) = (200, 0)
        expect(allNodes[0].position).toEqual({x: 500, y: 300});
        // Child shifted by delta
        expect(allNodes[2].position).toEqual({x: 500, y: 400});
        // Ghosts shifted by delta
        expect(allNodes[1].position).toEqual({x: 500, y: 250});
        expect(allNodes[3].position).toEqual({x: 500, y: 500});
    });
});

describe('rendersClusterElements', () => {
    const clusterElements = {model: {label: 'OpenAI', name: 'model_1', type: 'openAi/v1/model'}};

    it('is true for a configured cluster root', () => {
        expect(
            rendersClusterElements({
                data: {clusterElements},
                id: 'aiAgent_1',
                position: {x: 0, y: 0},
                type: 'clusterRoot',
            } as unknown as Node)
        ).toBe(true);
    });

    it('is true for a read-only node that carries cluster elements', () => {
        expect(
            rendersClusterElements({
                data: {clusterElements},
                id: 'aiAgent_1',
                position: {x: 0, y: 0},
                type: 'readonly',
            } as unknown as Node)
        ).toBe(true);
    });

    it('is false for a read-only node without cluster elements', () => {
        expect(
            rendersClusterElements({
                data: {},
                id: 'logger_1',
                position: {x: 0, y: 0},
                type: 'readonly',
            } as unknown as Node)
        ).toBe(false);
    });

    it('is false for a cluster root whose elements are all empty', () => {
        expect(
            rendersClusterElements({
                data: {clusterElements: {tools: []}},
                id: 'aiAgent_1',
                position: {x: 0, y: 0},
                type: 'clusterRoot',
            } as unknown as Node)
        ).toBe(false);
    });
});
