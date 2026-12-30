import {ClusterElementsType, NodeDataType, PropertyAllType} from '@/shared/types';
import {describe, expect, it} from 'vitest';

import getAgentGroupProperties from '../getAgentGroupProperties';

const text = (name: string) => ({controlType: 'TEXT', name, type: 'STRING'});

const properties = [
    text('startNode'),
    {
        controlType: 'ARRAY_BUILDER',
        items: [{properties: [text('from'), text('to'), text('condition')], type: 'OBJECT'}],
        name: 'transitions',
        type: 'ARRAY',
    },
] as unknown as PropertyAllType[];

const rootClusterElements = {
    agents: [
        {name: 'triage', type: 'springAgent/v1/agent'},
        {
            clusterElements: {
                agents: [
                    {label: 'Writer', name: 'writer', type: 'springAgent/v1/agent'},
                    {name: 'critic', type: 'springAgent/v1/agent'},
                ],
            },
            name: 'review',
            type: 'springAgent/v1/graph',
        },
    ],
} as unknown as ClusterElementsType;

const review = {
    clusterElementType: 'agents',
    componentName: 'springAgent',
    workflowNodeName: 'review',
} as NodeDataType;

describe('getAgentGroupProperties', () => {
    it("offers the group's own agents for the start and the transitions", () => {
        const [startNode, transitions] = getAgentGroupProperties(properties, review, rootClusterElements)!;
        const [from, to, condition] = (transitions.items as PropertyAllType[])[0].properties!;

        const options = [
            {label: 'Writer (writer)', value: 'writer'},
            {label: 'critic', value: 'critic'},
        ];

        for (const property of [startNode, from, to]) {
            expect(property).toMatchObject({controlType: 'SELECT', options});
        }

        expect(condition).toEqual(text('condition'));
    });

    it('keeps the texts while the group has no agents, and the fields of every other node', () => {
        expect(getAgentGroupProperties(properties, {...review, workflowNodeName: 'triage'}, rootClusterElements)).toBe(
            properties
        );
        expect(getAgentGroupProperties(properties, {...review, componentName: 'other'}, rootClusterElements)).toBe(
            properties
        );
        expect(getAgentGroupProperties(properties, undefined, rootClusterElements)).toBe(properties);
    });
});
