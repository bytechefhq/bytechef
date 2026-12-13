import {ApiCollectionDataI} from '../extractApiCollectionData';

export const SAMPLE_API_COLLECTION: ApiCollectionDataI = {
    collectionVersion: 1,
    contextPath: 'customers',
    description: 'Customer endpoints backed by the CRM workflows.',
    enabled: true,
    endpoints: [
        {
            enabled: true,
            httpMethod: 'GET',
            id: 11,
            name: 'Get customer',
            path: '/{id}',
            workflowLabel: 'Look up a customer',
            workflowUuid: '6f1c2f4e-2c1a-4f53-9d6e-1b5f0c7e8a90',
        },
        {
            enabled: true,
            httpMethod: 'POST',
            id: 12,
            name: 'Create customer',
            path: '/',
            workflowLabel: 'Create a customer in the CRM',
            workflowUuid: '1c8b2f3a-7d2e-4b0f-8e2c-9a1d3f5b7c21',
        },
        {
            enabled: false,
            httpMethod: 'DELETE',
            id: 13,
            name: 'Delete customer',
            path: '/{id}',
            workflowUuid: 'e0a4c9d2-51b7-4c6e-9f38-2d7b6a0c4f15',
        },
    ],
    environment: 'PRODUCTION',
    id: 7,
    name: 'Customers API',
    projectName: 'CRM',
    projectVersion: 2,
};
