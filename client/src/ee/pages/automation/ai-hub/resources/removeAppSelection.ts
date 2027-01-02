import {deleteSelection} from '@/app-runtime/viewer/previewSelection';
import {aiHubAppSelectionStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubAppSelectionStore';
import {toast} from 'sonner';

export default async function removeAppSelection(appId: string) {
    const {selections, setSelection} = aiHubAppSelectionStore.getState();

    const selection = selections[appId];

    if (!selection) {
        return;
    }

    setSelection(appId, undefined);

    try {
        await deleteSelection(selection.instanceId);
    } catch {
        toast.error('The selected part could not be removed.');
    }
}
