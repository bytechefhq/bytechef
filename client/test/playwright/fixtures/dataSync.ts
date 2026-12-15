/* eslint-disable react-hooks/rules-of-hooks -- Playwright fixtures use 'use' callback, not React hooks */
import {test as base} from '@playwright/test';

import {
    type DataSyncDeploymentI,
    type DataSyncI,
    createDataSyncViaApi,
    createDatabaseConnection,
    deployDataSyncProject,
} from '../utils/dataSyncUtils';
import {createSchema, dropSchema, skipUnlessDatabaseIsReachable} from '../utils/databaseUtils';
import {deleteConnection, deleteDeployment, getProjectWorkspaceId} from '../utils/deploymentUtils';
import {type ProjectFixturesType} from './project';

export interface DataSyncHelperI {
    connection: {id: number; name: string};
    create: () => Promise<DataSyncI>;
    deploy: (dataSync: Pick<DataSyncI, 'id' | 'projectId'>) => Promise<DataSyncDeploymentI>;
    schema: string;
    workspaceId: number;
}

export type DataSyncFixturesType = {
    dataSyncs: DataSyncHelperI;
};

export const dataSyncTest = base.extend<DataSyncFixturesType & ProjectFixturesType>({
    dataSyncs: async ({page, project}, use) => {
        await skipUnlessDatabaseIsReachable();

        const schema = await createSchema();
        const workspaceId = await getProjectWorkspaceId(page, project.id);

        const connection = await createDatabaseConnection(page, workspaceId);
        const deploymentIds: number[] = [];

        await use({
            connection,
            create: () => createDataSyncViaApi(page, workspaceId, project.id),
            deploy: async (dataSync) => {
                const deployment = await deployDataSyncProject(page, dataSync, {
                    destination: connection.id,
                    source: connection.id,
                });

                deploymentIds.push(deployment.deploymentId);

                return deployment;
            },
            schema,
            workspaceId,
        });

        for (const deploymentId of deploymentIds) {
            await deleteDeployment(page, deploymentId).catch(() => undefined);
        }

        await deleteConnection(page, connection.id).catch(() => undefined);

        await dropSchema(schema);
    },
});
