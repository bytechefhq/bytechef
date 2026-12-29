import {ComponentDefinitionBasic} from '@/shared/middleware/platform/configuration';

const getLatestComponentDefinition = (
    componentDefinitions: ComponentDefinitionBasic[],
    componentName: string
): ComponentDefinitionBasic | undefined =>
    componentDefinitions
        .filter((definition) => definition.name === componentName)
        .reduce<ComponentDefinitionBasic | undefined>(
            (latest, definition) => (!latest || definition.version > latest.version ? definition : latest),
            undefined
        );

export default getLatestComponentDefinition;
