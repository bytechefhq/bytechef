import styles from '@/pages/platform/workflow-editor/edges/WorkflowEdge.module.css';
import useWorkflowTestNodeStates from '@/pages/platform/workflow-editor/hooks/useWorkflowTestNodeStates';
import {EDGE_STYLES} from '@/shared/constants';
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

    // The class wins over the inline style, so an edge with a color of its own has to go without it
    const hasOwnColor = !!style?.stroke && style.stroke !== EDGE_STYLES.stroke;

    const className = twMerge(
        'fill-none stroke-2',
        !hasOwnColor && 'stroke-stroke-neutral-tertiary',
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
