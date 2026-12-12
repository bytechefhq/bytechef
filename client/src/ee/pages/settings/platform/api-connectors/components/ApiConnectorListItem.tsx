import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Collapsible, CollapsibleContent, CollapsibleTrigger} from '@/components/ui/collapsible';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import ApiConnectorEditDialog from '@/ee/pages/settings/platform/api-connectors/components/ApiConnectorEditDialog';
import ApiConnectorEndpointListItem from '@/ee/pages/settings/platform/api-connectors/components/ApiConnectorEndpointListItem';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import useOpenCopilot from '@/shared/components/copilot/hooks/useOpenCopilot';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {ApiConnector} from '@/shared/middleware/graphql';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {EllipsisVerticalIcon} from 'lucide-react';

import useApiConnectorListItem from './hooks/useApiConnectorListItem';

interface ApiConnectorItemProps {
    apiConnector: ApiConnector;
}

const ApiConnectorListItem = ({apiConnector}: ApiConnectorItemProps) => {
    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled);

    const openCopilot = useOpenCopilot();

    const {
        handleAlertDeleteDialogClick,
        handleOnCheckedChange,
        lastModifiedDate,
        setShowDeleteDialog,
        setShowEditDialog,
        showDeleteDialog,
        showEditDialog,
    } = useApiConnectorListItem({apiConnector});

    return (
        <Collapsible className="w-full rounded-md px-2 py-1 hover:bg-surface-neutral-primary-hover">
            <div className="flex items-center justify-between">
                <ListItemExpandButton hidden={!apiConnector.endpoints?.length} label="Toggle API connector" />

                <div className="flex-1">
                    <div className="flex items-center justify-between">
                        <div className="flex w-full items-center justify-between">
                            {apiConnector.description ? (
                                <Tooltip>
                                    <TooltipTrigger>
                                        <div className="space-x-1">
                                            <span className="font-semibold">{apiConnector.title}</span>

                                            <span>-</span>

                                            <span className="text-sm">{apiConnector.name} </span>
                                        </div>
                                    </TooltipTrigger>

                                    <TooltipContent>{apiConnector.description}</TooltipContent>
                                </Tooltip>
                            ) : (
                                <div className="space-x-1">
                                    <span className="font-semibold">{apiConnector.title}</span>

                                    <span>-</span>

                                    <span className="text-sm">{apiConnector.name}</span>
                                </div>
                            )}
                        </div>
                    </div>

                    <div className="mt-1 min-h-6 sm:flex sm:items-center sm:justify-between">
                        <div className="flex items-center">
                            <CollapsibleTrigger
                                className="group mr-4 flex text-xs font-semibold text-content-neutral-primary"
                                disabled={!apiConnector.endpoints?.length}
                            >
                                <span className="mr-1">
                                    {apiConnector.endpoints?.length === 1
                                        ? `1 endpoint`
                                        : `${apiConnector.endpoints?.length ?? 0} endpoints`}
                                </span>
                            </CollapsibleTrigger>
                        </div>
                    </div>
                </div>

                <div className="flex items-center justify-end gap-x-6 [&>:last-child]:-ml-3">
                    <div className="flex flex-col items-end gap-y-1 *:flex *:min-h-6 *:items-center">
                        <div>
                            <Switch checked={apiConnector.enabled ?? false} onCheckedChange={handleOnCheckedChange} />
                        </div>

                        <Tooltip>
                            <TooltipTrigger className="flex items-center text-sm text-content-neutral-secondary">
                                {lastModifiedDate ? (
                                    <span className="text-xs">
                                        {`Modified at ${lastModifiedDate.toLocaleDateString()} ${lastModifiedDate.toLocaleTimeString()}`}
                                    </span>
                                ) : (
                                    '-'
                                )}
                            </TooltipTrigger>

                            <TooltipContent>Modified Date</TooltipContent>
                        </Tooltip>
                    </div>

                    <DropdownMenu>
                        <DropdownMenuTrigger asChild>
                            <Button
                                icon={<EllipsisVerticalIcon className="size-4 hover:cursor-pointer" />}
                                size="icon"
                                variant="ghost"
                            />
                        </DropdownMenuTrigger>

                        <DropdownMenuContent align="end">
                            <DropdownMenuItem onClick={() => setShowEditDialog(true)}>Edit</DropdownMenuItem>

                            {copilotEnabled && (
                                <DropdownMenuItem
                                    onClick={() =>
                                        openCopilot({
                                            parameters: {apiConnectorId: apiConnector.id},
                                            source: Source.API_CONNECTOR,
                                        })
                                    }
                                >
                                    Ask Copilot
                                </DropdownMenuItem>
                            )}

                            <DropdownMenuSeparator />

                            <DropdownMenuItem
                                className="text-content-destructive"
                                onClick={() => setShowDeleteDialog(true)}
                            >
                                Delete
                            </DropdownMenuItem>
                        </DropdownMenuContent>
                    </DropdownMenu>
                </div>
            </div>

            <CollapsibleContent className="mt-4">
                {apiConnector.endpoints && apiConnector.endpoints.length > 0 ? (
                    <ul className="divide-y divide-stroke-neutral-primary">
                        {apiConnector.endpoints.map((endpoint) => (
                            <li
                                className="flex items-center justify-between rounded-md p-2 hover:bg-surface-neutral-primary-hover"
                                key={endpoint.id}
                            >
                                <ApiConnectorEndpointListItem
                                    apiConnectorEndpoint={endpoint}
                                    apiConnectorName={apiConnector.name}
                                    specification={apiConnector.specification ?? undefined}
                                />
                            </li>
                        ))}
                    </ul>
                ) : (
                    <div className="border-t pt-4 text-center text-sm text-content-neutral-secondary">
                        No endpoints configured
                    </div>
                )}
            </CollapsibleContent>

            {showDeleteDialog && (
                <AlertDialog
                    description="This action cannot be undone. This will permanently delete the API connector."
                    onCancel={() => setShowDeleteDialog(false)}
                    onConfirm={handleAlertDeleteDialogClick}
                    open
                />
            )}

            {showEditDialog && (
                <ApiConnectorEditDialog apiConnector={apiConnector} onClose={() => setShowEditDialog(false)} />
            )}
        </Collapsible>
    );
};

export default ApiConnectorListItem;
