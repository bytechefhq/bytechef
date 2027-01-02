import Badge from '@/components/Badge/Badge';
import {AiSkillFileChangeI, AiSkillFileChangeType} from '@/pages/automation/ai/skills/utils/getAiSkillFileChanges';
import {twMerge} from 'tailwind-merge';

const CHANGE_TYPE_BADGES: Record<
    AiSkillFileChangeType,
    {label: string; styleType: 'destructive-outline' | 'success-outline' | 'warning-outline'}
> = {
    added: {label: 'Added', styleType: 'success-outline'},
    changed: {label: 'Changed', styleType: 'warning-outline'},
    removed: {label: 'Removed', styleType: 'destructive-outline'},
};

interface AiSkillFileChangeListProps {
    changes: AiSkillFileChangeI[];
    onFileClick: (path: string) => void;
    selectedPath?: string;
}

const AiSkillFileChangeList = ({changes, onFileClick, selectedPath}: AiSkillFileChangeListProps) => (
    <ul aria-label="Changed files" className="flex flex-col gap-2">
        {changes.map(({changeType, path}) => {
            const {label, styleType} = CHANGE_TYPE_BADGES[changeType];

            return (
                <li key={path}>
                    <button
                        aria-current={selectedPath === path ? 'true' : undefined}
                        aria-label={`${label} ${path}`}
                        className={twMerge(
                            'flex w-full items-center justify-between gap-2 rounded-md border border-stroke-neutral-secondary px-3 py-2 text-left text-sm hover:bg-surface-neutral-primary-hover',
                            selectedPath === path && 'border-stroke-brand-primary'
                        )}
                        onClick={() => onFileClick(path)}
                        type="button"
                    >
                        <span className="truncate" title={path}>
                            {path}
                        </span>

                        <Badge label={label} styleType={styleType} />
                    </button>
                </li>
            );
        })}
    </ul>
);

export default AiSkillFileChangeList;
