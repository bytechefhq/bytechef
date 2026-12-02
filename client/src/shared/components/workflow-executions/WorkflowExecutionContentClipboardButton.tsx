import CopyButton from '@/components/CopyButton/CopyButton';
import {SPACE} from '@/shared/constants';

/* eslint-disable  @typescript-eslint/no-explicit-any */
const WorkflowExecutionContentClipboardButton = ({value}: {value: any}) => {
    const valueToCopy = typeof value === 'object' ? JSON.stringify(value, null, SPACE) : value;

    return (
        value &&
        (typeof value !== 'object' || Object.keys(value).length > 0) && (
            <CopyButton
                copiedMessage="Copied to clipboard"
                size="iconXs"
                tooltip="Copy to clipboard"
                value={valueToCopy}
                variant="ghost"
            />
        )
    );
};

export default WorkflowExecutionContentClipboardButton;
