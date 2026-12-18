import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {LIST_BODY_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {ArrowLeftIcon, MessageSquareXIcon} from 'lucide-react';
import {ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

const COMPOSER_MAX_WIDTH_CLASS_NAME = 'mx-auto max-w-5xl';

const handleCleanMessages = () => {
    const {context, generateConversationId, resetMessages, setContext} = useCopilotStore.getState();

    resetMessages();
    generateConversationId();
    setContext(context);
};

interface CopilotComposerLayoutProps {
    backLabel: string;
    children: ReactNode;
    description: string;
    onBack: () => void;
    title: string;
}

const CopilotComposerLayout = ({backLabel, children, description, onBack, title}: CopilotComposerLayoutProps) => (
    <LayoutContainer
        header={
            <Header
                centerTitle
                className={COMPOSER_MAX_WIDTH_CLASS_NAME}
                description={description}
                position="main"
                right={
                    <Tooltip>
                        <TooltipTrigger asChild>
                            <Button
                                aria-label="Clean messages"
                                icon={<MessageSquareXIcon />}
                                onClick={handleCleanMessages}
                                size="icon"
                                variant="ghost"
                            />
                        </TooltipTrigger>

                        <TooltipContent>Clean messages</TooltipContent>
                    </Tooltip>
                }
                title={
                    <div className="flex items-center gap-2">
                        <Button
                            aria-label={backLabel}
                            icon={<ArrowLeftIcon />}
                            onClick={onBack}
                            size="icon"
                            variant="ghost"
                        />

                        <h1 className="font-semibold">{title}</h1>
                    </div>
                }
            />
        }
        leftSidebarOpen={false}
    >
        <div
            className={twMerge(LIST_BODY_CLASS_NAME, COMPOSER_MAX_WIDTH_CLASS_NAME, 'min-h-0 flex-1 self-stretch pb-4')}
        >
            {children}
        </div>
    </LayoutContainer>
);

export default CopilotComposerLayout;
