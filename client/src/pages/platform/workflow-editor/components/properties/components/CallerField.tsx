import Button from '@/components/Button/Button';
import {CallerOptionI} from '@/pages/platform/workflow-editor/components/properties/callerValue';
import {UserRoundIcon, XIcon} from 'lucide-react';
import {ReactNode, useId} from 'react';

interface CallerFieldProps {
    deletePropertyButton?: ReactNode;
    label: string;
    onClear: () => void;
    option: CallerOptionI;
}

const CallerField = ({deletePropertyButton, label, onClear, option}: CallerFieldProps) => {
    const labelId = useId();

    return (
        <div aria-labelledby={labelId} className="space-y-1" role="group">
            <div className="flex items-center justify-between">
                <span className="text-sm font-medium" id={labelId}>
                    {label}
                </span>

                <div className="flex items-center">
                    <Button
                        aria-label={`Set another value for ${label}`}
                        icon={<XIcon />}
                        onClick={onClear}
                        size="iconSm"
                        type="button"
                        variant="destructiveGhost"
                    />

                    {deletePropertyButton}
                </div>
            </div>

            <div className="flex h-9 items-center gap-2 rounded-md border bg-muted px-3 text-sm">
                <UserRoundIcon aria-hidden className="size-4 shrink-0" />

                <span className="truncate">{`${option.label} of the person in the chat`}</span>
            </div>

            <p className="text-xs text-muted-foreground">
                The tool then runs only in the chat of an app, for a signed-in person.
            </p>
        </div>
    );
};

export default CallerField;
