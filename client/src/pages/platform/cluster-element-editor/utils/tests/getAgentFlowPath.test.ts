import {describe, expect, it} from 'vitest';

import getAgentFlowPath from '../getAgentFlowPath';

const writer = {height: 80, width: 200, x: 0, y: 300};
const critic = {height: 80, width: 200, x: 240, y: 300};

describe('getAgentFlowPath', () => {
    it('draws a straight line to the agent beside it', () => {
        expect(getAgentFlowPath({hasLabel: false, source: writer, span: 1, target: critic}).path).toBe(
            'M 200,340 L 240,340'
        );
    });

    it('draws an arc above the agents when the line has a label', () => {
        const {labelX, labelY, path} = getAgentFlowPath({hasLabel: true, source: writer, span: 1, target: critic});

        expect(path).toBe('M 150,300 C 150,240 290,240 290,300');
        expect(labelX).toBe(220);
        expect(labelY).toBe(255);
    });

    it('draws a higher arc for a line that leads back, so that it does not cover the way there', () => {
        const {labelY: labelYThere} = getAgentFlowPath({hasLabel: true, source: writer, span: 1, target: critic});
        const {labelY: labelYBack} = getAgentFlowPath({hasLabel: true, source: critic, span: -1, target: writer});

        expect(labelYBack).toBeLessThan(labelYThere);
    });

    it('draws an arc when the next agent was dragged to the other side', () => {
        const {path} = getAgentFlowPath({hasLabel: false, source: critic, span: 1, target: writer});

        expect(path).toContain(' C ');
    });
});
