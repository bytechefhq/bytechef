import {ApiCollection} from '@/ee/shared/middleware/automation/api-platform';

import ApiCollectionEndpointList from './ApiCollectionEndpointList';

interface ApiCollectionEndpointsProps {
    apiCollection: ApiCollection;
}

const ApiCollectionEndpoints = ({apiCollection}: ApiCollectionEndpointsProps) => (
    <ApiCollectionEndpointList
        apiCollectionEndpoints={apiCollection.endpoints}
        apiCollectionId={apiCollection.id!}
        collectionVersion={apiCollection.collectionVersion!}
        contextPath={apiCollection.contextPath}
        projectDeploymentId={apiCollection.projectDeploymentId!}
        projectId={apiCollection.projectId}
        projectVersion={apiCollection.projectVersion}
    />
);

export default ApiCollectionEndpoints;
