import {GRAPH_FRAME_NODE_TYPE} from '@/shared/constants';
import {NodeDataType} from '@/shared/types';
import {Node} from '@xyflow/react';

// eslint-disable-next-line @typescript-eslint/no-explicit-any
export const containsNodePosition = (metadata: any): metadata is {ui: {nodePosition: {x: number; y: number}}} =>
    metadata?.ui?.nodePosition !== undefined;

/**
 * Returns true when a node has been positioned — either by the user (nodePosition)
 * or by the chain-alignment algorithm (chainAlignedPosition). Downstream layout
 * functions use this to avoid moving already-positioned nodes.
 */
// eslint-disable-next-line @typescript-eslint/no-explicit-any
export const isNodePositioned = (metadata: any): boolean =>
    metadata?.ui?.nodePosition !== undefined || metadata?.ui?.chainAlignedPosition !== undefined;

// Short branches and empty-branch placeholders float centered between their
// frame's bars — but only while the leftover interior slack stays modest. In
// deeply nested frames the interior can be thousands of pixels tall, and a
// centered one-node chain becomes a floating island between two huge voids;
// past this slack the chain keeps its layout position at the entry instead,
// reading as a short branch plus one long merge line.
export const CHAIN_CENTERING_MAX_SLACK = 600;

function hasConfiguredClusterElements(node: Node): boolean {
    const data = node.data as NodeDataType;

    return (
        !!data.clusterElements &&
        Object.entries(data.clusterElements as Record<string, unknown>).some(
            ([, value]) => value !== null && value !== undefined && !(Array.isArray(value) && value.length === 0)
        )
    );
}

export function rendersClusterElements(node: Node): boolean {
    return (node.type === 'clusterRoot' || node.type === 'readonly') && hasConfiguredClusterElements(node);
}

export const REGULAR_NODE_HANDLE_OFFSET = 36;
export const CONFIGURED_CLUSTER_ROOT_HANDLE_OFFSET = 120;

export interface TrailingPlaceholderI {
    id: string;
    predecessorId: string;
}

/**
 * Overrides layout positions with saved metadata positions and offsets ghost/placeholder
 * nodes of dispatchers with saved positions so frames stay attached.
 *
 * When `crossAxisShift` is non-zero, saved positions are shifted on the cross-axis
 * to compensate for canvas centering changes (e.g., when a side panel opens/closes).
 */
export function applySavedPositions(
    allNodes: Node[],
    crossAxis: 'x' | 'y' = 'x',
    crossAxisShift: number = 0,
    trailingPlaceholder?: TrailingPlaceholderI
): Map<string, {x: number; y: number}> {
    const dispatcherDeltas = new Map<string, {x: number; y: number}>();

    const trailingPredecessorStartPosition = trailingPlaceholder
        ? {...allNodes.find((node) => node.id === trailingPlaceholder.predecessorId)?.position}
        : undefined;

    for (let nodeIndex = 0; nodeIndex < allNodes.length; nodeIndex++) {
        if (allNodes[nodeIndex].parentId) {
            continue;
        }

        const nodeData = allNodes[nodeIndex].data as NodeDataType;

        if (containsNodePosition(nodeData.metadata)) {
            const layoutPosition = allNodes[nodeIndex].position;
            const rawSavedPosition = nodeData.metadata.ui.nodePosition;

            // When one axis is undefined (cleared after node insertion to allow
            // the layout to shift on the main axis), fall back to the layout position.
            const savedPosition = {
                x: (rawSavedPosition.x ?? layoutPosition.x) + (crossAxis === 'x' ? crossAxisShift : 0),
                y: (rawSavedPosition.y ?? layoutPosition.y) + (crossAxis === 'y' ? crossAxisShift : 0),
            };

            allNodes[nodeIndex] = {
                ...allNodes[nodeIndex],
                position: savedPosition,
            };

            if (nodeData.taskDispatcher) {
                dispatcherDeltas.set(allNodes[nodeIndex].id, {
                    x: savedPosition.x - layoutPosition.x,
                    y: savedPosition.y - layoutPosition.y,
                });
            }
        }
    }

    if (dispatcherDeltas.size > 0) {
        const ghostAndPlaceholderTypes = new Set([
            'taskDispatcherTopGhostNode',
            'taskDispatcherBottomGhostNode',
            'taskDispatcherLeftGhostNode',
            GRAPH_FRAME_NODE_TYPE,
            'placeholder',
        ]);

        // Iteratively shift ghosts/placeholders and child workflow nodes.
        // When a shifted child is itself a task dispatcher, add it to
        // dispatcherDeltas so its own ghosts/placeholders and children
        // are shifted in the next iteration (handles arbitrary nesting).
        const shifted = new Set<string>();
        let changed = true;

        while (changed) {
            changed = false;

            for (let nodeIndex = 0; nodeIndex < allNodes.length; nodeIndex++) {
                if (shifted.has(allNodes[nodeIndex].id)) {
                    continue;
                }

                if (allNodes[nodeIndex].parentId) {
                    continue;
                }

                const nodeData = allNodes[nodeIndex].data as NodeDataType;

                if (ghostAndPlaceholderTypes.has(allNodes[nodeIndex].type!) && nodeData.taskDispatcherId) {
                    const delta = dispatcherDeltas.get(nodeData.taskDispatcherId);

                    if (delta) {
                        allNodes[nodeIndex] = {
                            ...allNodes[nodeIndex],
                            position: {
                                x: allNodes[nodeIndex].position.x + delta.x,
                                y: allNodes[nodeIndex].position.y + delta.y,
                            },
                        };

                        shifted.add(allNodes[nodeIndex].id);
                        changed = true;
                    }
                } else if (!ghostAndPlaceholderTypes.has(allNodes[nodeIndex].type!)) {
                    if (containsNodePosition(nodeData.metadata)) {
                        continue;
                    }

                    // Use nesting-data properties (NOT taskDispatcherId) to find the
                    // parent dispatcher. taskDispatcherId is the node's OWN ID when
                    // the node is itself a task dispatcher, not the parent's ID.
                    const parentDispatcherId =
                        nodeData.conditionData?.conditionId ||
                        nodeData.loopData?.loopId ||
                        nodeData.mapData?.mapId ||
                        nodeData.branchData?.branchId ||
                        nodeData.eachData?.eachId ||
                        nodeData.parallelData?.parallelId ||
                        nodeData.forkJoinData?.forkJoinId ||
                        nodeData.graphData?.graphId ||
                        nodeData.onErrorData?.onErrorId;

                    if (!parentDispatcherId) {
                        continue;
                    }

                    const delta = dispatcherDeltas.get(parentDispatcherId);

                    if (!delta) {
                        continue;
                    }

                    allNodes[nodeIndex] = {
                        ...allNodes[nodeIndex],
                        position: {
                            x: allNodes[nodeIndex].position.x + delta.x,
                            y: allNodes[nodeIndex].position.y + delta.y,
                        },
                    };

                    shifted.add(allNodes[nodeIndex].id);
                    changed = true;

                    // Propagate delta to nested dispatcher's descendants
                    if (nodeData.taskDispatcher && nodeData.taskDispatcherId) {
                        dispatcherDeltas.set(allNodes[nodeIndex].id, delta);
                    }
                }
            }
        }
    }

    if (trailingPlaceholder && trailingPredecessorStartPosition?.x !== undefined) {
        const predecessorNode = allNodes.find((node) => node.id === trailingPlaceholder.predecessorId);
        const placeholderIndex = allNodes.findIndex((node) => node.id === trailingPlaceholder.id && !node.parentId);

        if (predecessorNode && placeholderIndex !== -1) {
            const predecessorDeltaX = predecessorNode.position.x - trailingPredecessorStartPosition.x!;
            const predecessorDeltaY = predecessorNode.position.y - trailingPredecessorStartPosition.y!;

            if (predecessorDeltaX !== 0 || predecessorDeltaY !== 0) {
                allNodes[placeholderIndex] = {
                    ...allNodes[placeholderIndex],
                    position: {
                        x: allNodes[placeholderIndex].position.x + predecessorDeltaX,
                        y: allNodes[placeholderIndex].position.y + predecessorDeltaY,
                    },
                };
            }
        }
    }

    return dispatcherDeltas;
}
