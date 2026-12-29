/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import com.bytechef.ee.ai.hub.tool.CallMcpServerToolToolCallback;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AiHubToolApprovalMessages {

    private static final int MAX_REMOTE_TOOL_NAME_LENGTH = 200;
    private static final String REQUEST_AGAIN = " Request it again only if the user still wants it.";

    private AiHubToolApprovalMessages() {
    }

    public static String outcomeText(AiHubToolApproval aiHubToolApproval, @Nullable String toolResult) {
        AiHubToolApproval.Status status = aiHubToolApproval.getStatus();

        String decision = switch (status) {
            case APPROVED -> "approved and executed";
            case REJECTED -> "rejected";
            case FAILED -> "approved but the tool failed";
            default -> status.name()
                .toLowerCase(Locale.ROOT);
        };

        StringBuilder text = new StringBuilder()
            .append(AiHubContinuationStarter.CONTINUATION_PREFIX)
            .append(aiHubToolApproval.getId())
            .append(' ')
            .append(decision)
            .append("]\nTool: ")
            .append(aiHubToolApproval.getToolName());

        if (CallMcpServerToolToolCallback.TOOL_NAME.equals(aiHubToolApproval.getToolName())) {
            String remoteToolName = CallMcpServerToolToolCallback.readRemoteToolName(aiHubToolApproval.getArguments());

            if (remoteToolName != null) {
                text.append("\nMCP server tool: ")
                    .append(toQuotedToolName(remoteToolName));
            }
        }

        String undecidedReason = undecidedReason(status);

        if (undecidedReason != null) {
            text.append('\n')
                .append(undecidedReason);
        }

        String comment = aiHubToolApproval.getComment();

        if (comment != null && !comment.isBlank()) {
            text.append("\nComment: ")
                .append(comment);
        }

        if (toolResult != null) {
            text.append("\nResult:\n")
                .append(toolResult);
        }

        if (aiHubToolApproval.getExecutionError() != null) {
            text.append("\nError: ")
                .append(aiHubToolApproval.getExecutionError());
        }

        return text.toString();
    }

    private static String toQuotedToolName(String remoteToolName) {
        return JsonUtils.write(
            remoteToolName.length() > MAX_REMOTE_TOOL_NAME_LENGTH
                ? remoteToolName.substring(0, MAX_REMOTE_TOOL_NAME_LENGTH) : remoteToolName);
    }

    private static @Nullable String undecidedReason(AiHubToolApproval.Status status) {
        return switch (status) {
            case EXPIRED -> "Nobody decided before the approval expired, so the tool did not run." + REQUEST_AGAIN;
            case SUPERSEDED -> "The conversation moved on before anyone decided, so the tool did not run."
                + REQUEST_AGAIN;
            default -> null;
        };
    }
}
