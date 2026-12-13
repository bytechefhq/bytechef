import LoadingIcon from '@/components/LoadingIcon';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import CustomComponentDefinitionItemList from '@/ee/pages/settings/platform/custom-components/components/CustomComponentDefinitionItemList';
import {useCustomComponentDefinitionQuery} from '@/shared/middleware/graphql';

interface CustomComponentDefinitionDetailsProps {
    customComponentId: string;
    opensDetail: boolean;
}

const CustomComponentDefinitionDetails = ({customComponentId, opensDetail}: CustomComponentDefinitionDetailsProps) => {
    const {data, isError, isLoading} = useCustomComponentDefinitionQuery({id: customComponentId});

    if (isLoading) {
        return (
            <p className="flex items-center gap-2 text-sm text-content-neutral-secondary">
                <LoadingIcon className="size-4" />
                Loading component definition...
            </p>
        );
    }

    if (isError) {
        return (
            <p className="text-sm text-content-neutral-secondary">
                {`The component definition could not be loaded.${opensDetail ? ' Open the component to fix its source.' : ''}`}
            </p>
        );
    }

    const definitionSections = [
        {
            emptyMessage: 'No actions defined',
            items: data?.customComponentDefinition?.actions ?? [],
            label: 'Actions',
            value: 'actions',
        },
        {
            emptyMessage: 'No triggers defined',
            items: data?.customComponentDefinition?.triggers ?? [],
            label: 'Triggers',
            value: 'triggers',
        },
    ];

    return (
        <Tabs defaultValue="actions">
            <TabsList>
                {definitionSections.map((section) => (
                    <TabsTrigger key={section.value} value={section.value}>
                        {`${section.label} (${section.items.length})`}
                    </TabsTrigger>
                ))}
            </TabsList>

            {definitionSections.map((section) => (
                <TabsContent className="pt-2" key={section.value} value={section.value}>
                    <CustomComponentDefinitionItemList emptyMessage={section.emptyMessage} items={section.items} />
                </TabsContent>
            ))}
        </Tabs>
    );
};

export default CustomComponentDefinitionDetails;
