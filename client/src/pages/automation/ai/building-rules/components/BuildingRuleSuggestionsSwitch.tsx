import Switch from '@/components/Switch/Switch';
import {
    useBuildingRuleSuggestionsEnabledQuery,
    useUpdateBuildingRuleSuggestionsEnabledMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';

const BuildingRuleSuggestionsSwitch = () => {
    const queryClient = useQueryClient();

    const {data} = useBuildingRuleSuggestionsEnabledQuery();

    const updateBuildingRuleSuggestionsEnabledMutation = useUpdateBuildingRuleSuggestionsEnabledMutation({
        onSuccess: () => queryClient.invalidateQueries({queryKey: ['buildingRuleSuggestionsEnabled']}),
    });

    return (
        <Switch
            checked={data?.buildingRuleSuggestionsEnabled ?? false}
            description="When somebody states a lasting rule in a chat, the assistant offers to save it. Applies to the whole organization."
            disabled={!data || updateBuildingRuleSuggestionsEnabledMutation.isPending}
            label="Suggest rules in chats"
            onCheckedChange={(enabled) => updateBuildingRuleSuggestionsEnabledMutation.mutate({enabled})}
        />
    );
};

export default BuildingRuleSuggestionsSwitch;
