import '@xyflow/react/dist/base.css';
import GraphTransitionEditorLayer from '@/pages/platform/workflow-editor/components/properties/graph/GraphTransitionEditorLayer';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import {CANVAS_BACKGROUND_COLOR, CANVAS_TOP_OFFSET, LayoutDirectionType} from '@/shared/constants';
import {
    ComponentDefinitionBasic,
    TaskDispatcherDefinitionBasic,
    Workflow,
} from '@/shared/middleware/platform/configuration';
import {
    Background,
    BackgroundVariant,
    ConnectionMode,
    ReactFlow,
    useNodesInitialized,
    useReactFlow,
    useStore,
} from '@xyflow/react';
import {useEffect, useMemo} from 'react';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/react/shallow';

import GraphConnectionLine from '../edges/GraphConnectionLine';
import orderExecutedTriggerFanInEdgesLast from '../edges/orderExecutedTriggerFanInEdgesLast';
import useDisabledTaskNames from '../hooks/useDisabledTaskNames';
import {useRegisterWorkflowNodeCommands} from '../hooks/useRegisterWorkflowNodeCommands';
import useWorkflowEditorCanvas from '../hooks/useWorkflowEditorCanvas';
import useWorkflowTestNodeStates from '../hooks/useWorkflowTestNodeStates';
import {WorkflowEditorReadOnlyContext, useWorkflowEditorReadOnly} from '../providers/workflowEditorReadOnlyContext';
import useLayoutDirectionStore from '../stores/useLayoutDirectionStore';
import useWorkflowEditorStore from '../stores/useWorkflowEditorStore';
import {getAxisCenteredViewport} from '../utils/axisCenteredViewportUtils';
import FitViewOnWorkflowChange from './FitViewOnWorkflowChange';
import NodeActionsHint from './NodeActionsHint';
import WorkflowEditorToolbar from './WorkflowEditorToolbar';
import WorkflowIssuesNote from './WorkflowIssuesNote';

type ConditionalWorkflowEditorPropsType =
    | {
          readOnlyLayoutDirection?: LayoutDirectionType;
          readOnlyWorkflow?: Workflow;
          parentId?: never;
          parentType?: never;
      }
    | {
          readOnlyLayoutDirection?: never;
          readOnlyWorkflow?: never;
      };

type WorkflowEditorPropsType = {
    className?: string;
    componentDefinitions: ComponentDefinitionBasic[];
    customCanvasWidth?: number;
    enableUndoRedo?: boolean;
    fitViewOnLoad?: boolean;
    fitViewOnWorkflowChange?: boolean;
    leftSidebarOpen?: boolean;
    onFitView?: () => void;
    preview?: boolean;
    registerCommands?: boolean;
    taskDispatcherDefinitions: TaskDispatcherDefinitionBasic[];
};

const CANVAS_DEFAULT_VIEWPORT = {x: 0, y: CANVAS_TOP_OFFSET, zoom: 1};

const FIT_VIEW_OPTIONS = {maxZoom: 1, minZoom: 0.1, padding: 0.15};

const TRIGGER_NODE_HALF_WIDTH = 72 / 2;

const WorkflowEditor = ({
    className,
    componentDefinitions,
    customCanvasWidth,
    enableUndoRedo,
    fitViewOnLoad,
    fitViewOnWorkflowChange,
    leftSidebarOpen,
    onFitView,
    preview,
    readOnlyLayoutDirection,
    readOnlyWorkflow,
    registerCommands = false,
    taskDispatcherDefinitions,
}: WorkflowEditorPropsType & ConditionalWorkflowEditorPropsType) => {
    const fitsViewOnLoad = fitViewOnLoad || preview;

    const {fitView, getNodesBounds, setViewport} = useReactFlow();
    const nodesInitialized = useNodesInitialized();
    const flowHeight = useStore((state) => state.height);
    const flowWidth = useStore((state) => state.width);
    const layoutDirection = useLayoutDirectionStore((state) => state.layoutDirection);
    const {edges, nodes, onEdgesChange} = useWorkflowDataStore(
        useShallow((state) => ({
            edges: state.edges,
            nodes: state.nodes,
            onEdgesChange: state.onEdgesChange,
        }))
    );

    const {nodesLocked, setNodesLocked} = useWorkflowEditorStore(
        useShallow((state) => ({
            nodesLocked: state.nodesLocked,
            setNodesLocked: state.setNodesLocked,
        }))
    );

    const inheritedReadOnly = useWorkflowEditorReadOnly();

    const {
        edgeTypes,
        handleAddStickyNote,
        handleConnect,
        handleConnectEnd,
        handleNodeDragStart,
        handleNodeDragStop,
        handleNodesChange,
        handleReconnect,
        handleTransitionDeleteKeyDown,
        isValidConnection,
        nodeTypes,
        onDragOver,
        onDrop,
    } = useWorkflowEditorCanvas({
        componentDefinitions,
        customCanvasWidth,
        fitViewOnLoad: fitsViewOnLoad,
        fitViewOnWorkflowChange,
        leftSidebarOpen,
        readOnlyLayoutDirection,
        readOnlyWorkflow,
        taskDispatcherDefinitions,
    });

    useRegisterWorkflowNodeCommands(registerCommands && !inheritedReadOnly);

    const disabledTaskNames = useDisabledTaskNames();
    const workflowTestNodeStates = useWorkflowTestNodeStates();

    const renderedEdges = useMemo(
        () => orderExecutedTriggerFanInEdgesLast({disabledTaskNames, edges, nodes, workflowTestNodeStates}),
        [disabledTaskNames, edges, nodes, workflowTestNodeStates]
    );

    const readOnly = !!readOnlyWorkflow || inheritedReadOnly;

    useEffect(() => {
        if (!fitsViewOnLoad || !nodesInitialized || !flowWidth || !flowHeight) {
            return;
        }

        const triggerNode = nodes[0];

        if (layoutDirection === 'TB' && triggerNode) {
            void setViewport(
                getAxisCenteredViewport({
                    ...FIT_VIEW_OPTIONS,
                    axisX: triggerNode.position.x + TRIGGER_NODE_HALF_WIDTH,
                    bounds: getNodesBounds(nodes),
                    flowHeight,
                    flowWidth,
                }),
                {duration: 0}
            );
        } else {
            void fitView({...FIT_VIEW_OPTIONS, duration: 0});
        }

        onFitView?.();
    }, [
        fitsViewOnLoad,
        fitView,
        flowHeight,
        flowWidth,
        getNodesBounds,
        layoutDirection,
        nodes,
        nodesInitialized,
        onFitView,
        setViewport,
    ]);

    useEffect(() => {
        setNodesLocked(true);
    }, [setNodesLocked]);

    useEffect(() => {
        if (readOnly) {
            return;
        }

        document.addEventListener('keydown', handleTransitionDeleteKeyDown);

        return () => document.removeEventListener('keydown', handleTransitionDeleteKeyDown);
    }, [handleTransitionDeleteKeyDown, readOnly]);

    return (
        <WorkflowEditorReadOnlyContext.Provider value={readOnly}>
            <div className={twMerge('flex h-full flex-1 flex-col rounded-lg bg-background', className)}>
                <ReactFlow
                    connectionMode={ConnectionMode.Strict}
                    defaultViewport={CANVAS_DEFAULT_VIEWPORT}
                    deleteKeyCode={null}
                    edgeTypes={edgeTypes}
                    edges={renderedEdges}
                    edgesReconnectable={false}
                    isValidConnection={isValidConnection}
                    maxZoom={1.5}
                    minZoom={0.001}
                    nodeTypes={nodeTypes}
                    nodes={nodes}
                    nodesConnectable={false}
                    nodesDraggable={!readOnly && !nodesLocked}
                    onConnect={readOnly ? undefined : handleConnect}
                    onConnectEnd={readOnly ? undefined : handleConnectEnd}
                    onDragOver={readOnly ? undefined : onDragOver}
                    onDrop={readOnly ? undefined : onDrop}
                    onEdgesChange={onEdgesChange}
                    onNodeDragStart={handleNodeDragStart}
                    onNodeDragStop={handleNodeDragStop}
                    onNodesChange={handleNodesChange}
                    onReconnect={readOnly ? undefined : handleReconnect}
                    panActivationKeyCode={null}
                    panOnDrag={!preview}
                    panOnScroll={!preview}
                    proOptions={{hideAttribution: true}}
                    zoomOnDoubleClick={false}
                    zoomOnPinch={!preview}
                    zoomOnScroll={false}
                >
                    <Background color={CANVAS_BACKGROUND_COLOR} size={2} variant={BackgroundVariant.Dots} />

                    {!readOnly && <GraphTransitionEditorLayer />}

                    <GraphConnectionLine />

                    {fitViewOnWorkflowChange && <FitViewOnWorkflowChange customCanvasWidth={customCanvasWidth} />}

                    {!readOnly && nodes.length > 0 && <WorkflowIssuesNote fallback={<NodeActionsHint />} />}

                    {!preview && (
                        <WorkflowEditorToolbar
                            enableUndoRedo={enableUndoRedo}
                            onAddStickyNote={readOnly ? undefined : handleAddStickyNote}
                            readOnly={readOnly}
                            registerCommands={registerCommands}
                        />
                    )}
                </ReactFlow>
            </div>
        </WorkflowEditorReadOnlyContext.Provider>
    );
};

export default WorkflowEditor;
