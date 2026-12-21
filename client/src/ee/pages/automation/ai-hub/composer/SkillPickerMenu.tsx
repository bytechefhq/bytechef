import {Command, CommandGroup, CommandItem, CommandList} from '@/components/ui/command';
import {Popover, PopoverAnchor, PopoverContent} from '@/components/ui/popover';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/ui/tooltip';
import {AiHubSelectedSkillI} from '@/ee/pages/automation/ai-hub/composer/stores/useAiHubComposerStore';
import {AiSkillsQuery} from '@/shared/middleware/graphql';
import {RefObject} from 'react';

type SkillPickerSkillType = AiSkillsQuery['aiSkills'][number];

export interface SkillPickerMenuPropsI {
    anchorRef: RefObject<HTMLElement | null>;
    descriptionVisible: boolean;
    highlightedSkillId?: string;
    isLoading: boolean;
    onDismiss: () => void;
    onHighlight: (skillId: string) => void;
    onPointerHighlight: (skillId: string) => void;
    onPointerLeave: () => void;
    onSelect: (skill: AiHubSelectedSkillI) => void;
    open: boolean;
    query: string;
    skills: SkillPickerSkillType[];
}

const SkillPickerMenu = ({
    anchorRef,
    descriptionVisible,
    highlightedSkillId,
    isLoading,
    onDismiss,
    onHighlight,
    onPointerHighlight,
    onPointerLeave,
    onSelect,
    open,
    query,
    skills,
}: SkillPickerMenuPropsI) => {
    let emptyMessage = 'No skills yet';

    if (isLoading) {
        emptyMessage = 'Loading…';
    } else if (query) {
        emptyMessage = 'No matching skills';
    }

    return (
        <Popover
            onOpenChange={(nextOpen) => {
                if (!nextOpen) {
                    onDismiss();
                }
            }}
            open={open}
        >
            <PopoverAnchor virtualRef={anchorRef as RefObject<HTMLElement>} />

            <PopoverContent
                align="start"
                className="w-80 max-w-[calc(100vw-2rem)] p-0"
                onInteractOutside={(event) => {
                    if (anchorRef.current?.contains(event.target as Node)) {
                        event.preventDefault();
                    }
                }}
                onMouseDown={(event) => event.preventDefault()}
                onOpenAutoFocus={(event) => event.preventDefault()}
                side="top"
            >
                <Command onValueChange={onHighlight} shouldFilter={false} value={highlightedSkillId ?? ''}>
                    <CommandList className="max-h-72" onMouseLeave={onPointerLeave}>
                        <CommandGroup heading="Skills">
                            {skills.length === 0 && (
                                <div className="py-6 text-center text-sm text-muted-foreground">{emptyMessage}</div>
                            )}

                            {skills.map((skill) => (
                                <Tooltip
                                    key={skill.id}
                                    open={descriptionVisible && skill.id === highlightedSkillId && !!skill.description}
                                >
                                    <TooltipTrigger asChild>
                                        <CommandItem
                                            className="cursor-pointer"
                                            onMouseMove={() => onPointerHighlight(skill.id)}
                                            onSelect={() => onSelect({id: skill.id, name: skill.name})}
                                            value={skill.id}
                                        >
                                            <span className="min-w-0 flex-1 truncate">{skill.name}</span>
                                        </CommandItem>
                                    </TooltipTrigger>

                                    <TooltipContent
                                        align="start"
                                        className="max-w-[min(20rem,var(--radix-tooltip-content-available-width))] rounded-md border bg-popover p-3 text-sm whitespace-normal text-popover-foreground [&_svg]:hidden"
                                        collisionPadding={8}
                                        side="right"
                                        sideOffset={8}
                                    >
                                        {skill.description}
                                    </TooltipContent>
                                </Tooltip>
                            ))}
                        </CommandGroup>
                    </CommandList>
                </Command>
            </PopoverContent>
        </Popover>
    );
};

export default SkillPickerMenu;
