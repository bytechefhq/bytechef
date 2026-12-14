import {render, waitFor} from '@testing-library/react';
import {describe, expect, it} from 'vitest';

import WorkflowGraph from '../WorkflowGraph';
import {SAMPLE_GRAPH_WORKFLOW_DEFINITION} from '../fixtures/sampleGraphWorkflow';

describe('WorkflowGraph', () => {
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
});
