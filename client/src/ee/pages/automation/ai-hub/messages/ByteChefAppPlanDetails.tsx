import Badge from '@/components/Badge/Badge';
import AppAgentAbilities from '@/pages/automation/apps/components/AppAgentAbilities';
import AppLinkTexts from '@/pages/automation/apps/components/AppLinkTexts';
import {toVisibleName} from '@/shared/util/visible-text-utils';

import {
    type PlanChangeType,
    type PlanDescriptionI,
    type PlanEntryI,
    type PlanEntryStateType,
    type PlanFieldI,
} from './byteChefAppPlanDescription';

const CHANGE_LABELS: Record<PlanChangeType, string> = {added: 'Added', removed: 'Removed'};

const NO_CHAT_TEXT = 'The app cannot show a chat yet.';

const STATE_BADGES: Record<
    PlanEntryStateType,
    {label: string; styleType: 'destructive-outline' | 'secondary-outline' | 'warning-outline'}
> = {
    existing: {label: 'Existing', styleType: 'secondary-outline'},
    missing: {label: 'No longer in the project', styleType: 'destructive-outline'},
    new: {label: 'New', styleType: 'warning-outline'},
};

const ChangeBadge = ({change}: {change: PlanChangeType}) => (
    <Badge
        label={CHANGE_LABELS[change]}
        styleType={change === 'removed' ? 'destructive-outline' : 'success-outline'}
        weight="semibold"
    />
);

export const ToolApprovalFieldList = ({fields}: {fields: PlanFieldI[]}) => (
    <dl className="flex flex-col gap-1">
        {fields.map(({emptyText, items, label}) => (
            <div className="grid grid-cols-[minmax(0,120px)_1fr] gap-2 text-sm" key={label}>
                <dt className="font-medium text-muted-foreground">{label}</dt>

                <dd className="min-w-0">
                    {items.every((item) => item.change === 'removed') && emptyText && (
                        <span className="text-muted-foreground">{emptyText}</span>
                    )}

                    <ul>
                        {items.map(({change, id, text}, index) => (
                            <li className="flex flex-wrap items-start gap-x-2 gap-y-1" key={`${id}:${index}`}>
                                <bdi className="min-w-0 break-words whitespace-pre-wrap">{toVisibleName(text)}</bdi>

                                {change && <ChangeBadge change={change} />}
                            </li>
                        ))}
                    </ul>
                </dd>
            </div>
        ))}
    </dl>
);

interface PlanEntryListProps {
    entries: PlanEntryI[];
    entryLabel: string;
    label: string;
}

const PlanEntryList = ({entries, entryLabel, label}: PlanEntryListProps) => (
    <section aria-label={label} className="space-y-2">
        <h4 className="text-sm font-medium">{label}</h4>

        {entries.length === 0 && <p className="text-sm text-muted-foreground">None</p>}

        <ul className="space-y-2">
            {entries.map(({abilities, abilitiesFailed, change, fields, key, state, texts = []}, index) => (
                <li
                    aria-label={`${entryLabel} ${toVisibleName(key)}${change ? `, ${change}` : ''}`}
                    className="space-y-2 rounded-md border border-border p-2"
                    key={`${key}:${index}`}
                >
                    <div className="flex flex-wrap items-center gap-2 text-sm">
                        <bdi className="min-w-0 font-medium break-words">{toVisibleName(key)}</bdi>

                        <Badge {...STATE_BADGES[state]} />

                        {change && <ChangeBadge change={change} />}
                    </div>

                    <ToolApprovalFieldList fields={fields} />

                    <AppAgentAbilities abilities={abilities} failed={abilitiesFailed} preview />

                    <AppLinkTexts ariaLabel="What this use of the table opens" texts={texts} />
                </li>
            ))}
        </ul>
    </section>
);

const ByteChefAppPlanDetails = ({contextFields, plan}: {contextFields: PlanFieldI[]; plan: PlanDescriptionI}) => (
    <div className="space-y-3">
        <ToolApprovalFieldList fields={[...contextFields, ...plan.fields]} />

        <PlanEntryList entries={plan.tables} entryLabel="Data table" label="Data tables" />

        <PlanEntryList entries={plan.workflows} entryLabel="Workflow" label="Workflows" />

        {plan.agents.length > 0 && (
            <>
                <PlanEntryList entries={plan.agents} entryLabel="Agent" label="Agents" />

                {plan.agents.some(({change}) => change !== 'removed') && (
                    <p className="text-sm text-muted-foreground">{NO_CHAT_TEXT}</p>
                )}
            </>
        )}
    </div>
);

export default ByteChefAppPlanDetails;
