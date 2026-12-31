import Badge from '@/components/Badge/Badge';
import {AiSkillUsage, AiSkillUsages} from '@/shared/middleware/graphql';

interface AiSkillUsageGroupProps {
    hiddenCount: number;
    title: string;
    usages: AiSkillUsage[];
}

const AiSkillUsageGroup = ({hiddenCount, title, usages}: AiSkillUsageGroupProps) => {
    if (usages.length === 0 && hiddenCount === 0) {
        return null;
    }

    return (
        <div className="flex flex-col gap-1">
            <span className="text-xs font-medium text-content-neutral-secondary">{title}</span>

            <ul aria-label={title} className="flex flex-col gap-1">
                {usages.map((usage) => (
                    <li
                        className="flex items-center justify-between gap-2 text-sm text-content-neutral-primary"
                        key={`${usage.workflowId}-${usage.aiSkillVersion}-${usage.pinned}`}
                    >
                        <span className="min-w-0 break-words">
                            {`${usage.ownerName}, version ${usage.ownerVersion}, "${usage.workflowLabel}"`}
                        </span>

                        <span className="flex shrink-0 items-center gap-1">
                            {usage.pinned && <Badge label="Pinned" styleType="secondary-filled" />}

                            {usage.behind && <Badge label="Behind the latest" styleType="warning-outline" />}

                            <span className="font-semibold">{`V${usage.aiSkillVersion}`}</span>
                        </span>
                    </li>
                ))}

                {hiddenCount > 0 && (
                    <li className="text-sm text-content-neutral-secondary">
                        {usages.length > 0 ? `and ${hiddenCount} more you cannot see` : `${hiddenCount} you cannot see`}
                    </li>
                )}
            </ul>
        </div>
    );
};

const AiSkillUsageList = ({usages}: {usages: AiSkillUsages}) => (
    <div className="flex flex-col gap-3">
        <AiSkillUsageGroup
            hiddenCount={usages.hiddenPublishedCount}
            title="Published workflows"
            usages={usages.published}
        />

        <AiSkillUsageGroup hiddenCount={usages.hiddenDraftCount} title="Drafts" usages={usages.drafts} />
    </div>
);

export default AiSkillUsageList;
