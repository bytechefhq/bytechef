import {Background, BackgroundVariant, ReactFlow, ReactFlowProvider, type Viewport} from '@xyflow/react';

import '@xyflow/react/dist/style.css';
import {CANVAS_BACKGROUND_COLOR, DEFAULT_CLUSTER_ELEMENT_CANVAS_ZOOM} from '@/shared/constants';
import {useCallback, useEffect, useState} from 'react';
import {useShallow} from 'zustand/react/shallow';

import GraphConnectionLine from '../../workflow-editor/edges/GraphConnectionLine';
import useAgentConnections from '../hooks/useAgentConnections';
import useClusterElementsWorkflowEditor from '../hooks/useClusterElementsWorkflowEditor';
import useClusterElementsDataStore from '../stores/useClusterElementsDataStore';
import ClusterElementsWorkflowEditorToolbar from './ClusterElementsWorkflowEditorToolbar';

const SETTLE_DELAY = 350;

const getClusterElementsNodes = () => useClusterElementsDataStore.getState().nodes;

const ClusterElementsWorkflowEditor = () => {
    const [canvasReady, setCanvasReady] = useState(false);

    const {nodesLocked, onEdgesChange, setCanvasZoom, setNodesLocked} = useClusterElementsDataStore(
        useShallow((state) => ({
            nodesLocked: state.nodesLocked,
            onEdgesChange: state.onEdgesChange,
            setCanvasZoom: state.setCanvasZoom,
            setNodesLocked: state.setNodesLocked,
        }))
    );

    const {
        clusterElementsEdgeTypes,
        clusterElementsNodeTypes,
        edges,
        handleNodesChange,
        handleResetLayout,
        nodes,
        updateWorkflowMutation,
    } = useClusterElementsWorkflowEditor();

    const {handleConnect, isValidConnection} = useAgentConnections({
        getNodes: getClusterElementsNodes,
        updateWorkflowMutation,
    });

    const handleViewportChange = useCallback(
        (viewport: Viewport) => {
            setCanvasZoom(viewport.zoom);
        },
        [setCanvasZoom]
    );

    // Mount ReactFlow only after the hosting dialog's open transition settles. ReactFlow measures
    // handle positions once on mount; mounting it into a not-yet-settled layout caches wrong bounds
    // and renders edges non-vertical until a later remeasure corrects them (a visible snap on reopen).
    useEffect(() => {
        const timeoutId = setTimeout(() => setCanvasReady(true), SETTLE_DELAY);

        return () => clearTimeout(timeoutId);
    }, []);

    useEffect(() => {
        setNodesLocked(true);
    }, [setNodesLocked]);

    if (!canvasReady) {
        return <div className="size-full" />;
    }

    return (
        <div className="size-full">
            <ReactFlowProvider>
                <ReactFlow
                    defaultViewport={{x: 0, y: 0, zoom: DEFAULT_CLUSTER_ELEMENT_CANVAS_ZOOM}}
                    edgeTypes={clusterElementsEdgeTypes}
                    edges={edges}
                    isValidConnection={isValidConnection}
                    maxZoom={1}
                    minZoom={0.001}
                    nodeTypes={clusterElementsNodeTypes}
                    nodes={nodes}
                    nodesConnectable={false}
                    nodesDraggable={!nodesLocked}
                    onConnect={handleConnect}
                    onEdgesChange={onEdgesChange}
                    onNodesChange={handleNodesChange}
                    onViewportChange={handleViewportChange}
                    panOnDrag
                    panOnScroll
                    proOptions={{hideAttribution: true}}
                    zoomOnDoubleClick={false}
                    zoomOnScroll={false}
                >
                    <Background color={CANVAS_BACKGROUND_COLOR} size={2} variant={BackgroundVariant.Dots} />

                    <GraphConnectionLine />

                    <ClusterElementsWorkflowEditorToolbar onResetLayout={handleResetLayout} />
                </ReactFlow>
            </ReactFlowProvider>
        </div>
    );
};

export default ClusterElementsWorkflowEditor;
