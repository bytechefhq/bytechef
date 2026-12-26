import {type FrameLocator, type Locator, type Page, expect} from '@playwright/test';

import {type ScriptedHubModelI} from '../utils/scriptedHubModel';
import {type ScriptedToolCallI} from '../utils/scriptedModel';
import {AiHubPage} from './aiHubPage';

const TURN_TIMEOUT = 60000;

export interface ByteChefAppBuilderStateI {
    acceptedSourceSha256: string | null;
    appId: number;
    draftAccepted: boolean;
    missingNeeds: string[];
    name: string;
    pendingWorkflowKeys: string[];
    plan: Record<string, unknown>;
    planSha256: string;
    previewInstanceId: number;
    projectId: number;
    sourceUnread: boolean;
}

export interface ScreenBuildI {
    saved: boolean;
    sourceSha256: string | null;
    summary: string;
}

export const toolCall = (name: string, toolArguments: Record<string, unknown>): ScriptedToolCallI => ({
    arguments: toolArguments,
    name,
});

export async function clickWhenPointerArrives(locator: Locator): Promise<void> {
    await expect(async () => {
        await locator.page().mouse.move(0, 0);

        await locator.hover({timeout: 5000});

        const isHovered = await locator.evaluate((element) => element.matches(':hover'));

        expect(isHovered, 'the browser sends the pointer to the frame of the app').toBe(true);
    }).toPass({timeout: 30000});

    await locator.click();
}

const toJsonPart = (message: string) => message.slice(message.indexOf('{'), message.lastIndexOf('}') + 1);

export class ByteChefAppBuilderPage {
    readonly aiHubPage: AiHubPage;
    readonly allowButton: Locator;
    readonly approvalCard: Locator;
    readonly denyButton: Locator;
    readonly model: ScriptedHubModelI;
    readonly page: Page;
    readonly undoButton: Locator;

    constructor(page: Page, model: ScriptedHubModelI) {
        this.aiHubPage = new AiHubPage(page);
        this.allowButton = page.getByRole('button', {exact: true, name: 'Allow'});
        this.approvalCard = this.aiHubPage.toolApprovalCards.filter({has: this.allowButton}).last();
        this.denyButton = page.getByRole('button', {exact: true, name: 'Deny'});
        this.model = model;
        this.page = page;
        this.undoButton = page.getByRole('button', {exact: true, name: 'Undo'});
    }

    async goto(): Promise<void> {
        await this.aiHubPage.goto();

        await this.aiHubPage.setBuildMode(true);
    }

    async send(message: string, ...toolCalls: ScriptedToolCallI[]): Promise<void> {
        this.model.callTools(...toolCalls);

        await this.aiHubPage.sendAndWaitForTurnEnd(message, TURN_TIMEOUT);

        await expect(this.aiHubPage.runErrors).toHaveCount(0);
    }

    async runTool<ResultType>(message: string, call: ScriptedToolCallI): Promise<ResultType> {
        await this.send(message, call);

        return this.readToolResult<ResultType>();
    }

    readToolResult<ResultType>(): ResultType {
        const result = this.model.lastMessage();

        const answers = this.model.toolResults().map((toolResult) => toolResult.slice(0, 1000));

        expect(result, `the tools answered:\n${answers.join('\n')}`).toMatch(/^[[{]/);

        return JSON.parse(result) as ResultType;
    }

    async requestApproval(message: string, call: ScriptedToolCallI): Promise<void> {
        await this.send(message, call);

        await expect(this.allowButton).toBeVisible();
    }

    async openUnreadSources(): Promise<void> {
        const loadingSource = this.approvalCard.getByText('Loading the source.');
        const unopenedSource = this.approvalCard.getByRole('listitem').filter({hasText: 'Not opened yet.'});

        await expect(async () => {
            if ((await unopenedSource.count()) > 0) {
                const showButton = unopenedSource.first().getByRole('button', {name: /^Show the source of /});

                await showButton.click({timeout: 5000});
            }

            await expect(loadingSource).toHaveCount(0, {timeout: 30000});

            await expect(this.allowButton).toBeEnabled({timeout: 2000});
        }).toPass({timeout: 90000});
    }

    async allow(toolName: string): Promise<string> {
        await expect(this.allowButton).toBeEnabled({timeout: 30000});

        await this.allowButton.click();

        return this.waitForDecision(toolName);
    }

    async allowAndRead<ResultType>(toolName: string): Promise<ResultType> {
        const message = await this.allow(toolName);

        expect(message).toContain('approved and executed');

        return JSON.parse(toJsonPart(message)) as ResultType;
    }

    async waitForDecision(toolName: string): Promise<string> {
        await expect.poll(() => this.model.lastMessage(), {timeout: 30000}).toContain(`Tool: ${toolName}`);

        const message = this.model.lastMessage();

        await this.aiHubPage.waitForTurnEnd(TURN_TIMEOUT);

        return message;
    }

    async buildWorkflow(message: string, projectId: number, definition: object): Promise<string> {
        await this.send(
            message,
            toolCall('buildWorkflow', {request: `${message} Add it to project ${projectId}.`}),
            toolCall('createProjectWorkflow', {definition: JSON.stringify(definition), projectId})
        );

        return this.model.lastMessage();
    }

    async buildScreen(
        message: string,
        appId: number,
        source: string,
        currentSha256: string | null
    ): Promise<ScreenBuildI> {
        await this.send(
            message,
            toolCall('buildByteChefAppUi', {appId, request: message}),
            toolCall('getAppContext', {}),
            toolCall('saveAppSource', {source, ...(currentSha256 ? {expectedSha256: currentSha256} : {})})
        );

        return this.readToolResult<ScreenBuildI>();
    }

    previewFrame(appName: string): Locator {
        return this.page.getByTitle(`Preview of ${appName}`);
    }

    app(appName: string): FrameLocator {
        return this.previewFrame(appName).contentFrame().locator('iframe').contentFrame();
    }
}
