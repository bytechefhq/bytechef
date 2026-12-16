import {TooltipIconButton} from '@/components/assistant-ui/tooltip-icon-button';
import {isGitHubIssuesUrl} from '@/shared/components/ai-chat/messages/toProblemReportIssue';
import {useIsAnalyticsEnabled} from '@/shared/hooks/useAnalytics';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {ActionBarPrimitive, useAui, useAuiState} from '@assistant-ui/react';
import {ThumbsDownIcon, ThumbsUpIcon} from 'lucide-react';

const FEEDBACK_BUTTON_CLASS_NAME = 'data-[submitted=true]:text-foreground data-[submitted=true]:[&_svg]:fill-current';

const REPORT_PROBLEM_INSTRUCTIONS =
    'Use the reportProblem tool to draft a public GitHub issue that I will review. ' +
    'Leave out my data and all names. If you do not have that tool, say so and do not write a report.';

const ANSWER_OPENING_MAX_LENGTH = 200;

const toAnswerOpening = (content: ReadonlyArray<{text?: string; type: string}>): string => {
    const textPart = content.find((part) => part.type === 'text' && !!part.text?.trim());

    const text = textPart?.text?.replace(/\s+/g, ' ').trim() ?? '';

    return text.length > ANSWER_OPENING_MAX_LENGTH ? `${text.slice(0, ANSWER_OPENING_MAX_LENGTH)}...` : text;
};

interface AiChatFeedbackButtonsProps {
    reportable?: boolean;
}

const AiChatFeedbackButtons = ({reportable = true}: AiChatFeedbackButtonsProps) => {
    const aui = useAui();

    const analyticsEnabled = useIsAnalyticsEnabled();
    const reportBugUrl = useApplicationInfoStore((state) => state.docs.reportBugUrl);

    const answerOpening = useAuiState((state) => toAnswerOpening(state.message.content));
    const isLast = useAuiState((state) => state.message.isLast);
    const isRatedNegative = useAuiState((state) => state.message.metadata.submittedFeedback?.type === 'negative');

    const canReport = reportable && isGitHubIssuesUrl(reportBugUrl);
    const isReportOffered = isRatedNegative && (isLast || answerOpening !== '');

    const handleReportProblemClick = () => {
        const complaint = isLast
            ? 'Your last answer was not right.'
            : `Your earlier answer that starts with "${answerOpening}" was not right. Report that answer, not your last one.`;

        aui.thread.append({
            content: [{text: `${complaint} ${REPORT_PROBLEM_INSTRUCTIONS}`, type: 'text'}],
            role: 'user',
        });
    };

    if (!analyticsEnabled) {
        return null;
    }

    return (
        <>
            <ActionBarPrimitive.FeedbackPositive asChild>
                <TooltipIconButton className={FEEDBACK_BUTTON_CLASS_NAME} tooltip="Good response">
                    <ThumbsUpIcon />
                </TooltipIconButton>
            </ActionBarPrimitive.FeedbackPositive>

            <ActionBarPrimitive.FeedbackNegative asChild>
                <TooltipIconButton className={FEEDBACK_BUTTON_CLASS_NAME} tooltip="Bad response">
                    <ThumbsDownIcon />
                </TooltipIconButton>
            </ActionBarPrimitive.FeedbackNegative>

            {canReport && isReportOffered && (
                <button
                    className="rounded-md px-2 py-1 text-xs hover:bg-accent hover:text-foreground"
                    onClick={handleReportProblemClick}
                    type="button"
                >
                    Report a problem
                </button>
            )}
        </>
    );
};

export default AiChatFeedbackButtons;
