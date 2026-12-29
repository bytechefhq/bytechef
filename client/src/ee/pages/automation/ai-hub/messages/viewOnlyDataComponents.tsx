import {aiChatDataComponents} from '@/shared/components/ai-chat/messages/aiChatDataComponents';
import {type DataMessagePartProps} from '@assistant-ui/react';
import {type ComponentType} from 'react';

const withDisabledControls = <T,>(DataComponent: ComponentType<DataMessagePartProps<T>>) =>
    function ViewOnlyDataComponent(props: DataMessagePartProps<T>) {
        return (
            <fieldset className="m-0 min-w-0 border-0 p-0" disabled>
                <DataComponent {...props} />
            </fieldset>
        );
    };

export const viewOnlyDataComponents = {
    ...aiChatDataComponents,
    'ask-user-question': withDisabledControls(aiChatDataComponents['ask-user-question']),
    'create-connection': withDisabledControls(aiChatDataComponents['create-connection']),
    'select-connection': withDisabledControls(aiChatDataComponents['select-connection']),
    'select-property-option': withDisabledControls(aiChatDataComponents['select-property-option']),
};
