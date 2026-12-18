import {act, fireEvent, render, screen, userEvent, waitFor, within} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import WorkflowStepsCanvas from '../components/WorkflowStepsCanvas';
import {getWorkflowSteps} from '../utils/workflowSteps';

vi.mock('react-inlinesvg', () => ({default: ({src}: {src: string}) => <svg data-src={src} />}));

const componentTitles = new Map([
    ['aiAgent', 'AI Agent'],
    ['googleMail', 'Gmail'],
    ['openAi', 'OpenAI'],
    ['slack', 'Slack'],
]);

const sendEmail = {name: 'googleMail_1', type: 'googleMail/v1/sendEmail'};
const sendMessage = {name: 'slack_1', type: 'slack/v1/sendMessage'};

const getSteps = (tasks: unknown[]) => getWorkflowSteps({tasks, triggers: []}, componentTitles);

const getCanvas = (tasks: unknown[]) => (
    <WorkflowStepsCanvas
        componentDefinitionsByName={{openAi: {icon: 'openAi.svg', name: 'openAi', title: 'OpenAI'}}}
        label="Steps of the workflow"
        taskDispatcherDefinitionsByName={{}}
        workflowSteps={getSteps(tasks)}
    />
);

const getStep = (title: string) => screen.getByText(title).closest('li')!;

describe('WorkflowStepsCanvas', () => {
    beforeEach(() => {
        vi.spyOn(HTMLElement.prototype, 'offsetHeight', 'get').mockReturnValue(600);
        vi.spyOn(HTMLElement.prototype, 'offsetWidth', 'get').mockReturnValue(800);
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('draws another workflow from scratch instead of moving the steps it shares with the last one', async () => {
        const {rerender} = render(getCanvas([sendMessage, sendEmail]));

        const firstMessageStep = getStep('Send message');

        await waitFor(() => expect(firstMessageStep.style.opacity).toBe('1'));

        const firstTransform = firstMessageStep.style.transform;

        rerender(getCanvas([sendEmail, sendMessage]));

        const secondMessageStep = getStep('Send message');
        const secondTransform = secondMessageStep.style.transform;

        expect(firstMessageStep).not.toBeInTheDocument();
        expect(screen.getAllByText('Send message')).toHaveLength(1);
        expect(secondTransform).not.toBe(firstTransform);
        expect(secondMessageStep.style.opacity).toBe('0');

        await waitFor(() => expect(secondMessageStep.style.opacity).toBe('1'));

        expect(secondMessageStep.style.transform).toBe(secondTransform);
    });

    it('shows the apps an agent uses and names them for screen readers', () => {
        render(
            getCanvas([
                {
                    clusterElements: {model: {name: 'openAi_1', type: 'openAi/v1/model'}, tools: [sendEmail]},
                    name: 'aiAgent_1',
                    type: 'aiAgent/v1/chat',
                },
                sendMessage,
            ])
        );

        expect(
            within(within(getStep('Chat')).getByRole('list', {name: 'Uses'}))
                .getAllByRole('listitem')
                .map((app) => app.textContent)
        ).toEqual(['OpenAI: Model', 'Gmail: Send email']);

        expect(within(getStep('Send message')).queryByRole('list')).not.toBeInTheDocument();
    });

    it('tells more about a step when it is focused, and marks the steps whose data it uses', async () => {
        const onLeave = vi.fn();

        render(
            <WorkflowStepsCanvas
                componentDefinitionsByName={{}}
                label="Steps of the workflow"
                onLeave={onLeave}
                taskDispatcherDefinitionsByName={{}}
                workflowSteps={getSteps([
                    {label: 'Get the order', name: 'http_1', type: 'httpClient/v1/get'},
                    {...sendEmail, label: 'Confirm it'},
                    {
                        ...sendMessage,
                        description: 'Posts ${http_1.total} to the channel.',
                        label: 'Tell the team',
                        parameters: {text: '${http_1.total}'},
                    },
                ])}
            />
        );

        expect(screen.queryByRole('tooltip')).not.toBeInTheDocument();

        const detailsButton = screen.getByRole('button', {name: 'Details of Tell the team'});

        await userEvent.click(detailsButton);

        const details = screen.getByRole('tooltip');

        expect(details).toHaveTextContent('Posts total to the channel.');
        expect(details).toHaveTextContent('Data fromGet the order');
        expect(detailsButton).toHaveAccessibleDescription(/Posts total to the channel/);
        expect(getStep('Confirm it')).not.toHaveAttribute('data-source');
        expect(document.querySelectorAll('[data-source]')).toHaveLength(1);
        // From the order past the confirmation to the team, but not from the trigger.
        expect(document.querySelectorAll('[data-highlighted]')).toHaveLength(2);

        await userEvent.keyboard('{Escape}');

        expect(screen.queryByRole('tooltip')).not.toBeInTheDocument();
        expect(document.querySelectorAll('[data-highlighted]')).toHaveLength(0);
        expect(onLeave).not.toHaveBeenCalled();

        await userEvent.keyboard('{Escape}');

        expect(onLeave).toHaveBeenCalledTimes(1);
    });

    it('closes the details when another workflow is drawn', async () => {
        const {rerender} = render(getCanvas([sendMessage]));

        await userEvent.click(screen.getByRole('button', {name: 'Details of Send message'}));

        expect(screen.getByRole('tooltip')).toBeInTheDocument();

        rerender(getCanvas([sendEmail, sendMessage]));

        expect(screen.queryByRole('tooltip')).not.toBeInTheDocument();
    });

    it('keeps the details open while a finger scrolls them, and closes them when the mouse leaves', async () => {
        render(getCanvas([sendMessage]));

        await userEvent.click(screen.getByRole('button', {name: 'Details of Send message'}));

        const details = screen.getByRole('tooltip');

        vi.useFakeTimers();

        try {
            fireEvent.pointerLeave(details, {pointerType: 'touch'});

            act(() => vi.runAllTimers());

            expect(details).toBeInTheDocument();

            fireEvent.pointerLeave(details, {pointerType: 'mouse'});

            act(() => vi.runAllTimers());

            expect(details).not.toBeInTheDocument();
        } finally {
            vi.useRealTimers();
        }
    });

    it('shows on the card what a condition checks', () => {
        render(
            getCanvas([
                {
                    label: 'Is it paid?',
                    name: 'condition_1',
                    parameters: {expression: '=${http_1.paid} == true', rawExpression: true},
                    type: 'condition/v1',
                },
            ])
        );

        expect(getStep('Is it paid?')).toHaveTextContent('paid == true');
    });

    it('counts the apps that do not fit and still names them', () => {
        const tools = Array.from({length: 12}, (_, toolIndex) => ({
            name: `app${toolIndex}_1`,
            type: `app${toolIndex}/v1/run`,
        }));

        render(getCanvas([{clusterElements: {tools}, name: 'aiAgent_1', type: 'aiAgent/v1/chat'}]));

        const apps = within(getStep('Chat')).getAllByRole('listitem');

        expect(apps).toHaveLength(7);
        expect(apps[6]).toHaveTextContent('+6');
        expect(apps[6]).toHaveTextContent('App11: Run');
    });
});
