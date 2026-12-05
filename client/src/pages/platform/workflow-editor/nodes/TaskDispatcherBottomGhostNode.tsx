import {Handle, Position} from '@xyflow/react';
import {memo} from 'react';
import {twMerge} from 'tailwind-merge';

import useLayoutDirectionStore from '../stores/useLayoutDirectionStore';
import {mapHandlePosition} from '../utils/directionUtils';
import styles from './NodeTypes.module.css';
import TaskDispatcherGhostBarHalves from './TaskDispatcherGhostBarHalves';
import useTaskDispatcherGhostBarStatuses from './useTaskDispatcherGhostBarStatuses';

// ELK's iteration rings flip their content to the TOP edge in LR (see
// getRingContentSign in elkLayoutUtils): the rail returns into the bar's
// bottom end and the body exits into its top end, so the side handles swap
// ends — otherwise the ring connectors would cut diagonally across the body.
const LR_FLIPPED_RING_BAR_PATTERN = /-(loop|each|map)-(top|bottom)-ghost$/;

const TaskDispatcherBottomGhostNode = ({data, id}: {data?: unknown; id: string}) => {
    const layoutDirection = useLayoutDirectionStore((state) => state.layoutDirection);
    const isHorizontal = layoutDirection === 'LR';
    const isFlippedRingBar = isHorizontal && LR_FLIPPED_RING_BAR_PATTERN.test(id);

    const {leftStatus, rightStatus} = useTaskDispatcherGhostBarStatuses(id, data, true);

    return (
        <div
            className={twMerge(
                'nodrag flex',
                isHorizontal ? 'h-[72px] w-0.5 flex-col' : 'h-0.5 w-[72px]',
                'bg-stroke-neutral-tertiary'
            )}
            data-nodetype="taskDispatcherBottomGhostNode"
            key={id}
        >
            <TaskDispatcherGhostBarHalves
                isFlippedRingBar={isFlippedRingBar}
                leftStatus={leftStatus}
                rightStatus={rightStatus}
            />

            <Handle
                className={twMerge(styles.handle)}
                id={`${id}-top`}
                position={mapHandlePosition(Position.Top, layoutDirection)}
                type="target"
            />

            <Handle
                className={twMerge(isHorizontal ? (isFlippedRingBar ? 'bottom-8' : 'top-8') : 'left-8', styles.handle)}
                id={`${id}-left`}
                position={mapHandlePosition(isFlippedRingBar ? Position.Right : Position.Left, layoutDirection)}
                type="target"
            />

            <Handle
                className={twMerge(isHorizontal ? (isFlippedRingBar ? 'top-8' : 'bottom-8') : 'right-8', styles.handle)}
                id={`${id}-right`}
                position={mapHandlePosition(isFlippedRingBar ? Position.Left : Position.Right, layoutDirection)}
                type="target"
            />

            <Handle
                className={styles.handle}
                id={`${id}-bottom`}
                position={mapHandlePosition(Position.Bottom, layoutDirection)}
                type="source"
            />
        </div>
    );
};

export default memo(TaskDispatcherBottomGhostNode);
