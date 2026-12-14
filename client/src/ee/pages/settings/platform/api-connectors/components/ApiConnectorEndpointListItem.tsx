import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger} from '@/components/ui/dropdown-menu';
import {ApiConnectorEndpoint} from '@/shared/middleware/graphql';
import {CalendarIcon, EllipsisVerticalIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import useApiConnectorEndpointListItem from '../hooks/useApiConnectorEndpointListItem';
import {getHttpMethodBadgeColor} from '../utils/httpMethod-utils';

interface ApiConnectorEndpointListItemProps {
    apiConnectorEndpoint: ApiConnectorEndpoint;
    apiConnectorId: string;
    apiConnectorName: string;
    specification?: string;
}

const ApiConnectorEndpointListItem = ({
    apiConnectorEndpoint,
    apiConnectorId,
    apiConnectorName,
    specification,
}: ApiConnectorEndpointListItemProps) => {
    const {handleClick, icon, lastExecutionDate, method, setShowEditWorkflowDialog, showEditWorkflowDialog} =
        useApiConnectorEndpointListItem({apiConnectorEndpoint, apiConnectorId, apiConnectorName, specification});

    return (
        <>
            <Button className="flex flex-1 items-center justify-start text-left" onClick={handleClick} variant="ghost">
                <div className="flex flex-1 items-center">
                    {method && (
                        <Badge
                            className={twMerge('mr-4 w-20', getHttpMethodBadgeColor(method))}
                            icon={icon}
                            label={method}
                            styleType="secondary-filled"
                            weight="semibold"
                        />
                    )}

                    <div className="w-2/6 text-sm font-semibold">{apiConnectorEndpoint.name}</div>

                    <div className="text-xs text-content-neutral-secondary">{apiConnectorEndpoint.path}</div>
                </div>
            </Button>

            <div className="flex items-center justify-end gap-x-6 [&>:last-child]:-ml-3">
                {lastExecutionDate ? (
                    <Tooltip>
                        <TooltipTrigger className="flex items-center text-sm text-content-neutral-secondary">
                            <CalendarIcon
                                aria-hidden="true"
                                className="mr-0.5 size-3.5 shrink-0 text-content-neutral-tertiary"
                            />

                            <span className="text-xs">
                                {`Executed at ${lastExecutionDate.toLocaleDateString()} ${lastExecutionDate.toLocaleTimeString()}`}
                            </span>
                        </TooltipTrigger>

                        <TooltipContent side="left">Last Execution Date</TooltipContent>
                    </Tooltip>
                ) : (
                    <span className="text-xs">No executions</span>
                )}

                <DropdownMenu>
                    <DropdownMenuTrigger asChild>
                        <Button
                            icon={<EllipsisVerticalIcon className="size-4 hover:cursor-pointer" />}
                            size="icon"
                            variant="ghost"
                        />
                    </DropdownMenuTrigger>

                    <DropdownMenuContent align="end">
                        <DropdownMenuItem
                            disabled
                            onClick={() => setShowEditWorkflowDialog(true)}
                            title="Edit workflow (coming soon)"
                        >
                            Edit
                        </DropdownMenuItem>
                    </DropdownMenuContent>
                </DropdownMenu>
            </div>

            {showEditWorkflowDialog && (
                // TODO: Implement edit workflow dialog
                // <ProjectDeploymentEditWorkflowDialog
                //     onClose={() => setShowEditWorkflowDialog(false)}
                //     projectDeploymentEnabled={projectDeploymentEnabled}
                //     projectDeploymentWorkflow={projectDeploymentWorkflow}
                //     workflow={workflow}
                // />
                <></>
            )}
        </>
    );
};

export default ApiConnectorEndpointListItem;
