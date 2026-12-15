import {TooltipIconButton} from '@/components/assistant-ui/tooltip-icon-button';
import {isGitHubIssuesUrl} from '@/shared/components/ai-chat/messages/toProblemReportIssue';
import {useIsAnalyticsEnabled} from '@/shared/hooks/useAnalytics';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {ActionBarPrimitive, useAui, useAuiState} from '@assistant-ui/react';
import {ThumbsDownIcon, ThumbsUpIcon} from 'lucide-react';

const FEEDBACK_BUTTON_CLASS_NAME = 'data-[submitted=true]:text-foreground data-[submitted=true]:[&_svg]:fill-current';

const REPORT_PROBLEM_PROMPT =
    'Your last answer was not right. Use the reportProblem tool to draft a public GitHub issue that I will review. ' +
    'Leave out my data and all names. If you do not have that tool, say so and do not write a report.';

interface AiChatFeedbackButtonsProps {
    reportable?: boolean;
}

const AiChatFeedbackButtons = ({reportable = true}: AiChatFeedbackButtonsProps) => {
    const aui = useAui();

    const analyticsEnabled = useIsAnalyticsEnabled();
    const reportBugUrl = useApplicationInfoStore((state) => state.docs.reportBugUrl);

    const isReportOffered = useAuiState(
        (state) => state.message.isLast && state.message.metadata.submittedFeedback?.type === 'negative'
    );

    const canReport = reportable && isGitHubIssuesUrl(reportBugUrl);

    const handleReportProblemClick = () =>
        aui.thread.append({content: [{text: REPORT_PROBLEM_PROMPT, type: 'text'}], role: 'user'});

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
