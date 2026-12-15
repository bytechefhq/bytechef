import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import AgentChannelChips from '@/pages/automation/agents/components/AgentChannelChips';
import AgentsLeftSidebarDropdownMenu from '@/pages/automation/agents/components/AgentsLeftSidebarDropdownMenu';
import {describeCadence, fromCadenceParameters} from '@/pages/automation/agents/utils/agentScheduleCron';
import getAgentPath from '@/pages/automation/agents/utils/getAgentPath';
import WorkflowDescriptionTooltip from '@/shared/components/workflow/WorkflowDescriptionTooltip';
import openInPlace from '@/shared/util/openInPlace';
import {CalendarClockIcon} from 'lucide-react';
import {useMemo} from 'react';
import {Link} from 'react-router-dom';

export interface ProjectAgentListItemAgentI {
    channels?: ({channelType?: string | null; parameters?: unknown} | null)[] | null;
    description?: string | null;
    id: string;
    lastModifiedDate?: string | null;
    projectId: string;
    title: string;
}

interface ProjectAgentListItemProps {
    agent: ProjectAgentListItemAgentI;
    onAgentOpen?: (agent: ProjectAgentListItemAgentI) => void;
}

const ProjectAgentListItem = ({agent, onAgentOpen}: ProjectAgentListItemProps) => {
    const scheduleSummary = useMemo(
        () =>
            (agent.channels ?? [])
                .filter((channel) => channel?.channelType === 'schedule')
                .map((channel) => {
                    const parameters = (channel?.parameters ?? {}) as Record<string, unknown>;

                    return describeCadence(fromCadenceParameters(parameters)) || String(parameters.expression ?? '');
                })
                .filter(Boolean)
                .join(', '),
        [agent.channels]
    );

    return (
        <li className="group/row flex items-center justify-between rounded-md py-1 pl-3 hover:bg-surface-neutral-primary-hover">
            <Link
                aria-label={`Link to agent ${agent.title}`}
                className="flex min-w-0 flex-1 items-center gap-2"
                data-testid={`${agent.id}-link`}
                onClick={(event) => openInPlace(event, onAgentOpen && (() => onAgentOpen(agent)))}
                to={getAgentPath(agent)}
            >
                <div className="flex w-80 min-w-0 shrink-0 items-center gap-2 pr-1 text-sm font-semibold">
                    <WorkflowDescriptionTooltip description={agent.description ?? undefined}>
                        <span className="line-clamp-1 min-w-0 truncate text-start underline-offset-4 group-hover/row:text-content-brand-primary group-hover/row:underline">
                            {agent.title}
                        </span>
                    </WorkflowDescriptionTooltip>
                </div>

                <AgentChannelChips channels={agent.channels} className="ml-6 hidden sm:flex" />
            </Link>

            <div className="flex min-h-9 items-center justify-end gap-x-6">
                {scheduleSummary && (
                    <span className="mr-6 hidden min-w-0 items-center gap-1 truncate text-sm font-normal text-content-neutral-secondary sm:flex">
                        <CalendarClockIcon className="size-4 shrink-0" />

                        <span className="truncate">{scheduleSummary}</span>
                    </span>
                )}

                <Tooltip>
                    <TooltipTrigger className="hidden items-center text-sm text-content-neutral-secondary xl:block">
                        <span className="text-xs">
                            {agent.lastModifiedDate &&
                                `Modified at ${new Date(agent.lastModifiedDate).toLocaleDateString()} ${new Date(agent.lastModifiedDate).toLocaleTimeString()}`}
                        </span>
                    </TooltipTrigger>

                    <TooltipContent>Last Modified Date</TooltipContent>
                </Tooltip>

                <AgentsLeftSidebarDropdownMenu agent={agent} alwaysVisibleTrigger current={false} />
            </div>
        </li>
    );
};

export default ProjectAgentListItem;
