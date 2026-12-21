import {type ManagementMcpToolSectionType} from '../hooks/useManagementMcpTools';

const TOOL_NAMES_BY_BUILD_TOOL_NAME: Record<string, string[]> = {
    buildAiAgent: ['createAiAgent'],
    buildCodeWorkflow: ['createCodeWorkflow'],
    buildCustomComponent: ['createCustomComponent', 'updateCustomComponentSource', 'deleteCustomComponent'],
    buildEmbeddedAutomationWorkflow: ['createEmbeddedAutomationWorkflow'],
    buildEmbeddedIntegrationWorkflow: ['createIntegration', 'createIntegrationWorkflow'],
    buildWorkflow: ['createProjectWorkflow'],
    importWorkflow: ['createProjectWorkflow'],
};

const getStillPossibleToolNames = (
    tool: ManagementMcpToolSectionType['tools'][number],
    sections: ManagementMcpToolSectionType[]
) => {
    const toolNames = TOOL_NAMES_BY_BUILD_TOOL_NAME[tool.name];

    if (!tool.enabled || !toolNames) {
        return [];
    }

    const tools = sections.flatMap((section) => section.tools);

    return toolNames.filter((toolName) =>
        tools.some((candidateTool) => candidateTool.name === toolName && !candidateTool.enabled)
    );
};

export default getStillPossibleToolNames;
