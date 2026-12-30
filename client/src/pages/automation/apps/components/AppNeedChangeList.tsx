import Badge from '@/components/Badge/Badge';
import AppLinkTexts from '@/pages/automation/apps/components/AppLinkTexts';
import {APP_NEED_GROUP_LABELS, AppNeedChangeI, AppNeedChangeKindType} from '@/pages/automation/apps/utils/appNeeds';
import {TABLE_VISITORS_LABEL} from '@/pages/automation/apps/utils/appTableVisitorTexts';
import {toVisibleName} from '@/shared/util/visible-text-utils';

const CHANGE_LABELS: Record<AppNeedChangeKindType, string> = {
    added: 'Added',
    changed: 'Changed',
    removed: 'Removed',
};

interface NeedLinesProps {
    label?: string;
    lines?: string[];
}

const NeedLines = ({label, lines = []}: NeedLinesProps) => (
    <div className="text-content-neutral-secondary">
        {label && <span className="font-medium">{label}</span>}

        <ul aria-label={label}>
            {lines.filter(Boolean).map((line, index) => (
                <li className="break-words" key={`${index}:${line}`}>
                    <bdi>{toVisibleName(line)}</bdi>
                </li>
            ))}
        </ul>
    </div>
);

interface AppNeedChangeListProps {
    changes: AppNeedChangeI[];
    showChange?: boolean;
}

const AppNeedChangeList = ({changes, showChange = true}: AppNeedChangeListProps) => (
    <ul className="divide-y divide-stroke-neutral-primary rounded-md border border-stroke-neutral-secondary">
        {changes.map((change, index) => (
            <li className="flex flex-col gap-1 px-3 py-2 text-sm" key={`${index}:${change.group}:${change.key}`}>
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

                        {change.before?.join('\n') === change.after?.join('\n') ? (
                            <NeedLines lines={change.after} />
                        ) : (
                            <>
                                <NeedLines label="Was" lines={change.before} />

                                <NeedLines label="Now" lines={change.after} />
                            </>
                        )}
                    </>
                ) : (
                    <NeedLines lines={change.after ?? change.before} />
                )}

                <AppLinkTexts ariaLabel={TABLE_VISITORS_LABEL} texts={change.visitorTexts ?? []} />

                <AppLinkTexts texts={change.linkTexts ?? []} />
            </li>
        ))}
    </ul>
);

export default AppNeedChangeList;
