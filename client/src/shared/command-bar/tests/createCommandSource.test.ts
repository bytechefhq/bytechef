import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {createCommandSource} from '@/shared/command-bar/sources/createCommandSource';
import {type CommandContextI} from '@/shared/command-bar/types';
import {collectCommands} from '@/shared/command-bar/useCommandSourceRegistry';
import {EditionType} from '@/shared/stores/useApplicationInfoStore';
import {describe, expect, it} from 'vitest';

const context: CommandContextI = {
    edition: EditionType.EE,
    isFeatureEnabled: () => false,
    knowledgeBaseEnabled: true,
    pathname: '/automation/datatables',
    platformMode: PlatformType.AUTOMATION,
};

const EXPECTED_CREATE_COMMANDS = [
    {id: 'create.project', intentKey: 'project.create', to: '/automation/projects'},
    {id: 'create.connection', intentKey: 'connection.create', to: '/automation/connections'},
    {id: 'create.dataTable', intentKey: 'dataTable.create', to: '/automation/datatables'},
    {id: 'create.knowledgeBase', intentKey: 'knowledgeBase.create', to: '/automation/knowledge-bases'},
];

describe('createCommandSource', () => {
    it.each(EXPECTED_CREATE_COMMANDS)(
        'navigates $id to $to then publishes the $intentKey intent',
        ({id, intentKey, to}) => {
            const command = createCommandSource.getCommands(context).find((candidate) => candidate.id === id)!;

            expect(command.actions).toEqual([
                {to, type: 'navigate'},
                {key: intentKey, type: 'intent'},
            ]);
        }
    );

    it.each([
        {id: 'create.project', to: '/automation/projects2'},
        {id: 'create.connection', to: '/automation/connections2'},
        {id: 'create.dataTable', to: '/automation/datatables2'},
        {id: 'create.knowledgeBase', to: '/automation/knowledge-bases2'},
    ])('navigates $id to $to when the redesigned lists are on', ({id, to}) => {
        const command = createCommandSource
            .getCommands({...context, isFeatureEnabled: (featureFlag) => featureFlag === 'ff-7980'})
            .find((candidate) => candidate.id === id)!;

        expect(command.actions![0]).toEqual({to, type: 'navigate'});
    });

    it('exposes a create command for each supported resource', () => {
        expect(createCommandSource.getCommands(context).map((command) => command.id)).toEqual(
            EXPECTED_CREATE_COMMANDS.map((expectedCommand) => expectedCommand.id)
        );
    });

    it('hides every create command in Embedded mode', () => {
        const embeddedContext: CommandContextI = {
            ...context,
            pathname: '/embedded/integrations',
            platformMode: PlatformType.EMBEDDED,
        };

        expect(collectCommands([createCommandSource], embeddedContext)).toEqual([]);
    });

    it('hides "Create knowledge base" when the knowledge base is disabled', () => {
        const ids = collectCommands([createCommandSource], {...context, knowledgeBaseEnabled: false}).map(
            (command) => command.id
        );

        expect(ids).not.toContain('create.knowledgeBase');
        expect(ids).toContain('create.dataTable');
    });
});
