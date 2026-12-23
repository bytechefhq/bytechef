import Badge from '@/components/Badge/Badge';
import {GRAPH_TRANSITION_EDGE_COLOR, GRAPH_TRANSITION_EDGE_SELECTED_COLOR} from '@/shared/constants';
import {BaseEdge, EdgeLabelRenderer, EdgeProps, InternalNode, useInternalNode, useReactFlow} from '@xyflow/react';
import {useState} from 'react';

import {AgentFlowEdgeDataI} from '../utils/createAgentFlowEdges';
import getAgentFlowPath, {AgentFlowBoxI} from '../utils/getAgentFlowPath';
import AgentTransitionPopover from './AgentTransitionPopover';

// The condition of a branch stands beside the arrow that leads to the agent
const BRANCH_LABEL_OFFSET = {x: 10, y: 15};

const LABEL_Z_INDEX_OFFSET = 10;
const POPOVER_Z_INDEX_OFFSET = 1000;

function toBox(node: InternalNode): AgentFlowBoxI {
    return {
        height: node.measured.height ?? 0,
        width: node.measured.width ?? 0,
        x: node.internals.positionAbsolute.x,
        y: node.internals.positionAbsolute.y,
    };
}

export default function AgentFlowEdge({data, id, markerEnd, selectable, selected, source, target}: EdgeProps) {
    const [isHovered, setIsHovered] = useState(false);

    const {setEdges} = useReactFlow();

    const sourceNode = useInternalNode(source);
    const targetNode = useInternalNode(target);

    if (!sourceNode || !targetNode) {
        return null;
    }

    const {label, labelOnly, span, transition} = data as unknown as AgentFlowEdgeDataI;

    const targetBox = toBox(targetNode);

    const {labelX, labelY, path} = getAgentFlowPath({
        hasLabel: !!label,
        source: toBox(sourceNode),
        span,
        target: targetBox,
    });

    const labelPosition = labelOnly
        ? {x: targetBox.x + targetBox.width / 2 + BRANCH_LABEL_OFFSET.x, y: targetBox.y - BRANCH_LABEL_OFFSET.y}
        : {x: labelX, y: labelY};

    const zIndex = Math.max(sourceNode.internals.z, targetNode.internals.z);

    const isEditable = !!transition && !!selectable;
    const isActive = isEditable && (isHovered || !!selected);

    const selectOnly = (selectedEdgeId?: string) =>
        setEdges((edges) =>
            edges.map((edge) =>
                !!edge.selected === (edge.id === selectedEdgeId)
                    ? edge
                    : {...edge, selected: edge.id === selectedEdgeId}
            )
        );

    const labelBadge = label && (
        <Badge styleType={isActive ? 'secondary-filled' : 'secondary-outline'}>
            <span className="max-w-52 truncate" title={label}>
                {label}
            </span>
        </Badge>
    );

    return (
        <>
            {isEditable && (
                <path
                    className="cursor-pointer"
                    d={path}
                    fill="none"
                    onMouseEnter={() => setIsHovered(true)}
                    onMouseLeave={() => setIsHovered(false)}
                    stroke="transparent"
                    strokeWidth={20}
                    style={{pointerEvents: 'stroke'}}
                />
            )}

            {!labelOnly && (
                <BaseEdge
                    className="pointer-events-none"
                    id={id}
                    interactionWidth={0}
                    markerEnd={markerEnd}
                    path={path}
                    style={{
                        fill: 'none',
                        stroke: isActive ? GRAPH_TRANSITION_EDGE_SELECTED_COLOR : GRAPH_TRANSITION_EDGE_COLOR,
                        strokeWidth: isActive ? 2.5 : 2,
                    }}
                />
            )}

            {labelBadge && (
                <EdgeLabelRenderer>
                    <div
                        className="nodrag nopan pointer-events-none absolute"
                        style={{
                            transform: `translate(${labelOnly ? '0' : '-50%'}, -50%) translate(${labelPosition.x}px, ${labelPosition.y}px)`,
                            zIndex: zIndex + LABEL_Z_INDEX_OFFSET,
                        }}
                    >
                        {isEditable ? (
                            <button
                                aria-label={`Edit the transition from ${source} to ${target}`}
                                className="pointer-events-auto cursor-pointer"
                                onClick={() => selectOnly(id)}
                                onMouseEnter={() => setIsHovered(true)}
                                onMouseLeave={() => setIsHovered(false)}
                                type="button"
                            >
                                {labelBadge}
                            </button>
                        ) : (
                            labelBadge
                        )}
                    </div>
                </EdgeLabelRenderer>
            )}

            {isEditable && selected && (
                <EdgeLabelRenderer>
                    <div
                        className="nodrag nopan nowheel pointer-events-auto absolute"
                        style={{
                            transform: `translate(-50%, 16px) translate(${labelPosition.x}px, ${labelPosition.y}px)`,
                            zIndex: zIndex + POPOVER_Z_INDEX_OFFSET,
                        }}
                    >
                        <AgentTransitionPopover agentTransition={transition} onClose={() => selectOnly()} />
                    </div>
                </EdgeLabelRenderer>
            )}
        </>
    );
}
