import {CollapsibleContent} from '@/components/ui/collapsible';
import {ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

interface ListRowWorkflowsPanelProps {
    children: ReactNode;
    className?: string;
    embedded: boolean;
}

const ListRowWorkflowsPanel = ({children, className, embedded}: ListRowWorkflowsPanelProps) => (
    <CollapsibleContent className={embedded ? 'pb-1.5 pl-12 [li:last-child>div>div>&]:pb-0' : 'pr-1.5 pb-1.5 pl-12'}>
        <div
            className={twMerge(
                'rounded-md border border-stroke-neutral-secondary bg-surface-neutral-primary p-1.5',
                embedded
                    ? '[&_li]:pr-0 [&_li>div:last-child]:-mr-1.5 [&_li>div:last-child>button:last-child]:mx-1.5 [&_li>div:last-child>button:last-child]:w-6'
                    : '[&_li]:pr-1.5',
                className
            )}
        >
            {children}
        </div>
    </CollapsibleContent>
);

export default ListRowWorkflowsPanel;
