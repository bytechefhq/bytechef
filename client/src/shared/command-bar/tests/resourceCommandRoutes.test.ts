import {buildEmbeddedSearchResultRoute, buildSearchResultRoute} from '@/shared/command-bar/resourceCommandRoutes';
import {EmbeddedSearchAssetType, SearchAssetType} from '@/shared/middleware/graphql';
import {describe, expect, it} from 'vitest';

describe('buildSearchResultRoute', () => {
    it('routes a workflow to its project-workflow editor', () => {
        expect(buildSearchResultRoute({id: '77', projectId: '5', type: SearchAssetType.Workflow})).toBe(
            '/automation/projects/5/project-workflows/77'
        );
    });

    it('routes a project through its first project workflow', () => {
        expect(buildSearchResultRoute({id: '5', projectWorkflowId: '77', type: SearchAssetType.Project})).toBe(
            '/automation/projects/5/project-workflows/77'
        );
    });

    it('routes a project with no workflows to the projects list', () => {
        expect(buildSearchResultRoute({id: '5', type: SearchAssetType.Project})).toBe('/automation/projects');
    });

    it('routes a data table to the unhyphenated path', () => {
        expect(buildSearchResultRoute({id: '3', type: SearchAssetType.DataTable})).toBe('/automation/datatables/3');
    });

    it('routes an asset file to its detail page', () => {
        expect(buildSearchResultRoute({id: '7', type: SearchAssetType.AssetFile})).toBe('/automation/asset-files/7');
    });

    it('routes a type with no detail route to its list page, naming the item to open', () => {
        expect(buildSearchResultRoute({id: '4', type: SearchAssetType.Connection})).toBe(
            '/automation/connections?connectionId=4'
        );
        expect(buildSearchResultRoute({id: '4', type: SearchAssetType.Deployment})).toBe(
            '/automation/deployments?projectDeploymentId=4'
        );
        expect(buildSearchResultRoute({id: '4', type: SearchAssetType.ApiCollection})).toBe(
            '/automation/api-platform/api-collections?apiCollectionId=4'
        );
    });

    it('routes an MCP or A2A server to its list page, naming the server to open', () => {
        expect(buildSearchResultRoute({id: '4', type: SearchAssetType.McpServer})).toBe(
            '/automation/mcp-servers?mcpServerId=4'
        );
        expect(buildSearchResultRoute({id: '4', type: SearchAssetType.A2AServer})).toBe(
            '/automation/a2a-servers?a2aServerId=4'
        );
    });

    it('gives an API endpoint no route', () => {
        expect(buildSearchResultRoute({id: '4', type: SearchAssetType.ApiEndpoint})).toBeUndefined();
    });

    it('routes a knowledge base document to its knowledge base page', () => {
        const route = buildSearchResultRoute({
            id: '6',
            knowledgeBaseId: '2',
            type: SearchAssetType.KnowledgeBaseDocument,
        });

        expect(route).toBe('/automation/knowledge-bases/2');
        expect(route).not.toContain('/documents/');
    });

    describe('with the redesigned lists', () => {
        it.each([
            [SearchAssetType.ApiCollection, '/automation/api-platform/api-collections2?apiCollectionId=4'],
            [SearchAssetType.A2AServer, '/automation/a2a-servers2?a2aServerId=4'],
            [SearchAssetType.McpServer, '/automation/mcp-servers2?mcpServerId=4'],
            [SearchAssetType.Connection, '/automation/connections2?connectionId=4'],
            [SearchAssetType.Deployment, '/automation/project-deployments2?projectDeploymentId=4'],
            [SearchAssetType.KnowledgeBase, '/automation/knowledge-bases2/4'],
            [SearchAssetType.Project, '/automation/projects2'],
        ])('routes a %s to its redesigned page', (type, route) => {
            expect(buildSearchResultRoute({id: '4', type}, true)).toBe(route);
        });

        it('routes a knowledge base document to its redesigned knowledge base page', () => {
            expect(
                buildSearchResultRoute(
                    {id: '6', knowledgeBaseId: '2', type: SearchAssetType.KnowledgeBaseDocument},
                    true
                )
            ).toBe('/automation/knowledge-bases2/2');
        });

        it('keeps the pages that have no redesigned version', () => {
            expect(buildSearchResultRoute({id: '3', type: SearchAssetType.DataTable}, true)).toBe(
                '/automation/datatables/3'
            );
            expect(
                buildSearchResultRoute({id: '5', projectWorkflowId: '77', type: SearchAssetType.Project}, true)
            ).toBe('/automation/projects/5/project-workflows/77');
            expect(buildSearchResultRoute({id: '77', projectId: '5', type: SearchAssetType.Workflow}, true)).toBe(
                '/automation/projects/5/project-workflows/77'
            );
        });
    });

    it('routes a knowledge base document with no knowledge base id to undefined', () => {
        expect(buildSearchResultRoute({id: '6', type: SearchAssetType.KnowledgeBaseDocument})).toBeUndefined();
    });
});

describe('buildEmbeddedSearchResultRoute', () => {
    it.each([
        [EmbeddedSearchAssetType.AutomationProject, '/embedded/automations?projectId=4'],
        [EmbeddedSearchAssetType.ConnectedUser, '/embedded/connected-users?connectedUserId=4'],
        [EmbeddedSearchAssetType.Connection, '/embedded/connections?connectionId=4'],
        [EmbeddedSearchAssetType.Integration, '/embedded/integrations?integrationId=4'],
        [
            EmbeddedSearchAssetType.IntegrationInstanceConfiguration,
            '/embedded/configurations?integrationInstanceConfigurationId=4',
        ],
        [EmbeddedSearchAssetType.McpServer, '/embedded/mcp-servers?mcpServerId=4'],
    ])('routes a %s to its list page, naming the item to open', (type, route) => {
        expect(buildEmbeddedSearchResultRoute({id: '4', type})).toBe(route);
    });

    it.each([
        [EmbeddedSearchAssetType.AutomationProject, '/embedded/automations2?projectId=4'],
        [EmbeddedSearchAssetType.ConnectedUser, '/embedded/connected-users2?connectedUserId=4'],
        [EmbeddedSearchAssetType.Connection, '/embedded/connections2?connectionId=4'],
        [EmbeddedSearchAssetType.Integration, '/embedded/integrations2?integrationId=4'],
        [
            EmbeddedSearchAssetType.IntegrationInstanceConfiguration,
            '/embedded/configurations2?integrationInstanceConfigurationId=4',
        ],
        [EmbeddedSearchAssetType.McpServer, '/embedded/mcp-servers2?mcpServerId=4'],
    ])('routes a %s to its redesigned list page', (type, route) => {
        expect(buildEmbeddedSearchResultRoute({id: '4', type}, true)).toBe(route);
    });

    it('opens an automation configuration in its project in Development and on the configurations page elsewhere', () => {
        const result = {id: '4', projectId: '9', type: EmbeddedSearchAssetType.AutomationProjectConfiguration};

        expect(buildEmbeddedSearchResultRoute(result, false, true)).toBe(
            '/embedded/automations?projectId=9&tab=configurations'
        );
        expect(buildEmbeddedSearchResultRoute(result, true, true)).toBe(
            '/embedded/automations2?projectId=9&tab=configurations'
        );
        expect(buildEmbeddedSearchResultRoute(result, true)).toBe('/embedded/automation-configurations?projectId=9');
    });

    it('opens a workflow in its editor', () => {
        expect(
            buildEmbeddedSearchResultRoute({
                id: '4',
                projectId: '9',
                type: EmbeddedSearchAssetType.AutomationWorkflow,
                workflowUuid: 'uuid-4',
            })
        ).toBe('/embedded/automations/uuid-4/editor');
        expect(
            buildEmbeddedSearchResultRoute({
                id: '4',
                integrationId: '9',
                type: EmbeddedSearchAssetType.IntegrationWorkflow,
            })
        ).toBe('/embedded/integrations/9/integration-workflows/4');
    });

    it('opens a code workflow in the list of its project or integration', () => {
        expect(
            buildEmbeddedSearchResultRoute({
                codeWorkflow: true,
                id: '4',
                projectId: '9',
                type: EmbeddedSearchAssetType.AutomationWorkflow,
                workflowUuid: 'uuid-4',
            })
        ).toBe('/embedded/automations?projectId=9');
        expect(
            buildEmbeddedSearchResultRoute({
                codeWorkflow: true,
                id: '4',
                integrationId: '9',
                type: EmbeddedSearchAssetType.IntegrationWorkflow,
            })
        ).toBe('/embedded/integrations?integrationId=9');
    });

    it("opens the integration's configurations tab for an instance configuration in Development", () => {
        expect(
            buildEmbeddedSearchResultRoute(
                {id: '4', integrationId: '9', type: EmbeddedSearchAssetType.IntegrationInstanceConfiguration},
                false,
                true
            )
        ).toBe('/embedded/integrations?integrationId=9&tab=configurations');
    });
});
