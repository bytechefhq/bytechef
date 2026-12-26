import Button from '@/components/Button/Button';
import {
    Dialog,
    DialogBody,
    DialogCancelButton,
    DialogContent,
    DialogFooter,
    DialogHeader,
    DialogMain,
    DialogNextButton,
    DialogPreviousButton,
    type DialogStepI,
    DialogTrigger,
    DialogWizard,
    useDialogSteps,
} from '@/components/Dialog';
import LoadingDots from '@/components/LoadingDots';
import LoadingIcon from '@/components/LoadingIcon';
import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Alert, AlertDescription} from '@/components/ui/alert';
import {Form} from '@/components/ui/form';
import ProjectDeploymentAppsReview from '@/pages/automation/apps/components/ProjectDeploymentAppsReview';
import {useWorkflowsEnabledStore} from '@/pages/automation/project-deployments/stores/useWorkflowsEnabledStore';
import invalidateDeployedContentQueries from '@/pages/automation/project-deployments/utils/invalidateDeployedContentQueries';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {WorkflowMockProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import WorkflowsStepFilterInput from '@/shared/components/workflow-configuration/WorkflowsStepFilterInput';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import useNavigateInEnvironment from '@/shared/hooks/useNavigateInEnvironment';
import useWorkflowTestConfigurationConnections from '@/shared/hooks/useWorkflowTestConfigurationConnections';
import {
    ProjectDeployment,
    ProjectDeploymentApi,
    ProjectDeploymentWorkflow,
    ProjectDeploymentWorkflowConnection,
    ResponseError,
} from '@/shared/middleware/automation/configuration';
import {
    useCreateProjectDeploymentMutation,
    useUpdateProjectDeploymentMutation,
} from '@/shared/mutations/automation/projectDeployments.mutations';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {ProjectDeploymentTagKeys} from '@/shared/queries/automation/projectDeploymentTags.queries';
import {ProjectDeploymentKeys} from '@/shared/queries/automation/projectDeployments.queries';
import {useGetProjectVersionWorkflowsQuery} from '@/shared/queries/automation/projectWorkflows.queries';
import {ProjectKeys, useGetProjectQuery} from '@/shared/queries/automation/projects.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {synchronizeGroupedConnections} from '@/shared/util/synchronizeGroupedConnections';
import {useQueryClient} from '@tanstack/react-query';
import {InfoIcon, RocketIcon} from 'lucide-react';
import {ReactNode, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState} from 'react';
import {useForm} from 'react-hook-form';
import {useShallow} from 'zustand/react/shallow';

import ProjectDeploymentDialogBasicStep from './ProjectDeploymentDialogBasicStep';
import ProjectDeploymentDialogWorkflowsStep from './ProjectDeploymentDialogWorkflowsStep';
import getWorkflowComponentConnections, {
    buildDeploymentWorkflows,
    getWorkflowInputs,
} from './projectDeploymentDialog-utils';

interface ProjectDeploymentDialogStepContentProps {
    basicStepContent: ReactNode;
    isWorkflowsPending: boolean;
    workflowsStepContent: ReactNode;
}

interface ProjectDeploymentDialogFooterProps {
    connectionsGrouped: boolean;
    hasVisibleConnections?: boolean;
    isDeploymentPending: boolean;
    isWorkflowSelectionValid: boolean;
    onConnectionsGroupedChange: (grouped: boolean) => void;
}

const ProjectDeploymentDialogStepContent = ({
    basicStepContent,
    isWorkflowsPending,
    workflowsStepContent,
}: ProjectDeploymentDialogStepContentProps) => {
    const {currentStep} = useDialogSteps();

    if (currentStep.id !== 'workflows') {
        return <>{basicStepContent}</>;
    }

    if (isWorkflowsPending) {
        return (
            <div className="flex justify-center py-12">
                <LoadingDots />
            </div>
        );
    }

    return <>{workflowsStepContent}</>;
};

ProjectDeploymentDialogStepContent.displayName = 'ProjectDeploymentDialogStepContent';

const ProjectDeploymentDialogFooter = ({
    connectionsGrouped,
    hasVisibleConnections,
    isDeploymentPending,
    isWorkflowSelectionValid,
    onConnectionsGroupedChange,
}: ProjectDeploymentDialogFooterProps) => {
    const {isLastStep} = useDialogSteps();

    return (
        <DialogFooter
            startContent={
                <>
                    <DialogCancelButton />

                    {isLastStep && hasVisibleConnections && (
                        <div className="ml-2 flex items-center gap-2">
                            <Switch
                                checked={connectionsGrouped}
                                label="Group Connections"
                                onCheckedChange={onConnectionsGroupedChange}
                            />

                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <InfoIcon className="size-4 cursor-default text-content-neutral-secondary" />
                                </TooltipTrigger>

                                <TooltipContent>Connections grouped by their app.</TooltipContent>
                            </Tooltip>
                        </div>
                    )}
                </>
            }
        >
            <DialogPreviousButton className="lg:hidden" />

            {isLastStep && !isWorkflowSelectionValid ? (
                <Tooltip>
                    <TooltipTrigger asChild>
                        <span className="inline-flex">
                            <DialogNextButton
                                isPending={isDeploymentPending}
                                label="Next"
                                lastStepLabel={isDeploymentPending ? 'Saving...' : 'Save'}
                            />
                        </span>
                    </TooltipTrigger>

                    <TooltipContent>Enable at least one workflow to save this deployment</TooltipContent>
                </Tooltip>
            ) : (
                <DialogNextButton
                    isPending={isDeploymentPending}
                    label="Next"
                    lastStepLabel={isDeploymentPending ? 'Saving...' : 'Save'}
                />
            )}
        </DialogFooter>
    );
};

ProjectDeploymentDialogFooter.displayName = 'ProjectDeploymentDialogFooter';

interface ProjectDeploymentDialogProps {
    changeProjectVersion?: boolean;
    filterWorkflowUuids?: string[];
    initialProjectVersion?: number;
    onClose?: () => void;
    onOpenChange?: (isOpen: boolean) => void;
    onSuccess?: (deploymentId: number, environmentId?: number) => void;
    projectDeployment?: ProjectDeployment;
    projectDeployments?: ProjectDeployment[];
    projectDeploymentsLoading?: boolean;
    redirectOnSubmit?: boolean;
    showTabs?: boolean;
    triggerNode?: ReactNode;
}

const ProjectDeploymentDialog = ({
    changeProjectVersion = false,
    filterWorkflowUuids,
    initialProjectVersion,
    onClose,
    onOpenChange,
    onSuccess,
    projectDeployment,
    projectDeployments,
    projectDeploymentsLoading,
    redirectOnSubmit = true,
    showTabs,
    triggerNode,
}: ProjectDeploymentDialogProps) => {
    const [appsBlocked, setAppsBlocked] = useState(false);
    const [basicStepTab, setBasicStepTab] = useState<'new-deployment' | 'change-version'>(
        changeProjectVersion ? 'change-version' : 'new-deployment'
    );
    const [connectionsGrouped, setConnectionsGrouped] = useState(false);
    const [deploymentConflict, setDeploymentConflict] = useState(false);
    const [isOpen, setIsOpen] = useState(!triggerNode);
    const [latestProjectDeployment, setLatestProjectDeployment] = useState<ProjectDeployment | undefined>();
    const [selectedExistingDeployment, setSelectedExistingDeployment] = useState<ProjectDeployment | undefined>();
    const [tabInitialized, setTabInitialized] = useState(false);
    const [workflowsFilterQuery, setWorkflowsFilterQuery] = useState('');

    const effectiveProjectDeployment = selectedExistingDeployment ?? projectDeployment;
    const effectiveChangeProjectVersion = changeProjectVersion || !!selectedExistingDeployment;

    const initializedProjectKeyRef = useRef<string>('');
    const prefilledProjectKeyRef = useRef<string>('');

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const [resetWorkflowsEnabledStore, setWorkflowEnabled, workflowEnabledMap] = useWorkflowsEnabledStore(
        useShallow(({reset, setWorkflowEnabled, workflowEnabledMap}) => [reset, setWorkflowEnabled, workflowEnabledMap])
    );

    const {captureProjectDeploymentCreated} = useAnalytics();

    const canViewConnections = useHasWorkspaceScope(currentWorkspaceId, 'CONNECTION_VIEW');

    const form = useForm<ProjectDeployment>({
        defaultValues: {
            description: projectDeployment?.description || undefined,
            enabled: projectDeployment?.enabled || false,
            environmentId: projectDeployment?.environmentId ?? currentEnvironmentId,
            name: projectDeployment?.name || undefined,
            projectDeploymentWorkflows: [],
            projectId: projectDeployment?.projectId || undefined,
            projectVersion: initialProjectVersion ?? (projectDeployment?.projectVersion || undefined),
            tags:
                projectDeployment?.tags?.map((tag) => ({
                    ...tag,
                    label: tag.name,
                })) || [],
        },
    });

    const {control, formState, getValues, handleSubmit, reset, setValue, watch} = form;

    const watchedEnvironmentId = watch('environmentId');

    const deploymentEnvironmentId = watchedEnvironmentId ?? currentEnvironmentId;

    const environmentProjectDeployments = useMemo(
        () => projectDeployments?.filter((deployment) => deployment.environmentId === currentEnvironmentId),
        [currentEnvironmentId, projectDeployments]
    );

    const {data: connections} = useGetWorkspaceConnectionsQuery(
        {
            environmentId: deploymentEnvironmentId,
            id: currentWorkspaceId!,
        },
        !!currentWorkspaceId && canViewConnections
    );

    const watchedProjectDeploymentWorkflows = watch('projectDeploymentWorkflows');
    const watchedProjectVersion = watch('projectVersion');

    const {data: projectVersionWorkflows, isPending: isWorkflowsPending} = useGetProjectVersionWorkflowsQuery(
        getValues().projectId!,
        getValues().projectVersion!,
        true,
        !!getValues().projectId && !!getValues().projectVersion,
        false
    );

    const versionHasNoWorkflows = projectVersionWorkflows?.length === 0;

    const isWorkflowSelectionValid =
        versionHasNoWorkflows || !!watchedProjectDeploymentWorkflows?.some((workflow) => workflow.enabled);

    const workflows = useMemo(() => {
        if (!projectVersionWorkflows) {
            return undefined;
        }

        if (filterWorkflowUuids === undefined) {
            return projectVersionWorkflows;
        }

        if (filterWorkflowUuids.length === 0) {
            return [];
        }

        return projectVersionWorkflows.filter((workflow) => filterWorkflowUuids.includes(workflow.workflowUuid!));
    }, [projectVersionWorkflows, filterWorkflowUuids]);

    const {data: project} = useGetProjectQuery(getValues().projectId!, undefined, isOpen && !!getValues().projectId);

    const {data: latestProjectWorkflows} = useGetProjectVersionWorkflowsQuery(
        getValues().projectId!,
        project?.lastProjectVersion ?? 0,
        false,
        isOpen && !!project?.lastProjectVersion
    );

    const workflowTestConfigurationConnections = useWorkflowTestConfigurationConnections(
        latestProjectWorkflows,
        deploymentEnvironmentId,
        isOpen && !!latestProjectWorkflows
    );

    const hasVisibleConnections = workflows?.some((workflow) => {
        const isEnabled = workflowEnabledMap.get(workflow.id!);

        if (!isEnabled) {
            return false;
        }

        return getWorkflowComponentConnections(workflow, workflows).length > 0;
    });

    const queryClient = useQueryClient();

    const navigateInEnvironment = useNavigateInEnvironment();

    const onSuccessHandler = (deploymentId: number | void) => {
        if (!effectiveProjectDeployment?.id) {
            captureProjectDeploymentCreated();
        }

        void queryClient.invalidateQueries({
            queryKey: ProjectDeploymentKeys.projectDeployments,
        });
        invalidateDeployedContentQueries(queryClient);
        void queryClient.invalidateQueries({
            queryKey: ProjectDeploymentTagKeys.projectDeploymentTags,
        });
        void queryClient.invalidateQueries({
            queryKey: ProjectKeys.filteredProjects({id: currentWorkspaceId!}),
        });

        if (effectiveProjectDeployment?.projectId) {
            void queryClient.invalidateQueries({
                queryKey: [...ProjectKeys.projects, effectiveProjectDeployment.projectId],
            });
        }

        const submittedEnvironmentId = getValues().environmentId;
        const submittedProjectId = getValues().projectId;

        const savedDeploymentId = deploymentId || effectiveProjectDeployment?.id;

        if (onSuccess && savedDeploymentId) {
            onSuccess(savedDeploymentId, submittedEnvironmentId ?? undefined);
        }

        closeDialog();

        if (redirectOnSubmit) {
            const search = submittedProjectId != null ? `?projectId=${submittedProjectId}` : '';

            navigateInEnvironment(submittedEnvironmentId ?? currentEnvironmentId, `/automation/deployments${search}`, {
                state: {projectDeploymentId: savedDeploymentId},
            });
        }
    };

    const createProjectDeploymentMutation = useCreateProjectDeploymentMutation({
        onSuccess: (deploymentId) => onSuccessHandler(deploymentId),
    });

    const updateProjectDeploymentMutation = useUpdateProjectDeploymentMutation({
        onError: (error, variables) => {
            if (!(error instanceof ResponseError) || error.response.status !== 409) {
                return;
            }

            setDeploymentConflict(true);

            void queryClient.invalidateQueries({
                queryKey: ProjectDeploymentKeys.projectDeployments,
            });
            invalidateDeployedContentQueries(queryClient);

            void new ProjectDeploymentApi()
                .getProjectDeployment({id: variables.id!})
                .then(setLatestProjectDeployment)
                .catch(() => undefined);
        },
        onSuccess: () => onSuccessHandler(),
    });

    const isDeploymentPending = createProjectDeploymentMutation.isPending || updateProjectDeploymentMutation.isPending;

    const reviewsApps =
        effectiveChangeProjectVersion &&
        effectiveProjectDeployment?.id !== undefined &&
        watchedProjectVersion !== undefined &&
        watchedProjectVersion !== effectiveProjectDeployment.projectVersion;

    const isSaveDisabled = !isWorkflowSelectionValid || isDeploymentPending || (reviewsApps && appsBlocked);

    const handleBasicStepTabChange = (tab: 'new-deployment' | 'change-version') => {
        setTabInitialized(true);

        setBasicStepTab(tab);

        if (tab === 'new-deployment' && selectedExistingDeployment) {
            setSelectedExistingDeployment(undefined);

            reset({
                description: projectDeployment?.description || undefined,
                enabled: projectDeployment?.enabled || false,
                environmentId: projectDeployment?.environmentId ?? currentEnvironmentId,
                name: projectDeployment?.name || undefined,
                projectDeploymentWorkflows: [],
                projectId: projectDeployment?.projectId || undefined,
                projectVersion: projectDeployment?.projectVersion || undefined,
                tags:
                    projectDeployment?.tags?.map((tag) => ({
                        ...tag,
                        label: tag.name,
                    })) || [],
            });

            initializedProjectKeyRef.current = '';
        }
    };

    const handleExistingDeploymentSelect = (deployment: ProjectDeployment) => {
        setSelectedExistingDeployment(deployment);

        setDeploymentConflict(false);
        setLatestProjectDeployment(undefined);

        reset({
            ...form.getValues(),
            description: deployment.description,
            enabled: deployment.enabled ?? false,
            environmentId: deployment.environmentId,
            name: deployment.name,
            projectDeploymentWorkflows: [],
            projectId: deployment.projectId,
            projectVersion: deployment.projectVersion,
            tags:
                deployment.tags?.map((tag) => ({
                    ...tag,
                    label: tag.name,
                })) ?? [],
        });

        initializedProjectKeyRef.current = '';
    };

    const basicStepContent =
        showTabs && !tabInitialized ? null : (
            <ProjectDeploymentDialogBasicStep
                basicStepTab={basicStepTab}
                changeProjectVersion={effectiveChangeProjectVersion}
                control={control}
                getValues={getValues}
                handleTabChange={handleBasicStepTabChange}
                onDeploymentSelect={handleExistingDeploymentSelect}
                projectDeployment={effectiveProjectDeployment}
                projectDeployments={environmentProjectDeployments}
                projectDeploymentsLoading={projectDeploymentsLoading}
                projectLocked={!!projectDeployment?.projectId}
                setValue={setValue}
                showTabs={showTabs}
            />
        );

    const disabledWorkflowUuids = (projectVersionWorkflows ?? []).flatMap((workflow) => {
        const projectDeploymentWorkflow = watchedProjectDeploymentWorkflows?.find(
            (watchedProjectDeploymentWorkflow) => watchedProjectDeploymentWorkflow.workflowId === workflow.id
        );

        return workflow.workflowUuid && projectDeploymentWorkflow && !projectDeploymentWorkflow.enabled
            ? [workflow.workflowUuid]
            : [];
    });

    const workflowsStepContent = workflows && (
        <>
            {reviewsApps && (
                <ProjectDeploymentAppsReview
                    disabledWorkflowUuids={disabledWorkflowUuids}
                    newProjectVersion={watchedProjectVersion!}
                    onBlockedChange={setAppsBlocked}
                    projectDeployment={effectiveProjectDeployment!}
                    projectUuid={project?.uuid}
                    workflows={projectVersionWorkflows ?? []}
                />
            )}

            {versionHasNoWorkflows ? (
                <p className="text-sm text-content-neutral-secondary">This version has no workflows.</p>
            ) : (
                <ProjectDeploymentDialogWorkflowsStep
                    connections={connections}
                    connectionsGrouped={connectionsGrouped}
                    control={control}
                    filterQuery={workflowsFilterQuery}
                    formState={formState}
                    setValue={setValue}
                    workflows={workflows}
                />
            )}
        </>
    );

    const isBasicStepBlocked =
        basicStepTab === 'change-version' &&
        !projectDeploymentsLoading &&
        (environmentProjectDeployments?.length ?? 0) === 0 &&
        !!showTabs;

    const steps = useMemo<DialogStepI[]>(
        () => [
            {canProceed: !isBasicStepBlocked, id: 'basic', label: 'Basic'},
            {canProceed: !isSaveDisabled, id: 'workflows', label: 'Workflows'},
        ],
        [isBasicStepBlocked, isSaveDisabled]
    );

    const closeDialog = () => {
        setIsOpen(false);

        setTimeout(() => {
            reset();

            initializedProjectKeyRef.current = '';
            prefilledProjectKeyRef.current = '';

            setTabInitialized(false);

            setSelectedExistingDeployment(undefined);

            setDeploymentConflict(false);
            setLatestProjectDeployment(undefined);

            setBasicStepTab(changeProjectVersion ? 'change-version' : 'new-deployment');

            if (onClose) {
                onClose();
            }

            resetWorkflowsEnabledStore();

            setConnectionsGrouped(false);

            setWorkflowsFilterQuery('');
        }, 300);
    };

    const validateStep = useCallback(
        (step: DialogStepI) => (step.id === 'basic' ? form.trigger(undefined, {shouldFocus: true}) : true),
        [form]
    );

    const handleConnectionsGroupedChange = (grouped: boolean) => {
        setConnectionsGrouped(grouped);

        if (!grouped || !workflows) {
            return;
        }

        const projectDeploymentWorkflows = getValues('projectDeploymentWorkflows') ?? [];

        workflows.forEach((workflow) => {
            const workflowIndex = projectDeploymentWorkflows.findIndex(
                (projectDeploymentWorkflow) => projectDeploymentWorkflow.workflowId === workflow.id
            );

            if (workflowIndex < 0) {
                return;
            }

            const workflowConnections = projectDeploymentWorkflows[workflowIndex]?.connections ?? [];

            synchronizeGroupedConnections({
                componentConnections: getWorkflowComponentConnections(workflow, workflows),
                getConnectionId: (index) => workflowConnections[index]?.connectionId,
                setConnectionId: (index, connectionId) =>
                    setValue(
                        `projectDeploymentWorkflows.${workflowIndex}.connections.${index}.connectionId`,
                        connectionId as number,
                        {shouldDirty: true}
                    ),
            });
        });
    };

    const handleSaveClick = useCallback(
        (formData: ProjectDeployment) => {
            if (!formData) {
                return;
            }

            const projectDeploymentWorkflows = buildDeploymentWorkflows(
                formData.projectDeploymentWorkflows,
                workflows ?? []
            );

            if (effectiveProjectDeployment?.id) {
                const currentProjectDeployment =
                    latestProjectDeployment?.id === effectiveProjectDeployment.id
                        ? latestProjectDeployment
                        : effectiveProjectDeployment;

                setDeploymentConflict(false);

                updateProjectDeploymentMutation.mutate({
                    ...effectiveProjectDeployment,
                    ...formData,
                    enabled: currentProjectDeployment.enabled,
                    projectDeploymentWorkflows,
                    version: currentProjectDeployment.version,
                } as ProjectDeployment);
            } else {
                createProjectDeploymentMutation.mutate({
                    ...formData,
                    environmentId: formData.environmentId ?? currentEnvironmentId,
                    projectDeploymentWorkflows,
                });
            }
        },
        [
            createProjectDeploymentMutation,
            currentEnvironmentId,
            effectiveProjectDeployment,
            latestProjectDeployment,
            updateProjectDeploymentMutation,
            workflows,
        ]
    );

    const handleCompleteClick = useCallback(() => handleSubmit(handleSaveClick)(), [handleSaveClick, handleSubmit]);

    useEffect(() => {
        if (!workflows?.length) {
            return;
        }

        const filterKey = filterWorkflowUuids ? filterWorkflowUuids.join(',') : '';

        const projectKey = `${effectiveProjectDeployment?.id}-${getValues().projectId}-${getValues().projectVersion}-${filterKey}`;

        if (initializedProjectKeyRef.current === projectKey) {
            return;
        }

        initializedProjectKeyRef.current = projectKey;

        const findStoredProjectDeploymentWorkflow = (workflowUuid?: string) =>
            effectiveProjectDeployment?.projectDeploymentWorkflows?.find(
                (projectDeploymentWorkflow) => projectDeploymentWorkflow.workflowUuid === workflowUuid
            );

        const projectDeploymentWorkflows: ProjectDeploymentWorkflow[] = workflows.map((workflow) => {
            const projectDeploymentWorkflow = findStoredProjectDeploymentWorkflow(workflow.workflowUuid);

            setWorkflowEnabled(workflow.id!, !!(projectDeploymentWorkflow && projectDeploymentWorkflow.enabled));

            const componentConnections = getWorkflowComponentConnections(workflow, workflows);

            const newProjectDeploymentWorkflowConnections: ProjectDeploymentWorkflowConnection[] =
                componentConnections.map((componentConnection) => {
                    const owningProjectDeploymentWorkflow = componentConnection.subflowWorkflowUuid
                        ? findStoredProjectDeploymentWorkflow(componentConnection.subflowWorkflowUuid)
                        : projectDeploymentWorkflow;

                    const existingConnection = owningProjectDeploymentWorkflow?.connections?.find(
                        (projectDeploymentWorkflowConnection) =>
                            projectDeploymentWorkflowConnection.workflowNodeName ===
                                componentConnection.workflowNodeName &&
                            projectDeploymentWorkflowConnection.workflowConnectionKey === componentConnection.key
                    );

                    return (
                        existingConnection ??
                        ({
                            workflowConnectionKey: componentConnection.key,
                            workflowNodeName: componentConnection.workflowNodeName,
                        } as ProjectDeploymentWorkflowConnection)
                    );
                });

            const newProjectDeploymentWorkflowInputs: Record<string, unknown> = {
                ...(projectDeploymentWorkflow?.inputs ?? {}),
            };

            for (const workflowInput of getWorkflowInputs(workflow, workflows)) {
                if (!workflowInput.name || !workflowInput.subflowWorkflowUuid || !workflowInput.subflowInputName) {
                    continue;
                }

                const storedSubflowInputs = findStoredProjectDeploymentWorkflow(
                    workflowInput.subflowWorkflowUuid
                )?.inputs;

                if (storedSubflowInputs && workflowInput.subflowInputName in storedSubflowInputs) {
                    newProjectDeploymentWorkflowInputs[workflowInput.name] =
                        storedSubflowInputs[workflowInput.subflowInputName];
                }
            }

            return {
                ...(projectDeploymentWorkflow ?? {}),
                connections: newProjectDeploymentWorkflowConnections,
                inputs: newProjectDeploymentWorkflowInputs,
                version: undefined,
                workflowId: workflow.id!,
            };
        });

        setValue('projectDeploymentWorkflows', projectDeploymentWorkflows);

        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [effectiveProjectDeployment?.id, getValues().projectId, getValues().projectVersion, workflows]);

    useEffect(() => {
        const projectKey = initializedProjectKeyRef.current;

        if (
            !projectKey ||
            prefilledProjectKeyRef.current === projectKey ||
            !workflows?.length ||
            !connections ||
            !workflowTestConfigurationConnections.isFetched
        ) {
            return;
        }

        prefilledProjectKeyRef.current = projectKey;

        const availableConnectionIds = new Set(connections.map((connection) => connection.id));

        const projectDeploymentWorkflows = getValues('projectDeploymentWorkflows') ?? [];

        projectDeploymentWorkflows.forEach((projectDeploymentWorkflow, workflowIndex) => {
            const workflow = workflows.find((workflow) => workflow.id === projectDeploymentWorkflow.workflowId);

            if (!workflow) {
                return;
            }

            getWorkflowComponentConnections(workflow, workflows).forEach((componentConnection, connectionIndex) => {
                const storedConnectionId = projectDeploymentWorkflow.connections?.[connectionIndex]?.connectionId;

                if (storedConnectionId != null && !effectiveChangeProjectVersion) {
                    return;
                }

                const testConnectionId = workflowTestConfigurationConnections.findConnectionId(
                    componentConnection.subflowWorkflowUuid ?? workflow.workflowUuid,
                    componentConnection.workflowNodeName,
                    componentConnection.key
                );

                if (
                    testConnectionId == null ||
                    testConnectionId === storedConnectionId ||
                    !availableConnectionIds.has(testConnectionId)
                ) {
                    return;
                }

                setValue(
                    `projectDeploymentWorkflows.${workflowIndex}.connections.${connectionIndex}.connectionId`,
                    testConnectionId
                );
            });
        });
    }, [
        connections,
        effectiveChangeProjectVersion,
        getValues,
        setValue,
        workflowTestConfigurationConnections,
        workflows,
    ]);

    useLayoutEffect(() => {
        if (!isOpen) {
            setTabInitialized(false);

            return;
        }

        if (tabInitialized) {
            return;
        }

        if (changeProjectVersion) {
            setBasicStepTab('change-version');

            setTabInitialized(true);

            return;
        }

        if (projectDeploymentsLoading || environmentProjectDeployments === undefined) {
            return;
        }

        setBasicStepTab(environmentProjectDeployments.length > 0 ? 'change-version' : 'new-deployment');

        setTabInitialized(true);
    }, [isOpen, projectDeploymentsLoading, environmentProjectDeployments, changeProjectVersion, tabInitialized]);

    const deploymentConflictAlert = deploymentConflict && (
        <Alert variant="destructive">
            <AlertDescription>
                This deployment changed after you opened this dialog. Click Save to try again.
            </AlertDescription>
        </Alert>
    );

    const isWizard = !effectiveProjectDeployment?.id || effectiveChangeProjectVersion;

    const wizardTitle = effectiveChangeProjectVersion ? 'Change Project Version' : 'New Deployment';

    const wizardDescription = effectiveChangeProjectVersion
        ? 'Deploy a different version of this project.'
        : 'Deploy a project version.';

    return (
        <Dialog
            onOpenChange={(isOpen) => {
                if (isOpen) {
                    setIsOpen(isOpen);
                } else {
                    closeDialog();
                }

                if (onOpenChange) {
                    onOpenChange(isOpen);
                }
            }}
            open={isOpen}
        >
            {triggerNode && <DialogTrigger asChild>{triggerNode}</DialogTrigger>}

            <DialogContent
                hasSidebar={isWizard}
                onClick={(event) => event.stopPropagation()}
                onInteractOutside={(event) => event.preventDefault()}
            >
                {isWizard ? (
                    <DialogWizard
                        description={wizardDescription}
                        footer={
                            <ProjectDeploymentDialogFooter
                                connectionsGrouped={connectionsGrouped}
                                hasVisibleConnections={hasVisibleConnections}
                                isDeploymentPending={isDeploymentPending}
                                isWorkflowSelectionValid={isWorkflowSelectionValid}
                                onConnectionsGroupedChange={handleConnectionsGroupedChange}
                            />
                        }
                        headerEndContent={
                            <WorkflowsStepFilterInput
                                filterQuery={workflowsFilterQuery}
                                hidden={isWorkflowsPending}
                                onFilterQueryChange={setWorkflowsFilterQuery}
                            />
                        }
                        icon={<RocketIcon />}
                        onComplete={handleCompleteClick}
                        steps={steps}
                        title={wizardTitle}
                        validateStep={validateStep}
                    >
                        <WorkflowMockProvider>
                            <Form {...form}>
                                <ProjectDeploymentDialogStepContent
                                    basicStepContent={basicStepContent}
                                    isWorkflowsPending={isWorkflowsPending}
                                    workflowsStepContent={workflowsStepContent}
                                />

                                {deploymentConflictAlert}
                            </Form>
                        </WorkflowMockProvider>
                    </DialogWizard>
                ) : (
                    <DialogMain>
                        <DialogHeader
                            description="Update the deployment name, description and tags."
                            title={`Edit Deployment - ${effectiveProjectDeployment?.name}`}
                        />

                        <DialogBody>
                            <WorkflowMockProvider>
                                <Form {...form}>
                                    {basicStepContent}

                                    {deploymentConflictAlert}
                                </Form>
                            </WorkflowMockProvider>
                        </DialogBody>

                        <DialogFooter>
                            <DialogCancelButton />

                            {isWorkflowSelectionValid ? (
                                <Button
                                    disabled={isSaveDisabled}
                                    icon={isDeploymentPending ? <LoadingIcon /> : undefined}
                                    label={isDeploymentPending ? 'Saving...' : 'Save'}
                                    onClick={handleCompleteClick}
                                />
                            ) : (
                                <Tooltip>
                                    <TooltipTrigger asChild>
                                        <span className="inline-flex">
                                            <Button
                                                disabled={isSaveDisabled}
                                                icon={isDeploymentPending ? <LoadingIcon /> : undefined}
                                                label={isDeploymentPending ? 'Saving...' : 'Save'}
                                                onClick={handleCompleteClick}
                                            />
                                        </span>
                                    </TooltipTrigger>

                                    <TooltipContent>
                                        Enable at least one workflow to save this deployment
                                    </TooltipContent>
                                </Tooltip>
                            )}
                        </DialogFooter>
                    </DialogMain>
                )}
            </DialogContent>
        </Dialog>
    );
};

export default ProjectDeploymentDialog;
