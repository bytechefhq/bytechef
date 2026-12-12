import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {ButtonGroup} from '@/components/ui/button-group';
import {useUserGuidingLauncher} from '@/hooks/useUserGuiding';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import {Panel, useReactFlow} from '@xyflow/react';
import {
    ArrowRightIcon,
    BrushCleaningIcon,
    EyeOffIcon,
    FocusIcon,
    InfoIcon,
    LockIcon,
    LockOpenIcon,
    RedoIcon,
    StickyNoteIcon,
    UndoIcon,
    ZoomInIcon,
    ZoomOutIcon,
} from 'lucide-react';
import {useCallback} from 'react';
import {useShallow} from 'zustand/react/shallow';

import {useRegisterWorkflowCanvasCommands} from '../hooks/useRegisterWorkflowCanvasCommands';
import useWorkflowUndoRedo from '../hooks/useWorkflowUndoRedo';
import {useWorkflowEditor} from '../providers/workflowEditorProvider';
import useLayoutDirectionStore from '../stores/useLayoutDirectionStore';
import useWorkflowEditorStore from '../stores/useWorkflowEditorStore';
import getWorkflowTaskCount from '../utils/getWorkflowTaskCount';
import {saveLayoutDirection} from '../utils/layoutDirectionDefinitionUtils';
import WorkflowTestStatusLegend from './WorkflowTestStatusLegend';

interface WorkflowEditorToolbarPropsI {
    enableUndoRedo?: boolean;
    onAddStickyNote?: () => void;
    readOnly?: boolean;
    registerCommands?: boolean;
}

const WorkflowEditorToolbar = ({
    enableUndoRedo = false,
    onAddStickyNote,
    readOnly = false,
    registerCommands = false,
}: WorkflowEditorToolbarPropsI) => {
    const nodes = useWorkflowDataStore((state) => state.nodes);

    const {layoutDirection, setLayoutDirection} = useLayoutDirectionStore(
        useShallow((state) => ({
            layoutDirection: state.layoutDirection,
            setLayoutDirection: state.setLayoutDirection,
        }))
    );

    const {nodesLocked, setNodesLocked, setResetWorkflowLayout} = useWorkflowEditorStore(
        useShallow((state) => ({
            nodesLocked: state.nodesLocked,
            setNodesLocked: state.setNodesLocked,
            setResetWorkflowLayout: state.setResetWorkflowLayout,
        }))
    );

    const {fitView, zoomIn, zoomOut} = useReactFlow();
    const {canRedo, canUndo, handleRedo, handleUndo} = useWorkflowUndoRedo();
    const {updateWorkflowMutation} = useWorkflowEditor();
    const userGuidingLauncher = useUserGuidingLauncher();

    const taskCount = getWorkflowTaskCount(nodes);

    const layoutDirectionLabel = layoutDirection === 'TB' ? 'Switch to horizontal layout' : 'Switch to vertical layout';

    const handleZoomIn = useCallback(() => zoomIn({duration: 300}), [zoomIn]);

    const handleZoomOut = useCallback(() => zoomOut({duration: 300}), [zoomOut]);

    const handleFitView = useCallback(() => {
        void fitView({
            duration: 500,
            minZoom: 0.2,
            padding: {bottom: '16px', left: '16px', right: '16px', top: '64px'},
        });
    }, [fitView]);

    const handleToggleLayout = useCallback(() => {
        const nextLayoutDirection = layoutDirection === 'TB' ? 'LR' : 'TB';

        setLayoutDirection(nextLayoutDirection);

        if (!readOnly && updateWorkflowMutation) {
            saveLayoutDirection({layoutDirection: nextLayoutDirection, updateWorkflowMutation});
        }
    }, [layoutDirection, readOnly, setLayoutDirection, updateWorkflowMutation]);

    const handleClear = useCallback(() => {
        setResetWorkflowLayout(true);
    }, [setResetWorkflowLayout]);

    const handleToggleLock = useCallback(() => {
        setNodesLocked(!nodesLocked);
    }, [nodesLocked, setNodesLocked]);

    useRegisterWorkflowCanvasCommands({
        canRedo,
        canUndo,
        enableUndoRedo,
        enabled: registerCommands,
        onAddNote: onAddStickyNote,
        onFitView: handleFitView,
        onRedo: handleRedo,
        onUndo: handleUndo,
        onZoomIn: handleZoomIn,
        onZoomOut: handleZoomOut,
    });

    return (
        <>
            <Panel className="m-2 mb-3" position="bottom-left">
                <div className="flex items-start gap-2" style={{minWidth: 'max-content', overflowX: 'auto'}}>
                    <div className="flex items-center gap-1 rounded-md bg-surface-neutral-secondary px-3 py-[10px]">
                        <span className="text-xs font-medium whitespace-nowrap text-content-neutral-primary">
                            {taskCount} tasks
                        </span>

                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Button
                                    className="size-auto cursor-default rounded p-0 hover:bg-transparent active:bg-transparent"
                                    icon={<InfoIcon className="text-content-neutral-primary" />}
                                    size="iconXs"
                                    variant="ghost"
                                />
                            </TooltipTrigger>

                            <TooltipContent
                                className="rounded-lg bg-surface-tooltip text-content-onsurface-primary"
                                side="top"
                            >
                                Number of tasks executed per workflow run.
                            </TooltipContent>
                        </Tooltip>
                    </div>

                    <ButtonGroup>
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Button icon={<ZoomInIcon />} onClick={handleZoomIn} size="icon" variant="outline" />
                            </TooltipTrigger>

                            <TooltipContent
                                className="rounded-lg bg-surface-tooltip text-content-onsurface-primary"
                                side="top"
                            >
                                Zoom in
                            </TooltipContent>
                        </Tooltip>

                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Button icon={<ZoomOutIcon />} onClick={handleZoomOut} size="icon" variant="outline" />
                            </TooltipTrigger>

                            <TooltipContent
                                className="rounded-lg bg-surface-tooltip text-content-onsurface-primary"
                                side="top"
                            >
                                Zoom out
                            </TooltipContent>
                        </Tooltip>

                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Button icon={<FocusIcon />} onClick={handleFitView} size="icon" variant="outline" />
                            </TooltipTrigger>

                            <TooltipContent
                                className="rounded-lg bg-surface-tooltip text-content-onsurface-primary"
                                side="top"
                            >
                                Fit to screen
                            </TooltipContent>
                        </Tooltip>

                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Button
                                    aria-label={layoutDirectionLabel}
                                    icon={
                                        <ArrowRightIcon
                                            className="text-content-neutral-primary transition-transform duration-200"
                                            style={layoutDirection === 'LR' ? {transform: 'rotate(90deg)'} : undefined}
                                        />
                                    }
                                    onClick={handleToggleLayout}
                                    size="icon"
                                    variant="outline"
                                />
                            </TooltipTrigger>

                            <TooltipContent
                                className="rounded-lg bg-surface-tooltip text-content-onsurface-primary"
                                side="top"
                            >
                                {layoutDirectionLabel}
                            </TooltipContent>
                        </Tooltip>

                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Button
                                    aria-label="Reset layout"
                                    disabled={readOnly}
                                    icon={<BrushCleaningIcon />}
                                    onClick={handleClear}
                                    size="icon"
                                    variant="outline"
                                />
                            </TooltipTrigger>

                            <TooltipContent className="rounded-lg bg-surface-tooltip text-content-ontooltip" side="top">
                                Reset layout
                            </TooltipContent>
                        </Tooltip>

                        {!readOnly && onAddStickyNote && (
                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <Button
                                        aria-label="Add note"
                                        icon={<StickyNoteIcon />}
                                        onClick={onAddStickyNote}
                                        size="icon"
                                        variant="outline"
                                    />
                                </TooltipTrigger>

                                <TooltipContent
                                    className="rounded-lg bg-surface-tooltip text-content-onsurface-primary"
                                    side="top"
                                >
                                    Add note
                                </TooltipContent>
                            </Tooltip>
                        )}

                        {!readOnly && (
                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <button
                                        aria-label={nodesLocked ? 'Unlock node movement' : 'Lock node movement'}
                                        className="flex size-9 items-center justify-center rounded-md border border-stroke-neutral-secondary bg-surface-neutral-primary hover:bg-slate-50 active:bg-surface-neutral-secondary"
                                        onClick={handleToggleLock}
                                    >
                                        {nodesLocked ? (
                                            <LockIcon className="size-4 text-content-neutral-primary" />
                                        ) : (
                                            <LockOpenIcon className="size-4 text-content-neutral-primary" />
                                        )}
                                    </button>
                                </TooltipTrigger>

                                <TooltipContent
                                    className="rounded-lg bg-surface-tooltip text-content-onsurface-primary"
                                    side="top"
                                >
                                    {nodesLocked ? 'Unlock node movement' : 'Lock node movement'}
                                </TooltipContent>
                            </Tooltip>
                        )}

                        {userGuidingLauncher.available && !userGuidingLauncher.launcherHidden && (
                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <Button
                                        aria-label="Hide guide"
                                        icon={<EyeOffIcon />}
                                        onClick={userGuidingLauncher.hideLauncher}
                                        size="icon"
                                        variant="outline"
                                    />
                                </TooltipTrigger>

                                <TooltipContent
                                    className="rounded-lg bg-surface-tooltip text-content-onsurface-primary"
                                    side="top"
                                >
                                    Hide guide (show it again from Help & Feedback)
                                </TooltipContent>
                            </Tooltip>
                        )}
                    </ButtonGroup>

                    {enableUndoRedo && !readOnly && (
                        <ButtonGroup>
                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <Button
                                        disabled={!canUndo}
                                        icon={<UndoIcon />}
                                        onClick={handleUndo}
                                        size="icon"
                                        variant="outline"
                                    />
                                </TooltipTrigger>

                                <TooltipContent
                                    className="rounded-lg bg-surface-tooltip text-content-onsurface-primary"
                                    side="top"
                                >
                                    Undo
                                </TooltipContent>
                            </Tooltip>

                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <Button
                                        disabled={!canRedo}
                                        icon={<RedoIcon />}
                                        onClick={handleRedo}
                                        size="icon"
                                        variant="outline"
                                    />
                                </TooltipTrigger>

                                <TooltipContent
                                    className="rounded-lg bg-surface-tooltip text-content-onsurface-primary"
                                    side="top"
                                >
                                    Redo
                                </TooltipContent>
                            </Tooltip>
                        </ButtonGroup>
                    )}

                    <WorkflowTestStatusLegend />
                </div>
            </Panel>
        </>
    );
};

export default WorkflowEditorToolbar;
