import {describe, expect, it} from 'vitest';

import {type WorkflowStepI, getStepCount, getWorkflowSteps} from '../utils/workflowSteps';
import {LANE_STUB_LENGTH, getEdgePath, getPathEdgeIndexes, getStepsLayout} from '../utils/workflowStepsLayout';

const STEP_WIDTH = 200;

const componentTitles = new Map([
    ['aiAgent', 'AI Agent'],
    ['condition', 'Condition'],
    ['googleMail', 'Gmail'],
    ['slack', 'Slack'],
]);

const sendEmail = {label: 'Gmail', name: 'googleMail_1', type: 'googleMail/v1/sendEmail'};
const sendMessage = {label: 'Tell the team', name: 'slack_1', type: 'slack/v1/sendChannelMessage'};

const getSteps = (tasks: unknown[], triggers: unknown[] = [{name: 'trigger_1', type: 'webhook/v1/newRequest'}]) =>
    getWorkflowSteps({tasks, triggers}, componentTitles);

const getLaneTitles = (step: WorkflowStepI) =>
    step.lanes.map((lane) => [lane.label, ...lane.steps.map((laneStep) => laneStep.title)]);

describe('getWorkflowSteps', () => {
    it('names a step by its own label, or by its operation when the label only repeats the component', () => {
        expect(getSteps([sendEmail, sendMessage]).steps.map(({subtitle, title}) => [title, subtitle])).toEqual([
            ['Send email', 'Gmail'],
            ['Tell the team', 'Slack · Send channel message'],
        ]);
    });

    it('starts a workflow without a trigger manually', () => {
        expect(getSteps([], []).triggers.map(({title}) => title)).toEqual(['Manual']);
    });

    it.each([
        ['branch', {cases: [{key: 'bug', tasks: [sendMessage]}], default: []}, [['bug', 'Tell the team'], ['Default']]],
        ['condition', {caseFalse: [], caseTrue: [sendEmail]}, [['True', 'Send email'], ['False']]],
        ['each', {iteratee: sendEmail}, [['Each item', 'Send email']]],
        [
            'fork-join',
            {branches: [[sendEmail], [sendMessage]]},
            [
                [undefined, 'Send email'],
                [undefined, 'Tell the team'],
            ],
        ],
        ['loop', {iteratee: [sendEmail, sendMessage]}, [['Each item', 'Send email', 'Tell the team']]],
        [
            'on-error',
            {'main-branch': [sendEmail], 'on-error-branch': [sendMessage]},
            [
                ['Main', 'Send email'],
                ['On error', 'Tell the team'],
            ],
        ],
        [
            'parallel',
            {tasks: [sendEmail, sendMessage]},
            [
                [undefined, 'Send email'],
                [undefined, 'Tell the team'],
            ],
        ],
    ])('reads the lanes of %s', (name, parameters, lanes) => {
        const [step] = getSteps([{name: `${name}_1`, parameters, type: `${name}/v1`}]).steps;

        expect(getLaneTitles(step)).toEqual(lanes);
    });

    it('draws a nested step once when the server also lists it at the top level', () => {
        const {steps} = getSteps([
            {name: 'condition_1', parameters: {caseTrue: [sendEmail]}, type: 'condition/v1'},
            {...sendEmail, clusterElements: {tools: [sendMessage]}},
            sendMessage,
        ]);

        expect(steps.map((step) => step.title)).toEqual(['Condition', 'Tell the team']);
        expect(steps[0].lanes[0].steps[0].operationTypes).toContain('slack/v1/sendChannelMessage');
    });

    it('draws no lanes for a flow control without steps', () => {
        const [step] = getSteps([{name: 'condition_1', parameters: {caseTrue: []}, type: 'condition/v1'}]).steps;

        expect(step.lanes).toEqual([]);
    });

    it('places every step of a graph that loops back once', () => {
        const [graph] = getSteps([
            {
                name: 'graph_1',
                parameters: {
                    nodes: [sendEmail, sendMessage, {name: 'http_1', type: 'httpClient/v1/get'}],
                    startNode: 'slack_1',
                    transitions: [
                        {from: 'slack_1', to: 'googleMail_1'},
                        {from: 'googleMail_1', to: 'slack_1'},
                    ],
                },
                type: 'graph/v1',
            },
        ]).steps;

        expect(getLaneTitles(graph)).toEqual([
            [undefined, 'Tell the team'],
            [undefined, 'Get'],
        ]);

        expect(getLaneTitles(graph.lanes[0].steps[0])).toEqual([[undefined, 'Send email']]);
        expect(getLaneTitles(graph.lanes[0].steps[0].lanes[0].steps[0])).toEqual([['→ Tell the team']]);
    });

    it('credits an agent with the operations of its tools, but a flow control only with its own', () => {
        const workflowSteps = getSteps([
            {clusterElements: {tools: [sendEmail]}, name: 'aiAgent_1', type: 'aiAgent/v1/chat'},
            {name: 'condition_1', parameters: {caseTrue: [sendEmail]}, type: 'condition/v1'},
        ]);

        expect(workflowSteps.steps.map((step) => step.operationTypes)).toEqual([
            ['aiAgent/v1/chat', 'googleMail/v1/sendEmail'],
            ['condition/v1'],
        ]);

        expect(getStepCount(workflowSteps)).toBe(3);
    });

    it('lists the apps an agent uses: its model first, each app once, and those of its subagents', () => {
        const [agent] = getSteps([
            {
                clusterElements: {
                    chatMemory: null,
                    guardrails: [],
                    tools: [
                        sendEmail,
                        {name: 'googleMail_2', type: 'googleMail/v1/findEmail'},
                        {
                            clusterElements: {
                                model: {name: 'anthropic_2', type: 'anthropic/v1/model'},
                                subagent: [sendMessage],
                            },
                            name: 'aiAgentUtils_1',
                            type: 'aiAgentUtils/v1/taskTool',
                        },
                    ],
                    // eslint-disable-next-line sort-keys
                    model: {name: 'openAi_1', type: 'openAi/v1/model'},
                },
                name: 'aiAgent_1',
                type: 'aiAgent/v1/chat',
            },
        ]).steps;

        expect(agent.apps).toEqual([
            {componentName: 'openAi', label: 'Open ai: Model'},
            {componentName: 'googleMail', label: 'Gmail: Send email, Find email'},
            {componentName: 'aiAgentUtils', label: 'Ai agent utils: Task tool'},
            {componentName: 'anthropic', label: 'Anthropic: Model'},
            {componentName: 'slack', label: 'Slack: Send channel message'},
        ]);
    });

    it('reads the elements of a top-level agent, which the server sends in another shape than nested ones', () => {
        const [, agent] = getSteps([
            {label: 'Get the order', name: 'http_1', type: 'httpClient/v1/get'},
            {
                clusterElements: {
                    model: {
                        extensions: {},
                        parameters: {model: 'gpt-5-mini'},
                        type: 'openAi/v1/model',
                        workflowNodeName: 'openAi_1',
                    },
                    tools: [
                        {
                            extensions: {
                                clusterElements: {
                                    model: {name: 'anthropic_1', type: 'anthropic/v1/model'},
                                    tools: [{...sendMessage, parameters: {text: '${http_1.id}'}}],
                                },
                            },
                            type: 'aiAgentUtils/v1/taskTool',
                            workflowNodeName: 'aiAgentUtils_1',
                        },
                    ],
                },
                name: 'aiAgent_1',
                type: 'aiAgent/v1/chat',
            },
        ]).steps;

        expect(agent.apps.map(({label}) => label)).toEqual([
            'Open ai: gpt-5-mini',
            'Ai agent utils: Task tool',
            'Anthropic: Model',
            'Slack: Send channel message',
        ]);

        expect(agent.operationTypes).toEqual([
            'aiAgent/v1/chat',
            'openAi/v1/model',
            'aiAgentUtils/v1/taskTool',
            'anthropic/v1/model',
            'slack/v1/sendChannelMessage',
        ]);

        expect(agent.sourceNames).toEqual(['http_1']);
    });

    it('marks a disabled step, also when only its copy at the top level says so', () => {
        const {steps} = getSteps([
            {...sendEmail, disabled: true},
            {disabled: false, name: 'loop_1', parameters: {iteratee: [sendMessage]}, type: 'loop/v1'},
            {...sendMessage, disabled: true},
        ]);

        expect(steps.map(({disabled}) => disabled)).toEqual([true, false]);
        expect(steps[1].lanes[0].steps[0].disabled).toBe(true);
    });

    it('names the step that a graph transition leads to when that step is drawn elsewhere', () => {
        const [graph] = getSteps([
            {
                name: 'graph_1',
                parameters: {
                    nodes: [sendEmail, sendMessage, {name: 'http_1', type: 'httpClient/v1/get'}],
                    startNode: 'http_1',
                    transitions: [
                        {from: 'http_1', to: 'googleMail_1'},
                        {from: 'http_1', to: 'slack_1'},
                        {from: 'slack_1', to: 'googleMail_1'},
                        {from: 'googleMail_1', to: 'http_1'},
                        {from: 'googleMail_1', to: 'missing_1'},
                    ],
                },
                type: 'graph/v1',
            },
        ]).steps;

        const [emailLane, messageLane] = graph.lanes[0].steps[0].lanes;

        expect(emailLane.steps[0].lanes).toEqual([{endsHere: true, label: '→ Get', steps: []}]);
        expect(messageLane.steps[0].lanes).toEqual([{endsHere: true, label: '→ Send email', steps: []}]);
    });

    it('tells what a step does, what it checks and whose data it uses', () => {
        const {steps} = getSteps([
            {label: 'Get the order', name: 'http_1', type: 'httpClient/v1/get'},
            {
                description: ' Checks ${http_1.state}. ',
                name: 'condition_1',
                parameters: {
                    caseTrue: [{...sendMessage, description: null, parameters: {text: '${http_1.id} ${googleMail_1}'}}],
                    conditions: [[{operation: 'EQUALS', type: 'string', value1: '${http_1.state}', value2: 'paid'}]],
                },
                type: 'condition/v1',
            },
        ]);

        const [, condition] = steps;
        const [message] = condition.lanes[0].steps;

        expect(condition.description.map(({text}) => text).join('')).toBe('Checks state.');
        expect(condition.summary).toEqual({label: 'Condition', text: 'state = "paid"'});
        expect(condition.sourceNames).toEqual(['http_1']);
        expect(message.description).toEqual([]);
        expect(message.summary).toBeUndefined();
        expect(message.sourceNames).toEqual(['http_1']);
    });

    it('names the models an agent runs on, and the data its tools use', () => {
        const [, agent] = getSteps([
            {label: 'Get the order', name: 'http_1', type: 'httpClient/v1/get'},
            {
                clusterElements: {
                    model: {name: 'openAi_1', parameters: {model: 'gpt-5-mini'}, type: 'openAi/v1/model'},
                    tools: [
                        {...sendEmail, parameters: {to: '${http_1.email}'}},
                        {name: 'openAi_2', parameters: {model: '${http_1.model}'}, type: 'openAi/v1/model'},
                    ],
                },
                name: 'aiAgent_1',
                type: 'aiAgent/v1/chat',
            },
        ]).steps;

        expect(agent.apps[0].label).toBe('Open ai: gpt-5-mini, Model');
        expect(agent.sourceNames).toEqual(['http_1']);
    });

    it('does not count the trigger as a step', () => {
        expect(getStepCount(getSteps([]))).toBe(0);
        expect(getStepCount(getSteps([sendEmail, sendMessage]))).toBe(2);
    });
});

describe('getStepsLayout', () => {
    /** Its steps only lead to each other. */
    const loopingGraph = {
        name: 'graph_1',
        parameters: {
            nodes: [sendEmail, {name: 'http_1', type: 'httpClient/v1/get'}],
            startNode: 'googleMail_1',
            transitions: [
                {from: 'googleMail_1', to: 'http_1'},
                {from: 'http_1', to: 'googleMail_1'},
            ],
        },
        type: 'graph/v1',
    };

    const condition = {
        name: 'condition_1',
        parameters: {caseFalse: [], caseTrue: [sendEmail]},
        type: 'condition/v1',
    };

    it('joins every lane, also an empty one, with the next step', () => {
        const {edges, nodes} = getStepsLayout(getSteps([condition, sendMessage]), STEP_WIDTH);

        expect(nodes.map(({step}) => step.title)).toEqual(['New request', 'Condition', 'Send email', 'Tell the team']);

        expect(edges).toEqual([
            {from: 0, to: 1},
            {from: 1, label: 'True', to: 2},
            {from: 2, to: 3},
            {from: 1, label: 'False', laneOffset: expect.any(Number), to: 3},
        ]);
    });

    it('keeps steps apart and inside the drawing', () => {
        const nestedCondition = {
            ...condition,
            parameters: {caseFalse: [condition], caseTrue: [condition, sendMessage]},
        };

        const {height, nodes, width} = getStepsLayout(
            getSteps(
                [nestedCondition, sendMessage],
                [
                    {name: 'trigger_1', type: 'webhook/v1/newRequest'},
                    {name: 'trigger_2', type: 'slack/v1/newMessage'},
                ]
            ),
            STEP_WIDTH
        );

        nodes.forEach((node, nodeIndex) => {
            expect(node.centerX - STEP_WIDTH / 2).toBeGreaterThanOrEqual(0);
            expect(node.centerX + STEP_WIDTH / 2).toBeLessThanOrEqual(width);
            expect(node.y).toBeLessThan(height);

            nodes
                .slice(nodeIndex + 1)
                .filter((otherNode) => otherNode.y === node.y)
                .forEach((otherNode) =>
                    expect(Math.abs(otherNode.centerX - node.centerX)).toBeGreaterThanOrEqual(STEP_WIDTH)
                );
        });
    });

    it('makes room for the apps of an agent', () => {
        const agent = {clusterElements: {tools: [sendEmail]}, name: 'aiAgent_1', type: 'aiAgent/v1/chat'};

        const {height, nodes} = getStepsLayout(getSteps([agent, sendMessage]), STEP_WIDTH);

        const [triggerNode, agentNode, messageNode] = nodes;

        expect(agentNode.height).toBeGreaterThan(triggerNode.height);
        expect(messageNode.y - (agentNode.y + agentNode.height)).toBe(
            agentNode.y - (triggerNode.y + triggerNode.height)
        );
        expect(height).toBe(messageNode.y + messageNode.height);
    });

    it('never joins a transition to a drawn step with the step after the graph', () => {
        const {edges, height, nodes} = getStepsLayout(getSteps([loopingGraph, sendMessage]), STEP_WIDTH);

        expect(nodes.map(({step}) => step.title)).toEqual([
            'New request',
            'Graph',
            'Send email',
            'Get',
            'Tell the team',
        ]);

        expect(edges).toContainEqual({from: 3, label: '→ Send email', laneOffset: 0});
        expect(edges.filter((edge) => edge.to === 4)).toEqual([{from: 1, laneOffset: expect.any(Number), to: 4}]);

        const stubEnd = nodes[3].y + nodes[3].height + LANE_STUB_LENGTH;

        expect(nodes[4].y).toBeGreaterThan(stubEnd);
        expect(getStepsLayout(getSteps([loopingGraph]), STEP_WIDTH).height).toBeGreaterThanOrEqual(stubEnd);
        expect(height).toBe(nodes[4].y + nodes[4].height);
    });

    it('leads past the steps of a graph that only loops, not over them', () => {
        const {edges, nodes, width} = getStepsLayout(getSteps([loopingGraph, sendMessage]), STEP_WIDTH);

        const {laneOffset} = edges.find((edge) => edge.to === 4)!;

        const laneX = nodes[1].centerX + laneOffset!;

        [nodes[2], nodes[3]].forEach(({centerX}) => expect(Math.abs(laneX - centerX)).toBeGreaterThan(STEP_WIDTH / 2));

        expect(laneX).toBeLessThan(width);
    });

    it('draws no path past the steps of a graph when nothing follows it', () => {
        const getLeavingEdges = (tasks: unknown[]) => {
            const {edges, nodes} = getStepsLayout(getSteps(tasks), STEP_WIDTH);

            return edges.filter((edge) => nodes[edge.from].step.componentName === 'graph');
        };

        expect(getLeavingEdges([sendMessage, loopingGraph])).toHaveLength(1);
        expect(getLeavingEdges([{...condition, parameters: {caseFalse: [], caseTrue: [loopingGraph]}}])).toHaveLength(
            1
        );
        expect(getLeavingEdges([loopingGraph, sendMessage])).toHaveLength(2);
    });

    it('joins a graph that only loops with the next step when it is the last one in a lane', () => {
        const {edges, nodes} = getStepsLayout(
            getSteps([{...condition, parameters: {caseFalse: [], caseTrue: [loopingGraph]}}, sendMessage]),
            STEP_WIDTH
        );

        const sourceTitles = edges
            .filter((edge) => edge.to === nodes.length - 1)
            .map((edge) => nodes[edge.from].step.title);

        expect(sourceTitles).toEqual(['Graph', 'Condition']);
    });

    it('joins only the steps of a graph that end it with the next step', () => {
        const {edges, nodes} = getStepsLayout(
            getSteps([
                {
                    ...loopingGraph,
                    parameters: {
                        nodes: [...loopingGraph.parameters.nodes, {name: 'http_2', type: 'httpClient/v1/post'}],
                        startNode: 'googleMail_1',
                        transitions: [...loopingGraph.parameters.transitions, {from: 'googleMail_1', to: 'http_2'}],
                    },
                },
                sendMessage,
            ]),
            STEP_WIDTH
        );

        const sourceTitles = edges
            .filter((edge) => edge.to === nodes.length - 1)
            .map((edge) => nodes[edge.from].step.title);

        expect(sourceTitles).toEqual(['Post']);
    });
});

describe('getPathEdgeIndexes', () => {
    const {edges, nodes} = getStepsLayout(
        getSteps([
            {name: 'http_1', type: 'httpClient/v1/get'},
            {
                name: 'condition_1',
                parameters: {caseFalse: [], caseTrue: [sendEmail]},
                type: 'condition/v1',
            },
            sendMessage,
        ]),
        STEP_WIDTH
    );

    const getPathTitles = (from: number, to: number) =>
        getPathEdgeIndexes(edges, from, to).map((edgeIndex) => [
            nodes[edges[edgeIndex].from].step.title,
            edges[edgeIndex].label,
            nodes[edges[edgeIndex].to!].step.title,
        ]);

    it('follows the connections through the steps in between', () => {
        expect(getPathTitles(1, 3)).toEqual([
            ['Get', undefined, 'Condition'],
            ['Condition', 'True', 'Send email'],
        ]);
    });

    it('goes around steps when an empty lane allows it', () => {
        expect(getPathTitles(1, 4)).toEqual([
            ['Get', undefined, 'Condition'],
            ['Condition', 'False', 'Tell the team'],
        ]);
    });

    it('is empty when no connections lead there', () => {
        expect(getPathTitles(3, 1)).toEqual([]);
        expect(getPathTitles(2, 2)).toEqual([]);
    });
});

describe('getEdgePath', () => {
    it('runs straight down between steps above each other', () => {
        expect(getEdgePath({x: 10, y: 0}, {x: 10, y: 60}, {})).toBe('M10 0V60');
    });

    it('goes around through an empty lane', () => {
        expect(getEdgePath({x: 0, y: 0}, {x: 0, y: 100}, {label: 'False', laneOffset: 50})).toBe(
            'M0 0V8Q0 17 9 17H41Q50 17 50 26V74Q50 83 41 83H9Q0 83 0 92V100'
        );
    });
});
