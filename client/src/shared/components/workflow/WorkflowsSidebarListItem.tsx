import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {KeyboardEvent, ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

interface WorkflowsSidebarListItemProps {
    active: boolean;
    editedTimeAgo?: string;
    label?: string | null;
    menu?: ReactNode;
    onClick: () => void;
}

const WorkflowsSidebarListItem = ({active, editedTimeAgo, label, menu, onClick}: WorkflowsSidebarListItemProps) => {
    const handleKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
        if (event.key === 'Enter' || event.key === ' ') {
            event.preventDefault();

            onClick();
        }
    };

    return (
        <li
            className={twMerge(
                'flex w-full items-center justify-between gap-2 rounded-md border border-transparent pr-1 hover:bg-background',
                active && 'border-stroke-brand-primary bg-background'
            )}
        >
            <div
                aria-current={active || undefined}
                className="flex min-w-0 flex-1 cursor-pointer items-center gap-2 overflow-hidden rounded-md py-2 pl-3 focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
                onClick={onClick}
                onKeyDown={handleKeyDown}
                role="button"
                tabIndex={0}
            >
                <Tooltip>
                    <TooltipTrigger asChild>
                        <div className="flex min-w-0 flex-col gap-1 text-start">
                            <span className="truncate overflow-hidden text-sm font-medium">{label}</span>

                            {editedTimeAgo && (
                                <div className="flex gap-1 text-xs text-content-neutral-secondary">
                                    <span>Modified</span>

                                    <span>{editedTimeAgo}</span>
                                </div>
                            )}
                        </div>
                    </TooltipTrigger>

                    {label && label.length > 40 && <TooltipContent className="max-w-96">{label}</TooltipContent>}
                </Tooltip>
            </div>

            {menu}
        </li>
    );
};

export default WorkflowsSidebarListItem;
