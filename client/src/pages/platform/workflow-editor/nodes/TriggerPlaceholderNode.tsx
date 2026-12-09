import {NodeDataType} from '@/shared/types';
import {Handle, Position} from '@xyflow/react';
import {PlusIcon} from 'lucide-react';
import {memo} from 'react';
import {twMerge} from 'tailwind-merge';

import WorkflowNodesPopoverMenu from '../components/WorkflowNodesPopoverMenu';
import useCanvasDropzone from '../hooks/useCanvasDropzone';
import useLayoutDirectionStore from '../stores/useLayoutDirectionStore';
import {mapHandlePosition} from '../utils/directionUtils';
import DropzoneHighlight from './DropzoneHighlight';
import styles from './NodeTypes.module.css';

const TriggerPlaceholderNode = ({id}: {data: NodeDataType; id: string}) => {
    const layoutDirection = useLayoutDirectionStore((state) => state.layoutDirection);

    const {dropzoneHandlers, isDropzoneActive} = useCanvasDropzone('trigger');

    return (
        <WorkflowNodesPopoverMenu
            hideActionComponents
            hideClusterElementComponents
            hideTaskDispatchers
            sourceNodeId={id}
        >
            <div
                className="nodrag relative mx-2 flex size-8 cursor-pointer items-center justify-center rounded-md border-2 border-dashed border-stroke-neutral-tertiary bg-surface-neutral-primary text-content-neutral-secondary shadow-none hover:scale-105 hover:border-stroke-brand-secondary-hover hover:text-content-neutral-primary"
                title="Click to add a trigger"
                {...dropzoneHandlers}
            >
                <div
                    aria-hidden
                    className={twMerge(
                        'pointer-events-none absolute border-dashed border-stroke-neutral-tertiary',
                        layoutDirection === 'LR'
                            ? 'bottom-full left-1/2 h-10 -translate-x-1/2 border-l-2'
                            : 'top-1/2 right-full w-12 -translate-y-1/2 border-t-2'
                    )}
                />

                <PlusIcon className="size-4" />

                <span className="absolute top-full left-1/2 mt-1 -translate-x-1/2 text-xs whitespace-nowrap text-content-neutral-secondary">
                    Add trigger
                </span>

                {isDropzoneActive && <DropzoneHighlight />}

                <Handle
                    className={twMerge(styles.handle, 'invisible')}
                    position={mapHandlePosition(Position.Bottom, layoutDirection)}
                    type="source"
                />
            </div>
        </WorkflowNodesPopoverMenu>
    );
};

export default memo(TriggerPlaceholderNode);
