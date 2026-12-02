import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuGroup,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {ButtonGroup} from '@/components/ui/button-group';
import {CollapsibleContent, CollapsibleTrigger} from '@/components/ui/collapsible';
import IntegrationInstanceConfigurationDialog from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-dialog/IntegrationInstanceConfigurationDialog';
import IntegrationDialog from '@/ee/pages/embedded/integrations/components/IntegrationDialog';
import IntegrationPublishDialog from '@/ee/pages/embedded/integrations/components/IntegrationPublishDialog';
import IntegrationComponentElementList from '@/ee/pages/embedded/integrations/components/integration-list/IntegrationComponentElementList';
import IntegrationListItemPublishMenuItem from '@/ee/pages/embedded/integrations/components/integration-list/IntegrationListItemPublishMenuItem';
import IntegrationListItemTabs, {
    IntegrationListItemTabType,
} from '@/ee/pages/embedded/integrations/components/integration-list/IntegrationListItemTabs';
import useIntegrationComponentElements from '@/ee/pages/embedded/integrations/components/integration-list/useIntegrationComponentElements';
import {
    canPublishIntegration,
    isIntegrationConfigurable,
    isIntegrationConnectionOnly,
} from '@/ee/pages/embedded/shared/integrationPublication';
import {Integration, IntegrationInstanceConfiguration, Tag} from '@/ee/shared/middleware/embedded/configuration';
import {
    useDeleteIntegrationMutation,
    useUpdateIntegrationTagsMutation,
} from '@/ee/shared/mutations/embedded/integrations.mutations';
import {useCreateIntegrationWorkflowMutation} from '@/ee/shared/mutations/embedded/workflows.mutations';
import {IntegrationCategoryKeys} from '@/ee/shared/queries/embedded/integrationCategories.queries';
import {IntegrationTagKeys} from '@/ee/shared/queries/embedded/integrationTags.quries';
import {IntegrationKeys} from '@/ee/shared/queries/embedded/integrations.queries';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import TagList from '@/shared/components/TagList';
import WorkflowDialog from '@/shared/components/workflow/WorkflowDialog';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import {UNION_ENVIRONMENT_ID, useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {useGetWorkflowQuery} from '@/shared/queries/automation/workflows.queries';
import getCodeWorkflowLanguageLabel, {isJavaCodeWorkflow} from '@/shared/util/codeWorkflowLanguage-utils';
import {useQueryClient} from '@tanstack/react-query';
import {
    ChevronDownIcon,
    ComponentIcon,
    EditIcon,
    EllipsisVerticalIcon,
    PlusIcon,
    Settings2Icon,
    Trash2Icon,
    UploadIcon,
    WorkflowIcon,
    WrenchIcon,
    ZapIcon,
} from 'lucide-react';
import {ChangeEvent, ReactNode, useCallback, useRef, useState} from 'react';
import InlineSVG from 'react-inlinesvg';
import {Link, useNavigate, useSearchParams} from 'react-router-dom';
import {toast} from 'sonner';
import {twMerge} from 'tailwind-merge';

interface IntegrationItemProps {
    activeTab?: IntegrationListItemTabType;
    componentVersion?: number;
    configurationsContent: ReactNode;
    integration: Integration;
    onTabChange: (tab?: IntegrationListItemTabType) => void;
    remainingTags?: Tag[];
    workflowsContent: ReactNode;
}

const IntegrationListItem = ({
    activeTab,
    componentVersion,
    configurationsContent,
    integration,
    onTabChange,
    remainingTags,
    workflowsContent,
}: IntegrationItemProps) => {
    const javaCodeWorkflow = isJavaCodeWorkflow(integration.codeWorkflow, integration.codeWorkflowLanguage);

    const [showEditDialog, setShowEditDialog] = useState(false);
    const [showIntegrationInstanceConfigurationDialog, setShowIntegrationInstanceConfigurationDialog] = useState(false);
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showPublishIntegrationDialog, setShowPublishIntegrationDialog] = useState(false);
    const [showWorkflowDialog, setShowWorkflowDialog] = useState(false);

    const hiddenFileInputRef = useRef<HTMLInputElement>(null);

    const {captureIntegrationWorkflowCreated, captureIntegrationWorkflowImported} = useAnalytics();

    const canCreateConfiguration = useHasEmbeddedScope(
        'INTEGRATION_INSTANCE_CONFIGURATION_CREATE',
        DEVELOPMENT_ENVIRONMENT
    );
    const canCreateWorkflow = useHasEmbeddedScope('WORKFLOW_CREATE', DEVELOPMENT_ENVIRONMENT);
    const canDeleteIntegration = useHasEmbeddedScope('INTEGRATION_DELETE', UNION_ENVIRONMENT_ID);
    const canEditIntegration = useHasEmbeddedScope('WORKFLOW_EDIT', UNION_ENVIRONMENT_ID);
    const canPublishIntegrationScope = useHasEmbeddedScope('INTEGRATION_PUBLISH', UNION_ENVIRONMENT_ID);

    const hasPublishIntegrationAccess = canEditIntegration && canPublishIntegrationScope;

    const {
        actions: componentActions,
        isError: isComponentElementsError,
        isLoading: isComponentElementsLoading,
        refetch: refetchComponentElements,
        tools: componentTools,
    } = useIntegrationComponentElements(integration.componentName, componentVersion, !!activeTab);

    const navigate = useNavigate();

    const [searchParams] = useSearchParams();

    const queryClient = useQueryClient();

    const configurationCount = integration.developmentConfigurationCount;
    const workflowCount = integration.integrationWorkflowIds?.length ?? 0;
    const hasWorkflows = workflowCount > 0;
    const isConfigurable = isIntegrationConfigurable(integration);
    const connectionOnly = isIntegrationConnectionOnly(integration);
    const defaultTab: IntegrationListItemTabType = connectionOnly ? 'actions' : 'workflows';
    const expandable = connectionOnly || hasWorkflows || configurationCount !== 0;

    const createIntegrationWorkflowMutation = useCreateIntegrationWorkflowMutation({
        onSuccess: (integrationWorkflowId) => {
            captureIntegrationWorkflowCreated();

            void navigate(
                `/embedded/integrations/${integration.id}/integration-workflows/${integrationWorkflowId}?${searchParams}`
            );

            setShowWorkflowDialog(false);
        },
    });

    const deleteIntegrationMutation = useDeleteIntegrationMutation({
        onSuccess: () => {
            queryClient.removeQueries({
                queryKey: IntegrationKeys.integration(integration.id!),
            });

            void queryClient.invalidateQueries({
                queryKey: IntegrationKeys.integrations,
            });
            void queryClient.invalidateQueries({
                queryKey: IntegrationCategoryKeys.integrationCategories,
            });
            void queryClient.invalidateQueries({
                queryKey: IntegrationTagKeys.integrationTags,
            });

            setShowDeleteDialog(false);
        },
    });

    const importIntegrationWorkflowMutation = useCreateIntegrationWorkflowMutation({
        onSuccess: () => {
            captureIntegrationWorkflowImported();

            void queryClient.invalidateQueries({
                queryKey: IntegrationKeys.integrations,
            });

            if (hiddenFileInputRef.current) {
                hiddenFileInputRef.current.value = '';
            }

            toast('Workflow is imported.');

            if (!activeTab) {
                onTabChange('workflows');
            }
        },
    });

    const updateIntegrationTagsMutation = useUpdateIntegrationTagsMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({
                queryKey: IntegrationKeys.integrations,
            });
            void queryClient.invalidateQueries({
                queryKey: IntegrationTagKeys.integrationTags,
            });
        },
    });

    const handleFileChange = async (e: ChangeEvent<HTMLInputElement>) => {
        if (e.target.files) {
            importIntegrationWorkflowMutation.mutate({
                id: integration.id!,
                workflow: {
                    definition: await e.target.files[0].text(),
                },
            });
        }
    };

    const integrationUrl = `/embedded/integrations/${integration.id}/integration-workflows/${integration.integrationWorkflowIds?.[0]}?${searchParams}`;

    const handleIntegrationListItemClick = useCallback(
        (event: React.MouseEvent) => {
            const target = event.target as HTMLElement;

            const interactiveSelectors = [
                '[data-interactive]',
                '[role="menuitem"]',
                '[role="menu"]',
                '[data-radix-dropdown-menu-trigger]',
                '[data-radix-collapsible-trigger]',
                'button',
                'input',
                'svg',
            ].join(', ');

            if (!expandable || target.closest(interactiveSelectors)) {
                return;
            }

            onTabChange(activeTab ? undefined : defaultTab);
        },
        [activeTab, defaultTab, expandable, onTabChange]
    );

    return (
        <>
            <div
                className={twMerge(
                    'flex w-full items-center justify-between rounded-md px-3 hover:bg-surface-neutral-primary-hover',
                    expandable && 'cursor-pointer'
                )}
                onClick={(event) => handleIntegrationListItemClick(event)}
                role="presentation"
            >
                <ListItemExpandButton hidden={!expandable} label="Toggle integration" />

                <div className="flex min-w-0 flex-1 flex-col items-stretch gap-y-2 py-1 group-data-[state='open']/integration:border-none sm:flex-row sm:items-center sm:gap-y-0">
                    <div className="min-w-0 flex-1">
                        <div className="flex items-center justify-between">
                            <div className="relative flex items-center gap-2">
                                {hasWorkflows && !javaCodeWorkflow ? (
                                    <Link
                                        aria-label="Integration title link"
                                        className="group/title flex items-center gap-2"
                                        onClick={(event) => event.stopPropagation()}
                                        to={integrationUrl}
                                    >
                                        {integration?.icon ? (
                                            <InlineSVG
                                                aria-hidden="true"
                                                className="size-6 shrink-0"
                                                src={integration.icon}
                                            />
                                        ) : (
                                            <ComponentIcon
                                                aria-hidden="true"
                                                className="size-6 shrink-0 text-content-neutral-secondary"
                                            />
                                        )}

                                        <span className="text-base font-semibold text-content-neutral-primary underline-offset-4 group-hover/title:text-content-brand-primary group-hover/title:underline">
                                            {integration?.name}
                                        </span>
                                    </Link>
                                ) : (
                                    <div className="flex items-center gap-2">
                                        {integration?.icon ? (
                                            <InlineSVG
                                                aria-hidden="true"
                                                className="size-6 shrink-0"
                                                src={integration.icon}
                                            />
                                        ) : (
                                            <ComponentIcon
                                                aria-hidden="true"
                                                className="size-6 shrink-0 text-content-neutral-secondary"
                                            />
                                        )}

                                        <span className="text-base font-semibold text-content-neutral-primary">
                                            {integration?.name}
                                        </span>
                                    </div>
                                )}
                            </div>
                        </div>

                        <div className="relative mt-1 min-h-6 sm:flex sm:items-center sm:justify-between">
                            <div className="flex items-center gap-2">
                                <CollapsibleTrigger
                                    className="group mr-2 flex items-center text-xs font-semibold text-muted-foreground"
                                    disabled={!expandable}
                                >
                                    <span className="mr-1">
                                        {workflowCount === 1 ? '1 workflow' : `${workflowCount} workflows`}
                                    </span>

                                    <span className="mx-1">-</span>

                                    <span className="mr-1">
                                        {configurationCount === undefined
                                            ? 'configurations'
                                            : configurationCount === 1
                                              ? '1 configuration'
                                              : `${configurationCount} configurations`}
                                    </span>
                                </CollapsibleTrigger>

                                <div onClick={(event) => event.preventDefault()} role="presentation">
                                    {integration.tags && (
                                        <TagList
                                            getRequest={(id, tags) => ({
                                                id: id!,
                                                updateTagsRequest: {
                                                    tags: tags || [],
                                                },
                                            })}
                                            id={integration.id!}
                                            readOnly={!canEditIntegration}
                                            remainingTags={remainingTags}
                                            tags={integration.tags}
                                            updateTagsMutation={updateIntegrationTagsMutation}
                                        />
                                    )}
                                </div>
                            </div>
                        </div>
                    </div>

                    <div className="flex items-center justify-between gap-x-6 sm:justify-end [&>:last-child]:-ml-3">
                        <div className="flex w-24 shrink-0 justify-end">
                            {integration.codeWorkflow && (
                                <Badge
                                    className="uppercase"
                                    label={getCodeWorkflowLanguageLabel(integration.codeWorkflowLanguage) ?? 'Code'}
                                    styleType="secondary-filled"
                                    weight="semibold"
                                />
                            )}
                        </div>

                        {connectionOnly ? (
                            <div className="flex items-center gap-x-3 sm:w-60 sm:shrink-0 sm:flex-col sm:items-end sm:gap-x-0 sm:gap-y-1 sm:*:flex sm:*:min-h-6 sm:*:items-center">
                                <div className="flex items-center">
                                    <Badge
                                        className="border-transparent"
                                        label="No workflows"
                                        styleType="secondary-filled"
                                        weight="semibold"
                                    />
                                </div>

                                <div className="flex items-center text-sm text-content-neutral-secondary sm:mt-0">
                                    <span className="text-xs">No publishing needed</span>
                                </div>
                            </div>
                        ) : (
                            integration.lastIntegrationVersion && (
                                <div className="flex items-center gap-x-3 sm:w-60 sm:shrink-0 sm:flex-col sm:items-end sm:gap-x-0 sm:gap-y-1 sm:*:flex sm:*:min-h-6 sm:*:items-center">
                                    <div className="flex items-center">
                                        {integration.lastPublishedDate &&
                                        integration.lastIntegrationVersion &&
                                        !integration.unpublishedChanges ? (
                                            <Badge
                                                className="flex space-x-1 border-transparent"
                                                styleType="success-outline"
                                                weight="semibold"
                                            >
                                                <span>V{integration.lastIntegrationVersion - 1}</span>

                                                <span>PUBLISHED</span>
                                            </Badge>
                                        ) : (
                                            <Badge
                                                className="flex space-x-1"
                                                styleType="secondary-filled"
                                                weight="semibold"
                                            >
                                                <span>V{integration.lastIntegrationVersion}</span>

                                                <span>{integration.lastStatus}</span>
                                            </Badge>
                                        )}
                                    </div>

                                    <Tooltip>
                                        <TooltipTrigger>
                                            <div className="flex items-center text-sm text-content-neutral-secondary sm:mt-0">
                                                {integration.lastPublishedDate ? (
                                                    <span className="text-xs">
                                                        {`Published at ${integration.lastPublishedDate?.toLocaleDateString()} ${integration.lastPublishedDate?.toLocaleTimeString()}`}
                                                    </span>
                                                ) : (
                                                    <span className="text-xs">Not yet published</span>
                                                )}
                                            </div>
                                        </TooltipTrigger>

                                        <TooltipContent side="left">Last Published Date</TooltipContent>
                                    </Tooltip>
                                </div>
                            )
                        )}

                        <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                                <Button icon={<EllipsisVerticalIcon />} size="icon" variant="ghost" />
                            </DropdownMenuTrigger>

                            <DropdownMenuContent align="end">
                                <DropdownMenuGroup aria-label="Integration Actions">
                                    {canEditIntegration && (
                                        <DropdownMenuItem
                                            icon={<EditIcon />}
                                            label="Edit"
                                            onClick={() => setShowEditDialog(true)}
                                        />
                                    )}

                                    {!connectionOnly && hasPublishIntegrationAccess && (
                                        <IntegrationListItemPublishMenuItem
                                            canPublish={canPublishIntegration(integration)}
                                            onClick={() => setShowPublishIntegrationDialog(true)}
                                        />
                                    )}
                                </DropdownMenuGroup>

                                <DropdownMenuSeparator />

                                <DropdownMenuGroup aria-label="Workflow Actions">
                                    {canCreateWorkflow && (
                                        <>
                                            <DropdownMenuItem
                                                icon={<PlusIcon />}
                                                label="New Workflow"
                                                onSelect={() => setShowWorkflowDialog(true)}
                                            />

                                            <DropdownMenuItem
                                                icon={<UploadIcon />}
                                                label="Import Workflow"
                                                onSelect={() => hiddenFileInputRef.current?.click()}
                                            />
                                        </>
                                    )}

                                    {workflowCount > 0 && (
                                        <DropdownMenuItem
                                            icon={<WorkflowIcon />}
                                            label="View Workflows"
                                            onClick={() =>
                                                navigate(
                                                    `/embedded/integrations/${integration?.id}/integration-workflows/${integration.integrationWorkflowIds![0]}`
                                                )
                                            }
                                        />
                                    )}
                                </DropdownMenuGroup>

                                {canCreateConfiguration && (
                                    <>
                                        <DropdownMenuSeparator />

                                        <DropdownMenuGroup aria-label="Configuration Actions">
                                            <Tooltip>
                                                <TooltipTrigger asChild>
                                                    <span className="block">
                                                        <DropdownMenuItem
                                                            disabled={!isConfigurable}
                                                            icon={<Settings2Icon />}
                                                            label="New Configuration"
                                                            onSelect={() =>
                                                                setShowIntegrationInstanceConfigurationDialog(true)
                                                            }
                                                        />
                                                    </span>
                                                </TooltipTrigger>

                                                {!isConfigurable && (
                                                    <TooltipContent>
                                                        Publish the integration before configuring it.
                                                    </TooltipContent>
                                                )}
                                            </Tooltip>
                                        </DropdownMenuGroup>
                                    </>
                                )}

                                {canDeleteIntegration && (
                                    <>
                                        <DropdownMenuSeparator />

                                        <DropdownMenuItem
                                            icon={<Trash2Icon />}
                                            label="Delete"
                                            onClick={() => setShowDeleteDialog(true)}
                                            variant="destructive"
                                        />
                                    </>
                                )}
                            </DropdownMenuContent>
                        </DropdownMenu>
                    </div>
                </div>
            </div>

            <CollapsibleContent className="mt-1 mr-3 mb-3 ml-11">
                <IntegrationListItemTabs
                    actionCount={componentActions?.length}
                    actions={
                        activeTab === 'workflows' && workflowCount > 0 && canCreateWorkflow ? (
                            <ButtonGroup aria-label="Workflow Creation Actions">
                                <Button
                                    aria-label="Create Workflow"
                                    onClick={(event) => {
                                        event.stopPropagation();

                                        setShowWorkflowDialog(true);
                                    }}
                                    size="sm"
                                    variant="secondary"
                                >
                                    <PlusIcon />
                                    New Workflow
                                </Button>

                                <DropdownMenu>
                                    <DropdownMenuTrigger asChild>
                                        <Button
                                            aria-label="More Workflow Creation Actions"
                                            icon={<ChevronDownIcon />}
                                            size="sm"
                                            variant="secondary"
                                        >
                                            {' '}
                                        </Button>
                                    </DropdownMenuTrigger>

                                    <DropdownMenuContent align="end">
                                        <DropdownMenuItem
                                            aria-label="Import Workflow"
                                            icon={<UploadIcon />}
                                            label="Import Workflow"
                                            onClick={(event) => {
                                                event.stopPropagation();

                                                if (hiddenFileInputRef.current) {
                                                    hiddenFileInputRef.current.click();
                                                }
                                            }}
                                        />
                                    </DropdownMenuContent>
                                </DropdownMenu>
                            </ButtonGroup>
                        ) : activeTab === 'configurations' &&
                          canCreateConfiguration &&
                          isConfigurable &&
                          configurationCount !== 0 ? (
                            <IntegrationInstanceConfigurationDialog
                                integrationInstanceConfiguration={
                                    {
                                        environmentId: DEVELOPMENT_ENVIRONMENT,
                                        integrationId: integration.id,
                                    } as IntegrationInstanceConfiguration
                                }
                                triggerNode={
                                    <Button aria-label="Create Configuration" size="sm" variant="secondary">
                                        <PlusIcon />
                                        New Configuration
                                    </Button>
                                }
                            />
                        ) : undefined
                    }
                    actionsContent={
                        <IntegrationComponentElementList
                            elements={componentActions || []}
                            emptyIcon={<ZapIcon />}
                            idLabel="Action ID"
                            isError={isComponentElementsError}
                            isLoading={isComponentElementsLoading}
                            noun="actions"
                            onRetry={() => void refetchComponentElements()}
                        />
                    }
                    activeTab={activeTab ?? defaultTab}
                    configurationsContent={configurationsContent}
                    onTabChange={(tab) => onTabChange(tab)}
                    toolCount={componentTools?.length}
                    toolsContent={
                        <IntegrationComponentElementList
                            elements={componentTools || []}
                            emptyIcon={<WrenchIcon />}
                            idLabel="Tool ID"
                            isError={isComponentElementsError}
                            isLoading={isComponentElementsLoading}
                            noun="tools"
                            onRetry={() => void refetchComponentElements()}
                        />
                    }
                    workflowsContent={workflowsContent}
                />
            </CollapsibleContent>

            <AlertDialog
                description="This action cannot be undone. This will permanently delete the integration and workflows it contains."
                isPending={deleteIntegrationMutation.isPending}
                onCancel={() => setShowDeleteDialog(false)}
                onConfirm={() => {
                    if (integration.id) {
                        deleteIntegrationMutation.mutate(integration.id);
                    }
                }}
                open={showDeleteDialog}
            />

            {showEditDialog && <IntegrationDialog integration={integration} onClose={() => setShowEditDialog(false)} />}

            {showIntegrationInstanceConfigurationDialog && (
                <IntegrationInstanceConfigurationDialog
                    integrationInstanceConfiguration={
                        {
                            environmentId: DEVELOPMENT_ENVIRONMENT,
                            integrationId: integration.id,
                        } as IntegrationInstanceConfiguration
                    }
                    onClose={() => setShowIntegrationInstanceConfigurationDialog(false)}
                    onSuccess={() => onTabChange('configurations')}
                />
            )}

            {showPublishIntegrationDialog && !!integration.id && (
                <IntegrationPublishDialog
                    integration={integration}
                    onClose={() => setShowPublishIntegrationDialog(false)}
                />
            )}

            {showWorkflowDialog && !!integration.id && (
                <WorkflowDialog
                    createWorkflowMutation={createIntegrationWorkflowMutation}
                    onClose={() => setShowWorkflowDialog(false)}
                    parentId={integration.id}
                    useGetWorkflowQuery={useGetWorkflowQuery}
                />
            )}

            <input
                accept=".json,.yaml,.yml"
                className="hidden"
                onChange={handleFileChange}
                ref={hiddenFileInputRef}
                type="file"
            />
        </>
    );
};

export default IntegrationListItem;
