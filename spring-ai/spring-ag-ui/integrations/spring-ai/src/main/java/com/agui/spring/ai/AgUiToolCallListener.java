package com.agui.spring.ai;

public interface AgUiToolCallListener {

    void onToolCallStarted(String toolCallId, String toolName, String arguments);

    void onToolCallFinished(String toolCallId, String result);

    void onToolCallFailed(String toolCallId, Throwable throwable);
}
