import {type WorkflowStepI, type WorkflowStepLaneI, type WorkflowStepsI} from './workflowSteps';

const STEP_HEIGHT = 52;
/** What the row of an agent's apps adds to its step. */
const STEP_APPS_HEIGHT = 26;

const EMPTY_LANE_WIDTH = 72;
const LANE_GAP = 20;
const LANE_LABEL_SPACE = 28;
const LANES_END_SPACE = 8;
/** Fits the longest name a lane can show for a step drawn elsewhere. */
const NAMED_LANE_WIDTH = 132;
const ROW_GAP = 34;

/** How far below or above a step a connection turns sideways. */
const TURN_DISTANCE = 17;
const TURN_RADIUS = 9;

/** How far below its source a lane without steps ends when no step follows it. */
export const LANE_STUB_LENGTH = 60;
const LANE_STUB_DOT_RADIUS = 2.5;

export interface StepNodeI {
    /** The horizontal center of the step. */
    centerX: number;
    height: number;
    step: WorkflowStepI;
    y: number;
}

export interface StepEdgeI {
    from: number;
    label?: string;
    /** Set when the connection runs down a lane without steps: how far that lane is from the source's center. */
    laneOffset?: number;
    /** Missing when nothing follows the lane. */
    to?: number;
}

export interface StepsLayoutI {
    edges: StepEdgeI[];
    height: number;
    nodes: StepNodeI[];
    stepWidth: number;
    width: number;
}

type OpenEndType = Omit<StepEdgeI, 'to'>;

const sum = (values: number[]) => values.reduce((total, value) => total + value, 0);

export const getStepHeight = ({apps}: WorkflowStepI) => STEP_HEIGHT + (apps.length > 0 ? STEP_APPS_HEIGHT : 0);

const getRowWidth = (widths: number[]) => sum(widths) + LANE_GAP * Math.max(0, widths.length - 1);

/**
 * Places the steps top-down: lanes of a flow control sit side by side under it, and every end they leave open joins the
 * next step. Positions are in pixels at full size, measured from the top left corner.
 */
export function getStepsLayout({steps, triggers}: WorkflowStepsI, stepWidth: number): StepsLayoutI {
    const edges: StepEdgeI[] = [];
    const nodes: StepNodeI[] = [];

    const getLaneWidth = (lane: WorkflowStepLaneI) => {
        if (lane.steps.length > 0) {
            return getSequenceWidth(lane.steps);
        }

        return lane.endsHere ? NAMED_LANE_WIDTH : EMPTY_LANE_WIDTH;
    };

    const getSequenceWidth = (sequence: WorkflowStepI[]): number =>
        Math.max(stepWidth, ...sequence.map((step) => getRowWidth(step.lanes.map(getLaneWidth))));

    const placeStep = (step: WorkflowStepI, centerX: number, y: number, openEnds: OpenEndType[]) => {
        const nodeIndex = nodes.push({centerX, height: getStepHeight(step), step, y}) - 1;

        openEnds.forEach((openEnd) => edges.push({...openEnd, to: nodeIndex}));

        return nodeIndex;
    };

    const placeSequence = (
        sequence: WorkflowStepI[],
        centerX: number,
        startY: number,
        startOpenEnds: OpenEndType[]
    ): {nextY: number; openEnds: OpenEndType[]} => {
        let nextY = startY;
        let openEnds = startOpenEnds;

        sequence.forEach((step) => {
            const nodeIndex = placeStep(step, centerX, nextY, openEnds);

            openEnds = [{from: nodeIndex}];
            nextY += getStepHeight(step) + ROW_GAP;

            if (step.lanes.length === 0) {
                return;
            }

            const laneWidths = step.lanes.map(getLaneWidth);

            const lanesStartY = nextY;

            let laneLeft = centerX - getRowWidth(laneWidths) / 2;

            openEnds = [];

            step.lanes.forEach((lane, laneIndex) => {
                const laneCenterX = laneLeft + laneWidths[laneIndex] / 2;

                laneLeft += laneWidths[laneIndex] + LANE_GAP;

                if (lane.endsHere) {
                    edges.push({from: nodeIndex, label: lane.label, laneOffset: laneCenterX - centerX});

                    nextY = Math.max(nextY, lanesStartY - ROW_GAP + LANE_STUB_LENGTH + TURN_DISTANCE);

                    return;
                }

                if (lane.steps.length === 0) {
                    openEnds.push({from: nodeIndex, label: lane.label, laneOffset: laneCenterX - centerX});

                    nextY = Math.max(nextY, lanesStartY + LANE_LABEL_SPACE);

                    return;
                }

                const laneEnd = placeSequence(
                    lane.steps,
                    laneCenterX,
                    lanesStartY + (lane.label ? LANE_LABEL_SPACE : 0),
                    [{from: nodeIndex, label: lane.label}]
                );

                nextY = Math.max(nextY, laneEnd.nextY);

                openEnds.push(...laneEnd.openEnds);
            });

            nextY += LANES_END_SPACE;
        });

        return {nextY, openEnds};
    };

    const triggersWidth = getRowWidth(triggers.map(() => stepWidth));
    const width = Math.max(triggersWidth, getSequenceWidth(steps));

    const triggerOpenEnds = triggers.map((trigger, triggerIndex): OpenEndType => ({
        from: placeStep(
            trigger,
            (width - triggersWidth) / 2 + triggerIndex * (stepWidth + LANE_GAP) + stepWidth / 2,
            0,
            []
        ),
    }));

    const {openEnds} = placeSequence(steps, width / 2, STEP_HEIGHT + ROW_GAP, triggerOpenEnds);

    // Without an end of its own, the last condition's empty path would look as if it did not exist.
    const laneStubs = openEnds.filter((openEnd) => openEnd.laneOffset !== undefined);

    edges.push(...laneStubs);

    const getEdgeBottom = ({from, to}: StepEdgeI) =>
        to === undefined ? nodes[from].y + nodes[from].height + LANE_STUB_LENGTH : 0;

    return {
        edges,
        height: Math.max(...nodes.map((node) => node.y + node.height), ...edges.map(getEdgeBottom)),
        nodes,
        stepWidth,
        width,
    };
}

/**
 * The connections to follow from one step down to another: the way past the fewest steps, so a path through an empty
 * lane wins over one through steps that have nothing to do with it. Empty when no connections lead there.
 */
export function getPathEdgeIndexes(edges: StepEdgeI[], from: number, to: number): number[] {
    const incomingEdgeIndexes = new Map<number, number>();
    const pendingNodes = [from];

    while (pendingNodes.length > 0 && !incomingEdgeIndexes.has(to)) {
        const node = pendingNodes.shift()!;

        edges.forEach((edge, edgeIndex) => {
            if (edge.from === node && edge.to !== undefined && edge.to !== from && !incomingEdgeIndexes.has(edge.to)) {
                incomingEdgeIndexes.set(edge.to, edgeIndex);

                pendingNodes.push(edge.to);
            }
        });
    }

    const pathEdgeIndexes: number[] = [];

    for (let edgeIndex = incomingEdgeIndexes.get(to); edgeIndex !== undefined;) {
        pathEdgeIndexes.unshift(edgeIndex);

        edgeIndex = incomingEdgeIndexes.get(edges[edgeIndex].from);
    }

    return pathEdgeIndexes;
}

interface PointI {
    x: number;
    y: number;
}

/** Draws a lane without steps that nothing follows: down to a dot. */
export function getLaneStubPath(source: PointI, laneOffset: number): string {
    const laneX = source.x + laneOffset;
    const endY = source.y + LANE_STUB_LENGTH;

    const dot =
        `M${laneX - LANE_STUB_DOT_RADIUS} ${endY}` +
        `a${LANE_STUB_DOT_RADIUS} ${LANE_STUB_DOT_RADIUS} 0 1 0 ${LANE_STUB_DOT_RADIUS * 2} 0` +
        `a${LANE_STUB_DOT_RADIUS} ${LANE_STUB_DOT_RADIUS} 0 1 0 ${-LANE_STUB_DOT_RADIUS * 2} 0`;

    return getEdgePath(source, {x: laneX, y: endY - LANE_STUB_DOT_RADIUS}, {label: '', laneOffset}) + dot;
}

/**
 * Draws a connection between two steps. A labelled one turns right under its source, so its label has a lane of its
 * own; the others turn right above their target. One that passes an empty lane does both.
 */
export function getEdgePath(source: PointI, target: PointI, edge: Pick<StepEdgeI, 'label' | 'laneOffset'>): string {
    const laneX =
        edge.laneOffset !== undefined ? source.x + edge.laneOffset : edge.label === undefined ? source.x : target.x;

    const getTurn = (fromX: number, toX: number, y: number) => {
        const distance = toX - fromX;

        if (Math.abs(distance) < 1) {
            return '';
        }

        const radius = Math.min(TURN_RADIUS, Math.abs(distance) / 2);
        const direction = Math.sign(distance);

        return (
            `V${y - radius}Q${fromX} ${y} ${fromX + direction * radius} ${y}` +
            `H${toX - direction * radius}Q${toX} ${y} ${toX} ${y + radius}`
        );
    };

    // Steps on the move can come closer than both turns need.
    if (target.y - source.y < TURN_DISTANCE * 2 - 1) {
        return `M${source.x} ${source.y}L${target.x} ${target.y}`;
    }

    return (
        `M${source.x} ${source.y}` +
        getTurn(source.x, laneX, source.y + TURN_DISTANCE) +
        getTurn(laneX, target.x, target.y - TURN_DISTANCE) +
        `V${target.y}`
    );
}
