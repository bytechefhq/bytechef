import {AI_HUB_RESOURCES} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
import {type AiHubResourceTabKindType} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {BlocksIcon, CodeIcon, type LucideIcon, TableIcon} from 'lucide-react';

export type PickerKindType = AiHubResourceTabKindType | 'codeWorkflow' | 'customComponent' | 'dataTable';

interface PickerKindI {
    icon: LucideIcon;
    pluralLabel: string;
}

export const PICKER_KINDS: Record<PickerKindType, PickerKindI> = {
    ...AI_HUB_RESOURCES,
    codeWorkflow: {icon: CodeIcon, pluralLabel: 'Code Workflows'},
    customComponent: {icon: BlocksIcon, pluralLabel: 'Custom Components'},
    dataTable: {icon: TableIcon, pluralLabel: 'Data Tables'},
};

export const SORTED_PICKER_KINDS = (Object.keys(PICKER_KINDS) as PickerKindType[]).sort((firstKind, secondKind) =>
    PICKER_KINDS[firstKind].pluralLabel.localeCompare(PICKER_KINDS[secondKind].pluralLabel)
);
