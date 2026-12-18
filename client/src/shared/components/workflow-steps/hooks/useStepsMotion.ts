import {type RefObject, useCallback, useEffect, useLayoutEffect, useRef} from 'react';

import {type StepsLayoutI, getEdgePath, getLaneStubPath} from '../utils/workflowStepsLayout';

const SPRING_STIFFNESS = 330;
/** Critically damped: steps settle without overshooting. */
const SPRING_DAMPING = 2 * Math.sqrt(SPRING_STIFFNESS);

const FADE_IN_SPEED = 16;
const LANE_LABEL_OFFSET = 14;
const MAX_FRAME_SECONDS = 0.032;
/** How long the lowest steps of a new drawing wait at most before they appear. */
const MAX_WAIT_SECONDS = 0.18;
const RESTING_DISTANCE = 0.08;
const RESTING_SPEED = 1;
const SUBSTEPS_PER_FRAME = 2;
const WAIT_SECONDS_PER_PIXEL = 0.0004;

interface SpringI {
    speed: number;
    value: number;
}

interface StepBodyI {
    opacity: number;
    /** Seconds until the step starts to appear. */
    wait: number;
    x: SpringI;
    y: SpringI;
}

export interface CanvasViewI {
    left: number;
    top: number;
    /** In percent, so it rests at the same thresholds as the positions. */
    zoomPercent: number;
}

interface UseStepsMotionProps {
    /** Identifies the drawn workflow: another one is drawn from scratch instead of moving into place. */
    drawingId: number;
    edgeElementsRef: RefObject<(SVGPathElement | null)[]>;
    labelElementsRef: RefObject<(HTMLElement | null)[]>;
    layout: StepsLayoutI;
    stepElementsRef: RefObject<(HTMLElement | null)[]>;
    view: CanvasViewI;
    visible: boolean;
    worldRef: RefObject<HTMLElement | null>;
}

const frameAnimations = new WeakMap<Element, Animation>();

/**
 * Shows the element as given, through a paused animation instead of its `style` attribute: the dark theme's icon rules
 * look for styles with `:has([style*=...])`, so every write to the attribute restyles the whole page.
 */
const showFrame = (element: HTMLElement, frame: {opacity?: string; transform: string}) => {
    if (typeof element.animate !== 'function') {
        Object.assign(element.style, frame);

        return;
    }

    const keyframes = [frame, frame];
    const effect = frameAnimations.get(element)?.effect;

    if (effect instanceof KeyframeEffect) {
        effect.setKeyframes(keyframes);

        return;
    }

    const animation = element.animate(keyframes, {duration: 1, fill: 'both'});

    animation.pause();

    frameAnimations.set(element, animation);
};

const createSpring = (value: number): SpringI => ({speed: 0, value});

/** Moves the spring towards its target and tells whether it is still on its way. */
const advanceSpring = (spring: SpringI, target: number, seconds: number) => {
    const acceleration = -SPRING_STIFFNESS * (spring.value - target) - SPRING_DAMPING * spring.speed;

    spring.speed += acceleration * seconds;
    spring.value += spring.speed * seconds;

    if (Math.abs(spring.value - target) < RESTING_DISTANCE && Math.abs(spring.speed) < RESTING_SPEED) {
        spring.speed = 0;
        spring.value = target;

        return false;
    }

    return true;
};

const prefersReducedMotion = () => window.matchMedia('(prefers-reduced-motion: reduce)').matches;

/**
 * Draws a workflow: its steps appear in place, from top to bottom. While the same workflow stays, a change of its layout
 * or of the view moves what is drawn and keeps the connections attached on the way. Runs outside React: it writes to the
 * elements once per frame, and only while something changes.
 */
const useStepsMotion = ({
    drawingId,
    edgeElementsRef,
    labelElementsRef,
    layout,
    stepElementsRef,
    view,
    visible,
    worldRef,
}: UseStepsMotionProps) => {
    const bodiesRef = useRef<StepBodyI[]>([]);
    const cameraRef = useRef<Record<keyof CanvasViewI, SpringI> | undefined>(undefined);
    const drawnIdRef = useRef<number | undefined>(undefined);
    const frameIdRef = useRef<number | undefined>(undefined);
    const frameTimeRef = useRef(0);
    const targetRef = useRef({layout, view});

    const paint = useCallback(() => {
        const {edges, nodes, stepWidth} = targetRef.current.layout;

        bodiesRef.current.forEach((body, nodeIndex) => {
            const element = stepElementsRef.current[nodeIndex];

            if (element) {
                showFrame(element, {
                    opacity: `${body.opacity}`,
                    transform: `translate3d(${body.x.value - stepWidth / 2}px, ${body.y.value}px, 0)`,
                });
            }
        });

        edges.forEach((edge, edgeIndex) => {
            const source = bodiesRef.current[edge.from];
            const target = edge.to === undefined ? source : bodiesRef.current[edge.to];

            const edgeElement = edgeElementsRef.current[edgeIndex];
            const labelElement = labelElementsRef.current[edgeIndex];

            const opacity = `${Math.min(source.opacity, target.opacity)}`;
            const sourceBottom = source.y.value + nodes[edge.from].height;

            if (edgeElement) {
                edgeElement.setAttribute('opacity', opacity);

                const edgeStart = {x: source.x.value, y: sourceBottom};

                edgeElement.setAttribute(
                    'd',
                    edge.to === undefined
                        ? getLaneStubPath(edgeStart, edge.laneOffset ?? 0)
                        : getEdgePath(edgeStart, {x: target.x.value, y: target.y.value}, edge)
                );
            }

            if (labelElement) {
                const labelX = edge.laneOffset === undefined ? target.x.value : source.x.value + edge.laneOffset;

                const labelBottom =
                    edge.laneOffset === undefined
                        ? target.y.value - LANE_LABEL_OFFSET
                        : sourceBottom + LANE_LABEL_OFFSET * 3;

                showFrame(labelElement, {
                    opacity,
                    transform: `translate3d(${labelX}px, ${labelBottom}px, 0) translate(-50%, -100%)`,
                });
            }
        });

        if (worldRef.current && cameraRef.current) {
            const {left, top, zoomPercent} = cameraRef.current;

            showFrame(worldRef.current, {
                transform: `translate3d(${left.value}px, ${top.value}px, 0) scale(${zoomPercent.value / 100})`,
            });
        }
    }, [edgeElementsRef, labelElementsRef, stepElementsRef, worldRef]);

    /** Puts everything in its place at once. */
    const place = useCallback((appearing: boolean) => {
        const {layout, view} = targetRef.current;

        bodiesRef.current = layout.nodes.map(({centerX, y}) => ({
            opacity: appearing ? 0 : 1,
            wait: appearing ? Math.min(MAX_WAIT_SECONDS, y * WAIT_SECONDS_PER_PIXEL) : 0,
            x: createSpring(centerX),
            y: createSpring(y),
        }));

        cameraRef.current = {
            left: createSpring(view.left),
            top: createSpring(view.top),
            zoomPercent: createSpring(view.zoomPercent),
        };
    }, []);

    const advanceFrame = useCallback(
        (time: number) => {
            const {layout, view} = targetRef.current;
            const bodies = bodiesRef.current;

            const seconds = Math.min(MAX_FRAME_SECONDS, Math.max(0, time - frameTimeRef.current) / 1000);

            let moving = false;

            frameIdRef.current = undefined;
            frameTimeRef.current = time;

            for (let substep = 0; substep < SUBSTEPS_PER_FRAME; substep++) {
                const substepSeconds = seconds / SUBSTEPS_PER_FRAME;

                moving = false;

                layout.nodes.forEach(({centerX, y}, nodeIndex) => {
                    const body = bodies[nodeIndex];

                    moving = advanceSpring(body.x, centerX, substepSeconds) || moving;
                    moving = advanceSpring(body.y, y, substepSeconds) || moving;
                });

                moving = advanceSpring(cameraRef.current!.left, view.left, substepSeconds) || moving;
                moving = advanceSpring(cameraRef.current!.top, view.top, substepSeconds) || moving;
                moving = advanceSpring(cameraRef.current!.zoomPercent, view.zoomPercent, substepSeconds) || moving;
            }

            bodies.forEach((body) => {
                if (body.opacity === 1) {
                    return;
                }

                moving = true;

                if (body.wait > 0) {
                    body.wait -= seconds;

                    return;
                }

                const nextOpacity = body.opacity + (1 - body.opacity) * Math.min(1, seconds * FADE_IN_SPEED);

                body.opacity = 1 - nextOpacity < 0.01 ? 1 : nextOpacity;
            });

            paint();

            if (moving) {
                frameIdRef.current = requestAnimationFrame(advanceFrame);
            }
        },
        [paint]
    );

    useLayoutEffect(() => {
        const drawnBefore = drawnIdRef.current === drawingId;
        const animated = visible && !prefersReducedMotion();

        targetRef.current = {layout, view};

        if (!drawnBefore || !animated) {
            place(animated);
        }

        // A canvas without a size shows nothing yet, so its workflow still has to appear.
        drawnIdRef.current = visible ? drawingId : undefined;

        paint();

        if (animated && frameIdRef.current === undefined) {
            frameTimeRef.current = performance.now();
            frameIdRef.current = requestAnimationFrame(advanceFrame);
        }
    }, [advanceFrame, drawingId, layout, paint, place, view, visible]);

    useEffect(
        () => () => {
            if (frameIdRef.current !== undefined) {
                cancelAnimationFrame(frameIdRef.current);

                frameIdRef.current = undefined;
            }
        },
        []
    );
};

export default useStepsMotion;
