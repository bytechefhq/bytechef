import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Collapsible, CollapsibleContent} from '@/components/ui/collapsible';
import ApiConnectorEditDialog from '@/ee/pages/settings/platform/api-connectors/components/ApiConnectorEditDialog';
import ApiConnectorEndpointListItem from '@/ee/pages/settings/platform/api-connectors/components/ApiConnectorEndpointListItem';
import useApiConnectorListItem from '@/ee/pages/settings/platform/api-connectors/components/hooks/useApiConnectorListItem';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import ListDateCell from '@/shared/components/api-keys2/components/ListDateCell';
import {
    LIST_ROW_CLASS_NAME,
    LIST_ROW_CONTENT_CLASS_NAME,
    LIST_ROW_HOVER_CLASS_NAME,
    listRowAttributes,
} from '@/shared/components/list2/ListTable';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {ApiConnector} from '@/shared/middleware/graphql';
import {EllipsisVerticalIcon, PencilIcon, Trash2Icon} from 'lucide-react';
import {useState} from 'react';
import {twMerge} from 'tailwind-merge';

import {
    API_CONNECTOR_ROW_AREA_CLASS_NAMES,
    API_CONNECTOR_ROW_GRID_CLASS_NAME,
    formatEndpointCount,
    getApiConnectorEndpointCount,
    getApiConnectorTitle,
} from '../utils/apiConnectorList';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="dialog"]', '[role="menu"]'];

interface ApiConnectorRow2Props {
    apiConnector: ApiConnector;
    defaultExpanded?: boolean;
}

const ApiConnectorRow2 = ({apiConnector, defaultExpanded = false}: ApiConnectorRow2Props) => {
    const [expanded, setExpanded] = useState(defaultExpanded);

    const {
        handleAlertDeleteDialogClick,
        handleOnCheckedChange,
        lastModifiedDate,
        setShowDeleteDialog,
        setShowEditDialog,
        showDeleteDialog,
        showEditDialog,
    } = useApiConnectorListItem({apiConnector});

    const title = getApiConnectorTitle(apiConnector);
    const endpointCount = getApiConnectorEndpointCount(apiConnector);
    const hasEndpoints = endpointCount > 0;

    const titleElement = <span className="max-w-full truncate text-sm font-medium">{title}</span>;

    return (
        <li className={LIST_ROW_CLASS_NAME} {...listRowAttributes(`api-connector-${apiConnector.id}`)}>
            <Collapsible onOpenChange={setExpanded} open={expanded}>
                <div
                    className={twMerge(
                        API_CONNECTOR_ROW_GRID_CLASS_NAME,
                        LIST_ROW_CONTENT_CLASS_NAME,
                        hasEndpoints && LIST_ROW_HOVER_CLASS_NAME,
                        expanded && 'bg-surface-neutral-secondary/20 dark:bg-surface-neutral-secondary/15'
                    )}
                    onClick={(event) => {
                        if (hasEndpoints && isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                            setExpanded(!expanded);
                        }
                    }}
                    role="presentation"
                >
                    <div className={API_CONNECTOR_ROW_AREA_CLASS_NAMES.expand}>
                        <ListItemExpandButton
                            className="mr-0"
                            hidden={!hasEndpoints}
                            label={expanded ? `Hide endpoints of ${title}` : `Show endpoints of ${title}`}
                        />
                    </div>

                    <div className={API_CONNECTOR_ROW_AREA_CLASS_NAMES.name}>
                        {apiConnector.description ? (
                            <Tooltip>
                                <TooltipTrigger asChild>{titleElement}</TooltipTrigger>

                                <TooltipContent>{apiConnector.description}</TooltipContent>
                            </Tooltip>
                        ) : (
                            titleElement
                        )}

                        <span className="max-w-full truncate text-xs text-content-neutral-secondary">
                            {apiConnector.name}
                        </span>
                    </div>

                    <div
                        className={twMerge(
                            API_CONNECTOR_ROW_AREA_CLASS_NAMES.endpoints,
                            'text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums'
                        )}
                    >
                        {formatEndpointCount(endpointCount)}
                    </div>

                    <div className={API_CONNECTOR_ROW_AREA_CLASS_NAMES.enabled} data-interactive>
                        <Switch
                            aria-label={`Enable ${title}`}
                            checked={apiConnector.enabled ?? false}
                            onCheckedChange={handleOnCheckedChange}
                        />
                    </div>

                    <ListDateCell
                        className={API_CONNECTOR_ROW_AREA_CLASS_NAMES.modified}
                        date={lastModifiedDate}
                        label="Modified"
                    />

                    <div className={API_CONNECTOR_ROW_AREA_CLASS_NAMES.menu} data-interactive>
                        <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                                <Button
                                    aria-label={`More actions for ${title}`}
                                    icon={<EllipsisVerticalIcon />}
                                    size="icon"
                                    variant="ghost"
                                />
                            </DropdownMenuTrigger>

                            <DropdownMenuContent align="end">
                                <DropdownMenuItem
                                    icon={<PencilIcon />}
                                    label="Edit"
                                    onClick={() => setShowEditDialog(true)}
                                />

                                <DropdownMenuSeparator />

                                <DropdownMenuItem
                                    icon={<Trash2Icon />}
                                    label="Delete"
                                    onClick={() => setShowDeleteDialog(true)}
                                    variant="destructive"
                                />
                            </DropdownMenuContent>
                        </DropdownMenu>
                    </div>
                </div>

                <CollapsibleContent className="pr-1.5 pb-1.5 pl-12">
                    <ul
                        aria-label={`Endpoints of ${title}`}
                        className="divide-y divide-stroke-neutral-secondary overflow-hidden rounded-md border border-stroke-neutral-secondary bg-background"
                    >
                        {apiConnector.endpoints?.map((endpoint) => (
                            <li
                                className="flex items-center justify-between py-1 pr-[0.3125rem] pl-2"
                                key={endpoint.id}
                            >
                                <ApiConnectorEndpointListItem
                                    apiConnectorEndpoint={endpoint}
                                    apiConnectorId={apiConnector.id}
                                    apiConnectorName={apiConnector.name}
                                    specification={apiConnector.specification ?? undefined}
                                />
                            </li>
                        ))}
                    </ul>
                </CollapsibleContent>
            </Collapsible>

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
        </li>
    );
};

export default ApiConnectorRow2;
