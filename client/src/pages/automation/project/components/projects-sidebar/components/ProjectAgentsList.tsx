import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import AgentsLeftSidebarDropdownMenu from '@/pages/automation/agents/components/AgentsLeftSidebarDropdownMenu';
import useAgents from '@/pages/automation/agents/hooks/useAgents';
import getAgentPath from '@/pages/automation/agents/utils/getAgentPath';
import {useMemo} from 'react';
import {Link} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

interface ProjectAgentsListAgentI {
    createdDate?: string | null;
    id: string;
    lastModifiedDate?: string | null;
    projectId: string;
    title: string;
}

interface ProjectAgentsListProps {
    calculateTimeDifference: (date?: string) => string;
    currentAgentId?: string;
    emptyMessage: string;
    projectId: number;
    searchValue?: string;
    sortBy?: string;
}

interface ProjectAgentsListItemProps {
    agent: ProjectAgentsListAgentI;
    calculateTimeDifference: (date?: string) => string;
    current: boolean;
}

const ProjectAgentsListItem = ({agent, calculateTimeDifference, current}: ProjectAgentsListItemProps) => (
    <li
        className={twMerge(
            'flex w-full items-center justify-between gap-2 rounded-md border border-transparent pr-1 hover:bg-background',
            current && 'border-stroke-brand-primary bg-background'
        )}
    >
        <Link
            aria-current={current || undefined}
            className="flex min-w-0 flex-1 cursor-pointer items-center gap-2 overflow-hidden rounded-md py-2 pl-3 focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
            to={getAgentPath(agent)}
        >
            <Tooltip>
                <TooltipTrigger asChild>
                    <div className="flex min-w-0 flex-col gap-1 text-start">
                        <span className="truncate overflow-hidden text-sm font-medium">{agent.title}</span>

                        <div className="flex gap-1 text-xs text-content-neutral-secondary">
                            <span>Modified</span>

                            <span>{calculateTimeDifference(agent.lastModifiedDate ?? undefined)}</span>
                        </div>
                    </div>
                </TooltipTrigger>

                {agent.title.length > 40 && <TooltipContent className="max-w-96">{agent.title}</TooltipContent>}
            </Tooltip>
        </Link>

        <AgentsLeftSidebarDropdownMenu agent={agent} current={current} />
    </li>
);

const getTime = (date?: string | null) => (date ? new Date(date).getTime() : 0);

const AGENT_SORT_COMPARATORS: Record<string, (a: ProjectAgentsListAgentI, b: ProjectAgentsListAgentI) => number> = {
    alphabetical: (a, b) => a.title.localeCompare(b.title),
    'date-created': (a, b) => getTime(b.createdDate) - getTime(a.createdDate),
    'last-edited': (a, b) => getTime(b.lastModifiedDate) - getTime(a.lastModifiedDate),
    'reverse-alphabetical': (a, b) => b.title.localeCompare(a.title),
};

const ProjectAgentsList = ({
    calculateTimeDifference,
    currentAgentId,
    emptyMessage,
    projectId,
    searchValue = '',
    sortBy,
}: ProjectAgentsListProps) => {
    const {agents} = useAgents();

    const projectAgents = useMemo(
        () => agents.filter((agent) => projectId === 0 || +agent.projectId === projectId),
        [agents, projectId]
    );

    const visibleAgents = useMemo(() => {
        const normalizedSearchValue = searchValue.trim().toLowerCase();

        const matchingAgents = projectAgents.filter((agent) =>
            agent.title.toLowerCase().includes(normalizedSearchValue)
        );

        const comparator = sortBy ? AGENT_SORT_COMPARATORS[sortBy] : undefined;

        return comparator ? [...matchingAgents].sort(comparator) : matchingAgents;
    }, [projectAgents, searchValue, sortBy]);

    if (projectAgents.length === 0) {
        return <span className="w-full py-2 text-sm text-muted-foreground">{emptyMessage}</span>;
    }

    if (visibleAgents.length === 0) {
        return <span className="w-full py-2 text-sm text-muted-foreground">No agents found</span>;
    }

    return (
        <ul className="flex flex-col gap-2">
            {visibleAgents.map((agent) => (
                <ProjectAgentsListItem
                    agent={agent}
                    calculateTimeDifference={calculateTimeDifference}
                    current={agent.id === currentAgentId}
                    key={agent.id}
                />
            ))}
        </ul>
    );
};

export default ProjectAgentsList;
