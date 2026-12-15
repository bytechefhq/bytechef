import {CollapsibleContent} from '@/components/ui/collapsible';
import {ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

interface ListRowWorkflowsPanelProps {
    children: ReactNode;
    className?: string;
    embedded: boolean;
}

const ListRowWorkflowsPanel = ({children, className, embedded}: ListRowWorkflowsPanelProps) => (
    <CollapsibleContent className={embedded ? '-mr-1.5 pb-1.5 pl-12' : 'pr-1.5 pb-1.5 pl-12'}>
        <div
            className={twMerge(
                'rounded-md border border-stroke-neutral-secondary bg-surface-neutral-primary py-2 pr-1.5 pl-3',
                embedded ? 'rounded-r-none border-r-0 [&_li]:pr-0' : '[&_li]:pr-1.5',
                className
            )}
        >
            {children}
        </div>
    </CollapsibleContent>
);

export default ListRowWorkflowsPanel;
