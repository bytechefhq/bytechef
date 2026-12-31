/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.ai.agent.constant;

import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import java.util.List;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
public final class AiAgentConstants {

    public static final String AGENT_UUID_PARAM = "agentUuid";
    public static final String AI_AGENT_CHAT_TYPE = "aiAgent/v1/chat";
    public static final String AI_AGENT_NODE_NAME = "aiAgent_1";
    public static final String AI_AGENT_STREAM_CHAT_TYPE = "aiAgent/v1/streamChat";
    public static final String AI_AGENT_UTILS_COMPONENT = "aiAgentUtils";
    public static final String APPROVAL_COMPONENT = "approval";
    public static final String APPROVAL_EXPIRES_IN_PARAM = "approvalExpiresIn";
    public static final String APPROVAL_EXPIRES_IN_UNIT_PARAM = "approvalExpiresInUnit";
    public static final String APPROVAL_TOOL_GATE_ELEMENT_NAME = "approvalToolGate";
    public static final String APPROVAL_TOOL_GATE_NAME_PARAM = "name";
    public static final String APPROVAL_TOOL_GATE_NAME_VALUE = "Requires approval";
    public static final String APPROVAL_GATE_NODE_SUFFIX = "approvalGate";
    public static final String APPROVAL_TASK_CHANNEL_ELEMENT_NAME = "approvalTask";
    public static final String APPROVAL_TASK_COMPONENT = "approvalTask";
    public static final String APPROVAL_TOOL_ELEMENT_NAME = "requestApproval";
    public static final String APPROVAL_TOOL_NODE_SUFFIX = "approvalTool";
    public static final String ASK_USER_QUESTION = "askUserQuestion";
    public static final String ASK_USER_QUESTION_TOOL_ELEMENT_NAME = "askUserQuestionTool";
    public static final String AUTO_MEMORY = "autoMemory";
    public static final String AUTO_MEMORY_TOOL_ELEMENT_NAME = "autoMemoryTool";
    public static final String BRANCH_IN_NAME = "branch_in";
    public static final String BRANCH_OUT_NAME = "branch_out";
    public static final String BRANCH_TYPE = "branch/v1";
    public static final String BUILT_IN_TOOLS = "builtInTools";
    public static final String CALL_AI_AGENT_CONVERSATION_ID_PARAM = "conversationId";
    public static final String CALL_AI_AGENT_ELEMENT_NAME = "callAiAgent";
    public static final String CHAT_MEMORY_COMPACTION_STRATEGY_PARAM = "compactionStrategy";
    public static final String CHAT_MEMORY_COMPACTION_STRATEGY_TURN_WINDOW = "TURN_WINDOW";
    public static final String CHAT_MEMORY_COMPONENT = "chatMemory";
    public static final int CHAT_MEMORY_COMPONENT_VERSION = 2;
    public static final int CHAT_MEMORY_MAX_TURNS = 10;
    public static final String CHAT_MEMORY_MAX_TURNS_PARAM = "maxTurns";
    public static final String CLUSTER_KEY_APPROVAL_CHANNELS = "approvalChannels";
    public static final String CLUSTER_KEY_CHAT_MEMORY = "chatMemory";
    public static final String CLUSTER_KEY_MODEL = "model";
    public static final String CLUSTER_KEY_RAG = "rag";
    public static final String CLUSTER_KEY_TOOLS = "tools";
    public static final String CLUSTER_KEY_TYPING_INDICATORS = "typingIndicators";
    public static final String CLUSTER_KEY_VECTOR_STORE = "vectorStore";
    public static final String CONVERSATION_ID_PARAM = "conversationId";
    public static final String FIELD_ATTACHMENTS = "attachments";
    public static final String FIELD_CHANNEL = "channel";
    public static final String FIELD_CONVERSATION_ID = "conversationId";
    public static final String FIELD_MESSAGE_ID = "messageId";
    public static final String FIELD_TEXT = "text";
    public static final String FIELD_THREAD_ID = "threadId";
    public static final String KIND_APPROVAL_GATE = "APPROVAL_GATE";
    public static final String KIND_CHAT_MEMORY = "CHAT_MEMORY";
    public static final String KIND_KNOWLEDGE_BASE = "KNOWLEDGE_BASE";
    public static final String KIND_MODEL = "MODEL";
    public static final String KIND_SKILL = "SKILL";
    public static final String KIND_TOOL = "TOOL";
    public static final String KNOWLEDGE_BASE_COMPONENT = "knowledgeBase";
    public static final String KNOWLEDGE_BASE_ID_PARAM = "knowledgeBaseId";
    public static final String MAX_TOOL_CALLS = "maxToolCalls";
    public static final String MESSAGE_FROM_AI_EXPRESSION =
        "=fromAi('message', 'STRING', {'description': 'The message to send to the sub-agent.', 'required': true})";
    public static final String MESSAGE_PARAM = "message";
    public static final String MODEL_ELEMENT_NAME = "model";
    public static final String MODEL_PARAM_MODEL = "model";
    public static final String MODEL_PARAM_PARAMETERS = "parameters";
    public static final String MODEL_PARAM_PROVIDER = "provider";
    public static final String MODEL_PARAM_REASONING_EFFORT = "reasoningEffort";
    public static final String MODEL_PARAM_THINKING = "thinking";
    public static final String MODEL_PARAM_WEB_SEARCH = "webSearch";
    public static final Set<String> NATIVE_WEB_SEARCH_MODEL_PROVIDERS = Set.of("anthropic");
    public static final String QUESTION_ANSWER_RAG_COMPONENT = "questionAnswerRag";
    public static final String QUESTION_CHANNEL_CLUSTER_ELEMENT_NAME = "clusterElementName";
    public static final String QUESTION_CHANNEL_COMPONENT_NAME = "componentName";
    public static final String QUESTION_CHANNEL_COMPONENT_VERSION = "componentVersion";
    public static final String QUESTION_CHANNEL_PARAMETERS = "parameters";
    public static final String QUESTION_NODE_SUFFIX = "question";
    public static final String QUESTION_CONVERSATION_ID_PARAM = "questionConversationId";
    public static final String QUESTION_TRIGGER_NAME_PARAM = "questionTriggerName";
    public static final String RAG_ELEMENT_NAME = "rag";
    public static final String RAG_PARAM_SIMILARITY_THRESHOLD = "similarityThreshold";
    public static final String RAG_PARAM_TOP_K = "topK";
    public static final String REASONING_EFFORT = "reasoningEffort";
    public static final String SCHEDULE_PROMPT_PARAMETER = "prompt";
    public static final String SCHEDULE_QUESTION_CHANNEL_PARAM = "questionChannel";
    public static final String SKILLS_PARAM = "skills";
    public static final String SKILL_ID_PARAM = "skillId";
    public static final String SKILL_VERSIONS_PARAM = "skillVersions";
    public static final String SKILL_VERSION_PARAMETER = "version";
    public static final String SKILLS_TOOL_ELEMENT_NAME = "skillsTool";
    public static final String SKILL_MANAGEMENT = "skillManagement";
    public static final List<String> SKILL_MANAGEMENT_ACTION_NAMES = List.of(
        "createAiSkill", "updateAiSkill", "deleteAiSkill", "appendFilesToAiSkill", "removeFileFromAiSkill");
    public static final String STREAM_RESPONSE = "streamResponse";
    public static final String SYSTEM_PROMPT_PARAMETER = "systemPrompt";
    public static final String THINKING = "thinking";
    public static final Set<String> THINKING_MODEL_PROVIDERS = Set.of(
        "anthropic", "azureOpenAi", "gemini", "grok", "groq", "mistral", "nvidia", "ollama", "openAi", "perplexity");
    public static final String TOOL_DESCRIPTION_PARAM = "toolDescription";
    public static final String TOOL_NAME_PARAM = "toolName";
    public static final String TOOL_PARAM_ACTION_NAME = "actionName";
    public static final String TOOL_PARAM_COMPONENT_NAME = "componentName";
    public static final String TOOL_PARAM_COMPONENT_VERSION = "componentVersion";
    public static final String TOOL_PARAM_MODEL_FILLED_INPUTS = "modelFilledInputs";
    public static final String TOOL_PARAM_PARAMETERS = "parameters";
    public static final String TOOL_PARAM_REQUIRES_APPROVAL = AiAgentElement.PARAM_REQUIRES_APPROVAL;
    public static final String TYPING_INDICATOR_NODE_SUFFIX = "typingIndicator";
    public static final String VAR_SET_TYPE = "var/v1/set";
    public static final String WEB_SEARCH = "webSearch";
    public static final String WEB_SEARCH_CONNECTION_ID = "webSearchConnectionId";
    public static final String WEB_SEARCH_PROVIDER = "webSearchProvider";
    public static final String WORKFLOW_COMPONENT = "workflow";

    public static final String AGENT_OUTPUT_EXPRESSION = "${" + AI_AGENT_NODE_NAME + "}";
    public static final String CHAT_MEMORY_CONVERSATION_ID_EXPRESSION =
        "${" + BRANCH_IN_NAME + "." + FIELD_CONVERSATION_ID + "}";

    private AiAgentConstants() {
    }
}
