/* eslint-disable react-hooks/rules-of-hooks -- Playwright fixtures use 'use' callback, not React hooks */
import {test as base} from '@playwright/test';

import {prepareAiHub} from '../utils/aiHubUtils';
import {DEVELOPMENT_ENVIRONMENT_ID} from '../utils/apiUtils';
import {ensureAuthenticated} from '../utils/auth';
import {lastUsedModelStorageKey, waitForAppWorkspaceId} from '../utils/copilotUtils';
import {
    SCRIPTED_MODEL_SELECTION,
    SCRIPTED_PROVIDER_CATALOG,
    type ScriptedHubModelI,
    pointOllamaAt,
    startScriptedHubModel,
} from '../utils/scriptedHubModel';

const PROVIDER_TURN_TIMEOUT = 600000;

export type ScriptedAssistantFixturesType = {
    scriptedAssistant: ScriptedHubModelI;
};

export const scriptedAssistantTest = base.extend<ScriptedAssistantFixturesType>({
    scriptedAssistant: [
        async ({page}, use) => {
            await ensureAuthenticated(page);

            const workspaceIdPromise = waitForAppWorkspaceId(page);

            await page.goto('/automation/projects');

            const storageKey = lastUsedModelStorageKey(await workspaceIdPromise);

            await page.evaluate(({key, model}) => window.localStorage.setItem(key, JSON.stringify(model)), {
                key: storageKey,
                model: SCRIPTED_MODEL_SELECTION,
            });

            await prepareAiHub(page, {
                defaultModel: SCRIPTED_MODEL_SELECTION,
                providerCatalog: SCRIPTED_PROVIDER_CATALOG,
            });

            const model = await startScriptedHubModel();

            try {
                const restoreProvider = await pointOllamaAt(page, model.baseUrl, DEVELOPMENT_ENVIRONMENT_ID);

                try {
                    await use(model);
                } finally {
                    await restoreProvider();
                }
            } finally {
                await model.close();
            }
        },
        {timeout: PROVIDER_TURN_TIMEOUT},
    ],
});
