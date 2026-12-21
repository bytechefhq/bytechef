import Badge from '@/components/Badge/Badge';
import Switch from '@/components/Switch/Switch';
import {Sheet, SheetCloseButton, SheetContent, SheetDescription, SheetTitle} from '@/components/ui/sheet';
import {ManagementMcpToolSectionId} from '@/shared/middleware/graphql';

import {
    type ManagementMcpToolAreaType,
    type ManagementMcpToolCategoryType,
    type ManagementMcpToolSectionType,
} from '../hooks/useManagementMcpTools';
import getStillPossibleToolNames from '../utils/getStillPossibleToolNames';

const TOOL_NAME_LIST_FORMAT = new Intl.ListFormat('en');

const isOn = (category?: ManagementMcpToolCategoryType) => !category || category.alwaysOn || category.enabled;

interface ManagementMcpToolGroupSheetProps {
    areas: ManagementMcpToolAreaType[];
    canEdit: boolean;
    category: ManagementMcpToolCategoryType;
    onClose: () => void;
    sections: ManagementMcpToolSectionType[];
    setToolEnabled: (toolName: string, enabled: boolean) => void;
}

const ManagementMcpToolGroupSheet = ({
    areas,
    canEdit,
    category,
    onClose,
    sections,
    setToolEnabled,
}: ManagementMcpToolGroupSheetProps) => (
    <Sheet onOpenChange={(open) => !open && onClose()} open={true}>
        <SheetContent className="flex flex-col gap-0 p-0 sm:max-w-xl">
            <header className="flex w-full shrink-0 items-start justify-between gap-x-3 border-b border-b-border/50 p-4">
                <div className="flex flex-col gap-1">
                    <SheetTitle className="text-lg font-semibold">{category.title}</SheetTitle>

                    <SheetDescription>{category.description}</SheetDescription>
                </div>

                <SheetCloseButton />
            </header>

            {!isOn(category) && (
                <p className="px-4 pt-3 text-sm text-muted-foreground">
                    {`Turn ${category.title} on to choose single tools.`}
                </p>
            )}

            <ul className="flex-1 divide-y divide-border/50 overflow-y-auto">
                {category.tools.map((tool) => {
                    const toolSection = sections.find((section) => section.id === tool.section);
                    const toolArea =
                        tool.section === ManagementMcpToolSectionId.Automation
                            ? areas.find((area) => area.id === tool.area)
                            : undefined;
                    const offCategory = [toolSection, toolArea].find(
                        (toolCategory) => toolCategory && toolCategory.id !== category.id && !isOn(toolCategory)
                    );

                    const stillPossibleToolNames = getStillPossibleToolNames(tool, sections);

                    return (
                        <li aria-label={tool.name} className="flex items-start gap-4 p-4" key={tool.name}>
                            <div className="flex flex-1 flex-col gap-1">
                                <span className="flex flex-wrap items-center gap-2 font-medium">
                                    {tool.title}

                                    {toolArea && toolArea.id !== category.id && (
                                        <Badge label={toolArea.title} styleType="secondary-outline" />
                                    )}

                                    {tool.adminOnly && <Badge label="Admins only" styleType="secondary-outline" />}
                                </span>

                                <code className="font-mono text-xs text-muted-foreground">{tool.name}</code>

                                {tool.description && (
                                    <p className="line-clamp-3 text-sm text-muted-foreground">{tool.description}</p>
                                )}

                                {stillPossibleToolNames.length > 0 && (
                                    <p className="text-xs text-muted-foreground">
                                        {`Can still do the work of ${TOOL_NAME_LIST_FORMAT.format(stillPossibleToolNames)}, which ${stillPossibleToolNames.length === 1 ? 'is' : 'are'} off. Turn this tool off too to prevent that.`}
                                    </p>
                                )}

                                {offCategory && (
                                    <p className="text-xs text-muted-foreground">
                                        {`Turn ${offCategory.title} on to choose this tool.`}
                                    </p>
                                )}
                            </div>

                            <Switch
                                aria-label={`Turn ${tool.name} on or off`}
                                checked={tool.enabled}
                                disabled={!canEdit || !isOn(toolSection) || !isOn(toolArea)}
                                onCheckedChange={(checked) => setToolEnabled(tool.name, checked)}
                            />
                        </li>
                    );
                })}
            </ul>
        </SheetContent>
    </Sheet>
);

export default ManagementMcpToolGroupSheet;
