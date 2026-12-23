import Badge from '@/components/Badge/Badge';
import {toVisibleName} from '@/pages/automation/apps/byteChefAppSourceText';
import {APP_NEED_GROUP_LABELS, AppNeedChangeI, AppNeedChangeKindType} from '@/pages/automation/apps/utils/appNeeds';

const CHANGE_LABELS: Record<AppNeedChangeKindType, string> = {
    added: 'Added',
    changed: 'Changed',
    removed: 'Removed',
};

const NeedText = ({text = ''}: {text?: string}) => (
    <bdi className="break-words text-content-neutral-secondary">{toVisibleName(text)}</bdi>
);

interface AppNeedChangeListProps {
    changes: AppNeedChangeI[];
    showChange?: boolean;
}

const AppNeedChangeList = ({changes, showChange = true}: AppNeedChangeListProps) => (
    <ul className="divide-y divide-stroke-neutral-primary rounded-md border border-stroke-neutral-secondary">
        {changes.map((change) => (
            <li className="flex flex-col gap-1 px-3 py-2 text-sm" key={`${change.group}:${change.key}`}>
                <div className="flex items-center gap-2">
                    <bdi className="min-w-0 font-medium break-words">{toVisibleName(change.key)}</bdi>

                    <span className="text-content-neutral-secondary">{APP_NEED_GROUP_LABELS[change.group]}</span>

                    {showChange && (
                        <Badge
                            label={CHANGE_LABELS[change.change]}
                            styleType={change.change === 'removed' ? 'destructive-outline' : 'outline-outline'}
                            weight="semibold"
                        />
                    )}
                </div>

                {change.change === 'changed' && showChange ? (
                    <>
                        {change.changedFields && change.changedFields.length > 0 && (
                            <span className="text-content-neutral-secondary">{`Changed: ${change.changedFields.join(', ')}`}</span>
                        )}

                        {change.before === change.after ? (
                            <NeedText text={change.after} />
                        ) : (
                            <>
                                <NeedText text={`Was: ${change.before}`} />

                                <NeedText text={`Now: ${change.after}`} />
                            </>
                        )}
                    </>
                ) : (
                    <NeedText text={change.after ?? change.before} />
                )}
            </li>
        ))}
    </ul>
);

export default AppNeedChangeList;
