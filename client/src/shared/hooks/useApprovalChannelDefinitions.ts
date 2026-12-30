import {type ClusterElementDefinitionBasic} from '@/shared/middleware/platform/configuration';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetRootComponentClusterElementDefinitions} from '@/shared/queries/platform/clusterElementDefinitions.queries';
import {useMemo} from 'react';

export interface ApprovalChannelDefinitionI extends ClusterElementDefinitionBasic {
    label: string;
}

const useApprovalChannelDefinitions = (excludedComponentNames: string[]): ApprovalChannelDefinitionI[] => {
    const {data: clusterElementDefinitions} = useGetRootComponentClusterElementDefinitions({
        clusterElementType: 'approvalChannels',
        rootComponentName: 'aiAgent',
        rootComponentVersion: 1,
    });

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({});

    return useMemo(() => {
        const channelDefinitions = (clusterElementDefinitions ?? []).filter(
            ({componentName}) => !excludedComponentNames.includes(componentName)
        );

        const getLabel = ({componentName, title}: ClusterElementDefinitionBasic) => {
            if (!title) {
                return componentName;
            }

            const titleShared = channelDefinitions.filter((definition) => definition.title === title).length > 1;

            const componentTitle =
                componentDefinitions?.find(({name}) => name === componentName)?.title || componentName;

            return titleShared && componentTitle !== title ? `${componentTitle} (${title})` : title;
        };

        return channelDefinitions
            .map((channelDefinition) => ({...channelDefinition, label: getLabel(channelDefinition)}))
            .sort((first, second) => first.label.localeCompare(second.label));
    }, [clusterElementDefinitions, componentDefinitions, excludedComponentNames]);
};

export default useApprovalChannelDefinitions;
