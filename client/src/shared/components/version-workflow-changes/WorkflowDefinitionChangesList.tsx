import Badge, {BadgeStyleType} from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {WorkflowDefinitionChange, WorkflowNodeChangeKind} from '@/shared/middleware/graphql';
import {toVisibleName, toVisibleSource} from '@/shared/util/visible-text-utils';
import {useState} from 'react';
import {twMerge} from 'tailwind-merge';

const KIND_BADGES: Record<WorkflowNodeChangeKind, {label: string; styleType: BadgeStyleType}> = {
    [WorkflowNodeChangeKind.Added]: {label: 'Added', styleType: 'success-outline'},
    [WorkflowNodeChangeKind.Modified]: {label: 'Modified', styleType: 'warning-outline'},
    [WorkflowNodeChangeKind.Moved]: {label: 'Moved', styleType: 'primary-outline'},
    [WorkflowNodeChangeKind.Removed]: {label: 'Removed', styleType: 'destructive-outline'},
};

const VALUE_PREVIEW_LENGTH = 160;

const toPlainText = (text: string) => text;

const toVisibleText = (text: string) => toVisibleSource(text).text;

interface ValueChangeTextProps {
    showHiddenCharacters: boolean;
    text: string;
}

const ValueChangeText = ({showHiddenCharacters, text}: ValueChangeTextProps) => {
    const [expanded, setExpanded] = useState(false);

    const toShownText = showHiddenCharacters ? toVisibleText : toPlainText;

    if (text.length <= VALUE_PREVIEW_LENGTH) {
        return <>{toShownText(text)}</>;
    }

    return (
        <>
            {expanded ? toShownText(text) : `${toShownText(text.slice(0, VALUE_PREVIEW_LENGTH))}…`}

            <Button
                className="ml-1 h-auto p-0 font-sans text-xs"
                label={expanded ? 'Show less' : 'Show more'}
                onClick={() => setExpanded(!expanded)}
                variant="link"
            />
        </>
    );
};

interface WorkflowDefinitionChangesListProps {
    changes: WorkflowDefinitionChange[];
    showHiddenCharacters?: boolean;
}

const WorkflowDefinitionChangesList = ({changes, showHiddenCharacters = false}: WorkflowDefinitionChangesListProps) => {
    const toShownName = showHiddenCharacters ? toVisibleName : toPlainText;

    if (changes.length === 0) {
        return <p className="text-sm text-content-neutral-secondary">No structural changes.</p>;
    }

    return (
        <div className="flex flex-col gap-4">
            {changes.map((change, index) => {
                const kindBadge = KIND_BADGES[change.kind];

                return (
                    <section
                        className="flex flex-col gap-2"
                        key={`${change.kind}-${change.target}-${change.parentPath ?? ''}-${change.name ?? ''}-${index}`}
                    >
                        <div className="flex items-center gap-2 text-sm">
                            <Badge label={kindBadge.label} styleType={kindBadge.styleType} />

                            <span className="font-medium">
                                {toShownName(change.label || change.name || 'Workflow')}
                            </span>

                            {change.type && (
                                <span className="text-xs text-content-neutral-secondary">
                                    {toShownName(change.type)}
                                </span>
                            )}

                            {change.parentPath && (
                                <span className="text-xs text-content-neutral-secondary">{`in ${toShownName(change.parentPath)}`}</span>
                            )}
                        </div>

                        {change.valueChanges.length > 0 && (
                            <dl className="grid grid-cols-[minmax(0,1fr)_minmax(0,2fr)] gap-x-4 gap-y-1 pl-6 text-xs">
                                {change.valueChanges.map((valueChange) => (
                                    <div className="contents" key={valueChange.path}>
                                        <dt className="truncate font-mono text-content-neutral-secondary">
                                            {toShownName(valueChange.path)}
                                        </dt>

                                        <dd
                                            className={twMerge(
                                                'font-mono break-all',
                                                showHiddenCharacters && 'whitespace-pre-wrap'
                                            )}
                                        >
                                            <ValueChangeText
                                                showHiddenCharacters={showHiddenCharacters}
                                                text={`${valueChange.oldValue ?? '—'} → ${valueChange.newValue ?? '—'}`}
                                            />
                                        </dd>
                                    </div>
                                ))}
                            </dl>
                        )}
                    </section>
                );
            })}
        </div>
    );
};

export default WorkflowDefinitionChangesList;
