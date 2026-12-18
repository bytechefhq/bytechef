import {useWorkflowEditor} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import useDataPillPanelStore from '@/pages/platform/workflow-editor/stores/useDataPillPanelStore';
import useRightSidebarStore from '@/pages/platform/workflow-editor/stores/useRightSidebarStore';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowIssuesStore from '@/pages/platform/workflow-editor/stores/useWorkflowIssuesStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import useWorkflowTestChatStore from '@/pages/platform/workflow-editor/stores/useWorkflowTestChatStore';
import filterWorkflowNodeOutputs from '@/pages/platform/workflow-editor/utils/filterWorkflowNodeOutputs';
import openIssuesSidebar from '@/pages/platform/workflow-editor/utils/openIssuesSidebar';
import useCopilotPanelStore from '@/shared/components/copilot/stores/useCopilotPanelStore';
import {
    MODE,
    Source,
    isWorkflowEditorSource,
    useCopilotStore,
} from '@/shared/components/copilot/stores/useCopilotStore';
import {ComponentDefinitionBasic} from '@/shared/middleware/platform/configuration';
import {useGetTaskDispatcherDefinitionsQuery} from '@/shared/queries/platform/taskDispatcherDefinitions.queries';
import {useGetPreviousWorkflowNodeOutputsQuery} from '@/shared/queries/platform/workflowNodeOutputs.queries';
import {useGetWorkflowTestConfigurationQuery} from '@/shared/queries/platform/workflowTestConfigurations.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useEffect, useMemo} from 'react';
import {useMatch, useParams} from 'react-router-dom';
import {useShallow} from 'zustand/react/shallow';

const EMBEDDED_AUTOMATION_EDITOR_PATH = '/embedded/automations/:workflowUuid/editor';

export const useWorkflowLayout = (includeComponents?: string[]) => {
    const {copilotPanelOpen, setCopilotPanelOpen} = useCopilotPanelStore(
        useShallow((state) => ({
            copilotPanelOpen: state.copilotPanelOpen,
            setCopilotPanelOpen: state.setCopilotPanelOpen,
        }))
    );
    const setContext = useCopilotStore((state) => state.setContext);
    const dataPillPanelOpen = useDataPillPanelStore((state) => state.dataPillPanelOpen);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const {rightSidebarOpen, setRightSidebarOpen} = useRightSidebarStore(
        useShallow((state) => ({
            rightSidebarOpen: state.rightSidebarOpen,
            setRightSidebarOpen: state.setRightSidebarOpen,
        }))
    );
    const {issuesSidebarOpen, setIssuesSidebarOpen} = useWorkflowIssuesStore(
        useShallow((state) => ({
            issuesSidebarOpen: state.issuesSidebarOpen,
            setIssuesSidebarOpen: state.setIssuesSidebarOpen,
        }))
    );
    const {workflow, workflowNodes} = useWorkflowDataStore(
        useShallow((state) => ({
            workflow: state.workflow,
            workflowNodes: state.workflowNodes,
        }))
    );
    const {
        rootClusterElementNodeData,
        setShowWorkflowCodeEditorSheet,
        setShowWorkflowConnectionsSheet,
        setShowWorkflowInputsSheet,
        setShowWorkflowOutputsSheet,
    } = useWorkflowEditorStore(
        useShallow((state) => ({
            rootClusterElementNodeData: state.rootClusterElementNodeData,
            setShowWorkflowCodeEditorSheet: state.setShowWorkflowCodeEditorSheet,
            setShowWorkflowConnectionsSheet: state.setShowWorkflowConnectionsSheet,
            setShowWorkflowInputsSheet: state.setShowWorkflowInputsSheet,
            setShowWorkflowOutputsSheet: state.setShowWorkflowOutputsSheet,
        }))
    );
    const {currentNode, setWorkflowNodeDetailsPanelOpen, workflowNodeDetailsPanelOpen} =
        useWorkflowNodeDetailsPanelStore(
            useShallow((state) => ({
                currentNode: state.currentNode,
                setWorkflowNodeDetailsPanelOpen: state.setWorkflowNodeDetailsPanelOpen,
                workflowNodeDetailsPanelOpen: state.workflowNodeDetailsPanelOpen,
            }))
        );
    const setWorkflowTestChatPanelOpen = useWorkflowTestChatStore((state) => state.setWorkflowTestChatPanelOpen);

    // isLoading stays false once the query errors: a workflow without a test configuration yet errors, and that
    // must read as "nothing assigned", not as loading.
    const {data: workflowTestConfiguration, isLoading: workflowTestConfigurationLoading} =
        useGetWorkflowTestConfigurationQuery({
            environmentId: currentEnvironmentId,
            workflowId: workflow.id!,
        });

    const testConfigurationDisabled = useMemo(() => {
        const noInputs = (workflow?.inputs ?? []).length === 0;

        const noConnections =
            [...(workflow?.triggers ?? []), ...(workflow?.tasks ?? [])].flatMap(
                (operation) => operation.connections ?? []
            ).length === 0;

        return noInputs && noConnections;
    }, [workflow]);

    const {
        automationProjectId,
        codeWorkflow,
        codeWorkflowLanguage,
        connectedUserWorkflowUuid,
        useGetComponentDefinitionsQuery,
    } = useWorkflowEditor();
    const {integrationId, projectId} = useParams();

    const embeddedAutomationEditorMatch = useMatch(EMBEDDED_AUTOMATION_EDITOR_PATH);

    const componentDefinitionsQueryParameters: object = {
        actionDefinitions: true,
        clusterElementDefinitions: true,
        include: includeComponents,
        triggerDefinitions: true,
    };

    const {
        data: componentDefinitions,
        error: componentsError,
        isLoading: componentsIsLoading,
    } = useGetComponentDefinitionsQuery!(componentDefinitionsQueryParameters);

    const {
        data: taskDispatcherDefinitions,
        error: taskDispatcherDefinitionsError,
        isLoading: taskDispatcherDefinitionsLoading,
    } = useGetTaskDispatcherDefinitionsQuery();

    const currentNodeName = currentNode?.workflowNodeName ?? currentNode?.name;

    const graphTransitionEditorOpen = !!currentNode?.dataPillAnchorNodeName;

    const shouldFetchPreviousWorkflowNodeOutputs =
        (dataPillPanelOpen || workflowNodeDetailsPanelOpen || graphTransitionEditorOpen) &&
        !!workflowNodes?.length &&
        !!currentNode &&
        !!currentNodeName;

    const {data: workflowNodeOutputs, isPending: isWorkflowNodeOutputsPending} = useGetPreviousWorkflowNodeOutputsQuery(
        {
            environmentId: currentEnvironmentId,
            id: workflow.id!,
            lastWorkflowNodeName: currentNode?.clusterElementType
                ? rootClusterElementNodeData?.workflowNodeName
                : currentNodeName,
        },
        shouldFetchPreviousWorkflowNodeOutputs
    );

    const workflowNodeOutputsForFilter = shouldFetchPreviousWorkflowNodeOutputs ? workflowNodeOutputs : undefined;

    let filteredWorkflowNodeOutputs;
    let previousComponentDefinitions: ComponentDefinitionBasic[] = [];

    if (workflowNodeOutputsForFilter && componentDefinitions) {
        const filteredNodeOutputs = filterWorkflowNodeOutputs(
            workflowNodeOutputsForFilter,
            componentDefinitions,
            taskDispatcherDefinitions ?? []
        );

        filteredWorkflowNodeOutputs = filteredNodeOutputs.outputs;
        previousComponentDefinitions = filteredNodeOutputs.definitions;
    }

    const handleComponentsAndFlowControlsClick = () => {
        setIssuesSidebarOpen(false);
        setWorkflowNodeDetailsPanelOpen(false);
        setWorkflowTestChatPanelOpen(false);
        setRightSidebarOpen(!rightSidebarOpen);
    };

    const handleWorkflowIssuesClick = () => {
        if (issuesSidebarOpen) {
            setIssuesSidebarOpen(false);

            return;
        }

        openIssuesSidebar();
    };

    const handleCopilotClick = () => {
        const {context: currentContext} = useCopilotStore.getState();

        const isCodeWorkflow = codeWorkflow === true && !!codeWorkflowLanguage;

        const source = connectedUserWorkflowUuid
            ? Source.WORKFLOW_BUILDER_EMBEDDED
            : integrationId
              ? isCodeWorkflow
                  ? Source.CODE_WORKFLOW_EMBEDDED
                  : Source.WORKFLOW_EDITOR_EMBEDDED
              : embeddedAutomationEditorMatch
                ? isCodeWorkflow
                    ? Source.CODE_WORKFLOW_EMBEDDED_AUTOMATION
                    : Source.WORKFLOW_EDITOR_EMBEDDED_AUTOMATION
                : isCodeWorkflow
                  ? Source.CODE_WORKFLOW
                  : Source.WORKFLOW_EDITOR;

        const keepMode = isWorkflowEditorSource(source)
            ? isWorkflowEditorSource(currentContext.source)
            : currentContext.source === source;

        setContext({
            ...currentContext,
            mode: keepMode ? currentContext.mode : MODE.ASK,
            parameters: connectedUserWorkflowUuid
                ? {workflowUuid: connectedUserWorkflowUuid}
                : {
                      ...(integrationId ? {integrationId} : {}),
                      ...(isCodeWorkflow ? {language: codeWorkflowLanguage} : {}),
                      ...(isCodeWorkflow && embeddedAutomationEditorMatch && automationProjectId
                          ? {automationProjectId}
                          : {}),
                      ...(isCodeWorkflow && !integrationId && !embeddedAutomationEditorMatch && projectId
                          ? {projectId}
                          : {}),
                  },
            source,
        });

        if (!copilotPanelOpen) {
            setCopilotPanelOpen(!copilotPanelOpen);
        }
    };

    const handleWorkflowCodeEditorClick = () => setShowWorkflowCodeEditorSheet(true);

    const handleWorkflowConnectionsClick = () => setShowWorkflowConnectionsSheet(true);

    const handleWorkflowInputsClick = () => setShowWorkflowInputsSheet(true);

    const handleWorkflowOutputsClick = () => setShowWorkflowOutputsSheet(true);

    useEffect(() => {
        if (componentDefinitions) {
            useWorkflowDataStore.getState().setComponentDefinitions(componentDefinitions);
        }
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [componentDefinitions?.length]);

    useEffect(() => {
        if (taskDispatcherDefinitions) {
            useWorkflowDataStore.getState().setTaskDispatcherDefinitions(taskDispatcherDefinitions);
        }
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [taskDispatcherDefinitions?.length]);

    return {
        componentDefinitions,
        componentsError,
        componentsIsLoading,
        filteredWorkflowNodeOutputs,
        handleComponentsAndFlowControlsClick,
        handleCopilotClick,
        handleWorkflowCodeEditorClick,
        handleWorkflowConnectionsClick,
        handleWorkflowInputsClick,
        handleWorkflowIssuesClick,
        handleWorkflowOutputsClick,
        isWorkflowNodeOutputsPending,
        previousComponentDefinitions,
        taskDispatcherDefinitions,
        taskDispatcherDefinitionsError,
        taskDispatcherDefinitionsLoading,
        testConfigurationDisabled,
        workflowTestConfiguration,
        workflowTestConfigurationLoading,
    };
};
