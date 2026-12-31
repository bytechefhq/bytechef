import ApprovalRequestMessage, {
    ApprovalRequestDataI,
} from '@/shared/components/ai-chat/messages/ApprovalRequestMessage';
import AskUserQuestionMessage, {
    AskUserQuestionDataI,
} from '@/shared/components/ai-chat/messages/AskUserQuestionMessage';
import BuildingRuleSuggestionMessage, {
    BuildingRuleSuggestionDataI,
} from '@/shared/components/ai-chat/messages/BuildingRuleSuggestionMessage';
import CreateConnectionMessage, {
    CreateConnectionDataI,
} from '@/shared/components/ai-chat/messages/CreateConnectionMessage';
import ProblemReportMessage, {ProblemReportDataI} from '@/shared/components/ai-chat/messages/ProblemReportMessage';
import RunErrorMessage from '@/shared/components/ai-chat/messages/RunErrorMessage';
import SelectConnectionMessage, {
    SelectConnectionDataI,
} from '@/shared/components/ai-chat/messages/SelectConnectionMessage';
import SelectPropertyOptionMessage, {
    SelectPropertyOptionDataI,
} from '@/shared/components/ai-chat/messages/SelectPropertyOptionMessage';
import {RunErrorDataI} from '@/shared/components/ai-chat/messages/toRunErrorData';
import {DataMessagePartProps} from '@assistant-ui/react';

export const aiChatDataComponents = {
    'approval-request': (props: DataMessagePartProps<ApprovalRequestDataI>) => <ApprovalRequestMessage {...props} />,
    'ask-user-question': (props: DataMessagePartProps<AskUserQuestionDataI>) => <AskUserQuestionMessage {...props} />,
    'building-rule-suggestion': (props: DataMessagePartProps<BuildingRuleSuggestionDataI>) => (
        <BuildingRuleSuggestionMessage {...props} />
    ),
    'create-connection': (props: DataMessagePartProps<CreateConnectionDataI>) => <CreateConnectionMessage {...props} />,
    'problem-report': (props: DataMessagePartProps<ProblemReportDataI>) => <ProblemReportMessage {...props} />,
    'run-error': (props: DataMessagePartProps<RunErrorDataI>) => <RunErrorMessage {...props} />,
    'select-connection': (props: DataMessagePartProps<SelectConnectionDataI>) => <SelectConnectionMessage {...props} />,
    'select-property-option': (props: DataMessagePartProps<SelectPropertyOptionDataI>) => (
        <SelectPropertyOptionMessage {...props} />
    ),
};
