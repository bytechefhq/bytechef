import Button from '@/components/Button/Button';
import {ChevronDownIcon, ChevronUpIcon, ComponentIcon, Maximize2Icon, Minimize2Icon} from 'lucide-react';
import {
    type KeyboardEvent,
    type PointerEvent,
    useEffect,
    useId,
    useLayoutEffect,
    useMemo,
    useRef,
    useState,
} from 'react';
import InlineSVG from 'react-inlinesvg';
import {twMerge} from 'tailwind-merge';

import useStepDetails from '../hooks/useStepDetails';
import useStepsMotion from '../hooks/useStepsMotion';
import {type ComponentDefinitionsByNameType} from '../types';
import {type WorkflowStepsI} from '../utils/workflowSteps';
import {type StepNodeI, type StepsLayoutI, getPathEdgeIndexes, getStepsLayout} from '../utils/workflowStepsLayout';
import WorkflowStepApps from './WorkflowStepApps';
import WorkflowStepDetails from './WorkflowStepDetails';

const CANVAS_BACKGROUND_CLASS_NAME =
    'bg-surface-popover-canvas bg-[radial-gradient(hsl(var(--content-canvas_dot))_1px,transparent_1.2px)] bg-[size:20px_20px]';

const CANVAS_PADDING = 24;
/** Lets the last steps scroll out from under the controls in the corner. */
const CONTROLS_SPACE = 44;
const MAX_TOP_SPACE = 56;
/** Marks where data leaves one step and reaches another. */
const DATA_DOT_CLASS_NAME = 'absolute left-1/2 size-2 -translate-x-1/2 rounded-full bg-stroke-brand-focus';

const MIN_DRAG_DISTANCE = 4;
const MIN_FITTED_ZOOM = 0.05;
const MIN_ZOOM = 0.86;

const NO_MATCHED_OPERATION_TYPES = new Set<string>();
const NO_MATCHED_STEPS: never[] = [];

const NARROW_STEP_WIDTH = 172;
const STEP_WIDTH = 228;

interface DragStartI {
    dragging: boolean;
    left: number;
    top: number;
    x: number;
    y: number;
}

interface WorkflowStepsCanvasProps {
    componentDefinitionsByName: ComponentDefinitionsByNameType;
    label: string;
    /** The operations a search matched; the steps that run them stand out. */
    matchedOperationTypes?: Set<string>;
    /** Called when the user leaves the drawing with the keyboard. */
    onLeave?: () => void;
    taskDispatcherDefinitionsByName: ComponentDefinitionsByNameType;
    workflowSteps: WorkflowStepsI;
}

const WorkflowStepsCanvas = ({
    componentDefinitionsByName,
    label,
    matchedOperationTypes = NO_MATCHED_OPERATION_TYPES,
    onLeave,
    taskDispatcherDefinitionsByName,
    workflowSteps,
}: WorkflowStepsCanvasProps) => {
    const [canvasSize, setCanvasSize] = useState({height: 0, width: 0});
    const [drawing, setDrawing] = useState({id: 0, workflowSteps});
    // Both belong to the drawing they were chosen for, so another workflow starts without them.
    const [fittedSteps, setFittedSteps] = useState<WorkflowStepsI | undefined>();
    const [matchChoice, setMatchChoice] = useState<{index: number; matchedNodes: StepNodeI[]} | undefined>();

    const canvasRef = useRef<HTMLDivElement>(null);
    const dragStartRef = useRef<DragStartI | undefined>(undefined);
    const edgeElementsRef = useRef<(SVGPathElement | null)[]>([]);
    const labelElementsRef = useRef<(HTMLElement | null)[]>([]);
    const scrolledDrawingIdRef = useRef<number | undefined>(undefined);
    const stepElementsRef = useRef<(HTMLElement | null)[]>([]);
    const worldRef = useRef<HTMLDivElement>(null);

    const drawingId = drawing.workflowSteps === workflowSteps ? drawing.id : drawing.id + 1;

    // Another workflow gets elements of its own, so none of its steps can look like one that moved over.
    if (drawingId !== drawing.id) {
        setDrawing({id: drawingId, workflowSteps});
    }

    const detailsId = useId();

    const {close, closeSoon, keepOpen, open, openSoon, openedIndex} = useStepDetails(drawingId);

    const wideLayout = useMemo(() => getStepsLayout(workflowSteps, STEP_WIDTH), [workflowSteps]);
    const narrowLayout = useMemo(() => getStepsLayout(workflowSteps, NARROW_STEP_WIDTH), [workflowSteps]);

    const fitsWidth = ({width}: StepsLayoutI) => width * MIN_ZOOM <= canvasSize.width - CANVAS_PADDING * 2;

    // Narrow steps cut their titles, so they are only worth it when they spare the user the scrolling.
    const layout = !fitsWidth(wideLayout) && fitsWidth(narrowLayout) ? narrowLayout : wideLayout;

    const openedStep = openedIndex === undefined ? undefined : layout.nodes[openedIndex]?.step;
    const openedStepElement = openedIndex === undefined ? undefined : stepElementsRef.current[openedIndex];

    const sourceIndexes = useMemo(
        () =>
            (openedStep?.sourceNames ?? [])
                .map((sourceName) => layout.nodes.findIndex(({step}) => step.name === sourceName))
                .filter((nodeIndex) => nodeIndex >= 0),
        [layout, openedStep]
    );

    /** The connections that lead from the steps the opened one gets its data from. */
    const dataEdgeIndexes = useMemo(
        () =>
            new Set(
                openedIndex === undefined
                    ? []
                    : sourceIndexes.flatMap((sourceIndex) => getPathEdgeIndexes(layout.edges, sourceIndex, openedIndex))
            ),
        [layout, openedIndex, sourceIndexes]
    );

    // Connections overlap where they leave or join a step; those drawn last are on top.
    const edgeIndexes = layout.edges
        .map((_, edgeIndex) => edgeIndex)
        .sort((first, second) => Number(dataEdgeIndexes.has(first)) - Number(dataEdgeIndexes.has(second)));

    const visible = canvasSize.width > 0;

    const fitted = fittedSteps === workflowSteps;

    const matchedNodes = useMemo(
        () =>
            matchedOperationTypes.size > 0
                ? layout.nodes.filter(({step}) => step.operationTypes.some((type) => matchedOperationTypes.has(type)))
                : NO_MATCHED_STEPS,
        [layout, matchedOperationTypes]
    );

    const matchIndex = matchChoice?.matchedNodes === matchedNodes ? matchChoice.index : 0;

    const currentMatchedNode: StepNodeI | undefined = matchedNodes[matchIndex];

    const view = useMemo(() => {
        const heightZoom = (canvasSize.height - CANVAS_PADDING * 2) / layout.height;
        const widthZoom = (canvasSize.width - CANVAS_PADDING * 2) / layout.width;

        // A workflow that scrolls anyway would only get harder to read if it shrank.
        const getReadableZoom = (zoom: number) => (zoom < MIN_ZOOM ? 1 : zoom);

        const readableZoom = Math.min(1, getReadableZoom(widthZoom), getReadableZoom(heightZoom));
        const fittedZoom = Math.max(MIN_FITTED_ZOOM, Math.min(1, widthZoom, heightZoom));

        const zoom = fitted ? fittedZoom : readableZoom;

        const height = layout.height * zoom;
        const width = layout.width * zoom;

        return {
            contentHeight: height + CANVAS_PADDING * 2 + (zoom === fittedZoom ? 0 : CONTROLS_SPACE),
            contentWidth: width + CANVAS_PADDING * 2,
            exceedsCanvas: fittedZoom < readableZoom,
            left: Math.max(CANVAS_PADDING, (canvasSize.width - width) / 2),
            top: Math.max(CANVAS_PADDING, Math.min(MAX_TOP_SPACE, (canvasSize.height - height) / 2)),
            zoomPercent: zoom * 100,
        };
    }, [canvasSize, fitted, layout]);

    const isMatched = (operationTypes: string[]) => operationTypes.some((type) => matchedOperationTypes.has(type));

    const showMatch = (index: number) => {
        setFittedSteps(undefined);

        setMatchChoice({index: (index + matchedNodes.length) % matchedNodes.length, matchedNodes});
    };

    const handleKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
        // Escape first closes the details of a step.
        if (event.defaultPrevented) {
            return;
        }

        const leavesToTheLeft = event.key === 'ArrowLeft' && event.currentTarget.scrollLeft <= 0;

        if (onLeave && (event.key === 'Escape' || leavesToTheLeft)) {
            event.preventDefault();

            onLeave();
        }
    };

    const handlePointerDown = (event: PointerEvent<HTMLDivElement>) => {
        const canvas = event.currentTarget;
        const {left, top} = canvas.getBoundingClientRect();

        const onScrollbar = event.clientX - left >= canvas.clientWidth || event.clientY - top >= canvas.clientHeight;

        if (event.pointerType !== 'mouse' || event.button !== 0 || onScrollbar) {
            return;
        }

        dragStartRef.current = {
            dragging: false,
            left: canvas.scrollLeft,
            top: canvas.scrollTop,
            x: event.clientX,
            y: event.clientY,
        };
    };

    const handlePointerMove = (event: PointerEvent<HTMLDivElement>) => {
        const canvas = event.currentTarget;
        const dragStart = dragStartRef.current;

        if (!dragStart) {
            return;
        }

        // The button was released outside the canvas, where nothing told about it.
        if (event.buttons === 0) {
            dragStartRef.current = undefined;

            return;
        }

        const distanceX = event.clientX - dragStart.x;
        const distanceY = event.clientY - dragStart.y;

        // Until the pointer moves it can still be a click on a step.
        if (!dragStart.dragging) {
            if (Math.hypot(distanceX, distanceY) < MIN_DRAG_DISTANCE) {
                return;
            }

            dragStart.dragging = true;

            close();

            canvas.setPointerCapture(event.pointerId);
        }

        canvas.scrollTo({behavior: 'instant', left: dragStart.left - distanceX, top: dragStart.top - distanceY});
    };

    const handlePointerEnd = () => {
        dragStartRef.current = undefined;
    };

    useStepsMotion({
        drawingId,
        edgeElementsRef,
        labelElementsRef,
        layout,
        stepElementsRef,
        view,
        visible,
        worldRef,
    });

    useLayoutEffect(() => {
        const canvas = canvasRef.current;

        if (!canvas) {
            return;
        }

        const resizeObserver = new ResizeObserver(() =>
            setCanvasSize({height: canvas.offsetHeight, width: canvas.offsetWidth})
        );

        resizeObserver.observe(canvas);

        setCanvasSize({height: canvas.offsetHeight, width: canvas.offsetWidth});

        return () => resizeObserver.disconnect();
    }, []);

    // Brings the chosen match into view, or the trigger when there is none.
    useEffect(() => {
        const canvas = canvasRef.current;

        if (!canvas || !visible) {
            return;
        }

        const zoom = view.zoomPercent / 100;

        const left = currentMatchedNode
            ? view.left + currentMatchedNode.centerX * zoom - canvasSize.width / 2
            : (view.contentWidth - canvasSize.width) / 2;

        const top = currentMatchedNode
            ? view.top + (currentMatchedNode.y + currentMatchedNode.height / 2) * zoom - canvasSize.height / 2
            : 0;

        const scrolledBefore = scrolledDrawingIdRef.current === drawingId;

        scrolledDrawingIdRef.current = drawingId;

        canvas.scrollTo?.({
            behavior:
                scrolledBefore && !window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'smooth' : 'instant',
            left: Math.max(0, left),
            top: Math.max(0, top),
        });
    }, [canvasSize, currentMatchedNode, drawingId, view, visible]);

    const renderStep = (node: StepNodeI, nodeIndex: number) => {
        const {height, step} = node;

        const icon =
            componentDefinitionsByName[step.componentName]?.icon ??
            taskDispatcherDefinitionsByName[step.componentName]?.icon;

        const matched = isMatched(step.operationTypes);
        const opened = nodeIndex === openedIndex;
        const source = sourceIndexes.includes(nodeIndex);
        const subtitle = step.summary?.text ?? step.subtitle;

        const chosen = matched && matchedNodes.length > 1 && currentMatchedNode === node;

        return (
            <li
                className={twMerge(
                    'absolute top-0 left-0 flex flex-col justify-center gap-1.5 rounded-lg border border-stroke-neutral-tertiary bg-background px-3 shadow-xs will-change-transform',
                    step.disabled && 'border-dashed',
                    matched && 'border-stroke-brand-focus bg-surface-brand-secondary ring-1 ring-stroke-brand-focus',
                    chosen && 'ring-[3px]',
                    source && 'border-stroke-brand-focus',
                    'hover:border-stroke-brand-focus hover:bg-surface-brand-secondary hover:ring-2 hover:ring-stroke-brand-focus',
                    opened &&
                        'border-stroke-brand-focus bg-surface-brand-secondary shadow-md ring-2 ring-stroke-brand-focus'
                )}
                data-matched={matched || undefined}
                data-source={source || undefined}
                key={nodeIndex}
                onPointerEnter={({pointerType}) =>
                    pointerType === 'mouse' && !dragStartRef.current && openSoon(nodeIndex)
                }
                onPointerLeave={({pointerType}) => pointerType === 'mouse' && closeSoon()}
                ref={(element) => {
                    stepElementsRef.current[nodeIndex] = element;
                }}
                style={{height, width: layout.stepWidth}}
            >
                <div className="flex items-center gap-2.5">
                    {icon ? (
                        <InlineSVG
                            className="size-5 flex-none"
                            loader={<ComponentIcon className="size-5 flex-none text-content-neutral-secondary" />}
                            src={icon}
                            title={null}
                        />
                    ) : (
                        <ComponentIcon aria-hidden="true" className="size-5 flex-none text-content-neutral-secondary" />
                    )}

                    <span className="min-w-0">
                        <span
                            className={twMerge(
                                'block truncate text-sm font-medium text-content-neutral-primary',
                                step.disabled && 'text-content-neutral-secondary'
                            )}
                        >
                            {step.title}
                        </span>

                        {(step.disabled || subtitle !== step.title) && (
                            <span className="block truncate text-xs text-content-neutral-secondary">
                                {step.disabled ? `Disabled · ${subtitle}` : subtitle}
                            </span>
                        )}
                    </span>
                </div>

                {step.apps.length > 0 && (
                    <WorkflowStepApps
                        apps={step.apps}
                        componentDefinitionsByName={componentDefinitionsByName}
                        stepWidth={layout.stepWidth}
                    />
                )}

                {source && <span aria-hidden="true" className={twMerge(DATA_DOT_CLASS_NAME, '-bottom-1')} />}

                {opened && dataEdgeIndexes.size > 0 && (
                    <span aria-hidden="true" className={twMerge(DATA_DOT_CLASS_NAME, '-top-1')} />
                )}

                <button
                    aria-describedby={opened ? detailsId : undefined}
                    aria-label={`Details of ${step.title}`}
                    className="absolute inset-0 cursor-[inherit] rounded-lg focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none"
                    onBlur={({relatedTarget}) => {
                        // A click into the details, such as to select text, keeps them open.
                        if (relatedTarget && !document.getElementById(detailsId)?.contains(relatedTarget)) {
                            close();
                        }
                    }}
                    onClick={() => open(nodeIndex)}
                    onFocus={({currentTarget}) => currentTarget.matches(':focus-visible') && open(nodeIndex)}
                    type="button"
                />
            </li>
        );
    };

    return (
        <div className="relative flex min-h-0 flex-1">
            <div
                aria-label={label}
                className={twMerge(
                    'relative min-w-0 flex-1 overflow-auto focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none focus-visible:ring-inset',
                    CANVAS_BACKGROUND_CLASS_NAME,
                    view.exceedsCanvas && !fitted && 'cursor-grab select-none active:cursor-grabbing'
                )}
                data-steps-canvas
                onKeyDown={handleKeyDown}
                onPointerCancel={handlePointerEnd}
                onPointerDown={handlePointerDown}
                onPointerMove={handlePointerMove}
                onPointerUp={handlePointerEnd}
                ref={canvasRef}
                role="region"
                tabIndex={0}
            >
                <div
                    className="relative min-h-full min-w-full overflow-hidden"
                    style={{height: view.contentHeight, width: view.contentWidth}}
                >
                    <div className="absolute top-0 left-0 origin-top-left" key={drawingId} ref={worldRef}>
                        <svg
                            aria-hidden="true"
                            className="absolute top-0 left-0 size-px overflow-visible fill-none stroke-content-neutral-secondary/70 stroke-[1.5]"
                        >
                            {edgeIndexes.map((edgeIndex) => (
                                <path
                                    className={
                                        dataEdgeIndexes.has(edgeIndex)
                                            ? 'stroke-stroke-brand-focus stroke-[2.5]'
                                            : undefined
                                    }
                                    data-highlighted={dataEdgeIndexes.has(edgeIndex) || undefined}
                                    key={edgeIndex}
                                    ref={(element) => {
                                        edgeElementsRef.current[edgeIndex] = element;
                                    }}
                                />
                            ))}
                        </svg>

                        {layout.edges.map(
                            (edge, edgeIndex) =>
                                edge.label && (
                                    <span
                                        aria-hidden="true"
                                        className="absolute top-0 left-0 max-w-32 truncate rounded-full bg-surface-popover-canvas px-1.5 text-xs text-content-neutral-secondary"
                                        key={edgeIndex}
                                        ref={(element) => {
                                            labelElementsRef.current[edgeIndex] = element;
                                        }}
                                    >
                                        {edge.label}
                                    </span>
                                )
                        )}

                        <ol aria-label="Steps">{layout.nodes.map((node, nodeIndex) => renderStep(node, nodeIndex))}</ol>
                    </div>
                </div>
            </div>

            {openedStep && openedStepElement && (
                <WorkflowStepDetails
                    id={detailsId}
                    key={openedIndex}
                    onClose={close}
                    onMouseLeave={closeSoon}
                    onPointerEnter={keepOpen}
                    sourceTitles={sourceIndexes.map((sourceIndex) => layout.nodes[sourceIndex].step.title)}
                    step={openedStep}
                    stepElement={openedStepElement}
                />
            )}

            {(view.exceedsCanvas || matchedNodes.length > 1) && (
                <div className="absolute right-4 bottom-4 flex items-center gap-1 rounded-md border border-stroke-neutral-secondary bg-background p-1 shadow-md">
                    {matchedNodes.length > 1 && (
                        <>
                            <span className="px-2 text-xs text-content-neutral-secondary tabular-nums" role="status">
                                {`${matchIndex + 1} of ${matchedNodes.length} matching steps`}
                            </span>

                            <Button
                                aria-label="Previous matching step"
                                icon={<ChevronUpIcon />}
                                onClick={() => showMatch(matchIndex - 1)}
                                size="iconSm"
                                variant="ghost"
                            />

                            <Button
                                aria-label="Next matching step"
                                icon={<ChevronDownIcon />}
                                onClick={() => showMatch(matchIndex + 1)}
                                size="iconSm"
                                variant="ghost"
                            />
                        </>
                    )}

                    {view.exceedsCanvas && (
                        <Button
                            icon={fitted ? <Maximize2Icon /> : <Minimize2Icon />}
                            label={fitted ? 'Actual size' : 'Fit to view'}
                            onClick={() => setFittedSteps(fitted ? undefined : workflowSteps)}
                            size="sm"
                            variant="ghost"
                        />
                    )}
                </div>
            )}
        </div>
    );
};

export default WorkflowStepsCanvas;
