import {
    ComponentsTabToolbarProvider,
    ComponentsTabToolbarSlot,
} from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import Memories from '@/pages/automation/ai/memories/Memories';
import Memories2 from '@/pages/automation/ai/memories2/Memories2';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';

const AiHubMemories = () => {
    const isFeatureFlagEnabled = useFeatureFlagsStore();

    const MemoriesComponent = isFeatureFlagEnabled('ff-7980') ? Memories2 : Memories;

    return (
        <section aria-labelledby="ai-hub-memories-heading" className="flex w-full flex-col gap-4">
            <ComponentsTabToolbarProvider>
                <div className="flex w-full flex-wrap items-end gap-x-4 gap-y-2 px-4 3xl:mx-auto 3xl:w-4/5">
                    <div className="flex flex-col gap-1">
                        <h2 className="text-base font-semibold" id="ai-hub-memories-heading">
                            Memories
                        </h2>

                        <p className="text-sm text-content-neutral-secondary">
                            What the AI Hub assistant remembers about you in this workspace. Only you can see it.
                        </p>
                    </div>

                    <ComponentsTabToolbarSlot />
                </div>

                <MemoriesComponent owner="user" tabbed />
            </ComponentsTabToolbarProvider>
        </section>
    );
};

export default AiHubMemories;
