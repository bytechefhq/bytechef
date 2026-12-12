import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Link2OffIcon, Loader2Icon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import {type ConnectionWorkflowUsageI, countDistinctWorkflows} from '../utils/connectionWorkflows';

const getParentLabel = (connectionWorkflow: ConnectionWorkflowUsageI, parentLabel: string) =>
    connectionWorkflow.parentConnectedUser ? 'Connected user' : parentLabel;

export const getUsageLabel = (connectionWorkflow: ConnectionWorkflowUsageI) =>
    connectionWorkflow.usage === 'DEPLOYMENT' ? 'Deployed' : 'Test runs only';

const DEPLOYED_DESCRIPTION = 'A deployed version of this workflow runs with this connection.';

const USAGE_SUMMARY_DESCRIPTION =
    'Deployed workflows run for real, from their triggers and schedules. The others use this connection only for test runs in the workflow editor.';

// The card is a container, and each entry lays out by the card's width. Each entry is the workflow name over its
// project. From `@lg` (32rem) the "Deployed" label and Disconnect sit to the right, centred on both lines; the
// Disconnect button is the same width in every entry, so the labels end on one line. From `@xs` (20rem) the label stays
// top right and Disconnect drops under it, next to the project; without a label the name takes the whole first line.
// Narrower, Disconnect gets a line of its own, so the project is not squeezed into a word per line.
const ENTRY_GRID_CLASS_NAME =
    'grid grid-cols-[minmax(0,1fr)_auto] @lg/usage:grid-cols-[minmax(0,1fr)_auto_auto] @lg/usage:[grid-template-areas:"workflow_usage_action"_"project_usage_action"]';

const DEPLOYED_ENTRY_AREAS_CLASS_NAME =
    '[grid-template-areas:"workflow_usage"_"project_project"_"action_action"] @xs/usage:[grid-template-areas:"workflow_usage"_"project_action"]';

const ENTRY_AREAS_CLASS_NAME =
    '[grid-template-areas:"workflow_workflow"_"project_project"_"action_action"] @xs/usage:[grid-template-areas:"workflow_workflow"_"project_action"]';

/** How many of the workflows run for real; the rest only use the connection for test runs in the editor. */
const getUsageSummary = (connectionWorkflows: ConnectionWorkflowUsageI[]) => {
    const deployedCount = countDistinctWorkflows(
        connectionWorkflows.filter((connectionWorkflow) => connectionWorkflow.usage === 'DEPLOYMENT')
    );

    return deployedCount > 0 ? `${deployedCount} deployed` : 'none deployed';
};

interface ConnectionUsageListProps {
    connectionName: string;
    connectionWorkflows?: ConnectionWorkflowUsageI[];
    credentialsInvalid: boolean;
    isLoading: boolean;
    onDisconnectClick?: (connectionWorkflow: ConnectionWorkflowUsageI) => void;
    parentLabel?: string;
}

/**
 * The workflows that use a connection, as a small card inside the opened row: a heading, then one entry per workflow
 * with its name over its project. It is a list, not a table, so it never competes with the table's columns above
 * it. The workflow name opens the workflow. Only deployed workflows carry a label: they are the ones whose real runs
 * depend on the connection, and the heading says how many there are.
 */
const ConnectionUsageList = ({
    connectionName,
    connectionWorkflows,
    credentialsInvalid,
    isLoading,
    onDisconnectClick,
    parentLabel = 'Project',
}: ConnectionUsageListProps) => {
    if (isLoading) {
        return (
            <div className="rounded-md border border-stroke-neutral-secondary bg-surface-neutral-primary px-3 py-2.5">
                <output className="flex items-center gap-2 text-sm text-content-neutral-secondary">
                    <Loader2Icon aria-hidden="true" className="size-4 motion-safe:animate-spin" />

                    <span>Loading the workflows that use {connectionName}…</span>
                </output>
            </div>
        );
    }

    const workflows = connectionWorkflows ?? [];

    if (workflows.length === 0) {
        return (
            <div className="rounded-md border border-stroke-neutral-secondary bg-surface-neutral-primary px-3 py-2.5">
                <p className="text-sm text-content-neutral-secondary">No workflow uses this connection right now.</p>
            </div>
        );
    }

    // A workflow that is both deployed and used for test runs has an entry for each, but is one workflow.
    const workflowCount = countDistinctWorkflows(workflows);

    const headingCount = `${workflowCount} ${workflowCount === 1 ? 'workflow' : 'workflows'}`;

    return (
        <section
            aria-label={`Workflows that use ${connectionName}`}
            className="@container/usage overflow-hidden rounded-md border border-stroke-neutral-secondary bg-surface-neutral-primary"
        >
            <header className="flex flex-wrap items-baseline gap-x-2 gap-y-0.5 px-3 pt-2.5 pb-1">
                <h3 className="text-sm font-semibold text-content-neutral-primary">
                    {credentialsInvalid ? `Failing in ${headingCount}` : `Used by ${headingCount}`}
                </h3>

                <Tooltip>
                    <TooltipTrigger asChild>
                        <button
                            className="cursor-help rounded text-xs text-content-neutral-secondary tabular-nums underline decoration-stroke-neutral-secondary decoration-dotted underline-offset-4 focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none"
                            type="button"
                        >
                            {getUsageSummary(workflows)}
                        </button>
                    </TooltipTrigger>

                    <TooltipContent className="max-w-72">{USAGE_SUMMARY_DESCRIPTION}</TooltipContent>
                </Tooltip>
            </header>

            <ul role="list">
                {workflows.map((connectionWorkflow) => (
                    <li
                        className={twMerge(
                            ENTRY_GRID_CLASS_NAME,
                            connectionWorkflow.usage === 'DEPLOYMENT'
                                ? DEPLOYED_ENTRY_AREAS_CLASS_NAME
                                : ENTRY_AREAS_CLASS_NAME,
                            'items-center gap-x-4 border-t border-stroke-neutral-secondary px-3 py-2 first:border-t-0'
                        )}
                        key={`${connectionWorkflow.usage}-${connectionWorkflow.id}`}
                    >
                        <span className="min-w-0 text-sm [grid-area:workflow]">
                            {connectionWorkflow.onOpenClick ? (
                                <button
                                    className="max-w-full rounded text-left font-medium wrap-break-word text-content-neutral-primary underline decoration-stroke-neutral-secondary underline-offset-4 hover:text-content-brand-primary hover:decoration-current focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none"
                                    onClick={connectionWorkflow.onOpenClick}
                                    title={`Open ${connectionWorkflow.workflowName} in its ${getParentLabel(connectionWorkflow, parentLabel).toLowerCase()}`}
                                    type="button"
                                >
                                    {connectionWorkflow.workflowName}
                                </button>
                            ) : (
                                <span className="block font-medium wrap-break-word">
                                    {connectionWorkflow.workflowName}
                                </span>
                            )}
                        </span>

                        <span
                            className="min-w-0 text-xs wrap-break-word text-content-neutral-secondary [grid-area:project] @lg/usage:truncate"
                            title={connectionWorkflow.parentName}
                        >
                            <span className="sr-only">{`${getParentLabel(connectionWorkflow, parentLabel)}: `}</span>

                            {connectionWorkflow.parentName}

                            {connectionWorkflow.version !== undefined && (
                                <span className="tabular-nums">{` (v${connectionWorkflow.version})`}</span>
                            )}
                        </span>

                        {connectionWorkflow.usage === 'DEPLOYMENT' && (
                            <span
                                className="justify-self-end text-xs font-medium whitespace-nowrap text-content-brand-primary [grid-area:usage]"
                                title={DEPLOYED_DESCRIPTION}
                            >
                                {getUsageLabel(connectionWorkflow)}
                            </span>
                        )}

                        {onDisconnectClick && (
                            <span className="flex justify-self-start [grid-area:action] @xs/usage:justify-self-end">
                                <Button
                                    aria-label={`Disconnect ${connectionName} from ${connectionWorkflow.workflowName}`}
                                    icon={<Link2OffIcon />}
                                    label="Disconnect"
                                    onClick={() => onDisconnectClick(connectionWorkflow)}
                                    size="xs"
                                    variant="ghost"
                                />
                            </span>
                        )}
                    </li>
                ))}
            </ul>
        </section>
    );
};

export default ConnectionUsageList;
