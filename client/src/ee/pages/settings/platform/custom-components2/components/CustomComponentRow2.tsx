import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Collapsible, CollapsibleContent} from '@/components/ui/collapsible';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import {
    LIST_ROW_CLASS_NAME,
    LIST_ROW_CONTENT_CLASS_NAME,
    LIST_ROW_HOVER_CLASS_NAME,
    LIST_ROW_NAME_LINK_CLASS_NAME,
    listRowAttributes,
} from '@/shared/components/list2/ListTable';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {
    CustomComponent,
    CustomComponentLanguage,
    CustomComponentStatus,
    useDeleteCustomComponentMutation,
    useEnableCustomComponentMutation,
} from '@/shared/middleware/graphql';
import {CUSTOM_COMPONENTS_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import getCodeWorkflowLanguageLabel from '@/shared/util/codeWorkflowLanguage-utils';
import {useQueryClient} from '@tanstack/react-query';
import {format} from 'date-fns';
import {EllipsisVerticalIcon, Trash2Icon} from 'lucide-react';
import {useState} from 'react';
import {Link, useNavigate} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import CustomComponentDefinitionDetails from './CustomComponentDefinitionDetails';
import {
    CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES,
    CUSTOM_COMPONENT_ROW_GRID_CLASS_NAME,
    getCustomComponentTitle,
} from './customComponentRowGrid';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="dialog"]', '[role="menu"]', '[role="tablist"]'];

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

const CUSTOM_COMPONENTS_QUERY_KEY = ['customComponents'];

interface CustomComponentRow2Props {
    customComponent: CustomComponent;
}

const CustomComponentRow2 = ({customComponent}: CustomComponentRow2Props) => {
    const [expanded, setExpanded] = useState(false);
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);

    const isAdmin = useIsTenantAdmin();
    const navigate = useNavigate();
    const queryClient = useQueryClient();

    const invalidateCustomComponents = () => queryClient.invalidateQueries({queryKey: CUSTOM_COMPONENTS_QUERY_KEY});

    const deleteCustomComponentMutation = useDeleteCustomComponentMutation({onSuccess: invalidateCustomComponents});
    const enableCustomComponentMutation = useEnableCustomComponentMutation({onSuccess: invalidateCustomComponents});

    const opensDetail = customComponent.language !== CustomComponentLanguage.Java;
    const detailPath = `${CUSTOM_COMPONENTS_SETTINGS_PATH}/${customComponent.id}`;
    const title = getCustomComponentTitle(customComponent);
    const lastModifiedDate = customComponent.lastModifiedDate ? new Date(customComponent.lastModifiedDate) : undefined;
    const isDraft = customComponent.status === CustomComponentStatus.Draft;

    const handleDeleteConfirm = () => {
        deleteCustomComponentMutation.mutate({id: customComponent.id});

        setShowDeleteDialog(false);
    };

    const titleElement = opensDetail ? (
        <Link className={LIST_ROW_NAME_LINK_CLASS_NAME} to={detailPath}>
            {title}
        </Link>
    ) : (
        <span className="min-w-0 truncate text-sm font-medium">{title}</span>
    );

    return (
        <li className={LIST_ROW_CLASS_NAME} {...listRowAttributes(`custom-component-${customComponent.id}`)}>
            <Collapsible onOpenChange={setExpanded} open={expanded}>
                <div
                    className={twMerge(
                        CUSTOM_COMPONENT_ROW_GRID_CLASS_NAME,
                        LIST_ROW_CONTENT_CLASS_NAME,
                        LIST_ROW_HOVER_CLASS_NAME,
                        expanded && 'bg-surface-neutral-secondary/20 dark:bg-surface-neutral-secondary/15'
                    )}
                    onClick={(event) => {
                        if (!isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                            return;
                        }

                        if (opensDetail) {
                            void navigate(detailPath);
                        } else if (isAdmin) {
                            setExpanded(!expanded);
                        }
                    }}
                    role="presentation"
                >
                    <div className={CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.expand}>
                        {isAdmin && (
                            <ListItemExpandButton
                                className="mr-0"
                                label={expanded ? 'Hide actions and triggers' : 'Show actions and triggers'}
                            />
                        )}
                    </div>

                    <div className={twMerge(CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.name, 'flex flex-col items-start')}>
                        {customComponent.description ? (
                            <Tooltip>
                                <TooltipTrigger asChild>{titleElement}</TooltipTrigger>

                                <TooltipContent>{customComponent.description}</TooltipContent>
                            </Tooltip>
                        ) : (
                            titleElement
                        )}

                        <span className="max-w-full truncate text-xs text-content-neutral-secondary">
                            {customComponent.name}
                        </span>
                    </div>

                    <div className={CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.language}>
                        {customComponent.language && (
                            <Badge
                                className="uppercase"
                                label={
                                    getCodeWorkflowLanguageLabel(customComponent.language) ?? customComponent.language
                                }
                                styleType="secondary-filled"
                                weight="semibold"
                            />
                        )}
                    </div>

                    <div className={CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.status}>
                        {customComponent.status && (
                            <Badge
                                className={twMerge('flex gap-1', !isDraft && 'border-transparent')}
                                styleType={isDraft ? 'secondary-filled' : 'success-outline'}
                                weight="semibold"
                            >
                                {customComponent.componentVersion && <span>V{customComponent.componentVersion}</span>}

                                <span>{isDraft ? 'DRAFT' : 'PUBLISHED'}</span>
                            </Badge>
                        )}
                    </div>

                    <div className={CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.enabled} data-interactive>
                        <Switch
                            aria-label={`Enable ${title}`}
                            checked={customComponent.enabled ?? false}
                            onCheckedChange={(enable) =>
                                enableCustomComponentMutation.mutate({enable, id: customComponent.id})
                            }
                        />
                    </div>

                    <div className={CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.date}>
                        {lastModifiedDate ? (
                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <span
                                        className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                        data-interactive
                                    >
                                        <span className="sr-only">Modified </span>

                                        {format(lastModifiedDate, DATE_FORMAT)}
                                    </span>
                                </TooltipTrigger>

                                <TooltipContent>{`Modified ${format(lastModifiedDate, DATE_TIME_FORMAT)}`}</TooltipContent>
                            </Tooltip>
                        ) : (
                            <span className="text-sm text-content-neutral-secondary">-</span>
                        )}
                    </div>

                    <div className={CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES.menu} data-interactive>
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
                                    icon={<Trash2Icon />}
                                    label="Delete"
                                    onClick={() => setShowDeleteDialog(true)}
                                    variant="destructive"
                                />
                            </DropdownMenuContent>
                        </DropdownMenu>
                    </div>
                </div>

                <CollapsibleContent className="pr-3 pb-3 pl-12">
                    <CustomComponentDefinitionDetails
                        customComponentId={customComponent.id}
                        opensDetail={opensDetail}
                    />
                </CollapsibleContent>
            </Collapsible>

            {showDeleteDialog && (
                <AlertDialog
                    description="This action cannot be undone. This will permanently delete the custom component."
                    onCancel={() => setShowDeleteDialog(false)}
                    onConfirm={handleDeleteConfirm}
                    open
                />
            )}
        </li>
    );
};

export default CustomComponentRow2;
