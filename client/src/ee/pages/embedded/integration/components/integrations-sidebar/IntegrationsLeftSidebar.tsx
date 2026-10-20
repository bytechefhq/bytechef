import Button from '@/components/Button/Button';
import {ButtonGroup} from '@/components/ui/button-group';
import {DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger} from '@/components/ui/dropdown-menu';
import {ScrollArea} from '@/components/ui/scroll-area';
import {Skeleton} from '@/components/ui/skeleton';
import IntegrationSelect from '@/ee/pages/embedded/integration/components/integrations-sidebar/components/IntegrationSelect';
import IntegrationWorkflowsList from '@/ee/pages/embedded/integration/components/integrations-sidebar/components/IntegrationWorkflowsList';
import IntegrationWorkflowsListItem from '@/ee/pages/embedded/integration/components/integrations-sidebar/components/IntegrationWorkflowsListItem';
import IntegrationWorkflowsListSkeleton from '@/ee/pages/embedded/integration/components/integrations-sidebar/components/IntegrationWorkflowsListSkeleton';
import {useIntegrationsLeftSidebar} from '@/ee/pages/embedded/integration/components/integrations-sidebar/hooks/useIntegrationsLeftSidebar';
import {useCreateIntegrationWorkflow} from '@/ee/pages/embedded/integration/hooks/useCreateIntegrationWorkflow';
import {useImportIntegrationWorkflow} from '@/ee/pages/embedded/integration/hooks/useImportIntegrationWorkflow';
import IntegrationDialog from '@/ee/pages/embedded/integrations/components/IntegrationDialog';
import {WorkflowApi} from '@/ee/shared/middleware/embedded/configuration';
import {
    IntegrationWorkflowKeys,
    useGetIntegrationWorkflowsQuery,
} from '@/ee/shared/queries/embedded/integrationWorkflows.queries';
import {useGetIntegrationsQuery} from '@/ee/shared/queries/embedded/integrations.queries';
import {useGetWorkflowQuery} from '@/ee/shared/queries/embedded/workflows.queries';
import WorkflowDialog from '@/shared/components/workflow/WorkflowDialog';
import WorkflowsListFilter from '@/shared/components/workflow/WorkflowsListFilter';
import {
    CODE_WORKFLOW_SORT_OPTIONS,
    DEVELOPMENT_ENVIRONMENT,
    SORT_OPTIONS,
    SOURCE_ORDER_SORT_OPTION,
} from '@/shared/constants';
import {UNION_ENVIRONMENT_ID, useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {useIntegrationCodeWorkflowSourceQuery} from '@/shared/middleware/graphql';
import {useQueries} from '@tanstack/react-query';
import {ChevronDownIcon, PlusIcon, UploadIcon} from 'lucide-react';
import {RefObject, useEffect, useMemo, useRef, useState} from 'react';
import {PanelImperativeHandle} from 'react-resizable-panels';

interface IntegrationsLeftSidebarProps {
    bottomResizablePanelRef?: RefObject<PanelImperativeHandle | null>;
    currentWorkflowId: string;
    integrationId: number;
    onIntegrationClick: (integrationId: number, integrationWorkflowId: number) => void;
}

const workflowApi = new WorkflowApi();

const IntegrationsLeftSidebar = ({
    bottomResizablePanelRef,
    currentWorkflowId,
    integrationId,
    onIntegrationClick,
}: IntegrationsLeftSidebarProps) => {
    const [selectedIntegrationId, setSelectedIntegrationId] = useState(!isNaN(integrationId) ? integrationId : 0);
    const [sortBy, setSortBy] = useState<string>();
    const [searchValue, setSearchValue] = useState('');
    const [isLoading, setIsLoading] = useState(false);
    const [showWorkflowDialog, setShowWorkflowDialog] = useState(false);

    const searchInputRef = useRef<HTMLInputElement>(null);

    const {
        data: integrations,
        isLoading: integrationsLoading,
        refetch: refetchIntegrations,
    } = useGetIntegrationsQuery();

    const {data: selectedIntegrationWorkflows, isLoading: integrationWorkflowsLoading} =
        useGetIntegrationWorkflowsQuery(selectedIntegrationId, selectedIntegrationId !== 0);

    const allIntegrationWorkflowQueries = useQueries({
        queries:
            selectedIntegrationId === 0 && integrations
                ? integrations.map((integration) => ({
                      queryFn: () => workflowApi.getIntegrationWorkflows({id: integration.id!}),
                      queryKey: IntegrationWorkflowKeys.integrationWorkflows(integration.id!),
                  }))
                : [],
    });

    const allIntegrationsWorkflows = useMemo(
        () =>
            selectedIntegrationId === 0
                ? allIntegrationWorkflowQueries.flatMap((query) => query.data || [])
                : undefined,
        [allIntegrationWorkflowQueries, selectedIntegrationId]
    );
    const allIntegrationsWorkflowsLoading = allIntegrationWorkflowQueries.some((query) => query.isLoading);

    const workflows = selectedIntegrationWorkflows || allIntegrationsWorkflows;

    const {calculateTimeDifference, getFilteredWorkflows, getWorkflowsIntegrationId} = useIntegrationsLeftSidebar();

    const canCreateIntegration = useHasEmbeddedScope('INTEGRATION_CREATE', UNION_ENVIRONMENT_ID);
    const canCreateWorkflow = useHasEmbeddedScope('WORKFLOW_CREATE', DEVELOPMENT_ENVIRONMENT);

    const targetIntegrationId = selectedIntegrationId === 0 ? integrationId : selectedIntegrationId;

    const createIntegrationWorkflowMutation = useCreateIntegrationWorkflow({
        bottomResizablePanelRef,
        integrationId: targetIntegrationId,
    });

    const {handleWorkflowFileChange, workflowFileInputRef} = useImportIntegrationWorkflow(targetIntegrationId);

    const findIntegrationIdByWorkflow = getWorkflowsIntegrationId(integrations || []);

    const selectedIntegration = integrations?.find((integration) => integration.id === selectedIntegrationId);

    const targetIntegration = integrations?.find((integration) => integration.id === targetIntegrationId);

    const codeWorkflowSortShown = selectedIntegrationId !== 0 && !!selectedIntegration?.codeWorkflow;

    const {data: codeWorkflowSourceData} = useIntegrationCodeWorkflowSourceQuery(
        {integrationId: selectedIntegrationId},
        {enabled: codeWorkflowSortShown}
    );

    const codeWorkflowSource = codeWorkflowSortShown
        ? (codeWorkflowSourceData?.integrationCodeWorkflowSource ?? '')
        : undefined;

    const effectiveSortBy = sortBy || (codeWorkflowSortShown ? SOURCE_ORDER_SORT_OPTION.value : 'last-edited');

    const filteredWorkflowsList = useMemo(
        () => getFilteredWorkflows(workflows, effectiveSortBy, searchValue, codeWorkflowSource),
        [workflows, effectiveSortBy, searchValue, getFilteredWorkflows, codeWorkflowSource]
    );

    useEffect(() => {
        setIsLoading(integrationWorkflowsLoading || allIntegrationsWorkflowsLoading || integrationsLoading);
    }, [integrationWorkflowsLoading, allIntegrationsWorkflowsLoading, integrationsLoading]);

    useEffect(() => {
        if (selectedIntegrationId === 0) {
            void refetchIntegrations();
        }
    }, [selectedIntegrationId, refetchIntegrations]);

    useEffect(() => {
        setSelectedIntegrationId(!isNaN(integrationId) ? integrationId : 0);
    }, [integrationId]);

    useEffect(() => {
        if (isLoading) {
            return;
        }

        const timeoutId = setTimeout(() => {
            searchInputRef.current?.focus();
        }, 50);

        return () => clearTimeout(timeoutId);
    }, [isLoading, selectedIntegrationId]);

    return (
        <aside className="flex h-full min-w-[355px] flex-col items-center gap-2 bg-surface-main px-4 pt-2.5">
            <div className="flex w-full flex-col gap-4">
                {integrationsLoading ? (
                    <div className="flex items-center gap-2">
                        <Skeleton className="h-9 flex-1 rounded-md" />

                        <Skeleton className="size-9 rounded-md" />
                    </div>
                ) : (
                    integrations && (
                        <div className="flex items-center gap-2">
                            <IntegrationSelect
                                integrationId={integrationId}
                                integrations={integrations}
                                selectedIntegrationId={selectedIntegrationId}
                                setSelectedIntegrationId={setSelectedIntegrationId}
                            />

                            {canCreateIntegration && (
                                <IntegrationDialog
                                    integration={undefined}
                                    triggerNode={
                                        <Button
                                            aria-label="New integration"
                                            className="data-[state=open]:border-stroke-brand-secondary data-[state=open]:bg-surface-brand-secondary data-[state=open]:text-content-brand-primary"
                                            icon={<PlusIcon />}
                                            size="icon"
                                            variant="outline"
                                        />
                                    }
                                />
                            )}
                        </div>
                    )
                )}

                <WorkflowsListFilter
                    ref={searchInputRef}
                    searchValue={searchValue}
                    setSearchValue={setSearchValue}
                    setSortBy={setSortBy}
                    sortBy={effectiveSortBy}
                    sortOptions={codeWorkflowSortShown ? CODE_WORKFLOW_SORT_OPTIONS : SORT_OPTIONS}
                />

                {!targetIntegration?.codeWorkflow && canCreateWorkflow && (
                    <ButtonGroup className="w-full">
                        <Button
                            className="flex-1 [&_svg]:size-5"
                            icon={<PlusIcon />}
                            label="New Workflow"
                            onClick={() => setShowWorkflowDialog(true)}
                            variant="secondary"
                        />

                        <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                                <Button
                                    aria-label="More workflow options"
                                    className="data-[state=open]:border-stroke-brand-secondary data-[state=open]:bg-surface-brand-secondary data-[state=open]:text-content-brand-primary [&_svg]:size-5"
                                    icon={<ChevronDownIcon />}
                                    size="icon"
                                    variant="secondary"
                                />
                            </DropdownMenuTrigger>

                            <DropdownMenuContent align="end">
                                <DropdownMenuItem
                                    className="cursor-pointer"
                                    onClick={() => workflowFileInputRef.current?.click()}
                                >
                                    <UploadIcon /> Import Workflow
                                </DropdownMenuItem>
                            </DropdownMenuContent>
                        </DropdownMenu>
                    </ButtonGroup>
                )}
            </div>

            <ScrollArea className="mb-3 min-h-0 w-full flex-1 [&_[data-radix-scroll-area-viewport]>div]:block!">
                {isLoading && <IntegrationWorkflowsListSkeleton />}

                {!isLoading && (
                    <ul className={selectedIntegrationId === 0 ? 'flex flex-col gap-4' : 'flex flex-col gap-1'}>
                        {selectedIntegrationId === 0 &&
                            (integrations ? (
                                integrations.map((integration) => (
                                    <IntegrationWorkflowsList
                                        calculateTimeDifference={calculateTimeDifference}
                                        currentWorkflowId={currentWorkflowId}
                                        filteredWorkflowsList={filteredWorkflowsList}
                                        findIntegrationIdByWorkflow={findIntegrationIdByWorkflow}
                                        integration={integration}
                                        key={integration.id}
                                        onIntegrationClick={onIntegrationClick}
                                        setSelectedIntegrationId={setSelectedIntegrationId}
                                    />
                                ))
                            ) : (
                                <span className="w-full py-2 text-sm text-muted-foreground">No workflows found</span>
                            ))}

                        {selectedIntegrationId !== 0 && filteredWorkflowsList.length > 0 ? (
                            filteredWorkflowsList.map((workflow) => (
                                <IntegrationWorkflowsListItem
                                    calculateTimeDifference={calculateTimeDifference}
                                    currentWorkflowId={currentWorkflowId}
                                    findIntegrationIdByWorkflow={findIntegrationIdByWorkflow}
                                    integration={selectedIntegration}
                                    key={workflow.id}
                                    onIntegrationClick={onIntegrationClick}
                                    setSelectedIntegrationId={setSelectedIntegrationId}
                                    workflow={workflow}
                                />
                            ))
                        ) : (
                            <span className="w-full py-2 text-sm text-muted-foreground">No workflows found</span>
                        )}
                    </ul>
                )}
            </ScrollArea>

            {showWorkflowDialog && (
                <WorkflowDialog
                    createWorkflowMutation={createIntegrationWorkflowMutation}
                    onClose={() => setShowWorkflowDialog(false)}
                    parentId={targetIntegrationId}
                    useGetWorkflowQuery={useGetWorkflowQuery}
                />
            )}

            <input
                accept=".json,.yaml,.yml"
                className="hidden"
                onChange={handleWorkflowFileChange}
                ref={workflowFileInputRef}
                type="file"
            />
        </aside>
    );
};

export default IntegrationsLeftSidebar;
