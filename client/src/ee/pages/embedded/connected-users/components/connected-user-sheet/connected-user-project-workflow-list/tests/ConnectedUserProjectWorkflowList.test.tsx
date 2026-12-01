import {render, screen, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {describe, expect, it, vi} from 'vitest';

import ConnectedUserProjectWorkflowList from '../ConnectedUserProjectWorkflowList';
import {
    ConnectedUserProjectWorkflowType,
    ConnectedUserWorkflowTemplateSourceI,
    ConnectedUserWorkflowTemplateType,
} from '../ConnectedUserProjectWorkflowListItem';

vi.mock('../ConnectedUserProjectWorkflowListItem', () => ({
    default: ({
        connectedUserProjectWorkflow,
        projectName,
        workflowTemplate,
    }: {
        connectedUserProjectWorkflow: ConnectedUserProjectWorkflowType;
        projectName?: string;
        workflowTemplate?: ConnectedUserWorkflowTemplateType;
    }) => (
        <li data-project-name={projectName ?? ''} data-template-uuid={workflowTemplate?.workflowUuid ?? ''}>
            {connectedUserProjectWorkflow.workflow.label}
        </li>
    ),
}));

vi.mock('../ConnectedUserProjectConfigurationMenu', () => ({
    default: ({
        currentConfiguration,
        projectId,
    }: {
        currentConfiguration: {configurationName: string};
        projectId: string;
    }) => (
        <button type="button">{`Change configuration ${currentConfiguration.configurationName} ${projectId}`}</button>
    ),
}));

vi.mock('../ConnectedUserProjectConfigurationSwitch', () => ({
    default: ({
        configuration,
        connectedUserId,
    }: {
        configuration: {configurationName: string; enabled: boolean};
        connectedUserId: string;
    }) => (
        <span>{`Configuration switch ${configuration.configurationName} ${configuration.enabled} ${connectedUserId}`}</span>
    ),
}));

vi.mock('@/components/Tooltip/Tooltip', () => ({
    Tooltip: ({children}: {children: React.ReactNode}) => <>{children}</>,
    TooltipContent: () => null,
    TooltipTrigger: ({children}: {children: React.ReactNode}) => <span>{children}</span>,
}));

const createWorkflowTemplate = (workflowUuid: string): ConnectedUserWorkflowTemplateType => ({
    components: [],
    description: null,
    label: workflowUuid,
    lastModifiedDate: null,
    multipleCopiesAllowed: false,
    permissionExpression: null,
    referencesAllowed: true,
    triggers: [],
    workflowId: `workflow-${workflowUuid}`,
    workflowUuid,
});

const createConnectedUserProjectWorkflow = (
    id: string,
    label: string,
    sourceWorkflowUuids: {automationUuid?: string; copiedFromWorkflowUuid?: string} = {}
): ConnectedUserProjectWorkflowType => ({
    attentionReason: null,
    automationUuid: sourceWorkflowUuids.automationUuid ?? null,
    connectedUserId: '1050',
    copiedFromWorkflowUuid: sourceWorkflowUuids.copiedFromWorkflowUuid ?? null,
    enabled: true,
    id,
    lastExecutionDate: null,
    projectId: '0',
    provisionedBy: null,
    staticWebhookUrl: null,
    toolOnly: false,
    workflow: {id: `workflow-${id}`, label, triggers: []},
    workflowUuid: `uuid-${id}`,
    workflowVersion: 1,
});

const workflowTemplateSourcesByWorkflowUuid = new Map<string, ConnectedUserWorkflowTemplateSourceI>([
    [
        'template-standup',
        {projectId: '20', projectName: 'Team Rituals', workflowTemplate: createWorkflowTemplate('template-standup')},
    ],
    [
        'template-greeting',
        {
            projectId: '10',
            projectName: 'Automation Playground',
            workflowTemplate: createWorkflowTemplate('template-greeting'),
        },
    ],
]);

describe('ConnectedUserProjectWorkflowList', () => {
    it('groups workflows under their source project, sorted by name, with workflows created by the user last', async () => {
        render(
            <ConnectedUserProjectWorkflowList
                connectedUserProjectWorkflows={[
                    createConnectedUserProjectWorkflow('1', 'Custom Workflow'),
                    {
                        ...createConnectedUserProjectWorkflow('2', 'Daily standup reminder', {
                            automationUuid: 'template-standup',
                        }),
                        projectId: '20',
                    },
                    {
                        ...createConnectedUserProjectWorkflow('3', 'Greet on Request', {
                            automationUuid: 'template-greeting',
                        }),
                        projectId: '10',
                    },
                ]}
                workflowTemplateSourcesByWorkflowUuid={workflowTemplateSourcesByWorkflowUuid}
            />
        );

        const groups = screen.getAllByRole('region');

        expect(groups.map((group) => group.getAttribute('aria-label'))).toEqual([
            'Automation Playground',
            'Team Rituals',
            'Created by this user',
        ]);

        for (const group of groups) {
            await userEvent.click(within(group).getByRole('button', {name: 'Toggle workflows'}));
        }

        expect(within(groups[0]).getByText('Greet on Request')).toHaveAttribute(
            'data-project-name',
            'Automation Playground'
        );
        expect(within(groups[0]).getByText('Greet on Request')).toHaveAttribute(
            'data-template-uuid',
            'template-greeting'
        );
        expect(within(groups[1]).getByText('Daily standup reminder')).toHaveAttribute(
            'data-project-name',
            'Team Rituals'
        );
        expect(within(groups[2]).getByText('Custom Workflow')).toHaveAttribute('data-project-name', '');
    });

    it('shows a project group as a folder header above a collapsed card of its workflows', async () => {
        render(
            <ConnectedUserProjectWorkflowList
                connectedUserProjectWorkflows={[
                    createConnectedUserProjectWorkflow('1', 'Greet on Request', {
                        automationUuid: 'template-greeting',
                    }),
                    createConnectedUserProjectWorkflow('2', 'Summarize New Email', {
                        automationUuid: 'template-summarize',
                    }),
                ]}
                workflowTemplateSourcesByWorkflowUuid={
                    new Map([
                        ...workflowTemplateSourcesByWorkflowUuid,
                        [
                            'template-summarize',
                            {
                                projectId: '10',
                                projectName: 'Automation Playground',
                                workflowTemplate: createWorkflowTemplate('template-summarize'),
                            },
                        ],
                    ])
                }
            />
        );

        const playgroundGroup = screen.getByRole('region', {name: 'Automation Playground'});

        expect(within(playgroundGroup).getByRole('heading', {name: 'Automation Playground'})).toBeInTheDocument();
        expect(playgroundGroup.querySelector('svg.lucide-folder')).toBeInTheDocument();
        expect(within(playgroundGroup).getByText('2 workflows')).toBeInTheDocument();
        expect(within(playgroundGroup).queryByRole('listitem')).not.toBeInTheDocument();

        await userEvent.click(within(playgroundGroup).getByRole('button', {name: 'Toggle workflows'}));

        expect(
            within(playgroundGroup)
                .getAllByRole('listitem')
                .map((item) => item.textContent)
        ).toEqual(['Greet on Request', 'Summarize New Email']);
    });

    it('lists a copy of a project workflow under Created by this user, apart from the configuration references', async () => {
        render(
            <ConnectedUserProjectWorkflowList
                configurations={[
                    {
                        configurationEnabled: true,
                        configurationId: '51',
                        configurationName: 'Alpha',
                        configurationProjectVersion: 1,
                        enabled: true,
                        projectId: '10',
                    },
                ]}
                connectedUser={{connectedUserId: '1050', externalId: 'ext-1050'}}
                connectedUserProjectWorkflows={[
                    {
                        ...createConnectedUserProjectWorkflow('1', 'Greet on Request', {
                            automationUuid: 'template-greeting',
                        }),
                        projectId: '10',
                    },
                    {
                        ...createConnectedUserProjectWorkflow('2', 'Greet on Request', {
                            copiedFromWorkflowUuid: 'template-greeting',
                        }),
                        projectId: '99',
                    },
                ]}
                workflowTemplateSourcesByWorkflowUuid={workflowTemplateSourcesByWorkflowUuid}
            />
        );

        const playgroundGroup = screen.getByRole('region', {name: 'Automation Playground'});
        const createdByUserGroup = screen.getByRole('region', {name: 'Created by this user'});

        expect(within(playgroundGroup).getByText('Alpha')).toBeInTheDocument();
        expect(within(playgroundGroup).getByText('1 workflow')).toBeInTheDocument();
        expect(within(createdByUserGroup).getByText('No configuration')).toBeInTheDocument();

        await userEvent.click(within(createdByUserGroup).getByRole('button', {name: 'Toggle workflows'}));

        expect(within(createdByUserGroup).getByText('Greet on Request')).toHaveAttribute(
            'data-template-uuid',
            'template-greeting'
        );
    });

    it('marks project groups with a Managed badge and the Created by this user group with a Custom badge', () => {
        render(
            <ConnectedUserProjectWorkflowList
                connectedUserProjectWorkflows={[
                    createConnectedUserProjectWorkflow('1', 'Custom Workflow'),
                    {
                        ...createConnectedUserProjectWorkflow('2', 'Greet on Request', {
                            automationUuid: 'template-greeting',
                        }),
                        projectId: '10',
                    },
                ]}
                workflowTemplateSourcesByWorkflowUuid={workflowTemplateSourcesByWorkflowUuid}
            />
        );

        expect(
            within(screen.getByRole('region', {name: 'Automation Playground'})).getByText('Managed')
        ).toBeInTheDocument();
        expect(
            within(screen.getByRole('region', {name: 'Created by this user'})).getByText('Custom')
        ).toBeInTheDocument();
    });

    it('shows workflows created by the user under a folder header with a No configuration card', () => {
        render(
            <ConnectedUserProjectWorkflowList
                connectedUserProjectWorkflows={[createConnectedUserProjectWorkflow('1', 'Custom Workflow')]}
                workflowTemplateSourcesByWorkflowUuid={workflowTemplateSourcesByWorkflowUuid}
            />
        );

        const createdByUserGroup = screen.getByRole('region', {name: 'Created by this user'});

        expect(within(createdByUserGroup).getByRole('heading', {name: 'Created by this user'})).toBeInTheDocument();
        expect(createdByUserGroup.querySelector('svg.lucide-folder')).toBeInTheDocument();
        expect(within(createdByUserGroup).getByText('No configuration')).toBeInTheDocument();
        expect(within(createdByUserGroup).getByText('1 workflow')).toBeInTheDocument();
    });

    it('shows a configured project as a collapsed card with configuration name, version and workflow count', async () => {
        render(
            <ConnectedUserProjectWorkflowList
                configurations={[
                    {
                        configurationEnabled: true,
                        configurationId: '51',
                        configurationName: 'Default',
                        configurationProjectVersion: 3,
                        enabled: true,
                        projectId: '10',
                    },
                ]}
                connectedUser={{connectedUserId: '1050', externalId: 'ext-1050'}}
                connectedUserProjectWorkflows={[
                    {
                        ...createConnectedUserProjectWorkflow('1', 'Greet on Request', {
                            automationUuid: 'template-greeting',
                        }),
                        projectId: '10',
                    },
                    createConnectedUserProjectWorkflow('3', 'Custom Workflow'),
                ]}
                workflowTemplateSourcesByWorkflowUuid={workflowTemplateSourcesByWorkflowUuid}
            />
        );

        const playgroundGroup = screen.getByRole('region', {name: 'Automation Playground'});

        expect(within(playgroundGroup).getByText('Default')).toBeInTheDocument();
        expect(within(playgroundGroup).getByText('V3')).toBeInTheDocument();
        expect(within(playgroundGroup).getByText('1 workflow')).toBeInTheDocument();
        expect(
            within(playgroundGroup).getByRole('button', {name: 'Change configuration Default 10'})
        ).toBeInTheDocument();
        expect(within(playgroundGroup).queryByText('Greet on Request')).not.toBeInTheDocument();

        await userEvent.click(within(playgroundGroup).getByRole('button', {name: 'Toggle configuration'}));

        expect(within(playgroundGroup).getByRole('heading', {name: 'Workflows'})).toBeInTheDocument();
        expect(within(playgroundGroup).getByText('Greet on Request')).toBeInTheDocument();

        const createdByUserGroup = screen.getByRole('region', {name: 'Created by this user'});

        expect(
            within(createdByUserGroup).queryByRole('button', {name: 'Toggle configuration'})
        ).not.toBeInTheDocument();
        expect(
            within(createdByUserGroup).queryByRole('button', {name: /Change configuration/})
        ).not.toBeInTheDocument();
    });

    it('shows no Disabled badge on a configuration an admin disabled', () => {
        render(
            <ConnectedUserProjectWorkflowList
                configurations={[
                    {
                        configurationEnabled: false,
                        configurationId: '51',
                        configurationName: 'Default',
                        configurationProjectVersion: 3,
                        enabled: true,
                        projectId: '10',
                    },
                    {
                        configurationEnabled: true,
                        configurationId: '61',
                        configurationName: 'Beta',
                        configurationProjectVersion: 2,
                        enabled: true,
                        projectId: '20',
                    },
                ]}
                connectedUser={{connectedUserId: '1050', externalId: 'ext-1050'}}
                connectedUserProjectWorkflows={[
                    createConnectedUserProjectWorkflow('1', 'Greet on Request', {
                        automationUuid: 'template-greeting',
                    }),
                    createConnectedUserProjectWorkflow('2', 'Daily Standup', {
                        automationUuid: 'template-standup',
                    }),
                ]}
                workflowTemplateSourcesByWorkflowUuid={workflowTemplateSourcesByWorkflowUuid}
            />
        );

        expect(screen.queryByText('Disabled')).not.toBeInTheDocument();
        expect(
            within(screen.getByRole('region', {name: 'Automation Playground'})).getByText(
                'Configuration switch Default true 1050'
            )
        ).toBeInTheDocument();
    });

    it('shows a switch on a configured project card and none on the Created by this user card', () => {
        render(
            <ConnectedUserProjectWorkflowList
                configurations={[
                    {
                        configurationEnabled: true,
                        configurationId: '61',
                        configurationName: 'Beta',
                        configurationProjectVersion: 2,
                        enabled: false,
                        projectId: '20',
                    },
                ]}
                connectedUser={{connectedUserId: '1050', externalId: 'ext-1050'}}
                connectedUserProjectWorkflows={[
                    createConnectedUserProjectWorkflow('1', 'Daily Standup', {
                        automationUuid: 'template-standup',
                    }),
                    createConnectedUserProjectWorkflow('2', 'My Own Workflow'),
                ]}
                workflowTemplateSourcesByWorkflowUuid={workflowTemplateSourcesByWorkflowUuid}
            />
        );

        expect(
            within(screen.getByRole('region', {name: 'Team Rituals'})).getByText('Configuration switch Beta false 1050')
        ).toBeInTheDocument();
        expect(
            within(screen.getByRole('region', {name: 'Created by this user'})).queryByText(/Configuration switch/)
        ).not.toBeInTheDocument();
    });

    it('shows the configuration of the source project on a provisioned workflow, which carries no project id of its own', () => {
        render(
            <ConnectedUserProjectWorkflowList
                configurations={[
                    {
                        configurationEnabled: true,
                        configurationId: '51',
                        configurationName: 'Default',
                        configurationProjectVersion: 3,
                        enabled: true,
                        projectId: '10',
                    },
                ]}
                connectedUser={{connectedUserId: '1050', externalId: 'ext-1050'}}
                connectedUserProjectWorkflows={[
                    createConnectedUserProjectWorkflow('1', 'Greet on Request', {automationUuid: 'template-greeting'}),
                ]}
                workflowTemplateSourcesByWorkflowUuid={workflowTemplateSourcesByWorkflowUuid}
            />
        );

        const playgroundGroup = screen.getByRole('region', {name: 'Automation Playground'});

        expect(within(playgroundGroup).getByText('Default')).toBeInTheDocument();
        expect(within(playgroundGroup).queryByText('No configuration')).not.toBeInTheDocument();
        expect(
            within(playgroundGroup).getByRole('button', {name: 'Change configuration Default 10'})
        ).toBeInTheDocument();
    });

    it('toggles a configured project card when its row is clicked outside the controls', async () => {
        render(
            <ConnectedUserProjectWorkflowList
                configurations={[
                    {
                        configurationEnabled: true,
                        configurationId: '51',
                        configurationName: 'Default',
                        configurationProjectVersion: 3,
                        enabled: true,
                        projectId: '10',
                    },
                ]}
                connectedUser={{connectedUserId: '1050', externalId: 'ext-1050'}}
                connectedUserProjectWorkflows={[
                    {
                        ...createConnectedUserProjectWorkflow('1', 'Greet on Request', {
                            automationUuid: 'template-greeting',
                        }),
                        projectId: '10',
                    },
                ]}
                workflowTemplateSourcesByWorkflowUuid={workflowTemplateSourcesByWorkflowUuid}
            />
        );

        const playgroundGroup = screen.getByRole('region', {name: 'Automation Playground'});

        await userEvent.click(within(playgroundGroup).getByText('1 workflow'));

        expect(within(playgroundGroup).getByText('Greet on Request')).toBeInTheDocument();

        await userEvent.click(within(playgroundGroup).getByText('1 workflow'));

        expect(within(playgroundGroup).queryByText('Greet on Request')).not.toBeInTheDocument();
    });

    it('keeps two projects with the same name apart, each with its own configuration', () => {
        const sameNameTemplateSources = new Map<string, ConnectedUserWorkflowTemplateSourceI>([
            [
                'template-first',
                {
                    projectId: '10',
                    projectName: 'Onboarding',
                    workflowTemplate: createWorkflowTemplate('template-first'),
                },
            ],
            [
                'template-second',
                {
                    projectId: '20',
                    projectName: 'Onboarding',
                    workflowTemplate: createWorkflowTemplate('template-second'),
                },
            ],
        ]);

        render(
            <ConnectedUserProjectWorkflowList
                configurations={[
                    {
                        configurationEnabled: true,
                        configurationId: '51',
                        configurationName: 'Alpha',
                        configurationProjectVersion: 1,
                        enabled: true,
                        projectId: '10',
                    },
                    {
                        configurationEnabled: true,
                        configurationId: '61',
                        configurationName: 'Beta',
                        configurationProjectVersion: 2,
                        enabled: true,
                        projectId: '20',
                    },
                ]}
                connectedUser={{connectedUserId: '1050', externalId: 'ext-1050'}}
                connectedUserProjectWorkflows={[
                    {
                        ...createConnectedUserProjectWorkflow('1', 'First Workflow', {
                            automationUuid: 'template-first',
                        }),
                        projectId: '10',
                    },
                    {
                        ...createConnectedUserProjectWorkflow('2', 'Second Workflow', {
                            automationUuid: 'template-second',
                        }),
                        projectId: '20',
                    },
                ]}
                workflowTemplateSourcesByWorkflowUuid={sameNameTemplateSources}
            />
        );

        const groups = screen.getAllByRole('region', {name: 'Onboarding'});

        expect(groups).toHaveLength(2);
        expect(within(groups[0]).getByText('Alpha')).toBeInTheDocument();
        expect(within(groups[0]).getByText('V1')).toBeInTheDocument();
        expect(within(groups[0]).getByRole('button', {name: 'Change configuration Alpha 10'})).toBeInTheDocument();
        expect(within(groups[1]).getByText('Beta')).toBeInTheDocument();
        expect(within(groups[1]).getByText('V2')).toBeInTheDocument();
        expect(within(groups[1]).getByRole('button', {name: 'Change configuration Beta 20'})).toBeInTheDocument();
    });

    it('shows no configuration or menu on the Created by this user group when it mixes projects', async () => {
        render(
            <ConnectedUserProjectWorkflowList
                configurations={[
                    {
                        configurationEnabled: true,
                        configurationId: '51',
                        configurationName: 'Alpha',
                        configurationProjectVersion: 1,
                        enabled: true,
                        projectId: '10',
                    },
                    {
                        configurationEnabled: true,
                        configurationId: '61',
                        configurationName: 'Beta',
                        configurationProjectVersion: 2,
                        enabled: true,
                        projectId: '20',
                    },
                ]}
                connectedUser={{connectedUserId: '1050', externalId: 'ext-1050'}}
                connectedUserProjectWorkflows={[
                    {...createConnectedUserProjectWorkflow('1', 'First Custom Workflow'), projectId: '10'},
                    {...createConnectedUserProjectWorkflow('2', 'Second Custom Workflow'), projectId: '20'},
                ]}
                workflowTemplateSourcesByWorkflowUuid={workflowTemplateSourcesByWorkflowUuid}
            />
        );

        const createdByUserGroup = screen.getByRole('region', {name: 'Created by this user'});

        await userEvent.click(within(createdByUserGroup).getByRole('button', {name: 'Toggle workflows'}));

        expect(within(createdByUserGroup).getAllByRole('listitem')).toHaveLength(2);
        expect(
            within(createdByUserGroup).queryByRole('button', {name: 'Toggle configuration'})
        ).not.toBeInTheDocument();
        expect(
            within(createdByUserGroup).queryByRole('button', {name: /Change configuration/})
        ).not.toBeInTheDocument();
    });

    it.each([
        [4, true],
        [3, false],
    ])(
        'marks the project version when the last published version is %i: %s',
        (lastPublishedVersion, newerVersionAvailable) => {
            render(
                <ConnectedUserProjectWorkflowList
                    configurations={[
                        {
                            configurationEnabled: true,
                            configurationId: '51',
                            configurationName: 'Default',
                            configurationProjectVersion: 3,
                            enabled: true,
                            projectId: '10',
                        },
                    ]}
                    connectedUser={{connectedUserId: '1050', externalId: 'ext-1050'}}
                    connectedUserProjectWorkflows={[
                        {
                            ...createConnectedUserProjectWorkflow('1', 'Greet on Request', {
                                automationUuid: 'template-greeting',
                            }),
                            projectId: '10',
                        },
                    ]}
                    lastPublishedVersionsByProjectId={new Map([['10', lastPublishedVersion]])}
                    workflowTemplateSourcesByWorkflowUuid={workflowTemplateSourcesByWorkflowUuid}
                />
            );

            const playgroundGroup = screen.getByRole('region', {name: 'Automation Playground'});

            expect(within(playgroundGroup).getByText('V3')).toBeInTheDocument();
            expect(within(playgroundGroup).queryAllByRole('img', {name: 'Newer version available'})).toHaveLength(
                newerVersionAvailable ? 1 : 0
            );
        }
    );
});
