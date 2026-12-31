import {expect, mergeTests} from '@playwright/test';

import {loginTest, scriptedAgentsTest} from '../../fixtures';
import {AiAgentPage} from '../../pages/aiAgentPage';
import {readAiAgent} from '../../utils/aiAgentUtils';

const test = mergeTests(loginTest(), scriptedAgentsTest);

const CALLER_BUTTON_NAME = /^Set .*first number.* to the person in the chat$/i;
const CLEAR_BUTTON_NAME = /^Set another value for .*first number/i;

test.describe('The person in the chat as an input of a tool', () => {
    test('is chosen, kept and removed', async ({authenticatedPage: page, scriptedAgents}) => {
        test.setTimeout(120000);

        const {project} = scriptedAgents;

        const aiAgent = await scriptedAgents.createAdder({title: `Adder ${project.name}`});

        const aiAgentPage = new AiAgentPage(page);

        const dialog = page.getByRole('dialog');

        const openTool = async () => {
            await aiAgentPage.goto(project.id, aiAgent.id);

            await aiAgentPage.toolRow('mathHelper', 'addition').getByRole('button', {name: 'Configure tool'}).click();

            await expect(dialog).toBeVisible();
        };

        const save = async () => {
            await dialog.getByRole('button', {exact: true, name: 'Save'}).click();

            await expect(dialog).toBeHidden({timeout: 30000});
        };

        const readFirstNumber = async () => {
            const {elements} = await readAiAgent(page, aiAgent.id);

            const tool = elements.find(({kind}) => kind === 'TOOL');

            return (tool?.parameters?.parameters as Record<string, unknown> | undefined)?.firstNumber;
        };

        await openTool();

        await dialog.getByRole('button', {name: CALLER_BUTTON_NAME}).click();

        await expect(page.getByRole('menuitem')).toHaveText(['ID']);

        await page.getByRole('menuitem', {name: 'ID'}).click();

        await expect(dialog.getByText('ID of the person in the chat')).toBeVisible();

        await save();

        expect(await readFirstNumber()).toBe('${__caller.id}');

        await openTool();

        await expect(dialog.getByText('ID of the person in the chat')).toBeVisible();

        await dialog.getByRole('button', {name: CLEAR_BUTTON_NAME}).click();

        await expect(dialog.getByText('ID of the person in the chat')).toBeHidden();
        await expect(dialog.getByRole('button', {name: CALLER_BUTTON_NAME})).toBeVisible();
    });
});
