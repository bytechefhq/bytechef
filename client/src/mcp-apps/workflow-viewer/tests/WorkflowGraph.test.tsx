import {act, render, waitFor} from '@testing-library/react';
import {afterEach, describe, expect, it, vi} from 'vitest';

import WorkflowGraph from '../WorkflowGraph';
import {SAMPLE_GRAPH_WORKFLOW_DEFINITION} from '../fixtures/sampleGraphWorkflow';

class IdentityMatrix {
    readonly m22 = 1;
}

class ControlledResizeObserver {
    static observers: ControlledResizeObserver[] = [];

    readonly targets = new Set<Element>();

    private readonly callback: ResizeObserverCallback;

    constructor(callback: ResizeObserverCallback) {
        this.callback = callback;

        ControlledResizeObserver.observers.push(this);
    }

    disconnect() {
        this.targets.clear();
    }

    notify(isResized: (target: Element) => boolean, width: number) {
        const entries = [...this.targets]
            .filter(isResized)
            .map((target) => ({contentRect: {width}, target}) as unknown as ResizeObserverEntry);

        if (entries.length > 0) {
            this.callback(entries, this);
        }
    }

    observe(target: Element) {
        this.targets.add(target);
    }

    unobserve(target: Element) {
        this.targets.delete(target);
    }
}

const resize = (isResized: (target: Element) => boolean, width: number) =>
    act(async () => {
        ControlledResizeObserver.observers.forEach((observer) => observer.notify(isResized, width));
    });

describe('WorkflowGraph', () => {
    afterEach(() => {
        ControlledResizeObserver.observers = [];

        vi.restoreAllMocks();
        vi.unstubAllGlobals();
    });

    it('renders the frame and start marker of a graph task', async () => {
        const {container} = render(
            <div style={{height: 600, width: 800}}>
                <WorkflowGraph workflowDefinition={SAMPLE_GRAPH_WORKFLOW_DEFINITION} />
            </div>
        );

        await waitFor(() => expect(container.querySelector('[data-nodetype="graphFrame"]')).toBeInTheDocument(), {
            timeout: 10000,
        });

        expect(container.querySelector('[data-graph-frame-id="triage"]')).toBeInTheDocument();
        expect(container.querySelector('[data-nodetype="graphStart"]')).toHaveTextContent('Start');
        expect(container.querySelector('.react-flow__node-graphFrame .react-flow__handle')).toBeInTheDocument();
    });

    it('keeps the nodes visible when a new width lays the graph out again', async () => {
        vi.stubGlobal('DOMMatrixReadOnly', IdentityMatrix);
        vi.stubGlobal('ResizeObserver', ControlledResizeObserver);
        vi.spyOn(HTMLElement.prototype, 'offsetHeight', 'get').mockReturnValue(50);
        vi.spyOn(HTMLElement.prototype, 'offsetWidth', 'get').mockReturnValue(200);

        const {container} = render(<WorkflowGraph workflowDefinition={SAMPLE_GRAPH_WORKFLOW_DEFINITION} />);

        const findNode = () => container.querySelector<HTMLElement>('.react-flow__node-readonly')!;

        await waitFor(() => expect(findNode()).toBeInTheDocument(), {timeout: 10000});

        await resize((target) => target.classList.contains('react-flow__node'), 200);

        expect(findNode().style.visibility).toBe('visible');

        const transformBeforeResize = findNode().style.transform;

        await resize((target) => target === container.firstElementChild, 1400);

        await waitFor(() => expect(findNode().style.transform).not.toBe(transformBeforeResize), {timeout: 10000});

        expect(findNode().style.visibility).toBe('visible');
    });
});
