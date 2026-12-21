import {ManagementMcpToolAreaId, ManagementMcpToolSectionId} from '@/shared/middleware/graphql';

import {type ManagementMcpToolAreaType, type ManagementMcpToolSectionType} from '../../hooks/useManagementMcpTools';

interface CreateToolOptionsI {
    adminOnly?: boolean;
    area?: ManagementMcpToolAreaId;
    enabled?: boolean;
    section?: ManagementMcpToolSectionId;
}

export const createTool = (
    name: string,
    {
        adminOnly = false,
        area = ManagementMcpToolAreaId.Core,
        enabled = true,
        section = ManagementMcpToolSectionId.Automation,
    }: CreateToolOptionsI = {}
) => ({
    adminOnly,
    area,
    description: `${name} description`,
    enabled,
    name,
    section,
    title: name,
});

export const createAreas = (dataTablesEnabled = true): ManagementMcpToolAreaType[] => [
    {
        alwaysOn: true,
        description: 'Projects, workflows, runs, deployments, connections and components.',
        enabled: true,
        id: ManagementMcpToolAreaId.Core,
        title: 'Projects and workflows',
        tools: [createTool('getProject'), createTool('createProject')],
    },
    {
        alwaysOn: false,
        description: 'Data tables and their records.',
        enabled: dataTablesEnabled,
        id: ManagementMcpToolAreaId.DataTables,
        title: 'Data tables',
        tools: [
            createTool('listDataTables', {
                area: ManagementMcpToolAreaId.DataTables,
                enabled: dataTablesEnabled,
            }),
            createTool('createDataTable', {
                area: ManagementMcpToolAreaId.DataTables,
                enabled: dataTablesEnabled,
            }),
            createTool('deleteDataTable', {
                area: ManagementMcpToolAreaId.DataTables,
                enabled: false,
            }),
        ],
    },
];

interface CreateSectionsOptionsI {
    automationEnabled?: boolean;
    embeddedEnabled?: boolean;
}

export const createSections = ({
    automationEnabled = true,
    embeddedEnabled = true,
}: CreateSectionsOptionsI = {}): ManagementMcpToolSectionType[] => {
    const areas = createAreas();

    return [
        {
            alwaysOn: true,
            areas: [],
            description: 'Component catalog and docs that Automation and Embedded clients both use.',
            enabled: true,
            id: ManagementMcpToolSectionId.Platform,
            title: 'Platform',
            tools: [
                createTool('listComponents', {
                    section: ManagementMcpToolSectionId.Platform,
                }),
            ],
        },
        {
            alwaysOn: false,
            areas,
            description: 'Projects, workflows and everything else you build in Automation.',
            enabled: automationEnabled,
            id: ManagementMcpToolSectionId.Automation,
            title: 'Automation',
            tools: areas.flatMap((area) => area.tools),
        },
        {
            alwaysOn: false,
            areas: [],
            description: 'Integrations, connected users, Embedded MCP servers and their runs.',
            enabled: embeddedEnabled,
            id: ManagementMcpToolSectionId.Embedded,
            title: 'Embedded',
            tools: [
                createTool('getEmbeddedIntegration', {
                    enabled: embeddedEnabled,
                    section: ManagementMcpToolSectionId.Embedded,
                }),
                createTool('createIntegration', {
                    adminOnly: true,
                    enabled: embeddedEnabled,
                    section: ManagementMcpToolSectionId.Embedded,
                }),
            ],
        },
    ];
};
