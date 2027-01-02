/* eslint-disable react-hooks/rules-of-hooks -- Playwright fixtures use 'use' callback, not React hooks */
import {type FrameLocator, type Locator, expect, mergeTests} from '@playwright/test';

import {
    type DataTableColumnI,
    acceptAppDraft,
    chooseAppPreviewNeeds,
    createDataTable,
    dropDataTables,
    importDataTableRows,
    saveAppNeeds,
} from '../utils/appUtils';
import getRandomString from '../utils/getRandomString';
import {internalApi} from '../utils/rbacUtils';
import {byteChefAppTest, openViewer, readByteChefAppSource} from './byteChefApp';
import {scriptedAgentsTest} from './scriptedAgents';

const COLUMNS: DataTableColumnI[] = [{name: 'item', type: 'STRING'}];

export interface ByteChefAppChatI {
    addRequest: () => Promise<void>;
    app: FrameLocator;
    chat: Locator;
    messageBox: Locator;
    open: () => Promise<void>;
}

export type ByteChefAppChatFixturesType = {
    chatApp: ByteChefAppChatI;
    chatRequiresApproval: boolean;
};

export const byteChefAppChatTest = mergeTests(scriptedAgentsTest, byteChefAppTest).extend<ByteChefAppChatFixturesType>({
    chatApp: async (
        {adminApi, chatRequiresApproval, cleanUpAfterwards, createByteChefApp, page, scriptedAgents, workspaceId},
        use
    ) => {
        const tableName = `chat_${getRandomString().slice(0, 8)}`;

        cleanUpAfterwards(`drop the data tables ${tableName}`, () => dropDataTables(adminApi, workspaceId, tableName));

        const tableId = await createDataTable(adminApi, workspaceId, tableName, COLUMNS);

        const agentTitle = `Request helper ${scriptedAgents.project.name}`;

        if (chatRequiresApproval) {
            await scriptedAgents.createAdder({requiresApproval: true, title: agentTitle});
        } else {
            await scriptedAgents.createListener(agentTitle);
        }

        const {deploymentId, workflows} = await scriptedAgents.deploy();

        expect(workflows, 'the project has only the workflow of its agent').toHaveLength(1);

        const {uuid: projectUuid} = await internalApi<{uuid: string}>(
            adminApi,
            'GET',
            `/projects/${scriptedAgents.project.id}`
        );

        const {appId, instanceId} = await createByteChefApp(readByteChefAppSource('chat'));

        await saveAppNeeds(adminApi, appId, {
            agents: [{key: 'helper', projectUuid, workflowUuid: workflows[0].workflowUuid}],
            tables: [
                {
                    columns: COLUMNS,
                    key: 'requests',
                    operations: ['READ'],
                    serverSetValues: [],
                    tableName,
                    writableColumns: [],
                },
            ],
        });

        await acceptAppDraft(adminApi, appId);

        await chooseAppPreviewNeeds(adminApi, appId, {
            agents: [{id: String(deploymentId), key: 'helper'}],
            tables: [{id: tableId, key: 'requests'}],
        });

        const chat = page.getByRole('region', {name: 'Chat'});

        const messageBox = chat.getByRole('textbox', {name: 'Message'});

        const open = async () => {
            await openViewer(page, instanceId, true);

            await expect(chat.getByRole('heading', {name: agentTitle})).toBeVisible({timeout: 30000});
        };

        await open();

        await use({
            addRequest: () => importDataTableRows(adminApi, tableId, ['item', 'Desk']),
            app: page.frameLocator('iframe'),
            chat,
            messageBox,
            open,
        });
    },
    chatRequiresApproval: [false, {option: true}],
});
