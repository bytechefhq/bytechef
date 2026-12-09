import McpToolListSkeleton from '@/pages/platform/mcp-servers/components/McpToolListSkeleton';
import {ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

interface McpWorkflowToolsSectionProps {
    action: ReactNode;
    children: ReactNode;
    className?: string;
    emptyMessage: string;
    isEmpty: boolean;
    isLoading: boolean;
    title: string;
}

const McpWorkflowToolsSection = ({
    action,
    children,
    className,
    emptyMessage,
    isEmpty,
    isLoading,
    title,
}: McpWorkflowToolsSectionProps) => (
    <section className={twMerge('mt-2', className)}>
        <div className="flex items-center justify-between pl-3">
            <h3 className="text-sm font-semibold">{title}</h3>

            {action}
        </div>

        {isLoading && <McpToolListSkeleton />}

        {!isLoading && isEmpty && <p className="px-3 py-2.5 text-sm text-content-neutral-secondary">{emptyMessage}</p>}

        {!isLoading && !isEmpty && <div className="divide-y divide-stroke-neutral-primary">{children}</div>}
    </section>
);

export default McpWorkflowToolsSection;
