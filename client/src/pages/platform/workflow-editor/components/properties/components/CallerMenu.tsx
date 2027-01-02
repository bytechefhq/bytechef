import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuLabel,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {CallerOptionI} from '@/pages/platform/workflow-editor/components/properties/callerValue';
import {UserRoundIcon} from 'lucide-react';

interface CallerMenuProps {
    label: string;
    onSelect: (value: string) => void;
    options: CallerOptionI[];
}

const CallerMenu = ({label, onSelect, options}: CallerMenuProps) => (
    <DropdownMenu>
        <DropdownMenuTrigger asChild>
            <Button
                aria-label={`Set ${label} to the person in the chat`}
                className="self-center"
                icon={<UserRoundIcon />}
                size="iconSm"
                title="Use the person in the chat"
                type="button"
                variant="ghost"
            />
        </DropdownMenuTrigger>

        <DropdownMenuContent align="end">
            <DropdownMenuLabel>The person in the chat</DropdownMenuLabel>

            {options.map((option) => (
                <DropdownMenuItem key={option.value} onSelect={() => onSelect(option.value)}>
                    {option.label}
                </DropdownMenuItem>
            ))}
        </DropdownMenuContent>
    </DropdownMenu>
);

export default CallerMenu;
