import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {CircleCheckIcon, KeyRoundIcon, Trash2Icon, TriangleAlertIcon} from 'lucide-react';
import {useState} from 'react';
import {twMerge} from 'tailwind-merge';

import {type ConnectionHealthI} from '../utils/connectionStatus';
import {type ConnectionWorkflowUsageI, countDistinctWorkflows} from '../utils/connectionWorkflows';
import {preloadConnectionDialog} from './LazyConnectionDialog';

export const ConnectionStatusLabel = ({health}: {health: ConnectionHealthI}) => {
    if (health.credentialsInvalid) {
        return (
            <span className="inline-flex items-center gap-1.5 text-sm font-medium whitespace-nowrap text-content-destructive-primary">
                <span className="sr-only">Status: </span>

                <TriangleAlertIcon aria-hidden="true" className="size-4" />

                <span>Credentials invalid</span>
            </span>
        );
    }

    return (
        <Tooltip>
            <TooltipTrigger asChild>
                <span
                    className={twMerge(
                        'inline-flex cursor-default items-center gap-2 text-sm whitespace-nowrap',
                        health.inUse ? 'text-content-neutral-primary' : 'text-content-neutral-secondary'
                    )}
                >
                    <span className="sr-only">Status: </span>

                    <span
                        aria-hidden="true"
                        className={twMerge(
                            'size-2 rounded-full',
                            health.inUse
                                ? 'bg-content-success-primary'
                                : 'border-[1.5px] border-content-neutral-secondary'
                        )}
                    />

                    {health.inUse ? 'In use' : 'Unused'}
                </span>
            </TooltipTrigger>

            <TooltipContent className="max-w-64">
                {health.inUse
                    ? 'A deployed or tested workflow uses this connection.'
                    : 'No workflow uses this connection. You can delete it.'}
            </TooltipContent>
        </Tooltip>
    );
};

interface ConnectionFixLineProps {
    canReconnect: boolean;
    failingWorkflows?: ConnectionWorkflowUsageI[];
    inUse: boolean;
    listShown: boolean;
    onDeleteClick?: () => void;
    onReconnectClick: () => void;
}

/** What a broken connection breaks, and the way out, right under the row instead of behind a click. */
const getFixMessage = (inUse: boolean, listShown: boolean, failingWorkflows?: ConnectionWorkflowUsageI[]) => {
    if (!inUse) {
        return 'The saved credentials were rejected, and no workflow uses this connection. Reconnect it, or delete it.';
    }

    const failingWorkflowCount = countDistinctWorkflows(failingWorkflows ?? []);

    if (failingWorkflowCount) {
        const workflows = failingWorkflowCount === 1 ? 'The workflow' : `The ${failingWorkflowCount} workflows`;

        return `The saved credentials were rejected. ${workflows} ${listShown ? 'below ' : ''}fail until it is reconnected.`;
    }

    return 'The saved credentials were rejected. Workflows that use this connection fail until it is reconnected.';
};

export const ConnectionFixLine = ({
    canReconnect,
    failingWorkflows,
    inUse,
    listShown,
    onDeleteClick,
    onReconnectClick,
}: ConnectionFixLineProps) => (
    <div className="flex flex-wrap items-center gap-x-3 gap-y-2 pr-3 pb-3 pl-12" data-interactive>
        <p className="min-w-0 flex-1 basis-64 text-sm text-content-neutral-secondary">
            {getFixMessage(inUse, listShown, failingWorkflows)}

            {!canReconnect && ' Only the person who created it, or an admin, can reconnect it.'}
        </p>

        <div className="flex items-center gap-2">
            {!inUse && onDeleteClick && (
                <Button icon={<Trash2Icon />} label="Delete" onClick={onDeleteClick} size="sm" variant="ghost" />
            )}

            {canReconnect && (
                <Button
                    icon={<KeyRoundIcon />}
                    label="Reconnect"
                    onClick={onReconnectClick}
                    onFocus={preloadConnectionDialog}
                    onPointerEnter={preloadConnectionDialog}
                    size="sm"
                />
            )}
        </div>
    </div>
);

interface ConnectionReconnectedLineProps {
    connectionWorkflows?: ConnectionWorkflowUsageI[];
    inUse: boolean;
}

const getReconnectedMessage = (inUse: boolean, connectionWorkflows?: ConnectionWorkflowUsageI[]) => {
    if (!inUse) {
        return 'Reconnected. No workflow uses it yet.';
    }

    if (!connectionWorkflows?.length) {
        return 'Reconnected. Workflows that use it can run again.';
    }

    const [firstWorkflow] = connectionWorkflows;
    const otherWorkflowCount = countDistinctWorkflows(connectionWorkflows) - 1;

    if (otherWorkflowCount === 0) {
        return `Reconnected. “${firstWorkflow.workflowName}” can run again.`;
    }

    return `Reconnected. “${firstWorkflow.workflowName}” and ${otherWorkflowCount} more ${otherWorkflowCount === 1 ? 'workflow' : 'workflows'} can run again.`;
};

/**
 * Takes the fix line's place once a broken connection is valid again, so the problem visibly resolves where the user
 * was looking, and names what runs again. It is a status message, so a screen reader hears the fix as well.
 */
export const ConnectionReconnectedLine = ({connectionWorkflows, inUse}: ConnectionReconnectedLineProps) => (
    <output className="flex items-center gap-2 pr-3 pb-3 pl-12 text-sm text-content-success-primary motion-safe:animate-in motion-safe:duration-500 motion-safe:fade-in motion-safe:slide-in-from-top-1">
        <CircleCheckIcon aria-hidden="true" className="size-4 flex-none" />

        <span className="min-w-0">{getReconnectedMessage(inUse, connectionWorkflows)}</span>
    </output>
);

/**
 * Whether a dialog has ever been open. A row renders its dialogs only from then on, so a list of closed rows does not
 * build three dialogs per row, and a dialog that has been shown stays mounted so it can animate closed.
 */
export const useHasBeenOpen = (open: boolean) => {
    const [hasBeenOpen, setHasBeenOpen] = useState(open);

    if (open && !hasBeenOpen) {
        setHasBeenOpen(true);
    }

    return hasBeenOpen;
};
