import {LayoutDirectionType} from '@/shared/constants';
import {Panel, useReactFlow} from '@xyflow/react';
import {ArrowLeftRightIcon, ArrowUpDownIcon, MaximizeIcon, MinusIcon, PlusIcon} from 'lucide-react';

interface WorkflowGraphControlsProps {
    direction: LayoutDirectionType;
    onToggleDirection: () => void;
}

export default function WorkflowGraphControls({direction, onToggleDirection}: WorkflowGraphControlsProps) {
    const {fitView, zoomIn, zoomOut} = useReactFlow();

    return (
        <Panel position="bottom-left">
            <div className="flex flex-col items-center justify-center rounded-md border border-stroke-neutral-secondary bg-surface-neutral-primary text-content-neutral-primary">
                <button
                    aria-label={direction === 'LR' ? 'Switch to vertical layout' : 'Switch to horizontal layout'}
                    className="p-2 hover:bg-surface-neutral-primary-hover"
                    onClick={onToggleDirection}
                    type="button"
                >
                    {direction === 'LR' ? <ArrowUpDownIcon size={12} /> : <ArrowLeftRightIcon size={12} />}
                </button>

                <div className="h-px w-full bg-stroke-neutral-secondary" />

                <button
                    className="p-2 hover:bg-surface-neutral-primary-hover"
                    onClick={() => zoomIn({duration: 300})}
                    type="button"
                >
                    <PlusIcon size={12} />
                </button>

                <div className="h-px w-full bg-stroke-neutral-secondary" />

                <button
                    className="p-2 hover:bg-surface-neutral-primary-hover"
                    onClick={() => zoomOut({duration: 300})}
                    type="button"
                >
                    <MinusIcon size={12} />
                </button>

                <div className="h-px w-full bg-stroke-neutral-secondary" />

                <button
                    className="p-2 hover:bg-surface-neutral-primary-hover"
                    onClick={() => fitView({duration: 500})}
                    type="button"
                >
                    <MaximizeIcon size={12} />
                </button>
            </div>
        </Panel>
    );
}
