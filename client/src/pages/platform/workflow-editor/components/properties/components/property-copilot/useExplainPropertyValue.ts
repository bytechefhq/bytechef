import {ExplainPropertyValueInput, useExplainPropertyValueMutation} from '@/shared/middleware/graphql';

export function useExplainPropertyValue() {
    const {isPending, mutateAsync} = useExplainPropertyValueMutation();

    const explain = async (input: ExplainPropertyValueInput) => {
        const data = await mutateAsync({input});

        return data.explainPropertyValue;
    };

    return {explain, isPending};
}
