import {Skeleton} from '@/components/ui/skeleton';
import ProjectBreadcrumbSkeleton from '@/pages/automation/project/components/project-header/components/ProjectBreadcrumbSkeleton';
import Header from '@/shared/layout/Header';

const AgentDetailHeaderSkeleton = () => (
    <div data-testid="agent-detail-header-skeleton">
        <Header
            centerTitle
            position="main"
            right={
                <div className="flex items-center gap-1">
                    <Skeleton className="h-9 w-20" />

                    <Skeleton className="h-9 w-56" />

                    <Skeleton className="size-9" />

                    <Skeleton className="size-9" />
                </div>
            }
            title={
                <div className="flex min-w-0 items-center gap-2">
                    <Skeleton className="size-9" />

                    <ProjectBreadcrumbSkeleton />
                </div>
            }
        />
    </div>
);

export default AgentDetailHeaderSkeleton;
