/* eslint-disable react-hooks/rules-of-hooks -- Playwright fixtures use 'use' callback, not React hooks */
import {test as base} from '@playwright/test';

import {deleteConnectionThroughApi, listProjectDeployments} from '../utils/aiHubUtils';
import {
    type DataSyncDeploymentI,
    type DataSyncI,
    createDataSyncViaApi,
    createDatabaseConnection,
    deleteDataSyncViaApi,
    deployDataSyncProject,
    listProjectDataSyncs,
} from '../utils/dataSyncUtils';
import {createSchema, dropSchema, skipUnlessDatabaseIsReachable} from '../utils/databaseUtils';
import {deleteDeployment, getProjectWorkspaceId} from '../utils/deploymentUtils';
import {type ProjectFixturesType} from './project';

export interface DataSyncHelperI {
    connection: {id: number; name: string};
    create: () => Promise<DataSyncI>;
    createConnection: () => Promise<{id: number; name: string}>;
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

        const connectionIds: number[] = [];

        const createConnection = async () => {
            const createdConnection = await createDatabaseConnection(page, workspaceId);

            connectionIds.push(createdConnection.id);

            return createdConnection;
        };

        const connection = await createConnection();

        await use({
            connection,
            create: () => createDataSyncViaApi(page, workspaceId, project.id),
            createConnection,
            deploy: (dataSync) =>
                deployDataSyncProject(page, dataSync, {destination: connection.id, source: connection.id}),
            schema,
            workspaceId,
        });

        try {
            const deployments = await listProjectDeployments(page, {projectId: Number(project.id), workspaceId});

            for (const deployment of deployments) {
                await deleteDeployment(page, deployment.id);
            }

            const projectDataSyncs = await listProjectDataSyncs(page, workspaceId, project.id);

            for (const projectDataSync of projectDataSyncs) {
                const {errors} = await deleteDataSyncViaApi(page, projectDataSync.id);

                if (errors?.length) {
                    console.warn(`Failed to delete data sync ${projectDataSync.id}:`, errors[0].message);
                }
            }

            for (const connectionId of connectionIds) {
                await deleteConnectionThroughApi(page, connectionId);
            }
        } catch (error) {
            console.warn(`Failed to clean up the data syncs of project ${project.id}:`, error);
        } finally {
            await dropSchema(schema);
        }
    },
});
