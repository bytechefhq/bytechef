import {type AiAgentChannelDefinitionsQuery, useAiAgentChannelDefinitionsQuery} from '@/shared/middleware/graphql';
import {useMemo} from 'react';

export type AiAgentChannelDefinitionType = AiAgentChannelDefinitionsQuery['aiAgentChannelDefinitions'][number];

export const useAiAgentChannelDefinitions = () => {
    const {data, isLoading} = useAiAgentChannelDefinitionsQuery();

    const definitions: AiAgentChannelDefinitionType[] = useMemo(() => data?.aiAgentChannelDefinitions ?? [], [data]);

    const addableDefinitions = useMemo(
        () => definitions.filter((definition) => !definition.pinned && !definition.schedule),
        [definitions]
    );

    const definitionsByType: Record<string, AiAgentChannelDefinitionType> = useMemo(
        () => Object.fromEntries(definitions.map((definition) => [definition.channelType, definition])),
        [definitions]
    );

    return {addableDefinitions, definitions, definitionsByType, isLoading};
};
