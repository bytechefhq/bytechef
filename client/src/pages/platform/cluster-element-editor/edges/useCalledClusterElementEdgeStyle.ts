import styles from '@/pages/platform/workflow-editor/edges/WorkflowEdge.module.css';
import useWorkflowTestNodeStates from '@/pages/platform/workflow-editor/hooks/useWorkflowTestNodeStates';
import {GRAPH_TRANSITION_EDGE_COLOR} from '@/shared/constants';
import {Node} from '@xyflow/react';
import {CSSProperties} from 'react';
import {twMerge} from 'tailwind-merge';

interface CalledClusterElementEdgeStyleI {
    className: string;
    style?: CSSProperties;
}

export default function useCalledClusterElementEdgeStyle(
    targetClusterElement: Node | undefined,
    style?: CSSProperties
): CalledClusterElementEdgeStyleI {
    const workflowTestNodeStates = useWorkflowTestNodeStates();

    const status = targetClusterElement
        ? workflowTestNodeStates[(targetClusterElement.data.workflowNodeName as string) || targetClusterElement.id]
              ?.status
        : undefined;

    // The line that leads to the first agent of a group keeps the color of the direction
    if (style?.stroke === GRAPH_TRANSITION_EDGE_COLOR) {
        return {className: 'fill-none stroke-2', style};
    }

    const className = twMerge(
        'fill-none stroke-stroke-neutral-tertiary stroke-2',
        status === 'RUNNING' && styles.runningPath,
        status === 'COMPLETED' && 'stroke-green-500',
        status === 'FAILED' && 'stroke-red-500',
        (status === 'BLOCKED' || status === 'WITHHELD') && 'stroke-amber-500',
        status === 'DENIED' && 'stroke-rose-500',
        status === 'REDACTED' && 'stroke-sky-500'
    );

    if (!status || !style) {
        return {className, style};
    }

    const styleWithoutStroke: CSSProperties = {...style};

    delete styleWithoutStroke.stroke;

    return {className, style: styleWithoutStroke};
}
