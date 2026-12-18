import {type StepSummaryI, type StepTextPartI, getReferencedNames, getStepSummary, getTextParts} from './stepDetails';
import {collectOperationTypes, getOperation, humanizeOperationName} from './workflowOperations';

const MANUAL_TRIGGER: RawStepI = {name: 'manual', type: 'manual/v1/manual'};

interface RawStepI {
    clusterElements?: Record<string, unknown> | null;
    description?: string | null;
    disabled?: boolean;
    label?: string;
    name: string;
    parameters?: Record<string, unknown>;
    type: string;
}

/** An agent's model, memory or tool. The server names it differently when its agent is not nested in another step. */
interface RawClusterElementI extends Omit<RawStepI, 'name'> {
    extensions?: {clusterElements?: RawStepI['clusterElements']} | null;
    name?: string;
    workflowNodeName?: string;
}

interface RawLaneI {
    label?: string;
    steps: RawStepI[];
}

interface GraphTransitionI {
    from: string;
    to: string;
}

/** The part of a workflow that is drawn; every middleware's workflow has it. */
interface WorkflowSourceI {
    tasks?: unknown[];
    triggers?: unknown[];
}

export interface WorkflowStepAppI {
    componentName: string;
    /** The app and what the step uses it for, such as "Gmail: Send email, Find email" or "OpenAI: gpt-5-mini". */
    label: string;
}

export interface WorkflowStepLaneI {
    /** Set when the lane only names a step drawn elsewhere, so nothing continues from it. */
    endsHere?: boolean;
    label?: string;
    steps: WorkflowStepI[];
}

export interface WorkflowStepI {
    /** The apps of an agent's model, memory, tools and subagents; each app once, the model first. */
    apps: WorkflowStepAppI[];
    componentName: string;
    /** What its author wrote about it. */
    description: StepTextPartI[];
    disabled: boolean;
    /** The paths a flow control can take; an empty path goes straight to the next step. */
    lanes: WorkflowStepLaneI[];
    name: string;
    /** The types of every operation the step runs itself, such as an agent's tools, but not those in its lanes. */
    operationTypes: string[];
    /** The names of the steps whose data it uses. */
    sourceNames: string[];
    subtitle: string;
    /** What a condition checks or when a schedule runs. */
    summary?: StepSummaryI;
    title: string;
}

export interface WorkflowStepsI {
    steps: WorkflowStepI[];
    triggers: WorkflowStepI[];
}

const isStep = (value: unknown): value is RawStepI =>
    typeof value === 'object' &&
    value !== null &&
    typeof (value as RawStepI).name === 'string' &&
    typeof (value as RawStepI).type === 'string';

/** An `each` step holds a single step where a `loop` holds a list. */
const toSteps = (value: unknown): RawStepI[] => (Array.isArray(value) ? value : [value]).filter(isStep);

/** Every step of the workflow by its name, however deep it is nested; an agent's model and tools are not steps. */
const collectSteps = (node: unknown, stepsByName: Map<string, RawStepI>) => {
    if (typeof node !== 'object' || node === null) {
        return;
    }

    if (isStep(node)) {
        stepsByName.set(node.name, {...stepsByName.get(node.name), ...node});
    }

    Object.entries(node)
        .filter(([key]) => key !== 'clusterElements')
        .forEach(([, value]) => collectSteps(value, stepsByName));
};

/** The model an agent runs on says more than that it has one. */
const getElementTitle = ({parameters, type}: RawStepI) => {
    const [, , operationName] = type.split('/');

    const model = parameters?.model;

    const isModelName = typeof model === 'string' && model !== '' && !model.startsWith('=') && !model.includes('${');

    if (operationName === 'model' && isModelName) {
        return model;
    }

    return operationName && humanizeOperationName(operationName);
};

const toList = (value: unknown): unknown[] => (Array.isArray(value) ? value : []);

const toClusterElement = (element: RawClusterElementI | null | undefined): unknown => ({
    ...element,
    clusterElements: element?.clusterElements ?? element?.extensions?.clusterElements,
    name: element?.name ?? element?.workflowNodeName,
});

/** An agent's model, memory and tools, and those of its subagents. */
const getClusterElements = (clusterElements: RawStepI['clusterElements']): RawStepI[] => {
    const {model, ...otherElements} = clusterElements ?? {};

    return ([model, ...Object.values(otherElements)].flat() as (RawClusterElementI | null | undefined)[])
        .map(toClusterElement)
        .filter(isStep)
        .flatMap((element) => [element, ...getClusterElements(element.clusterElements)]);
};

/** Whether every path down the lane leads to a step drawn elsewhere, so none is left to continue from. */
const isClosedLane = ({endsHere, steps}: WorkflowStepLaneI): boolean => {
    const lastLanes = steps.at(-1)?.lanes ?? [];

    return !!endsHere || (lastLanes.length > 0 && lastLanes.every(isClosedLane));
};

/** Nothing follows the last step, so a graph there needs no path past its steps. */
const removeUnusedPaths = (steps: WorkflowStepI[]): WorkflowStepI[] =>
    steps.map((step, stepIndex) =>
        stepIndex < steps.length - 1
            ? step
            : {
                  ...step,
                  lanes: step.lanes
                      .filter((lane) => step.componentName !== 'graph' || lane.endsHere || lane.steps.length > 0)
                      .map((lane) => ({...lane, steps: removeUnusedPaths(lane.steps)})),
              }
    );

/**
 * A graph can loop back, which a top-down drawing cannot show. Every step is placed under the first transition that
 * reaches it; a transition to a step placed elsewhere becomes a lane that names that step.
 */
const getGraphLanes = (
    parameters: Record<string, unknown>,
    toLaneStep: (step: RawStepI, graphLanes?: WorkflowStepLaneI[]) => WorkflowStepI,
    getTitle: (step: RawStepI) => string
): WorkflowStepLaneI[] => {
    const steps = toSteps(parameters.nodes);
    const stepsByName = new Map(steps.map((step) => [step.name, step]));
    const transitions = toList(parameters.transitions) as GraphTransitionI[];

    const childNames = new Map<string, string[]>();
    const placedNames = new Set<string>();

    const getNextNames = (name: string) => [
        ...new Set(
            transitions
                .filter((transition) => transition?.from === name && stepsByName.has(transition.to))
                .map(({to}) => to)
        ),
    ];

    const placeFrom = (rootName: string) => {
        const pendingNames = [rootName];

        placedNames.add(rootName);

        while (pendingNames.length > 0) {
            const name = pendingNames.shift()!;

            const nextNames = getNextNames(name).filter((nextName) => !placedNames.has(nextName));

            nextNames.forEach((nextName) => placedNames.add(nextName));

            childNames.set(name, nextNames);

            pendingNames.push(...nextNames);
        }
    };

    const startName =
        typeof parameters.startNode === 'string' && stepsByName.has(parameters.startNode)
            ? parameters.startNode
            : steps[0]?.name;

    const rootNames: string[] = [];

    [startName, ...steps.map((step) => step.name)].forEach((name) => {
        if (name && !placedNames.has(name)) {
            rootNames.push(name);

            placeFrom(name);
        }
    });

    const toLane = (name: string): WorkflowStepLaneI => {
        const laneNames = childNames.get(name) ?? [];

        const namedLanes = getNextNames(name)
            .filter((nextName) => !laneNames.includes(nextName))
            .map((nextName) => ({endsHere: true, label: `→ ${getTitle(stepsByName.get(nextName)!)}`, steps: []}));

        return {steps: [toLaneStep(stepsByName.get(name)!, [...laneNames.map(toLane), ...namedLanes])]};
    };

    return rootNames.map(toLane);
};

/** The parameters that hold a flow control's nested steps, with the paths they form. */
const LANES_BY_FLOW_CONTROL: Record<
    string,
    {getLanes: (parameters: Record<string, unknown>) => RawLaneI[]; parameterNames: string[]}
> = {
    branch: {
        getLanes: (parameters) => [
            ...(toList(parameters.cases) as {key?: number | string; tasks?: unknown}[]).map((branchCase) => ({
                label: String(branchCase?.key ?? ''),
                steps: toSteps(branchCase?.tasks),
            })),
            {label: 'Default', steps: toSteps(parameters.default)},
        ],
        parameterNames: ['cases', 'default'],
    },
    condition: {
        getLanes: (parameters) => [
            {label: 'True', steps: toSteps(parameters.caseTrue)},
            {label: 'False', steps: toSteps(parameters.caseFalse)},
        ],
        parameterNames: ['caseFalse', 'caseTrue'],
    },
    each: {
        getLanes: (parameters) => [{label: 'Each item', steps: toSteps(parameters.iteratee)}],
        parameterNames: ['iteratee'],
    },
    'fork-join': {
        getLanes: (parameters) => toList(parameters.branches).map((branch) => ({steps: toSteps(branch)})),
        parameterNames: ['branches'],
    },
    loop: {
        getLanes: (parameters) => [{label: 'Each item', steps: toSteps(parameters.iteratee)}],
        parameterNames: ['iteratee'],
    },
    map: {
        getLanes: (parameters) => [{label: 'Each item', steps: toSteps(parameters.iteratee)}],
        parameterNames: ['iteratee'],
    },
    'on-error': {
        getLanes: (parameters) => [
            {label: 'Main', steps: toSteps(parameters['main-branch'])},
            {label: 'On error', steps: toSteps(parameters['on-error-branch'])},
        ],
        parameterNames: ['main-branch', 'on-error-branch'],
    },
    parallel: {
        getLanes: (parameters) => toSteps(parameters.tasks).map((step) => ({steps: [step]})),
        parameterNames: ['tasks'],
    },
};

const GRAPH_PARAMETER_NAMES = ['nodes', 'transitions'];

export function getWorkflowSteps(workflow: WorkflowSourceI, componentTitles: Map<string, string>): WorkflowStepsI {
    // The server lists nested steps at the top level as well, where they carry details their nested copies lack.
    const tasks = toSteps(workflow.tasks ?? []);
    const tasksByName = new Map(tasks.map((task) => [task.name, task]));
    const nestedStepNames = new Set<string>();

    // Its own parameters keep the walk inside the nested tree, whatever the top level holds under that name.
    const toNestedStep = (step: RawStepI): RawStepI => ({...tasksByName.get(step.name), ...step});

    const getComponentTitle = (componentName: string) =>
        componentTitles.get(componentName) ?? humanizeOperationName(componentName);

    const getStepTexts = ({label, type}: RawStepI) => {
        const [componentName, , operationName] = type.split('/');

        const componentTitle = getComponentTitle(componentName);

        // New steps are labelled with their component's title, which says less than the operation.
        const customLabel = label && label !== componentTitle ? label : undefined;

        return {
            subtitle: customLabel ? getOperation(type, componentTitles).label : componentTitle,
            title: customLabel ?? (operationName ? humanizeOperationName(operationName) : componentTitle),
        };
    };

    const stepsByName = new Map<string, RawStepI>();

    collectSteps([workflow.triggers, workflow.tasks], stepsByName);

    const titlesByName = new Map([...stepsByName].map(([name, step]) => [name, getStepTexts(step).title]));

    const getApps = (step: RawStepI): WorkflowStepAppI[] => {
        const operationTitlesByComponentName = new Map<string, Set<string>>();

        getClusterElements(step.clusterElements).forEach((element) => {
            const [componentName] = element.type.split('/');

            const elementTitle = getElementTitle(element);

            const operationTitles = operationTitlesByComponentName.get(componentName) ?? new Set();

            if (elementTitle) {
                operationTitles.add(elementTitle);
            }

            operationTitlesByComponentName.set(componentName, operationTitles);
        });

        return [...operationTitlesByComponentName].map(([componentName, operationTitles]) => ({
            componentName,
            label: [getComponentTitle(componentName), [...operationTitles].join(', ')].filter(Boolean).join(': '),
        }));
    };

    const toLaneStep = (step: RawStepI, graphLanes?: WorkflowStepLaneI[]) => {
        nestedStepNames.add(step.name);

        return toWorkflowStep(toNestedStep(step), graphLanes);
    };

    const toWorkflowStep = (step: RawStepI, graphLanes: WorkflowStepLaneI[] = []): WorkflowStepI => {
        const [componentName] = step.type.split('/');

        const parameters = step.parameters ?? {};
        const flowControl = LANES_BY_FLOW_CONTROL[componentName];
        const isGraph = componentName === 'graph';

        const ownLanes = isGraph
            ? getGraphLanes(parameters, toLaneStep, (graphStep) => getStepTexts(toNestedStep(graphStep)).title)
            : (flowControl?.getLanes(parameters) ?? []).map(({label, steps}) => ({
                  label,
                  steps: steps.map((laneStep) => toLaneStep(laneStep)),
              }));

        const laneParameterNames = isGraph ? GRAPH_PARAMETER_NAMES : (flowControl?.parameterNames ?? []);

        const operationTypes = new Set([step.type]);

        const ownParameters = Object.fromEntries(
            Object.entries(parameters).filter(([name]) => !laneParameterNames.includes(name))
        );

        collectOperationTypes({...step, parameters: ownParameters}, operationTypes);

        const lanes: WorkflowStepLaneI[] = [...ownLanes, ...graphLanes];

        // A graph whose steps only lead to each other has no end of its own, yet the next step still follows it.
        if (isGraph && lanes.length > 0 && lanes.every(isClosedLane)) {
            lanes.push({steps: []});
        }

        return {
            apps: getApps(step),
            componentName,
            description: getTextParts(step.description?.trim() ?? '', titlesByName),
            disabled: !!step.disabled,
            lanes: lanes.some((lane) => lane.endsHere || lane.steps.length > 0) ? lanes : [],
            name: step.name,
            operationTypes: [...operationTypes],
            sourceNames: getReferencedNames([ownParameters, step.clusterElements], titlesByName).filter(
                (name) => name !== step.name
            ),
            summary: getStepSummary(step, titlesByName),
            ...getStepTexts(step),
        };
    };

    // "Manual, Manual" says less than that this is how the workflow starts.
    const toTrigger = (trigger: RawStepI): WorkflowStepI => {
        const step = toWorkflowStep(trigger);

        return step.subtitle === step.title ? {...step, subtitle: 'Trigger'} : step;
    };

    const triggers = toSteps(workflow.triggers ?? []);
    const steps = tasks.map((task) => toWorkflowStep(task));

    return {
        steps: removeUnusedPaths(steps.filter((_, stepIndex) => !nestedStepNames.has(tasks[stepIndex].name))),
        triggers: (triggers.length > 0 ? triggers : [MANUAL_TRIGGER]).map(toTrigger),
    };
}

function flattenWorkflowSteps(steps: WorkflowStepI[]): WorkflowStepI[] {
    return steps.flatMap((step) => [step, ...step.lanes.flatMap((lane) => flattenWorkflowSteps(lane.steps))]);
}

/** How many steps a workflow runs, nested ones included. Its trigger is not a step: it is named separately. */
export const getStepCount = ({steps}: WorkflowStepsI) => flattenWorkflowSteps(steps).length;
