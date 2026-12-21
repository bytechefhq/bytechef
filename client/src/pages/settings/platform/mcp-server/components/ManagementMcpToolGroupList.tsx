import Badge from '@/components/Badge/Badge';
import Switch from '@/components/Switch/Switch';
import {ChevronRightIcon, type LucideIcon} from 'lucide-react';
import {Fragment, type ReactNode} from 'react';

import {type ManagementMcpToolCategoryType} from '../hooks/useManagementMcpTools';

export const getToolCountLabel = (category: ManagementMcpToolCategoryType) => {
    const count = category.tools.length;
    const enabledCount = category.tools.filter((tool) => tool.enabled).length;

    if (!category.refreshing && (category.alwaysOn || category.enabled) && enabledCount < count) {
        return `${enabledCount} of ${count} on`;
    }

    return count === 1 ? '1 tool' : `${count} tools`;
};

interface ManagementMcpToolGroupListProps {
    canEdit: boolean;
    categories: ManagementMcpToolCategoryType[];
    icons: Record<string, LucideIcon>;
    onCategoryClick: (categoryId: string) => void;
    parentOff?: {title: string};
    renderBelow?: (categoryId: string) => ReactNode;
    setCategoryEnabled: (categoryId: string, enabled: boolean) => void;
    title?: string;
}

const ManagementMcpToolGroupList = ({
    canEdit,
    categories,
    icons,
    onCategoryClick,
    parentOff,
    renderBelow,
    setCategoryEnabled,
    title,
}: ManagementMcpToolGroupListProps) => (
    <fieldset className="space-y-3 border-0">
        {title && <h3 className="font-semibold text-foreground">{title}</h3>}

        {parentOff && <p className="text-sm text-muted-foreground">{`Turn ${parentOff.title} on to choose areas.`}</p>}

        <ul className="divide-y divide-border/50 rounded-md border border-stroke-neutral-secondary">
            {categories.map((category) => {
                const CategoryIcon = icons[category.id];
                const below = renderBelow?.(category.id);

                return (
                    <Fragment key={category.id}>
                        <li className="flex items-center gap-4 p-4">
                            <button
                                className="flex flex-1 items-start gap-3 text-left"
                                onClick={() => onCategoryClick(category.id)}
                                type="button"
                            >
                                {CategoryIcon && (
                                    <CategoryIcon className="mt-0.5 size-4 shrink-0 text-content-neutral-secondary" />
                                )}

                                <span className="flex flex-col gap-1">
                                    <span className="flex items-center gap-2 font-medium">
                                        {category.title}

                                        {category.alwaysOn && <Badge label="Always on" styleType="secondary-outline" />}
                                    </span>

                                    <span className="text-sm text-muted-foreground">{category.description}</span>
                                </span>
                            </button>

                            <span className="flex items-center gap-1 text-sm whitespace-nowrap text-muted-foreground">
                                {getToolCountLabel(category)}

                                <ChevronRightIcon className="size-4" />
                            </span>

                            {!category.alwaysOn && (
                                <Switch
                                    aria-label={`Turn ${category.title} on or off`}
                                    checked={category.enabled}
                                    disabled={!canEdit || !!parentOff}
                                    onCheckedChange={(checked) => setCategoryEnabled(category.id, checked)}
                                />
                            )}
                        </li>

                        {below && <li className="py-4 pr-4 pl-11">{below}</li>}
                    </Fragment>
                );
            })}
        </ul>
    </fieldset>
);

export default ManagementMcpToolGroupList;
