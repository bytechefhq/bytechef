import Badge from '@/components/Badge/Badge';
import {GRAPH_TRANSITION_EDGE_COLOR} from '@/shared/constants';
import {BaseEdge, EdgeLabelRenderer, EdgeProps, InternalNode, useInternalNode} from '@xyflow/react';

import {AgentFlowEdgeDataI} from '../utils/createAgentFlowEdges';
import getAgentFlowPath, {AgentFlowBoxI} from '../utils/getAgentFlowPath';

const LABEL_Z_INDEX_OFFSET = 10;

function toBox(node: InternalNode): AgentFlowBoxI {
    return {
        height: node.measured.height ?? 0,
        width: node.measured.width ?? 0,
        x: node.internals.positionAbsolute.x,
        y: node.internals.positionAbsolute.y,
    };
}

export default function AgentFlowEdge({data, id, markerEnd, source, target}: EdgeProps) {
    const sourceNode = useInternalNode(source);
    const targetNode = useInternalNode(target);

    if (!sourceNode || !targetNode) {
        return null;
    }

    const {label, labelOnly, span} = data as unknown as AgentFlowEdgeDataI;

    const targetBox = toBox(targetNode);

    const {labelX, labelY, path} = getAgentFlowPath({
        hasLabel: !!label,
        source: toBox(sourceNode),
        span,
        target: targetBox,
    });

    const labelPosition = labelOnly ? {x: targetBox.x + targetBox.width / 2, y: targetBox.y} : {x: labelX, y: labelY};

    return (
        <>
            {!labelOnly && (
                <BaseEdge
                    className="pointer-events-none"
                    id={id}
                    interactionWidth={0}
                    markerEnd={markerEnd}
                    path={path}
                    style={{fill: 'none', stroke: GRAPH_TRANSITION_EDGE_COLOR, strokeWidth: 2}}
                />
            )}

            {label && (
                <EdgeLabelRenderer>
                    <div
                        className="nodrag nopan pointer-events-none absolute"
                        style={{
                            transform: `translate(-50%, -50%) translate(${labelPosition.x}px, ${labelPosition.y}px)`,
                            zIndex: Math.max(sourceNode.internals.z, targetNode.internals.z) + LABEL_Z_INDEX_OFFSET,
                        }}
                    >
                        <Badge styleType="secondary-outline">
                            <span className="max-w-52 truncate" title={label}>
                                {label}
                            </span>
                        </Badge>
                    </div>
                </EdgeLabelRenderer>
            )}
        </>
    );
}
