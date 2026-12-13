import {describe, expect, it} from 'vitest';

import {extractApiCollectionData} from '../extractApiCollectionData';

describe('extractApiCollectionData', () => {
    it('reads the collection and its endpoints', () => {
        expect(
            extractApiCollectionData({
                collectionVersion: 1,
                contextPath: 'customers',
                description: null,
                enabled: true,
                endpoints: [
                    {
                        enabled: true,
                        httpMethod: 'GET',
                        id: 11,
                        name: 'Get customer',
                        path: '/{id}',
                        workflowLabel: 'Look up a customer',
                        workflowUuid: 'uuid-1',
                    },
                ],
                environment: 'PRODUCTION',
                id: 7,
                name: 'Customers API',
                projectName: 'CRM',
                projectVersion: 2,
            })
        ).toEqual({
            collectionVersion: 1,
            contextPath: 'customers',
            description: undefined,
            enabled: true,
            endpoints: [
                {
                    enabled: true,
                    httpMethod: 'GET',
                    id: 11,
                    name: 'Get customer',
                    path: '/{id}',
                    workflowLabel: 'Look up a customer',
                    workflowUuid: 'uuid-1',
                },
            ],
            environment: 'PRODUCTION',
            id: 7,
            name: 'Customers API',
            projectName: 'CRM',
            projectVersion: 2,
        });
    });

    it('drops endpoints that are not objects', () => {
        const apiCollection = extractApiCollectionData({endpoints: [null, 'GET', {path: '/a'}], name: 'API'});

        expect(apiCollection?.endpoints).toHaveLength(1);
        expect(apiCollection?.endpoints[0]).toMatchObject({enabled: false, httpMethod: 'UNKNOWN', path: '/a'});
    });

    it.each([undefined, null, 'text', [], {error: 'not found'}, {name: 'API'}, {endpoints: []}])(
        'returns undefined for %j',
        (structuredContent) => {
            expect(extractApiCollectionData(structuredContent)).toBeUndefined();
        }
    );
});
