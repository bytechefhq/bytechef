import {Skeleton} from '@/components/ui/skeleton';
import AgentDetailContentSkeleton from '@/pages/automation/agents/components/detail/AgentDetailContentSkeleton';
import AgentDetailHeaderSkeleton from '@/pages/automation/agents/components/detail/AgentDetailHeaderSkeleton';
import AgentTestChatPanelSkeleton from '@/pages/automation/agents/components/detail/AgentTestChatPanelSkeleton';
import WorkflowsListSkeleton from '@/pages/automation/project/components/projects-sidebar/components/WorkflowsListSkeleton';
import useProjectsLeftSidebarStore from '@/pages/automation/project/stores/useProjectsLeftSidebarStore';

const ProjectAgentSkeleton = () => {
    const projectLeftSidebarOpen = useProjectsLeftSidebarStore((state) => state.projectLeftSidebarOpen);

    return (
        <div className="flex size-full">
            {projectLeftSidebarOpen && (
                <aside
                    className="flex h-full w-[355px] shrink-0 flex-col gap-4 bg-surface-main px-4 pt-2.5"
                    data-testid="projects-left-sidebar-skeleton"
                >
                    <div className="flex items-center gap-2">
                        <Skeleton className="h-9 flex-1" />

                        <Skeleton className="size-9" />
                    </div>

                    <Skeleton className="h-9 w-full rounded-lg" />

                    <Skeleton className="h-9 w-full" />

                    <WorkflowsListSkeleton />
                </aside>
            )}

            <div className="flex min-w-0 flex-1 flex-col">
                <AgentDetailHeaderSkeleton />

                <div className="@container flex min-h-0 flex-1">
                    <div className="min-w-[420px] flex-1 overflow-hidden">
                        <AgentDetailContentSkeleton />
                    </div>

                    <div className="m-3 w-[580px] min-w-[320px] overflow-hidden rounded-lg border border-stroke-neutral-secondary bg-background @max-[764px]:hidden">
                        <AgentTestChatPanelSkeleton />
                    </div>
                </div>
            </div>
        </div>
    );
};

export default ProjectAgentSkeleton;
