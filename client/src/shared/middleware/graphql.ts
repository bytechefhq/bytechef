import type * as Types from './graphql-types';

import type { DocumentTypeDecoration } from '@graphql-typed-document-node/core';
import { useQuery, useMutation, UseQueryOptions, UseMutationOptions } from '@tanstack/react-query';
import { fetcher } from './graphqlFetcher';
export * from './graphql-types';
import type {KnowledgeBaseDocument as KnowledgeBaseDocumentSchemaType} from './graphql-types';
export type KnowledgeBaseDocument = KnowledgeBaseDocumentSchemaType;
/** Internal type. DO NOT USE DIRECTLY. */
type Exact<T extends { [key: string]: unknown }> = { [K in keyof T]: T[K] };
/** Internal type. DO NOT USE DIRECTLY. */
export type Incremental<T> = T | { [P in keyof T]?: P extends ' $fragmentName' | '__typename' ? T[P] : never };
export type EnvironmentPromotionPreviewQueryVariables = Exact<{
  resourceType: Types.PromotionResourceType;
  sourceEnvironmentId: string | number;
  sourceId: string | number;
  targetEnvironmentId: string | number;
}>;


export type EnvironmentPromotionPreviewQuery = { environmentPromotionPreview: { destructiveChangesHash: string, existingTargetId: string | null, existingTargetName: string | null, resourceType: Types.PromotionResourceType, sourceEnvironmentId: string, sourceId: string, targetEnvironmentId: string, warnings: Array<string>, changes: Array<{ assetType: string, destructive: boolean, detail: string | null, key: string, kind: Types.PromotionChangeKind, name: string, parentName: string | null }>, connections: Array<{ componentName: string, connectionVersion: number, existingTargetConnectionIds: Array<string>, sourceConnectionId: string, sourceConnectionName: string, suggestedTargetConnectionId: string | null, usedBy: Array<string>, targetCandidates: Array<{ connectionId: string, name: string }> }>, linkCandidates: Array<{ name: string, targetId: string }> } };

export type LinkEnvironmentPromotionTargetMutationVariables = Exact<{
  input: Types.LinkEnvironmentPromotionTargetInput;
}>;


export type LinkEnvironmentPromotionTargetMutation = { linkEnvironmentPromotionTarget: boolean };

export type PromoteToEnvironmentMutationVariables = Exact<{
  input: Types.PromoteToEnvironmentInput;
}>;


export type PromoteToEnvironmentMutation = { promoteToEnvironment: { created: boolean, targetId: string, targetUrl: string | null, unresolvedConnectionIds: Array<string>, warnings: Array<string> } };

export type AiAgentEvalResultQueryVariables = Exact<{
  id: string | number;
}>;


export type AiAgentEvalResultQuery = { aiAgentEvalResult: { id: string, status: Types.AiAgentEvalResultStatus, score: number | null, conclusion: Types.AiAgentEvalResultConclusion | null, errorMessage: string | null, transcriptFile: string | null, createdDate: any, scenario: { id: string, name: string, type: Types.AiAgentScenarioType, userMessage: string | null, expectedOutput: string | null, personaPrompt: string | null, maxTurns: number | null, createdDate: any, lastModifiedDate: any, judges: Array<{ id: string, name: string, type: Types.AiAgentJudgeType, configuration: any, createdDate: any, lastModifiedDate: any }> }, verdicts: Array<{ id: string, judgeName: string, judgeType: Types.AiAgentJudgeType, judgeScope: Types.AiAgentJudgeScope, status: Types.AiAgentJudgeVerdictStatus, reasonCode: string | null, score: number | null, explanation: string }> } | null };

export type AiAgentEvalResultTranscriptQueryVariables = Exact<{
  id: string | number;
}>;


export type AiAgentEvalResultTranscriptQuery = { aiAgentEvalResultTranscript: string | null };

export type AiAgentEvalRunQueryVariables = Exact<{
  id: string | number;
}>;


export type AiAgentEvalRunQuery = { aiAgentEvalRun: { id: string, name: string, status: Types.AiAgentEvalRunStatus, averageScore: number | null, totalScenarios: number, completedScenarios: number, agentVersion: string | null, totalInputTokens: number | null, totalOutputTokens: number | null, startedDate: any, completedDate: any, createdDate: any, results: Array<{ id: string, status: Types.AiAgentEvalResultStatus, score: number | null, conclusion: Types.AiAgentEvalResultConclusion | null, errorMessage: string | null, transcriptFile: string | null, inputTokens: number | null, outputTokens: number | null, runIndex: number | null, createdDate: any, scenario: { id: string, name: string, type: Types.AiAgentScenarioType, userMessage: string | null, expectedOutput: string | null, personaPrompt: string | null, maxTurns: number | null, createdDate: any, lastModifiedDate: any, judges: Array<{ id: string, name: string, type: Types.AiAgentJudgeType, configuration: any, createdDate: any, lastModifiedDate: any }> }, verdicts: Array<{ id: string, judgeName: string, judgeType: Types.AiAgentJudgeType, judgeScope: Types.AiAgentJudgeScope, status: Types.AiAgentJudgeVerdictStatus, reasonCode: string | null, score: number | null, explanation: string }> }> } | null };

export type AiAgentEvalRunsQueryVariables = Exact<{
  agentEvalTestId: string | number;
  limit?: number | null | undefined;
  offset?: number | null | undefined;
}>;


export type AiAgentEvalRunsQuery = { aiAgentEvalRuns: Array<{ id: string, name: string, status: Types.AiAgentEvalRunStatus, averageScore: number | null, totalScenarios: number, completedScenarios: number, startedDate: any, completedDate: any, createdDate: any }> };

export type AiAgentEvalTestQueryVariables = Exact<{
  id: string | number;
}>;


export type AiAgentEvalTestQuery = { aiAgentEvalTest: { id: string, name: string, description: string | null, createdDate: any, lastModifiedDate: any, scenarios: Array<{ id: string, name: string, type: Types.AiAgentScenarioType, userMessage: string | null, expectedOutput: string | null, personaPrompt: string | null, maxTurns: number | null, numberOfRuns: number | null, createdDate: any, lastModifiedDate: any, judges: Array<{ id: string, name: string, type: Types.AiAgentJudgeType, configuration: any, createdDate: any, lastModifiedDate: any }>, toolSimulations: Array<{ id: string, responsePrompt: string, simulationModel: string | null, toolName: string, createdDate: any, lastModifiedDate: any }> }> } | null };

export type AiAgentEvalTestsQueryVariables = Exact<{
  workflowId: string;
  workflowNodeName: string;
}>;


export type AiAgentEvalTestsQuery = { aiAgentEvalTests: Array<{ id: string, name: string, description: string | null, createdDate: any, lastModifiedDate: any, scenarios: Array<{ id: string, name: string, type: Types.AiAgentScenarioType, userMessage: string | null, expectedOutput: string | null, personaPrompt: string | null, maxTurns: number | null, numberOfRuns: number | null, createdDate: any, lastModifiedDate: any, toolSimulations: Array<{ id: string, toolName: string, responsePrompt: string, simulationModel: string | null }>, judges: Array<{ id: string, name: string, type: Types.AiAgentJudgeType, configuration: any, createdDate: any, lastModifiedDate: any }> }> }> };

export type AiAgentJudgesQueryVariables = Exact<{
  workflowId: string;
  workflowNodeName: string;
}>;


export type AiAgentJudgesQuery = { aiAgentJudges: Array<{ id: string, name: string, type: Types.AiAgentJudgeType, configuration: any, createdDate: any, lastModifiedDate: any }> };

export type CancelAiAgentEvalRunMutationVariables = Exact<{
  id: string | number;
}>;


export type CancelAiAgentEvalRunMutation = { cancelAiAgentEvalRun: { id: string, status: Types.AiAgentEvalRunStatus } };

export type CreateAiAgentEvalScenarioMutationVariables = Exact<{
  agentEvalTestId: string | number;
  name: string;
  type: Types.AiAgentScenarioType;
  userMessage?: string | null | undefined;
  expectedOutput?: string | null | undefined;
  personaPrompt?: string | null | undefined;
  maxTurns?: number | null | undefined;
  numberOfRuns?: number | null | undefined;
}>;


export type CreateAiAgentEvalScenarioMutation = { createAiAgentEvalScenario: { id: string, name: string, type: Types.AiAgentScenarioType, userMessage: string | null, expectedOutput: string | null, personaPrompt: string | null, maxTurns: number | null, numberOfRuns: number | null, createdDate: any, lastModifiedDate: any, judges: Array<{ id: string, name: string, type: Types.AiAgentJudgeType, configuration: any, createdDate: any, lastModifiedDate: any }> } };

export type CreateAiAgentEvalTestMutationVariables = Exact<{
  workflowId: string;
  workflowNodeName: string;
  name: string;
  description?: string | null | undefined;
}>;


export type CreateAiAgentEvalTestMutation = { createAiAgentEvalTest: { id: string, name: string, description: string | null, createdDate: any, lastModifiedDate: any } };

export type CreateAiAgentJudgeMutationVariables = Exact<{
  workflowId: string;
  workflowNodeName: string;
  name: string;
  type: Types.AiAgentJudgeType;
  configuration: any;
}>;


export type CreateAiAgentJudgeMutation = { createAiAgentJudge: { id: string, name: string, type: Types.AiAgentJudgeType, configuration: any, createdDate: any, lastModifiedDate: any } };

export type CreateAiAgentScenarioJudgeMutationVariables = Exact<{
  agentEvalScenarioId: string | number;
  name: string;
  type: Types.AiAgentJudgeType;
  configuration: any;
}>;


export type CreateAiAgentScenarioJudgeMutation = { createAiAgentScenarioJudge: { id: string, name: string, type: Types.AiAgentJudgeType, configuration: any, createdDate: any, lastModifiedDate: any } };

export type CreateAiAgentScenarioToolSimulationMutationVariables = Exact<{
  agentEvalScenarioId: string | number;
  toolName: string;
  responsePrompt: string;
  simulationModel?: string | null | undefined;
}>;


export type CreateAiAgentScenarioToolSimulationMutation = { createAiAgentScenarioToolSimulation: { id: string, toolName: string, responsePrompt: string, simulationModel: string | null } };

export type DeleteAiAgentEvalScenarioMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteAiAgentEvalScenarioMutation = { deleteAiAgentEvalScenario: boolean };

export type DeleteAiAgentEvalTestMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteAiAgentEvalTestMutation = { deleteAiAgentEvalTest: boolean };

export type DeleteAiAgentJudgeMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteAiAgentJudgeMutation = { deleteAiAgentJudge: boolean };

export type DeleteAiAgentScenarioJudgeMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteAiAgentScenarioJudgeMutation = { deleteAiAgentScenarioJudge: boolean };

export type DeleteAiAgentScenarioToolSimulationMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteAiAgentScenarioToolSimulationMutation = { deleteAiAgentScenarioToolSimulation: boolean };

export type StartAiAgentEvalRunMutationVariables = Exact<{
  agentEvalTestId: string | number;
  name: string;
  environmentId: string | number;
  scenarioIds?: Array<string | number> | string | number | null | undefined;
  aiAgentJudgeIds?: Array<string | number> | string | number | null | undefined;
}>;


export type StartAiAgentEvalRunMutation = { startAiAgentEvalRun: { id: string, name: string, status: Types.AiAgentEvalRunStatus, totalScenarios: number, completedScenarios: number, agentVersion: string | null, createdDate: any } };

export type UpdateAiAgentEvalScenarioMutationVariables = Exact<{
  id: string | number;
  name?: string | null | undefined;
  userMessage?: string | null | undefined;
  expectedOutput?: string | null | undefined;
  personaPrompt?: string | null | undefined;
  maxTurns?: number | null | undefined;
  numberOfRuns?: number | null | undefined;
}>;


export type UpdateAiAgentEvalScenarioMutation = { updateAiAgentEvalScenario: { id: string, name: string, type: Types.AiAgentScenarioType, userMessage: string | null, expectedOutput: string | null, personaPrompt: string | null, maxTurns: number | null, numberOfRuns: number | null, createdDate: any, lastModifiedDate: any, judges: Array<{ id: string, name: string, type: Types.AiAgentJudgeType, configuration: any, createdDate: any, lastModifiedDate: any }> } };

export type UpdateAiAgentEvalTestMutationVariables = Exact<{
  id: string | number;
  name?: string | null | undefined;
  description?: string | null | undefined;
}>;


export type UpdateAiAgentEvalTestMutation = { updateAiAgentEvalTest: { id: string, name: string, description: string | null, createdDate: any, lastModifiedDate: any } };

export type UpdateAiAgentJudgeMutationVariables = Exact<{
  id: string | number;
  name?: string | null | undefined;
  configuration?: any;
}>;


export type UpdateAiAgentJudgeMutation = { updateAiAgentJudge: { id: string, name: string, type: Types.AiAgentJudgeType, configuration: any, createdDate: any, lastModifiedDate: any } };

export type UpdateAiAgentScenarioJudgeMutationVariables = Exact<{
  id: string | number;
  name?: string | null | undefined;
  configuration?: any;
}>;


export type UpdateAiAgentScenarioJudgeMutation = { updateAiAgentScenarioJudge: { id: string, name: string, type: Types.AiAgentJudgeType, configuration: any, createdDate: any, lastModifiedDate: any } };

export type UpdateAiAgentScenarioToolSimulationMutationVariables = Exact<{
  id: string | number;
  toolName?: string | null | undefined;
  responsePrompt?: string | null | undefined;
  simulationModel?: string | null | undefined;
}>;


export type UpdateAiAgentScenarioToolSimulationMutation = { updateAiAgentScenarioToolSimulation: { id: string, toolName: string, responsePrompt: string, simulationModel: string | null } };

export type DeleteAiHubChatArtifactMutationVariables = Exact<{
  input: Types.DeleteAiHubChatArtifactInput;
}>;


export type DeleteAiHubChatArtifactMutation = { deleteAiHubChatArtifact: boolean };

export type RecordReferencedAiHubChatArtifactMutationVariables = Exact<{
  input: Types.RecordReferencedAiHubChatArtifactInput;
}>;


export type RecordReferencedAiHubChatArtifactMutation = { recordReferencedAiHubChatArtifact: { id: string, chatId: string, type: string, action: string, artifactId: string, artifactName: string, createdAt: any } };

export type AiHubChatActiveRunIdQueryVariables = Exact<{
  workspaceId: string | number;
  id: string | number;
}>;


export type AiHubChatActiveRunIdQuery = { aiHubChatActiveRunId: string | null };

export type AiHubChatArtifactsByAiHubChatQueryVariables = Exact<{
  workspaceId: string | number;
  id: string | number;
}>;


export type AiHubChatArtifactsByAiHubChatQuery = { aiHubChatArtifactsByAiHubChat: Array<{ id: string, chatId: string, type: string, action: string, artifactId: string, artifactName: string, metadataJson: string | null, createdAt: any }> };

export type AiHubChatMessagesQueryVariables = Exact<{
  workspaceId: string | number;
  id: string | number;
}>;


export type AiHubChatMessagesQuery = { aiHubChatMessages: Array<{ id: string, role: string, content: string, referencedResourcesJson: string | null, timestamp: any, toolEventsJson: string | null }> };

export type AiHubChatsQueryVariables = Exact<{
  workspaceId: string | number;
  environment: number;
  status?: Types.AiHubChatStatus | null | undefined;
}>;


export type AiHubChatsQuery = { aiHubChats: Array<{ id: string, threadId: string, title: string | null, lastPreview: string | null, status: Types.AiHubChatStatus, isOwner: boolean, kind: Types.AiHubChatKind, workflowExecutionId: string | null }> };

export type AiHubRunningChatIdsQueryVariables = Exact<{
  workspaceId: string | number;
  environment: number;
}>;


export type AiHubRunningChatIdsQuery = { aiHubRunningChatIds: Array<string> };

export type CancelAiHubRunMutationVariables = Exact<{
  workspaceId: string | number;
  id: string | number;
  runId?: string | null | undefined;
}>;


export type CancelAiHubRunMutation = { cancelAiHubRun: boolean };

export type CreateAiHubChatMutationVariables = Exact<{
  workspaceId: string | number;
  environment: number;
  threadId: string;
}>;


export type CreateAiHubChatMutation = { createAiHubChat: { id: string, threadId: string, title: string | null, lastPreview: string | null, status: Types.AiHubChatStatus, isOwner: boolean, kind: Types.AiHubChatKind, workflowExecutionId: string | null } };

export type CreateWorkflowChatAiHubChatMutationVariables = Exact<{
  workspaceId: string | number;
  environment: number;
  workflowExecutionId: string;
  title?: string | null | undefined;
}>;


export type CreateWorkflowChatAiHubChatMutation = { createWorkflowChatAiHubChat: { id: string, threadId: string, title: string | null, lastPreview: string | null, status: Types.AiHubChatStatus, isOwner: boolean, kind: Types.AiHubChatKind, workflowExecutionId: string | null } };

export type DecideAiHubWorkflowChatApprovalMutationVariables = Exact<{
  workspaceId: string | number;
  id: string | number;
  resumeId: string;
  approved?: boolean | null | undefined;
  data?: any;
}>;


export type DecideAiHubWorkflowChatApprovalMutation = { decideAiHubWorkflowChatApproval: string };

export type DeleteAiHubChatMutationVariables = Exact<{
  workspaceId: string | number;
  id: string | number;
}>;


export type DeleteAiHubChatMutation = { deleteAiHubChat: boolean };

export type FollowAiHubWorkflowChatRequestsMutationVariables = Exact<{
  workspaceId: string | number;
  id: string | number;
}>;


export type FollowAiHubWorkflowChatRequestsMutation = { followAiHubWorkflowChatRequests: { closedResumeIds: Array<string>, openResumeIds: Array<string>, workingResumeIds: Array<string> } };

export type GenerateAiHubChatTitleMutationVariables = Exact<{
  workspaceId: string | number;
  id: string | number;
}>;


export type GenerateAiHubChatTitleMutation = { generateAiHubChatTitle: { id: string, threadId: string, title: string | null, lastPreview: string | null, status: Types.AiHubChatStatus, isOwner: boolean, kind: Types.AiHubChatKind, workflowExecutionId: string | null } };

export type TruncateAiHubChatMessagesMutationVariables = Exact<{
  workspaceId: string | number;
  id: string | number;
  messageId: string;
  keepMessage: boolean;
}>;


export type TruncateAiHubChatMessagesMutation = { truncateAiHubChatMessages: number | null };

export type UpdateAiHubChatMutationVariables = Exact<{
  input: Types.AiHubChatPatchInput;
}>;


export type UpdateAiHubChatMutation = { updateAiHubChat: { id: string, threadId: string, title: string | null, lastPreview: string | null, status: Types.AiHubChatStatus, isOwner: boolean, kind: Types.AiHubChatKind, workflowExecutionId: string | null } };

export type AiHubDisabledToolsQueryVariables = Exact<{
  workspaceId: string | number;
  threadId?: string | null | undefined;
}>;


export type AiHubDisabledToolsQuery = { aiHubDisabledTools: Array<{ id: string, threadId: string | null, componentName: string, toolName: string | null }> };

export type UpdateAiHubToolEnabledMutationVariables = Exact<{
  workspaceId: string | number;
  threadId?: string | null | undefined;
  componentName: string;
  toolName?: string | null | undefined;
  enabled: boolean;
}>;


export type UpdateAiHubToolEnabledMutation = { updateAiHubToolEnabled: boolean };

export type AiHubToolApprovalDefaultToolNamesQueryVariables = Exact<{ [key: string]: never; }>;


export type AiHubToolApprovalDefaultToolNamesQuery = { aiHubToolApprovalDefaultToolNames: Array<string> };

export type AiHubToolApprovalRulesQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type AiHubToolApprovalRulesQuery = { aiHubToolApprovalRules: Array<{ id: string, workspaceId: any, toolName: string, mode: Types.AiHubToolApprovalRuleMode }> };

export type AiHubToolApprovalsQueryVariables = Exact<{
  workspaceId: string | number;
  chatId: string | number;
}>;


export type AiHubToolApprovalsQuery = { aiHubToolApprovals: Array<{ id: string, chatId: string, toolName: string, componentName: string | null, arguments: string, status: Types.AiHubToolApprovalStatus, decidedByUserId: any, comment: string | null, expiresAt: any, executionError: string | null }> };

export type CreateAiHubToolApprovalRuleMutationVariables = Exact<{
  workspaceId: string | number;
  toolName: string;
  mode: Types.AiHubToolApprovalRuleMode;
}>;


export type CreateAiHubToolApprovalRuleMutation = { createAiHubToolApprovalRule: { id: string, workspaceId: any, toolName: string, mode: Types.AiHubToolApprovalRuleMode } };

export type DeleteAiHubToolApprovalRuleMutationVariables = Exact<{
  workspaceId: string | number;
  ruleId: string | number;
}>;


export type DeleteAiHubToolApprovalRuleMutation = { deleteAiHubToolApprovalRule: boolean };

export type ResolveAiHubToolApprovalMutationVariables = Exact<{
  workspaceId: string | number;
  approvalId: string | number;
  approved: boolean;
  comment?: string | null | undefined;
}>;


export type ResolveAiHubToolApprovalMutation = { resolveAiHubToolApproval: { runId: string | null, approval: { id: string, status: Types.AiHubToolApprovalStatus, executionError: string | null } } };

export type AiAutoMemoriesQueryVariables = Exact<{
  workspaceId: string | number;
  environment: number;
  principal?: Types.AiAutoMemoryPrincipalInput | null | undefined;
}>;


export type AiAutoMemoriesQuery = { aiAutoMemories: Array<{ id: string, workspaceId: any, principalType: Types.AiAutoMemoryPrincipalType, principalId: any, name: string, title: string, description: string | null, environmentId: any, createdAt: any, updatedAt: any, version: any, workflowUuid: string | null }> };

export type AiAutoMemoryQueryVariables = Exact<{
  workspaceId: string | number;
  id: string | number;
  environment: number;
  principal?: Types.AiAutoMemoryPrincipalInput | null | undefined;
}>;


export type AiAutoMemoryQuery = { aiAutoMemory: { id: string, workspaceId: any, principalType: Types.AiAutoMemoryPrincipalType, principalId: any, name: string, title: string, description: string | null, content: string, environmentId: any, createdAt: any, updatedAt: any, version: any, workflowUuid: string | null } | null };

export type AiAutoMemoryPrincipalsQueryVariables = Exact<{
  workspaceId: string | number;
  environment: number;
}>;


export type AiAutoMemoryPrincipalsQuery = { aiAutoMemoryPrincipals: Array<{ principalType: Types.AiAutoMemoryPrincipalType, principalId: any, label: string, memoryCount: number }> };

export type DeleteAiAutoMemoryMutationVariables = Exact<{
  workspaceId: string | number;
  id: string | number;
  environment: number;
  principal?: Types.AiAutoMemoryPrincipalInput | null | undefined;
}>;


export type DeleteAiAutoMemoryMutation = { deleteAiAutoMemory: boolean };

export type UpdateAiAutoMemoryMutationVariables = Exact<{
  input: Types.UpdateAiAutoMemoryInput;
}>;


export type UpdateAiAutoMemoryMutation = { updateAiAutoMemory: { id: string, workspaceId: any, principalType: Types.AiAutoMemoryPrincipalType, principalId: any, name: string, title: string, description: string | null, content: string, environmentId: any, createdAt: any, updatedAt: any, version: any } };

export type AiSkillQueryVariables = Exact<{
  id: string | number;
}>;


export type AiSkillQuery = { aiSkill: { id: string, name: string, description: string | null, createdBy: string | null, createdDate: any, lastModifiedDate: any } };

export type AiSkillFileContentQueryVariables = Exact<{
  id: string | number;
  path: string;
}>;


export type AiSkillFileContentQuery = { aiSkillFileContent: string };

export type AiSkillFilePathsQueryVariables = Exact<{
  id: string | number;
}>;


export type AiSkillFilePathsQuery = { aiSkillFilePaths: Array<string> };

export type AiSkillTagsQueryVariables = Exact<{ [key: string]: never; }>;


export type AiSkillTagsQuery = { aiSkillTags: Array<{ id: string, name: string }> };

export type AiSkillsQueryVariables = Exact<{ [key: string]: never; }>;


export type AiSkillsQuery = { aiSkills: Array<{ id: string, name: string, description: string | null, createdBy: string | null, createdDate: any, lastModifiedDate: any, tags: Array<{ id: string, name: string }> }> };

export type CreateAdditionalFilesInSkillMutationVariables = Exact<{
  id: string | number;
  additionalFiles: any;
}>;


export type CreateAdditionalFilesInSkillMutation = { createAdditionalFilesInSkill: { description: string | null, id: string, lastModifiedDate: any, name: string } };

export type CreateAiSkillMutationVariables = Exact<{
  name: string;
  description?: string | null | undefined;
  filename: string;
  fileBytes: string;
}>;


export type CreateAiSkillMutation = { createAiSkill: { id: string, name: string, description: string | null, createdDate: any, lastModifiedDate: any } };

export type CreateAiSkillFromInstructionsMutationVariables = Exact<{
  name: string;
  description?: string | null | undefined;
  instructions: string;
}>;


export type CreateAiSkillFromInstructionsMutation = { createAiSkillFromInstructions: { id: string, name: string, description: string | null, createdDate: any, lastModifiedDate: any } };

export type DeleteAiSkillMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteAiSkillMutation = { deleteAiSkill: boolean };

export type RemoveFileInSkillMutationVariables = Exact<{
  id: string | number;
  path: string;
}>;


export type RemoveFileInSkillMutation = { removeFileInSkill: { description: string | null, id: string, lastModifiedDate: any, name: string } };

export type UpdateAiSkillMutationVariables = Exact<{
  id: string | number;
  name: string;
  description?: string | null | undefined;
}>;


export type UpdateAiSkillMutation = { updateAiSkill: { id: string, name: string, description: string | null, createdDate: any, lastModifiedDate: any } };

export type UpdateAiSkillContentMutationVariables = Exact<{
  id: string | number;
  path?: string | null | undefined;
  content: string;
}>;


export type UpdateAiSkillContentMutation = { updateAiSkillContent: { description: string | null, id: string, lastModifiedDate: any, name: string } };

export type UpdateAiSkillTagsMutationVariables = Exact<{
  id: string | number;
  tags?: Array<Types.AiSkillTagInput> | Types.AiSkillTagInput | null | undefined;
}>;


export type UpdateAiSkillTagsMutation = { updateAiSkillTags: { id: string } };

export type AuditEventsQueryVariables = Exact<{
  eventType?: string | null | undefined;
  fromDate?: any;
  toDate?: any;
  search?: string | null | undefined;
  platform?: Types.PlatformType | null | undefined;
  page?: number | null | undefined;
  size?: number | null | undefined;
}>;


export type AuditEventsQuery = { auditEvents: { number: number, size: number, totalElements: any, totalPages: number, content: Array<{ eventDate: any, eventType: string, id: string, outcome: Types.AuditEventOutcome | null, platform: Types.PlatformType | null, principal: string, data: Array<{ key: string, value: string }> }> } };

export type AuditEventTypesQueryVariables = Exact<{ [key: string]: never; }>;


export type AuditEventTypesQuery = { auditEventTypes: Array<string> };

export type AddAiAgentChannelMutationVariables = Exact<{
  input: Types.AddAiAgentChannelInput;
}>;


export type AddAiAgentChannelMutation = { addAiAgentChannel: { id: string, channelType: string, position: number, parameters: any, connectionId: string | null } };

export type AddAiAgentElementMutationVariables = Exact<{
  input: Types.AddAiAgentElementInput;
}>;


export type AddAiAgentElementMutation = { addAiAgentElement: { id: string, kind: string, referenceId: string | null, position: number, parameters: any, connectionId: string | null } };

export type AiAgentQueryVariables = Exact<{
  id: string | number;
}>;


export type AiAgentQuery = { aiAgent: { id: string, name: string, title: string, description: string | null, instructions: string | null, workspaceId: string | null, projectId: string, uuid: string, projectWorkflowUuid: string, unpublishedChanges: boolean, lastPublishedVersion: number, respondentsProblem: Types.AiAgentRespondentsProblem | null, settings: any, lastModifiedDate: string | null, draftWorkflowId: string, channels: Array<{ id: string, channelType: string, position: number, parameters: any, connectionId: string | null }>, elements: Array<{ id: string, kind: string, referenceId: string | null, position: number, parameters: any, connectionId: string | null }>, respondents: Array<{ activeAccount: boolean | null, id: string, name: string | null, place: Types.AiAgentRespondentPlace }> } | null };

export type AiAgentChannelDefinitionsQueryVariables = Exact<{ [key: string]: never; }>;


export type AiAgentChannelDefinitionsQuery = { aiAgentChannelDefinitions: Array<{ approvalCapable: boolean, channelType: string, componentName: string, componentVersion: number, connectionRequired: boolean, description: string | null, icon: string | null, pinned: boolean, propertiesConfigurable: boolean, replyActionName: string | null, schedule: boolean, title: string, triggerName: string }> };

export type AiAgentDeploymentsQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type AiAgentDeploymentsQuery = { aiAgentDeployments: Array<{ id: string, name: string, agentId: string, agentTitle: string, projectId: string, environmentId: number, enabled: boolean, projectVersion: number, lastExecutionDate: string | null, workflows: Array<{ workflowId: string, enabled: boolean, triggers: Array<{ name: string, type: string, parameters: any, staticWebhookUrl: string | null }> }> }> };

export type AiAgentMcpClientToolsQueryVariables = Exact<{
  agentId: string | number;
  connectionId: string | number;
}>;


export type AiAgentMcpClientToolsQuery = { aiAgentMcpClientTools: Array<{ name: string, title: string | null, description: string | null, readOnly: boolean }> };

export type AiAgentsQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type AiAgentsQuery = { aiAgents: Array<{ id: string, uuid: string, name: string, title: string, description: string | null, projectId: string, projectWorkflowUuid: string, unpublishedChanges: boolean, lastPublishedVersion: number, publishedDate: string | null, createdDate: string | null, lastModifiedDate: string | null, elements: Array<{ id: string, kind: string, parameters: any }>, channels: Array<{ id: string, channelType: string, parameters: any }> }> };

export type CreateAiAgentMutationVariables = Exact<{
  input: Types.CreateAiAgentInput;
}>;


export type CreateAiAgentMutation = { createAiAgent: { id: string, projectId: string } };

export type DeleteAiAgentMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteAiAgentMutation = { deleteAiAgent: boolean };

export type DeleteAiAgentChannelMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteAiAgentChannelMutation = { deleteAiAgentChannel: boolean };

export type DeleteAiAgentElementMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteAiAgentElementMutation = { deleteAiAgentElement: boolean };

export type ExportAiAgentQueryVariables = Exact<{
  id: string | number;
}>;


export type ExportAiAgentQuery = { exportAiAgent: string };

export type ImportAiAgentMutationVariables = Exact<{
  workspaceId: string | number;
  json: string;
  projectId?: string | number | null | undefined;
}>;


export type ImportAiAgentMutation = { importAiAgent: { hasRespondents: boolean, id: string, projectId: string, title: string } };

export type UpdateAiAgentMutationVariables = Exact<{
  input: Types.UpdateAiAgentInput;
}>;


export type UpdateAiAgentMutation = { updateAiAgent: { id: string } };

export type UpdateAiAgentChannelMutationVariables = Exact<{
  input: Types.UpdateAiAgentChannelInput;
}>;


export type UpdateAiAgentChannelMutation = { updateAiAgentChannel: boolean };

export type UpdateAiAgentElementMutationVariables = Exact<{
  input: Types.UpdateAiAgentElementInput;
}>;


export type UpdateAiAgentElementMutation = { updateAiAgentElement: boolean };

export type UpdateAiAgentRespondentsMutationVariables = Exact<{
  id: string | number;
  baseRespondents: Array<Types.AiAgentRespondentInput> | Types.AiAgentRespondentInput;
  respondents: Array<Types.AiAgentRespondentInput> | Types.AiAgentRespondentInput;
}>;


export type UpdateAiAgentRespondentsMutation = { updateAiAgentRespondents: boolean };

export type UpdateAiAgentSettingsMutationVariables = Exact<{
  id: string | number;
  settings: any;
}>;


export type UpdateAiAgentSettingsMutation = { updateAiAgentSettings: boolean };

export type WorkspaceChatAgentsQueryVariables = Exact<{
  workspaceId: string | number;
  environmentId: string | number;
}>;


export type WorkspaceChatAgentsQuery = { workspaceChatAgents: Array<{ agentName: string, agentTitle: string, aiAgentId: string, projectDeploymentId: string, workflowExecutionId: string, workflowLabel: string }> };

export type AcceptAppDraftMutationVariables = Exact<{
  appId: string | number;
  sourceSha256?: string | null | undefined;
  acceptedSourceSha256?: string | null | undefined;
  needsSha256: string;
}>;


export type AcceptAppDraftMutation = { acceptAppDraft: { appId: string, accepted: boolean, needsAccepted: boolean, sourceAccepted: boolean } };

export type AppQueryVariables = Exact<{
  id: string | number;
}>;


export type AppQuery = { app: { id: string, uuid: string, name: string, description: string | null, categoryId: string | null, tagIds: Array<string>, hasIcon: boolean, portalDiscoverable: boolean, projectId: string, workspaceId: string, kind: Types.AppKind, ownerUserId: string, status: Types.AppStatus, createdBy: string | null, createdDate: string | null, lastModifiedBy: string | null, lastModifiedDate: string | null, version: number, instances: Array<{ id: string, uuid: string, workspaceId: string, environmentId: string, name: string, ownerUserId: string, projectDeploymentId: string | null, enabled: boolean, inVersion: boolean, projectVersion: number | null, visibility: string, hostingTarget: Types.AppHostingTarget, url: string | null, secretKeyHint: string | null, secretKeyLastUsedDate: string | null, userAuthMode: Types.AppUserAuthMode, currentAppDeploymentId: string | null, deploymentConnectionId: string | null, deploymentProviderAvailable: boolean, createdBy: string | null, createdDate: string | null, lastModifiedBy: string | null, lastModifiedDate: string | null, version: number, app: { id: string, name: string, description: string | null, status: Types.AppStatus } }> } };

export type AppAgentsQueryVariables = Exact<{
  appId: string | number;
  agents?: Array<Types.AppAgentNeedInput> | Types.AppAgentNeedInput | null | undefined;
}>;


export type AppAgentsQuery = { appAgents: Array<{ key: string, projectUuid: string, projectName: string | null, workflowUuid: string, projectDeploymentId: string | null, usedAsWorkflow: boolean, abilities: { state: Types.AppAgentState, source: Types.AppAgentSource | null, label: string | null, chatMemory: boolean, mayAskByItself: boolean, notesAndSkillChangesOff: boolean, rulesRead: boolean, tools: Array<{ kind: Types.AppAgentToolKind, label: string, componentName: string | null, name: string | null, approval: Types.AppAgentApproval, block: Types.AppAgentBlock, viaAgent: string | null, depth: number, state: Types.AppAgentState }> } }> };

export type AppAgentFieldsFragment = { key: string, projectUuid: string, projectName: string | null, workflowUuid: string, projectDeploymentId: string | null, usedAsWorkflow: boolean, abilities: { state: Types.AppAgentState, source: Types.AppAgentSource | null, label: string | null, chatMemory: boolean, mayAskByItself: boolean, notesAndSkillChangesOff: boolean, rulesRead: boolean, tools: Array<{ kind: Types.AppAgentToolKind, label: string, componentName: string | null, name: string | null, approval: Types.AppAgentApproval, block: Types.AppAgentBlock, viaAgent: string | null, depth: number, state: Types.AppAgentState }> } };

export type AppAgentAbilitiesFieldsFragment = { state: Types.AppAgentState, source: Types.AppAgentSource | null, label: string | null, chatMemory: boolean, mayAskByItself: boolean, notesAndSkillChangesOff: boolean, rulesRead: boolean, tools: Array<{ kind: Types.AppAgentToolKind, label: string, componentName: string | null, name: string | null, approval: Types.AppAgentApproval, block: Types.AppAgentBlock, viaAgent: string | null, depth: number, state: Types.AppAgentState }> };

export type AppBindableAgentsQueryVariables = Exact<{
  appInstanceId: string | number;
}>;


export type AppBindableAgentsQuery = { appBindableAgents: Array<{ projectDeploymentId: string, projectDeploymentName: string | null, projectName: string, projectUuid: string, workflowUuid: string }> };

export type AppBindableConnectionsQueryVariables = Exact<{
  appInstanceId: string | number;
}>;


export type AppBindableConnectionsQuery = { appBindableConnections: Array<{ id: string, name: string, componentName: string, connectionVersion: number, componentVersion: number }> };

export type AppCategoriesQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type AppCategoriesQuery = { appCategories: Array<{ id: string | null, name: string | null }> };

export type AppComponentOperationsQueryVariables = Exact<{
  componentName: string;
  componentVersion: number;
}>;


export type AppComponentOperationsQuery = { appComponentOperations: { actionNames: Array<string>, toolNames: Array<string> } };

export type AppConfirmedNeedsQueryVariables = Exact<{
  appInstanceId: string | number;
}>;


export type AppConfirmedNeedsQuery = { appConfirmedNeeds: { appInstanceId: string, needs: Array<{ kind: Types.AppNeedKind, key: string, needHash: string, need: any, coveredByOtherRow: boolean, fillingId: string | null, liveNeeds: Array<any>, movedLinkColumns: Array<string>, usedByLiveVersion: boolean }> } };

export type AppConfirmedNeedsFieldsFragment = { appInstanceId: string, needs: Array<{ kind: Types.AppNeedKind, key: string, needHash: string, need: any, coveredByOtherRow: boolean, fillingId: string | null, liveNeeds: Array<any>, movedLinkColumns: Array<string>, usedByLiveVersion: boolean }> };

export type AppDraftQueryVariables = Exact<{
  appId: string | number;
}>;


export type AppDraftQuery = { appDraft: { appId: string, kind: Types.AppKind, accepted: boolean, acceptedDate: string | null, needsSha256: string, needsWithSchemasSha256: string, needsAccepted: boolean, acceptedNeedsSha256: string, sourceSha256: string | null, sourceAccepted: boolean, acceptedSourceSha256: string | null, gitRef: string | null, gitCommitSha: string | null, acceptedGitRef: string | null, acceptedGitCommitSha: string | null, needs: { agents: Array<{ key: string, projectUuid: string, workflowUuid: string, label: string | null }>, workflows: Array<{ key: string, projectUuid: string, workflowUuid: string, inputSchema: any, outputSchema: any }>, tables: Array<{ key: string, tableName: string, operations: Array<Types.AppDataTableOperation>, ownerColumn: string | null, writableColumns: Array<string>, columns: Array<{ name: string, type: Types.ColumnType }>, serverSetValues: Array<{ column: string, type: Types.AppServerSetValueType, value: any }>, links: Array<{ column: string, tableName: string, labelColumn: string, columns: Array<{ name: string, type: Types.ColumnType }> }> }>, connections: Array<{ key: string, componentName: string, connectionVersion: number, actionNames: Array<string>, toolNames: Array<string>, proxyEnabled: boolean, proxyAllowedMethods: Array<string> }>, apiCollections: Array<{ key: string, name: string, endpoints: Array<string> }> }, proposal: { proposedBy: string, proposedDate: string } | null, acceptedNeeds: { agents: Array<{ key: string, projectUuid: string, workflowUuid: string, label: string | null }>, workflows: Array<{ key: string, projectUuid: string, workflowUuid: string, inputSchema: any, outputSchema: any }>, tables: Array<{ key: string, tableName: string, operations: Array<Types.AppDataTableOperation>, ownerColumn: string | null, writableColumns: Array<string>, columns: Array<{ name: string, type: Types.ColumnType }>, serverSetValues: Array<{ column: string, type: Types.AppServerSetValueType, value: any }>, links: Array<{ column: string, tableName: string, labelColumn: string, columns: Array<{ name: string, type: Types.ColumnType }> }> }>, connections: Array<{ key: string, componentName: string, connectionVersion: number, actionNames: Array<string>, toolNames: Array<string>, proxyEnabled: boolean, proxyAllowedMethods: Array<string> }>, apiCollections: Array<{ key: string, name: string, endpoints: Array<string> }> } | null } };

export type AppNeedsFieldsFragment = { agents: Array<{ key: string, projectUuid: string, workflowUuid: string, label: string | null }>, workflows: Array<{ key: string, projectUuid: string, workflowUuid: string, inputSchema: any, outputSchema: any }>, tables: Array<{ key: string, tableName: string, operations: Array<Types.AppDataTableOperation>, ownerColumn: string | null, writableColumns: Array<string>, columns: Array<{ name: string, type: Types.ColumnType }>, serverSetValues: Array<{ column: string, type: Types.AppServerSetValueType, value: any }>, links: Array<{ column: string, tableName: string, labelColumn: string, columns: Array<{ name: string, type: Types.ColumnType }> }> }>, connections: Array<{ key: string, componentName: string, connectionVersion: number, actionNames: Array<string>, toolNames: Array<string>, proxyEnabled: boolean, proxyAllowedMethods: Array<string> }>, apiCollections: Array<{ key: string, name: string, endpoints: Array<string> }> };

export type AppInstanceQueryVariables = Exact<{
  id: string | number;
}>;


export type AppInstanceQuery = { appInstance: { id: string, uuid: string, workspaceId: string, environmentId: string, name: string, ownerUserId: string, projectDeploymentId: string | null, enabled: boolean, inVersion: boolean, projectVersion: number | null, visibility: string, hostingTarget: Types.AppHostingTarget, url: string | null, secretKeyHint: string | null, secretKeyLastUsedDate: string | null, userAuthMode: Types.AppUserAuthMode, currentAppDeploymentId: string | null, deploymentConnectionId: string | null, deploymentProviderAvailable: boolean, createdBy: string | null, createdDate: string | null, lastModifiedBy: string | null, lastModifiedDate: string | null, version: number, app: { id: string, name: string, description: string | null, status: Types.AppStatus } } };

export type AppInstanceAgentsQueryVariables = Exact<{
  appInstanceId: string | number;
  projectVersion?: number | null | undefined;
  choices?: Types.AppNeedChoicesInput | null | undefined;
}>;


export type AppInstanceAgentsQuery = { appInstanceAgents: Array<{ key: string, projectUuid: string, projectName: string | null, workflowUuid: string, projectDeploymentId: string | null, usedAsWorkflow: boolean, abilities: { state: Types.AppAgentState, source: Types.AppAgentSource | null, label: string | null, chatMemory: boolean, mayAskByItself: boolean, notesAndSkillChangesOff: boolean, rulesRead: boolean, tools: Array<{ kind: Types.AppAgentToolKind, label: string, componentName: string | null, name: string | null, approval: Types.AppAgentApproval, block: Types.AppAgentBlock, viaAgent: string | null, depth: number, state: Types.AppAgentState }> } }> };

export type AppInstanceConfigurationQueryVariables = Exact<{
  id: string | number;
}>;


export type AppInstanceConfigurationQuery = { appInstance: { id: string, configuration: any } };

export type AppInstanceDeploymentSettingsQueryVariables = Exact<{
  id: string | number;
}>;


export type AppInstanceDeploymentSettingsQuery = { appInstance: { id: string, environmentId: string, hostingTarget: Types.AppHostingTarget, deploymentConnectionId: string | null, deploymentProviderAvailable: boolean, deploymentSettings: any } };

export type AppInstanceGrantsQueryVariables = Exact<{
  workspaceId: string | number;
  appInstanceId: string | number;
}>;


export type AppInstanceGrantsQuery = { appInstanceGrants: Array<any> };

export type AppMissingNeedsQueryVariables = Exact<{
  appInstanceId: string | number;
  projectVersion: number;
}>;


export type AppMissingNeedsQuery = { appMissingNeeds: Array<{ key: string, kind: Types.AppNeedKind, label: string, need: any, needHash: string, linkColumn: string | null }> };

export type AppPreviewQueryVariables = Exact<{
  appId: string | number;
}>;


export type AppPreviewQuery = { appPreview: { workflowProjectDeploymentId: string | null, missingNeeds: Array<string>, appInstance: { id: string, environmentId: string, workspaceId: string, secretKeyHint: string | null, secretKeyLastUsedDate: string | null, userAuthMode: Types.AppUserAuthMode }, choices: { appInstanceId: string, needs: Array<{ kind: Types.AppNeedKind, key: string, needHash: string, fillingId: string | null, movedLinkColumns: Array<string> }> } } };

export type AppPreviewFieldsFragment = { workflowProjectDeploymentId: string | null, missingNeeds: Array<string>, appInstance: { id: string, environmentId: string, workspaceId: string, secretKeyHint: string | null, secretKeyLastUsedDate: string | null, userAuthMode: Types.AppUserAuthMode }, choices: { appInstanceId: string, needs: Array<{ kind: Types.AppNeedKind, key: string, needHash: string, fillingId: string | null, movedLinkColumns: Array<string> }> } };

export type AppReleasesQueryVariables = Exact<{
  appInstanceId: string | number;
  limit?: number | null | undefined;
}>;


export type AppReleasesQuery = { appReleases: Array<{ id: string, provider: Types.AppDeploymentProviderType, url: string | null, status: Types.AppDeploymentStatus, errorMessage: string | null, current: boolean, gitCommitSha: string | null, createdBy: string | null, createdDate: string | null, finishedDate: string | null, appVersion: { id: string, projectVersion: number, gitRef: string | null, gitCommitSha: string | null } }> };

export type AppTagsQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type AppTagsQuery = { appTags: Array<{ id: string, name: string }> };

export type AppUserAuthAvailableQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type AppUserAuthAvailableQuery = { appUserAuthAvailable: boolean };

export type AppVersionsQueryVariables = Exact<{
  appId: string | number;
}>;


export type AppVersionsQuery = { appVersions: Array<{ id: string, appId: string, projectVersion: number, gitRef: string | null, gitCommitSha: string | null, createdBy: string | null, createdDate: string | null, neededAgents: Array<{ key: string, projectUuid: string, workflowUuid: string, label: string | null }>, neededTables: Array<{ key: string, operations: Array<Types.AppDataTableOperation>, ownerColumn: string | null, callerIdColumns: Array<string> }>, neededWorkflows: Array<{ projectUuid: string, workflowUuid: string }> }> };

export type AppsQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type AppsQuery = { apps: Array<{ id: string, uuid: string, name: string, description: string | null, categoryId: string | null, tagIds: Array<string>, hasIcon: boolean, portalDiscoverable: boolean, projectId: string, workspaceId: string, kind: Types.AppKind, ownerUserId: string, status: Types.AppStatus, createdBy: string | null, createdDate: string | null, lastModifiedBy: string | null, lastModifiedDate: string | null, version: number, instances: Array<{ id: string, uuid: string, workspaceId: string, environmentId: string, name: string, ownerUserId: string, projectDeploymentId: string | null, enabled: boolean, inVersion: boolean, projectVersion: number | null, visibility: string, hostingTarget: Types.AppHostingTarget, url: string | null, secretKeyHint: string | null, secretKeyLastUsedDate: string | null, userAuthMode: Types.AppUserAuthMode, currentAppDeploymentId: string | null, createdBy: string | null, createdDate: string | null, lastModifiedBy: string | null, lastModifiedDate: string | null, version: number, app: { id: string, name: string, description: string | null, status: Types.AppStatus } }> }> };

export type AppsLeavingDraftCountQueryVariables = Exact<{
  projectId: string | number;
  projectVersion: number;
}>;


export type AppsLeavingDraftCountQuery = { appsLeavingDraftCount: number };

export type ByteChefAppBuilderStateQueryVariables = Exact<{
  appId: string | number;
}>;


export type ByteChefAppBuilderStateQuery = { byteChefAppBuilderState: { appId: string, previewInstanceId: string, projectId: string, name: string, plan: any, planSha256: string, pendingWorkflowKeys: Array<string>, missingNeeds: Array<string>, draftAccepted: boolean, needsAccepted: boolean, acceptedSourceSha256: string | null, sourceUnread: boolean, sourceUndoable: boolean, workflowsDeployed: boolean | null, planPublishOpen: boolean, planDeploymentOpen: boolean, tables: Array<{ key: string, tableName: string, operations: Array<Types.AppDataTableOperation>, ownerColumn: string | null, writableColumns: Array<string>, serverSetColumns: Array<string>, columns: Array<{ name: string, type: Types.ColumnType }>, links: Array<{ column: string, tableName: string, labelColumn: string, columns: Array<{ name: string, type: Types.ColumnType }> }> }>, workflows: Array<{ key: string, name: string | null, inputSchema: string | null, outputSchema: string | null }>, neededAgents: Array<{ key: string, abilities: { state: Types.AppAgentState, source: Types.AppAgentSource | null, label: string | null, chatMemory: boolean, mayAskByItself: boolean, notesAndSkillChangesOff: boolean, rulesRead: boolean, tools: Array<{ kind: Types.AppAgentToolKind, label: string, componentName: string | null, name: string | null, approval: Types.AppAgentApproval, block: Types.AppAgentBlock, viaAgent: string | null, depth: number, state: Types.AppAgentState }> } }> } };

export type ByteChefAppPlanNamesQueryVariables = Exact<{
  workspaceId: string | number;
  appId?: string | number | null | undefined;
  plan: any;
}>;


export type ByteChefAppPlanNamesQuery = { byteChefAppPlanNames: { appName: string | null, projectId: string | null, projectName: string | null, tableNames: any, workflowNames: any, agents: Array<{ key: string, label: string, projectName: string }> } };

export type ByteChefAppPlanReviewQueryVariables = Exact<{
  workspaceId: string | number;
  appId?: string | number | null | undefined;
  plan: any;
  expectedPlanSha256?: string | null | undefined;
}>;


export type ByteChefAppPlanReviewQuery = { byteChefAppPlanReview: { problems: Array<string>, projectName: string | null, tableNames: any, fileColumnNames: any, workflowNames: any, triggeredWorkflowNames: any, changes: Array<string>, builtWorkflowKeys: Array<string>, planPublishOpen: boolean, planDeploymentOpen: boolean, links: Array<{ key: string, column: string, tableName: string, columns: Array<string>, labelColumn: string, writable: boolean, blocksDeletes: boolean }>, agents: Array<{ key: string, projectName: string | null, abilities: { state: Types.AppAgentState, source: Types.AppAgentSource | null, label: string | null, chatMemory: boolean, mayAskByItself: boolean, notesAndSkillChangesOff: boolean, rulesRead: boolean, tools: Array<{ kind: Types.AppAgentToolKind, label: string, componentName: string | null, name: string | null, approval: Types.AppAgentApproval, block: Types.AppAgentBlock, viaAgent: string | null, depth: number, state: Types.AppAgentState }> } }> } };

export type ByteChefAppPublishSourceQueryVariables = Exact<{
  appId: string | number;
}>;


export type ByteChefAppPublishSourceQuery = { byteChefAppPublishSource: { appId: string, appName: string, publishedProjectVersion: number | null, publishedSource: string | null, publishedSourceMissing: boolean, acceptedSource: string, acceptedSha256: string, contentKey: string | null, publishedNeeds: { agents: Array<{ key: string, projectUuid: string, workflowUuid: string, label: string | null }>, workflows: Array<{ key: string, projectUuid: string, workflowUuid: string, inputSchema: any, outputSchema: any }>, tables: Array<{ key: string, tableName: string, operations: Array<Types.AppDataTableOperation>, ownerColumn: string | null, writableColumns: Array<string>, columns: Array<{ name: string, type: Types.ColumnType }>, serverSetValues: Array<{ column: string, type: Types.AppServerSetValueType, value: any }>, links: Array<{ column: string, tableName: string, labelColumn: string, columns: Array<{ name: string, type: Types.ColumnType }> }> }>, connections: Array<{ key: string, componentName: string, connectionVersion: number, actionNames: Array<string>, toolNames: Array<string>, proxyEnabled: boolean, proxyAllowedMethods: Array<string> }>, apiCollections: Array<{ key: string, name: string, endpoints: Array<string> }> } | null, acceptedNeeds: { agents: Array<{ key: string, projectUuid: string, workflowUuid: string, label: string | null }>, workflows: Array<{ key: string, projectUuid: string, workflowUuid: string, inputSchema: any, outputSchema: any }>, tables: Array<{ key: string, tableName: string, operations: Array<Types.AppDataTableOperation>, ownerColumn: string | null, writableColumns: Array<string>, columns: Array<{ name: string, type: Types.ColumnType }>, serverSetValues: Array<{ column: string, type: Types.AppServerSetValueType, value: any }>, links: Array<{ column: string, tableName: string, labelColumn: string, columns: Array<{ name: string, type: Types.ColumnType }> }> }>, connections: Array<{ key: string, componentName: string, connectionVersion: number, actionNames: Array<string>, toolNames: Array<string>, proxyEnabled: boolean, proxyAllowedMethods: Array<string> }>, apiCollections: Array<{ key: string, name: string, endpoints: Array<string> }> } } };

export type ByteChefAppSourceDiffQueryVariables = Exact<{
  appId: string | number;
}>;


export type ByteChefAppSourceDiffQuery = { byteChefAppSourceDiff: { assetFileId: string, currentSource: string, currentSha256: string, accepted: boolean, acceptedSha256: string | null, acceptedSource: string | null, acceptedSourceAvailable: boolean } | null };

export type ByteChefAppsQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type ByteChefAppsQuery = { byteChefApps: Array<{ appId: string, projectId: string, name: string, pendingWorkflowKeys: Array<string> }> };

export type CancelAppReleaseMutationVariables = Exact<{
  appInstanceId: string | number;
  appReleaseId: string | number;
}>;


export type CancelAppReleaseMutation = { cancelAppRelease: { id: string, appInstanceId: string, status: Types.AppDeploymentStatus } };

export type ConfirmAppNeedsMutationVariables = Exact<{
  appInstanceId: string | number;
  projectVersion: number;
  choices: Types.AppNeedChoicesInput;
}>;


export type ConfirmAppNeedsMutation = { confirmAppNeeds: { appInstanceId: string, needs: Array<{ kind: Types.AppNeedKind, key: string, needHash: string, need: any, coveredByOtherRow: boolean, fillingId: string | null, liveNeeds: Array<any>, movedLinkColumns: Array<string>, usedByLiveVersion: boolean }> } };

export type CreateAppMutationVariables = Exact<{
  projectId: string | number;
  input: Types.AppInput;
}>;


export type CreateAppMutation = { createApp: { id: string, name: string, projectId: string, kind: Types.AppKind } };

export type DeleteAppMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteAppMutation = { deleteApp: boolean };

export type DeleteDormantAppMutationVariables = Exact<{
  appInstanceId: string | number;
}>;


export type DeleteDormantAppMutation = { deleteDormantApp: boolean };

export type DiscardAppNeedsProposalMutationVariables = Exact<{
  appId: string | number;
  expectedNeedsSha256: string;
}>;


export type DiscardAppNeedsProposalMutation = { discardAppNeedsProposal: { appId: string, accepted: boolean, needsAccepted: boolean } };

export type EnableAppInstanceMutationVariables = Exact<{
  id: string | number;
  enable: boolean;
}>;


export type EnableAppInstanceMutation = { enableAppInstance: { id: string, uuid: string, workspaceId: string, environmentId: string, name: string, ownerUserId: string, projectDeploymentId: string | null, enabled: boolean, inVersion: boolean, projectVersion: number | null, visibility: string, hostingTarget: Types.AppHostingTarget, url: string | null, secretKeyHint: string | null, secretKeyLastUsedDate: string | null, userAuthMode: Types.AppUserAuthMode, currentAppDeploymentId: string | null, createdBy: string | null, createdDate: string | null, lastModifiedBy: string | null, lastModifiedDate: string | null, version: number, app: { id: string, name: string, description: string | null, status: Types.AppStatus } } };

export type GrantAppInstanceAccessMutationVariables = Exact<{
  workspaceId: string | number;
  appInstanceId: string | number;
  userId: string | number;
}>;


export type GrantAppInstanceAccessMutation = { grantAppInstanceAccess: boolean };

export type PortalAppsQueryVariables = Exact<{
  environmentId: string | number;
}>;


export type PortalAppsQuery = { portalApps: Array<{ id: string, name: string, description: string | null, categoryId: string | null, categoryName: string | null, hasIcon: boolean, favorite: boolean, lastUsedDate: string | null, instances: Array<{ id: string, name: string, workspaceId: string, workspaceName: string, url: string, lastUsedDate: string | null, useCount: number }> }> };

export type ProjectAppPublishReviewQueryVariables = Exact<{
  projectId: string | number;
}>;


export type ProjectAppPublishReviewQuery = { projectAppPublishReview: Array<{ appId: string, name: string, state: Types.AppPublishReviewState, details: string | null, sourceSha256: string | null, needsSha256: string | null, needsAcceptedAfterSource: boolean, contentKey: string | null }> };

export type ProjectAppsQueryVariables = Exact<{
  projectId: string | number;
}>;


export type ProjectAppsQuery = { projectApps: Array<{ id: string, name: string, description: string | null, projectId: string, kind: Types.AppKind, status: Types.AppStatus, lastModifiedDate: string | null }> };

export type ProjectDeploymentAppsQueryVariables = Exact<{
  projectDeploymentId: string | number;
}>;


export type ProjectDeploymentAppsQuery = { projectDeploymentApps: Array<{ id: string, workspaceId: string, environmentId: string, name: string, projectDeploymentId: string | null, enabled: boolean, inVersion: boolean, projectVersion: number | null, visibility: string, hostingTarget: Types.AppHostingTarget, url: string | null, secretKeyHint: string | null, secretKeyLastUsedDate: string | null, userAuthMode: Types.AppUserAuthMode, deploymentConnectionId: string | null, deploymentProviderAvailable: boolean, app: { id: string, name: string, status: Types.AppStatus }, currentDeployment: { id: string, provider: Types.AppDeploymentProviderType, url: string | null, status: Types.AppDeploymentStatus, errorMessage: string | null, current: boolean, gitCommitSha: string | null, createdBy: string | null, createdDate: string | null, finishedDate: string | null, appVersion: { id: string, projectVersion: number, gitRef: string | null, gitCommitSha: string | null } } | null, deployments: Array<{ id: string, provider: Types.AppDeploymentProviderType, url: string | null, status: Types.AppDeploymentStatus, errorMessage: string | null, current: boolean, gitCommitSha: string | null, createdBy: string | null, createdDate: string | null, finishedDate: string | null, appVersion: { id: string, projectVersion: number, gitRef: string | null, gitCommitSha: string | null } }>, movedLinks: Array<{ key: string, linkColumn: string }> }> };

export type AppReleaseFieldsFragment = { id: string, provider: Types.AppDeploymentProviderType, url: string | null, status: Types.AppDeploymentStatus, errorMessage: string | null, current: boolean, gitCommitSha: string | null, createdBy: string | null, createdDate: string | null, finishedDate: string | null, appVersion: { id: string, projectVersion: number, gitRef: string | null, gitCommitSha: string | null } };

export type RecordAppLaunchMutationVariables = Exact<{
  appInstanceId: string | number;
}>;


export type RecordAppLaunchMutation = { recordAppLaunch: boolean };

export type RetryAppReleaseMutationVariables = Exact<{
  appInstanceId: string | number;
}>;


export type RetryAppReleaseMutation = { retryAppRelease: { id: string, status: Types.AppDeploymentStatus } };

export type RevokeAppInstanceAccessMutationVariables = Exact<{
  workspaceId: string | number;
  appInstanceId: string | number;
  userId: string | number;
}>;


export type RevokeAppInstanceAccessMutation = { revokeAppInstanceAccess: boolean };

export type RotateAppInstanceSecretKeyMutationVariables = Exact<{
  id: string | number;
}>;


export type RotateAppInstanceSecretKeyMutation = { rotateAppInstanceSecretKey: { secretKey: string | null, appInstance: { id: string, uuid: string, workspaceId: string, environmentId: string, name: string, ownerUserId: string, projectDeploymentId: string | null, enabled: boolean, inVersion: boolean, projectVersion: number | null, visibility: string, hostingTarget: Types.AppHostingTarget, url: string | null, secretKeyHint: string | null, secretKeyLastUsedDate: string | null, userAuthMode: Types.AppUserAuthMode, currentAppDeploymentId: string | null, createdBy: string | null, createdDate: string | null, lastModifiedBy: string | null, lastModifiedDate: string | null, version: number, app: { id: string, name: string, description: string | null, status: Types.AppStatus } } } };

export type RotateAppPreviewKeyMutationVariables = Exact<{
  appId: string | number;
}>;


export type RotateAppPreviewKeyMutation = { rotateAppPreviewKey: { secretKey: string | null, appInstance: { id: string, secretKeyHint: string | null } } };

export type SetAppCommitMutationVariables = Exact<{
  appId: string | number;
  gitRef?: string | null | undefined;
  gitCommitSha: string;
}>;


export type SetAppCommitMutation = { setAppCommit: { gitCommitSha: string, gitRef: string | null, needsAccepted: boolean } };

export type SetAppFavoriteMutationVariables = Exact<{
  appId: string | number;
  favorite: boolean;
}>;


export type SetAppFavoriteMutation = { setAppFavorite: boolean };

export type SetAppInstanceVisibilityMutationVariables = Exact<{
  workspaceId: string | number;
  appInstanceId: string | number;
  visibility: Types.ResourceVisibility;
}>;


export type SetAppInstanceVisibilityMutation = { setAppInstanceVisibility: boolean };

export type SetAppPreviewChoicesMutationVariables = Exact<{
  appId: string | number;
  choices: Types.AppNeedChoicesInput;
  workflowProjectDeploymentId?: string | number | null | undefined;
  acceptedNeedsSha256?: string | null | undefined;
}>;


export type SetAppPreviewChoicesMutation = { setAppPreviewChoices: { workflowProjectDeploymentId: string | null, missingNeeds: Array<string>, appInstance: { id: string, environmentId: string, workspaceId: string, secretKeyHint: string | null, secretKeyLastUsedDate: string | null, userAuthMode: Types.AppUserAuthMode }, choices: { appInstanceId: string, needs: Array<{ kind: Types.AppNeedKind, key: string, needHash: string, fillingId: string | null, movedLinkColumns: Array<string> }> } } };

export type SetByteChefAppSourceDraftMutationVariables = Exact<{
  appId: string | number;
  assetFileId: string | number;
}>;


export type SetByteChefAppSourceDraftMutation = { setByteChefAppSourceDraft: boolean };

export type UndoByteChefAppSourceMutationVariables = Exact<{
  appId: string | number;
  expectedSha256: string;
}>;


export type UndoByteChefAppSourceMutation = { undoByteChefAppSource: string };

export type UpdateAppMutationVariables = Exact<{
  id: string | number;
  input: Types.AppUpdateInput;
}>;


export type UpdateAppMutation = { updateApp: { id: string, uuid: string, name: string, description: string | null, projectId: string, workspaceId: string, kind: Types.AppKind, ownerUserId: string, status: Types.AppStatus, createdBy: string | null, createdDate: string | null, lastModifiedBy: string | null, lastModifiedDate: string | null, version: number, instances: Array<{ id: string, uuid: string, workspaceId: string, environmentId: string, name: string, ownerUserId: string, projectDeploymentId: string | null, enabled: boolean, inVersion: boolean, projectVersion: number | null, visibility: string, hostingTarget: Types.AppHostingTarget, url: string | null, secretKeyHint: string | null, secretKeyLastUsedDate: string | null, userAuthMode: Types.AppUserAuthMode, currentAppDeploymentId: string | null, createdBy: string | null, createdDate: string | null, lastModifiedBy: string | null, lastModifiedDate: string | null, version: number, app: { id: string, name: string, description: string | null, status: Types.AppStatus } }> } };

export type UpdateAppInstanceMutationVariables = Exact<{
  id: string | number;
  input: Types.AppInstanceUpdateInput;
}>;


export type UpdateAppInstanceMutation = { updateAppInstance: { id: string, uuid: string, workspaceId: string, environmentId: string, name: string, ownerUserId: string, projectDeploymentId: string | null, enabled: boolean, inVersion: boolean, projectVersion: number | null, visibility: string, hostingTarget: Types.AppHostingTarget, url: string | null, secretKeyHint: string | null, secretKeyLastUsedDate: string | null, userAuthMode: Types.AppUserAuthMode, currentAppDeploymentId: string | null, createdBy: string | null, createdDate: string | null, lastModifiedBy: string | null, lastModifiedDate: string | null, version: number, app: { id: string, name: string, description: string | null, status: Types.AppStatus } } };

export type UpdateAppInstanceConfigurationMutationVariables = Exact<{
  id: string | number;
  configuration: any;
}>;


export type UpdateAppInstanceConfigurationMutation = { updateAppInstanceConfiguration: { id: string, configuration: any } };

export type UpdateAppInstanceDeploymentSettingsMutationVariables = Exact<{
  id: string | number;
  input: Types.AppInstanceDeploymentSettingsInput;
}>;


export type UpdateAppInstanceDeploymentSettingsMutation = { updateAppInstanceDeploymentSettings: { id: string, deploymentConnectionId: string | null, deploymentSettings: any } };

export type UpdateAppInstanceUserAuthMutationVariables = Exact<{
  id: string | number;
  userAuthMode: Types.AppUserAuthMode;
}>;


export type UpdateAppInstanceUserAuthMutation = { updateAppInstanceUserAuth: { id: string, uuid: string, workspaceId: string, environmentId: string, name: string, ownerUserId: string, projectDeploymentId: string | null, enabled: boolean, inVersion: boolean, projectVersion: number | null, visibility: string, hostingTarget: Types.AppHostingTarget, url: string | null, secretKeyHint: string | null, secretKeyLastUsedDate: string | null, userAuthMode: Types.AppUserAuthMode, currentAppDeploymentId: string | null, createdBy: string | null, createdDate: string | null, lastModifiedBy: string | null, lastModifiedDate: string | null, version: number, app: { id: string, name: string, description: string | null, status: Types.AppStatus } } };

export type UpdateAppNeedsMutationVariables = Exact<{
  appId: string | number;
  needs: Types.AppNeedsInput;
  expectedNeedsSha256?: string | null | undefined;
}>;


export type UpdateAppNeedsMutation = { updateAppNeeds: { appId: string, accepted: boolean, needsSha256: string, needsAccepted: boolean } };

export type UpdateAppPreviewUserAuthMutationVariables = Exact<{
  appId: string | number;
  userAuthMode: Types.AppUserAuthMode;
}>;


export type UpdateAppPreviewUserAuthMutation = { updateAppPreviewUserAuth: { workflowProjectDeploymentId: string | null, missingNeeds: Array<string>, appInstance: { id: string, environmentId: string, workspaceId: string, secretKeyHint: string | null, secretKeyLastUsedDate: string | null, userAuthMode: Types.AppUserAuthMode }, choices: { appInstanceId: string, needs: Array<{ kind: Types.AppNeedKind, key: string, needHash: string, fillingId: string | null, movedLinkColumns: Array<string> }> } } };

export type UpdateAppStatusMutationVariables = Exact<{
  id: string | number;
  status: Types.AppStatus;
}>;


export type UpdateAppStatusMutation = { updateAppStatus: { id: string, uuid: string, name: string, description: string | null, projectId: string, workspaceId: string, kind: Types.AppKind, ownerUserId: string, status: Types.AppStatus, createdBy: string | null, createdDate: string | null, lastModifiedBy: string | null, lastModifiedDate: string | null, version: number, instances: Array<{ id: string, uuid: string, workspaceId: string, environmentId: string, name: string, ownerUserId: string, projectDeploymentId: string | null, enabled: boolean, inVersion: boolean, projectVersion: number | null, visibility: string, hostingTarget: Types.AppHostingTarget, url: string | null, secretKeyHint: string | null, secretKeyLastUsedDate: string | null, userAuthMode: Types.AppUserAuthMode, currentAppDeploymentId: string | null, createdBy: string | null, createdDate: string | null, lastModifiedBy: string | null, lastModifiedDate: string | null, version: number, app: { id: string, name: string, description: string | null, status: Types.AppStatus } }> } };

export type UpdateAppTagsMutationVariables = Exact<{
  id: string | number;
  tags: Array<Types.TagInput> | Types.TagInput;
}>;


export type UpdateAppTagsMutation = { updateAppTags: { id: string, tagIds: Array<string> } };

export type WithdrawAppNeedMutationVariables = Exact<{
  appInstanceId: string | number;
  kind: Types.AppNeedKind;
  key: string;
  needHash: string;
}>;


export type WithdrawAppNeedMutation = { withdrawAppNeed: { appInstanceId: string, needs: Array<{ kind: Types.AppNeedKind, key: string, needHash: string, need: any, coveredByOtherRow: boolean, fillingId: string | null, liveNeeds: Array<any>, movedLinkColumns: Array<string>, usedByLiveVersion: boolean }> } };

export type WorkspaceAppAgentsQueryVariables = Exact<{
  workspaceId: string | number;
  projectId?: string | number | null | undefined;
}>;


export type WorkspaceAppAgentsQuery = { workspaceAppAgents: Array<{ projectId: string, projectUuid: string, projectName: string, workflowUuid: string, label: string }> };

export type WorkspaceAppsQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type WorkspaceAppsQuery = { apps: Array<{ id: string, name: string, projectId: string, kind: Types.AppKind, lastModifiedDate: string | null }> };

export type ApprovalTaskQueryVariables = Exact<{
  id: string | number;
}>;


export type ApprovalTaskQuery = { approvalTask: { assigneeId: string | null, createdBy: string | null, createdDate: string | null, description: string | null, dueDate: string | null, id: string, jobResumeId: string | null, lastModifiedBy: string | null, lastModifiedDate: string | null, name: string, priority: Types.ApprovalTaskPriority, status: Types.ApprovalTaskStatus, version: number } | null };

export type ApprovalTaskDecisionRouteQueryVariables = Exact<{
  id: string | number;
}>;


export type ApprovalTaskDecisionRouteQuery = { approvalTask: { id: string, decisionRoute: Types.ApprovalTaskDecisionRoute } | null };

export type ApprovalTasksQueryVariables = Exact<{
  environmentId?: number | null | undefined;
}>;


export type ApprovalTasksQuery = { approvalTasks: Array<{ assigneeId: string | null, createdBy: string | null, createdDate: string | null, description: string | null, dueDate: string | null, id: string, jobResumeId: string | null, lastModifiedBy: string | null, lastModifiedDate: string | null, name: string, priority: Types.ApprovalTaskPriority, status: Types.ApprovalTaskStatus, version: number } | null> | null };

export type DecideApprovalTaskMutationVariables = Exact<{
  id: string | number;
  approved: boolean;
  comment?: string | null | undefined;
}>;


export type DecideApprovalTaskMutation = { decideApprovalTask: { id: string, status: Types.ApprovalTaskStatus } | null };

export type DeleteApprovalTaskMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteApprovalTaskMutation = { deleteApprovalTask: boolean | null };

export type PendingApprovalsQueryVariables = Exact<{
  environmentId?: number | null | undefined;
}>;


export type PendingApprovalsQuery = { pendingApprovals: Array<{ createdDate: string | null, expiresAt: string | null, formUrl: string | null, jobId: string, workflowLabel: string } | null> | null };

export type UpdateApprovalTaskMutationVariables = Exact<{
  approvalTask: Types.ApprovalTaskInput;
}>;


export type UpdateApprovalTaskMutation = { updateApprovalTask: { assigneeId: string | null, description: string | null, dueDate: string | null, id: string, name: string, priority: Types.ApprovalTaskPriority, status: Types.ApprovalTaskStatus, version: number } | null };

export type DeleteAssetFileMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteAssetFileMutation = { deleteAssetFile: boolean };

export type DisableAssetFilePublicLinkMutationVariables = Exact<{
  id: string | number;
}>;


export type DisableAssetFilePublicLinkMutation = { disableAssetFilePublicLink: { id: string, publicLinkUrl: string | null } };

export type EnableAssetFilePublicLinkMutationVariables = Exact<{
  id: string | number;
}>;


export type EnableAssetFilePublicLinkMutation = { enableAssetFilePublicLink: { id: string, publicLinkUrl: string | null } };

export type GetAssetFileQueryVariables = Exact<{
  id: string | number;
}>;


export type GetAssetFileQuery = { assetFile: { createdBy: string | null, createdDate: any, description: string | null, downloadUrl: string, environmentId: any, id: string, lastModifiedBy: string | null, lastModifiedDate: any, mimeType: string, name: string, publicLinkUrl: string | null, sizeBytes: any, source: Types.AssetFileSource, tags: Array<{ id: string, name: string }> } | null };

export type GetAssetFileTagsQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type GetAssetFileTagsQuery = { assetFileTags: Array<{ id: string, name: string }> };

export type GetAssetFileTextContentQueryVariables = Exact<{
  id: string | number;
}>;


export type GetAssetFileTextContentQuery = { assetFileTextContent: string | null };

export type GetAssetFileVersionsQueryVariables = Exact<{
  id: string | number;
}>;


export type GetAssetFileVersionsQuery = { assetFileVersions: Array<{ createdBy: string | null, createdDate: any, id: string, mimeType: string, sizeBytes: any, versionNumber: number }> };

export type GetAssetFilesQueryVariables = Exact<{
  workspaceId: string | number;
  environment?: number | null | undefined;
  tagIds?: Array<string | number> | string | number | null | undefined;
  mimeTypePrefix?: string | null | undefined;
}>;


export type GetAssetFilesQuery = { assetFiles: Array<{ createdBy: string | null, createdDate: any, description: string | null, downloadUrl: string, environmentId: any, id: string, lastModifiedBy: string | null, lastModifiedDate: any, mimeType: string, name: string, publicLinkUrl: string | null, sizeBytes: any, source: Types.AssetFileSource, tags: Array<{ id: string, name: string }> }> };

export type RestoreAssetFileVersionMutationVariables = Exact<{
  id: string | number;
  versionId: string | number;
}>;


export type RestoreAssetFileVersionMutation = { restoreAssetFileVersion: { id: string, lastModifiedDate: any, mimeType: string, name: string, sizeBytes: any } };

export type UpdateAssetFileMutationVariables = Exact<{
  input: Types.UpdateAssetFileInput;
}>;


export type UpdateAssetFileMutation = { updateAssetFile: { createdBy: string | null, createdDate: any, description: string | null, downloadUrl: string, id: string, lastModifiedBy: string | null, lastModifiedDate: any, mimeType: string, name: string, sizeBytes: any, source: Types.AssetFileSource } };

export type UpdateAssetFileTagsMutationVariables = Exact<{
  input: Types.UpdateAssetFileTagsInput;
}>;


export type UpdateAssetFileTagsMutation = { updateAssetFileTags: { id: string, tags: Array<{ id: string, name: string }> } };

export type UpdateAssetFileTextContentMutationVariables = Exact<{
  id: string | number;
  content: string;
}>;


export type UpdateAssetFileTextContentMutation = { updateAssetFileTextContent: { id: string, lastModifiedDate: any, sizeBytes: any } };

export type A2aEligibleProjectVersionWorkflowsQueryVariables = Exact<{
  projectId: string | number;
  projectVersion: number;
}>;


export type A2aEligibleProjectVersionWorkflowsQuery = { a2aEligibleProjectVersionWorkflows: Array<{ id: string, workflow: { id: string, label: string } }> };

export type A2aProjectWorkflowsByA2aProjectIdQueryVariables = Exact<{
  a2aProjectId: string | number;
}>;


export type A2aProjectWorkflowsByA2aProjectIdQuery = { a2aProjectWorkflowsByA2aProjectId: Array<{ enabled: boolean, id: string, projectDeploymentWorkflowEnabled: boolean, skillDescription: string | null, skillName: string | null, workflowId: string | null, workflowLabel: string | null } | null> | null };

export type A2aProjectsQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type A2aProjectsQuery = { a2aProjects: Array<{ a2aServerId: string, id: string, projectId: string | null } | null> | null };

export type A2aProjectsByServerIdQueryVariables = Exact<{
  a2aServerId: string | number;
}>;


export type A2aProjectsByServerIdQuery = { a2aProjectsByServerId: Array<{ id: string, lastModifiedDate: any, projectDeploymentId: string | null, projectId: string | null, projectVersion: number | null, workflowIds: Array<string> } | null> | null };

export type A2aServerTagsQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type A2aServerTagsQuery = { a2aServerTags: Array<{ id: string, name: string } | null> | null };

export type A2aServersQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type A2aServersQuery = { a2aServers: Array<{ authenticationRequired: boolean, description: string | null, enabled: boolean, environmentId: string, id: string, lastModifiedDate: any, name: string, secretKey: string | null, tags: Array<{ id: string, name: string } | null> | null } | null> | null };

export type AddWorkspaceUserMutationVariables = Exact<{
  workspaceId: string | number;
  userId: string | number;
  role?: Types.WorkspaceRole | null | undefined;
  customRoleId?: string | number | null | undefined;
}>;


export type AddWorkspaceUserMutation = { addWorkspaceUser: { id: string | null, workspaceId: string, userId: string, workspaceRole: Types.WorkspaceRole | null, customRoleId: string | null, user: { email: string, firstName: string | null, lastName: string | null } | null } };

export type AffectedWorkflowsQueryVariables = Exact<{
  workspaceId: string | number;
  userLogin: string;
}>;


export type AffectedWorkflowsQuery = { affectedWorkflows: Array<{ workflowId: string, workflowName: string, connectionIds: Array<string> }> };

export type AssignWorkspaceUserCustomRoleMutationVariables = Exact<{
  workspaceId: string | number;
  userId: string | number;
  customRoleId: string | number;
}>;


export type AssignWorkspaceUserCustomRoleMutation = { assignWorkspaceUserCustomRole: { id: string | null, userId: string, workspaceRole: Types.WorkspaceRole | null, customRoleId: string | null } };

export type AutomationGettingStartedQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type AutomationGettingStartedQuery = { automationGettingStarted: { aiHubAvailable: boolean, aiHubUsed: boolean, completed: boolean, deployed: boolean, httpClientAdded: boolean, live: boolean, loggerAdded: boolean, mcpAvailable: boolean, mcpUsed: boolean, projectCreated: boolean, published: boolean, workflowCompleted: boolean, workflowCreated: boolean, firstRun: { date: string, errorMessage: string | null, jobId: string, projectDeploymentEnabled: boolean | null, projectDeploymentId: string, status: string } | null, lastFailedRun: { date: string, errorMessage: string | null, jobId: string, projectDeploymentEnabled: boolean | null, projectDeploymentId: string, status: string } | null } };

export type AutomationGettingStartedCompletedQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type AutomationGettingStartedCompletedQuery = { automationGettingStartedCompleted: boolean };

export type BuiltInRolesQueryVariables = Exact<{ [key: string]: never; }>;


export type BuiltInRolesQuery = { builtInRoles: Array<{ name: string, scopes: Array<string> }> };

export type ConnectionGrantsQueryVariables = Exact<{
  workspaceId: string | number;
  connectionId: string | number;
}>;


export type ConnectionGrantsQuery = { connectionGrants: Array<any> };

export type ConnectionWorkflowsQueryVariables = Exact<{
  connectionId: string | number;
}>;


export type ConnectionWorkflowsQuery = { connectionWorkflows: Array<{ id: string, projectId: string, projectName: string, projectVersion: number, usage: Types.ConnectionWorkflowUsage, workflowId: string, workflowName: string, workflowUuid: string | null }> };

export type CreateA2aProjectMutationVariables = Exact<{
  input: Types.CreateA2aProjectInput;
}>;


export type CreateA2aProjectMutation = { createA2aProject: { id: string } | null };

export type CreateA2aServerMutationVariables = Exact<{
  input: Types.CreateA2aServerInput;
}>;


export type CreateA2aServerMutation = { createA2aServer: { id: string } | null };

export type CreateCustomRoleMutationVariables = Exact<{
  input: Types.CreateCustomRoleInput;
}>;


export type CreateCustomRoleMutation = { createCustomRole: { id: string, name: string, description: string | null, scopes: Array<string> } };

export type CreateMcpProjectMutationVariables = Exact<{
  input: Types.CreateMcpProjectInput;
}>;


export type CreateMcpProjectMutation = { createMcpProject: { id: string, mcpServerId: string, projectDeploymentId: string, projectVersion: number | null } | null };

export type CreateOrganizationConnectionMutationVariables = Exact<{
  input: Types.CreateOrganizationConnectionInput;
}>;


export type CreateOrganizationConnectionMutation = { createOrganizationConnection: string };

export type CreateWorkspaceApiKeyMutationVariables = Exact<{
  workspaceId: string | number;
  name: string;
  environmentId: string | number;
}>;


export type CreateWorkspaceApiKeyMutation = { createWorkspaceApiKey: string };

export type CreateMcpServerMutationVariables = Exact<{
  input: Types.CreateWorkspaceMcpServerInput;
}>;


export type CreateMcpServerMutation = { createWorkspaceMcpServer: { id: string, name: string, type: Types.PlatformType, environmentId: string, enabled: boolean } | null };

export type CustomRolesQueryVariables = Exact<{
  workspaceId?: string | number | null | undefined;
}>;


export type CustomRolesQuery = { customRoles: Array<{ id: string, name: string, description: string | null, scopes: Array<string> }> };

export type DeleteA2aProjectMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteA2aProjectMutation = { deleteA2aProject: boolean | null };

export type DeleteA2aServerMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteA2aServerMutation = { deleteA2aServer: boolean | null };

export type DeleteCustomRoleMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteCustomRoleMutation = { deleteCustomRole: boolean };

export type DeleteMcpProjectMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteMcpProjectMutation = { deleteMcpProject: boolean | null };

export type DeleteMcpProjectWorkflowMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteMcpProjectWorkflowMutation = { deleteMcpProjectWorkflow: boolean | null };

export type DeleteOrganizationConnectionMutationVariables = Exact<{
  connectionId: string | number;
}>;


export type DeleteOrganizationConnectionMutation = { deleteOrganizationConnection: boolean };

export type DeleteSharedProjectMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteSharedProjectMutation = { deleteSharedProject: boolean };

export type DeleteSharedWorkflowMutationVariables = Exact<{
  workflowId: string;
}>;


export type DeleteSharedWorkflowMutation = { deleteSharedWorkflow: boolean };

export type DeleteWorkspaceApiKeyMutationVariables = Exact<{
  apiKeyId: string | number;
}>;


export type DeleteWorkspaceApiKeyMutation = { deleteWorkspaceApiKey: boolean };

export type DeleteWorkspaceMcpServerMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteWorkspaceMcpServerMutation = { deleteWorkspaceMcpServer: boolean | null };

export type DisconnectConnectionMutationVariables = Exact<{
  connectionId: string | number;
}>;


export type DisconnectConnectionMutation = { disconnectConnection: boolean };

export type DisconnectConnectionFromWorkflowMutationVariables = Exact<{
  connectionId: string | number;
  id: string | number;
  usage: Types.ConnectionWorkflowUsage;
}>;


export type DisconnectConnectionFromWorkflowMutation = { disconnectConnectionFromWorkflow: boolean };

export type ExportSharedProjectMutationVariables = Exact<{
  id: string | number;
  description?: string | null | undefined;
}>;


export type ExportSharedProjectMutation = { exportSharedProject: boolean | null };

export type ExportSharedWorkflowMutationVariables = Exact<{
  workflowId: string;
  description?: string | null | undefined;
}>;


export type ExportSharedWorkflowMutation = { exportSharedWorkflow: boolean };

export type GrantConnectionAccessMutationVariables = Exact<{
  workspaceId: string | number;
  connectionId: string | number;
  userId: string | number;
}>;


export type GrantConnectionAccessMutation = { grantConnectionAccess: boolean };

export type GrantProjectAccessMutationVariables = Exact<{
  workspaceId: string | number;
  projectId: string | number;
  userId: string | number;
}>;


export type GrantProjectAccessMutation = { grantProjectAccess: boolean };

export type ImportProjectTemplateMutationVariables = Exact<{
  id: string;
  workspaceId: string | number;
  sharedProject: boolean;
}>;


export type ImportProjectTemplateMutation = { importProjectTemplate: string };

export type ImportWorkflowTemplateMutationVariables = Exact<{
  workflowUuid: string;
  projectId: string | number;
  sharedWorkflow: boolean;
}>;


export type ImportWorkflowTemplateMutation = { importWorkflowTemplate: string };

export type InviteWorkspaceUserMutationVariables = Exact<{
  workspaceId: string | number;
  email: string;
  role?: Types.WorkspaceRole | null | undefined;
  customRoleId?: string | number | null | undefined;
}>;


export type InviteWorkspaceUserMutation = { inviteWorkspaceUser: { id: string | null, userId: string, workspaceId: string, workspaceRole: Types.WorkspaceRole | null, customRoleId: string | null } };

export type McpProjectWorkflowPropertiesQueryVariables = Exact<{
  mcpProjectWorkflowId: string | number;
}>;


export type McpProjectWorkflowPropertiesQuery = { mcpProjectWorkflowProperties: Array<
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null, items: Array<
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any }
        | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
      > | null }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any, properties: Array<
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any }
        | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
      > | null }
    | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, maxLength: number | null, minLength: number | null, placeholder: string | null, regex: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
   | null> | null };

export type McpProjectsQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type McpProjectsQuery = { mcpProjects: Array<{ id: string, mcpServerId: string, project: { id: string, name: string } | null } | null> | null };

export type McpProjectsByServerIdQueryVariables = Exact<{
  mcpServerId: string | number;
}>;


export type McpProjectsByServerIdQuery = { mcpProjectsByServerId: Array<{ id: string, projectDeploymentId: string, mcpServerId: string, createdBy: string | null, createdDate: any, lastModifiedBy: string | null, lastModifiedDate: any, version: number | null, projectVersion: number | null, project: { id: string, name: string, category: { id: string | null, name: string | null } | null, tags: Array<{ id: string, name: string } | null> | null } | null, mcpProjectWorkflows: Array<{ id: string, enabled: boolean, mcpProjectId: any, projectDeploymentWorkflowId: any, parameters: any, createdBy: string | null, createdDate: any, lastModifiedBy: string | null, lastModifiedDate: any, version: number | null, projectDeploymentWorkflow: { id: string, enabled: boolean, inputs: any, projectDeploymentId: string, version: number, workflowId: string, connections: Array<{ connectionId: string | null, workflowConnectionKey: string, workflowNodeName: string }> } | null, workflow: { id: string, label: string } | null } | null> | null } | null> | null };

export type MyWorkspaceRoleQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type MyWorkspaceRoleQuery = { myWorkspaceRole: string | null };

export type MyWorkspaceScopesQueryVariables = Exact<{
  workspaceId: string | number;
  environment?: Types.EnvironmentEnum | null | undefined;
}>;


export type MyWorkspaceScopesQuery = { myWorkspaceScopes: Array<string> };

export type OrganizationConnectionsQueryVariables = Exact<{
  environmentId?: string | number | null | undefined;
}>;


export type OrganizationConnectionsQuery = { organizationConnections: Array<{ id: string, name: string, componentName: string, environmentId: number, visibility: Types.ResourceVisibility, createdBy: string | null, createdDate: string | null, lastModifiedDate: string | null }> };

export type PermissionScopeGroupsQueryVariables = Exact<{ [key: string]: never; }>;


export type PermissionScopeGroupsQuery = { permissionScopeGroups: Array<{ name: string, scopes: Array<string> }> };

export type PreBuiltProjectTemplatesQueryVariables = Exact<{
  query?: string | null | undefined;
  category?: string | null | undefined;
}>;


export type PreBuiltProjectTemplatesQuery = { preBuiltProjectTemplates: Array<{ authorName: string | null, categories: Array<string>, description: string | null, featured: boolean, id: string | null, projectVersion: number | null, publicUrl: string | null, components: Array<{ key: string | null, value: Array<{ icon: string | null, name: string, title: string | null, version: number | null, connection: { authorizationRequired: boolean, componentName: string, version: number } | null } | null> }>, project: { name: string, description: string | null } | null, workflows: Array<{ id: string, label: string }> }> };

export type PreBuiltWorkflowTemplatesQueryVariables = Exact<{
  query?: string | null | undefined;
  category?: string | null | undefined;
}>;


export type PreBuiltWorkflowTemplatesQuery = { preBuiltWorkflowTemplates: Array<{ authorName: string | null, categories: Array<string>, description: string | null, id: string | null, projectVersion: number | null, publicUrl: string | null, components: Array<{ icon: string | null, name: string, title: string | null, version: number | null, connection: { version: number } | null }>, workflow: { label: string, description: string | null } }> };

export type ProjectByIdQueryVariables = Exact<{
  id: string | number;
}>;


export type ProjectByIdQuery = { project: { id: string, name: string } | null };

export type ProjectGrantsQueryVariables = Exact<{
  workspaceId: string | number;
  projectId: string | number;
}>;


export type ProjectGrantsQuery = { projectGrants: Array<any> };

export type ProjectTemplateQueryVariables = Exact<{
  id: string;
  sharedProject: boolean;
}>;


export type ProjectTemplateQuery = { projectTemplate: { authorName: string | null, description: string | null, projectVersion: number | null, publicUrl: string | null, components: Array<{ key: string | null, value: Array<{ icon: string | null, name: string, title: string | null, version: number | null, connection: { authorizationRequired: boolean, componentName: string, version: number } | null } | null> }>, project: { name: string } | null, workflows: Array<{ description: string | null, id: string, label: string, workflow: { description: string | null, label: string, tasks: Array<{ clusterElements: any, clusterRoot: boolean, description: string | null, label: string | null, metadata: any, name: string, node: string | null, parameters: any, type: string }>, triggers: Array<{ description: string | null, label: string | null, name: string, parameters: any, type: string }> } }> } | null };

export type ProjectVersionWorkflowChangeQueryVariables = Exact<{
  projectId: string | number;
  projectVersion: number;
  workflowUuid: string;
}>;


export type ProjectVersionWorkflowChangeQuery = { projectVersionWorkflowChange: { workflowUuid: string, label: string | null, changeType: Types.WorkflowChangeType, baseVersion: number | null, version: number, oldDefinition: string | null, newDefinition: string | null, changes: Array<{ kind: Types.WorkflowNodeChangeKind, target: Types.WorkflowNodeChangeTarget, name: string | null, type: string | null, label: string | null, parentPath: string | null, valueChanges: Array<{ path: string, oldValue: string | null, newValue: string | null }> }> } };

export type ProjectVersionWorkflowChangesQueryVariables = Exact<{
  projectId: string | number;
  projectVersion: number;
}>;


export type ProjectVersionWorkflowChangesQuery = { projectVersionWorkflowChanges: { baseVersion: number | null, version: number, workflows: Array<{ workflowUuid: string, label: string | null, changeType: Types.WorkflowChangeType, changeCount: number }> } };

export type ReassignAllConnectionsMutationVariables = Exact<{
  workspaceId: string | number;
  userLogin: string;
  newOwnerLogin: string;
}>;


export type ReassignAllConnectionsMutation = { reassignAllConnections: boolean };

export type RemoveWorkspaceUserMutationVariables = Exact<{
  workspaceId: string | number;
  userId: string | number;
}>;


export type RemoveWorkspaceUserMutation = { removeWorkspaceUser: boolean };

export type RemoveWorkspaceUserEnvironmentRoleMutationVariables = Exact<{
  workspaceId: string | number;
  userId: string | number;
  environment: Types.EnvironmentEnum;
}>;


export type RemoveWorkspaceUserEnvironmentRoleMutation = { removeWorkspaceUserEnvironmentRole: boolean };

export type RevokeConnectionAccessMutationVariables = Exact<{
  workspaceId: string | number;
  connectionId: string | number;
  userId: string | number;
}>;


export type RevokeConnectionAccessMutation = { revokeConnectionAccess: boolean };

export type RevokeProjectAccessMutationVariables = Exact<{
  workspaceId: string | number;
  projectId: string | number;
  userId: string | number;
}>;


export type RevokeProjectAccessMutation = { revokeProjectAccess: boolean };

export type SetConnectionVisibilityMutationVariables = Exact<{
  workspaceId: string | number;
  connectionId: string | number;
  visibility: Types.ResourceVisibility;
}>;


export type SetConnectionVisibilityMutation = { setConnectionVisibility: boolean };

export type SetProjectVisibilityMutationVariables = Exact<{
  workspaceId: string | number;
  projectId: string | number;
  visibility: Types.ResourceVisibility;
}>;


export type SetProjectVisibilityMutation = { setProjectVisibility: boolean };

export type SetWorkspaceUserEnvironmentRoleMutationVariables = Exact<{
  workspaceId: string | number;
  userId: string | number;
  environment: Types.EnvironmentEnum;
  role?: Types.WorkspaceRole | null | undefined;
  customRoleId?: string | number | null | undefined;
}>;


export type SetWorkspaceUserEnvironmentRoleMutation = { setWorkspaceUserEnvironmentRole: { id: string | null, userId: string, workspaceRole: Types.WorkspaceRole | null, customRoleId: string | null, environment: Types.EnvironmentEnum | null } };

export type SharedProjectQueryVariables = Exact<{
  projectUuid: string;
}>;


export type SharedProjectQuery = { sharedProject: { description: string | null, exported: boolean, projectVersion: number | null, publicUrl: string | null } | null };

export type SharedWorkflowQueryVariables = Exact<{
  workflowUuid: string;
}>;


export type SharedWorkflowQuery = { sharedWorkflow: { description: string | null, exported: boolean, projectVersion: number | null, publicUrl: string | null } | null };

export type ToolEligibleProjectVersionWorkflowsQueryVariables = Exact<{
  projectId: string | number;
  projectVersion: number;
}>;


export type ToolEligibleProjectVersionWorkflowsQuery = { toolEligibleProjectVersionWorkflows: Array<{ id: string, workflow: { id: string, label: string } }> };

export type ToolEligibleWorkflowPropertiesQueryVariables = Exact<{
  projectId: string | number;
  workflowId: string;
}>;


export type ToolEligibleWorkflowPropertiesQuery = { toolEligibleWorkflowProperties: Array<
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null, items: Array<
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any }
        | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
      > | null }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any, properties: Array<
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any }
        | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
      > | null }
    | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, maxLength: number | null, minLength: number | null, placeholder: string | null, regex: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
   | null> | null };

export type UnresolvedConnectionsQueryVariables = Exact<{
  workspaceId: string | number;
  userLogin: string;
}>;


export type UnresolvedConnectionsQuery = { unresolvedConnections: Array<{ connectionId: string, connectionName: string, visibility: Types.ResourceVisibility, environmentId: number, dependentWorkflowCount: number }> };

export type UpdateA2aProjectMutationVariables = Exact<{
  id: string | number;
  input: Types.UpdateA2aProjectInput;
}>;


export type UpdateA2aProjectMutation = { updateA2aProject: { id: string } | null };

export type UpdateA2aProjectWorkflowEnabledMutationVariables = Exact<{
  id: string | number;
  enabled: boolean;
}>;


export type UpdateA2aProjectWorkflowEnabledMutation = { updateA2aProjectWorkflowEnabled: { enabled: boolean, id: string } | null };

export type UpdateA2aProjectWorkflowParametersMutationVariables = Exact<{
  id: string | number;
  input: Types.A2aProjectWorkflowParametersInput;
}>;


export type UpdateA2aProjectWorkflowParametersMutation = { updateA2aProjectWorkflowParameters: { id: string } | null };

export type UpdateA2aServerMutationVariables = Exact<{
  id: string | number;
  input: Types.UpdateA2aServerInput;
}>;


export type UpdateA2aServerMutation = { updateA2aServer: { id: string } | null };

export type UpdateA2aServerTagsMutationVariables = Exact<{
  id: string | number;
  tags: Array<Types.TagInput> | Types.TagInput;
}>;


export type UpdateA2aServerTagsMutation = { updateA2aServerTags: Array<{ id: string } | null> | null };

export type UpdateConnectionCredentialsMutationVariables = Exact<{
  input: Types.UpdateConnectionCredentialsInput;
}>;


export type UpdateConnectionCredentialsMutation = { updateConnectionCredentials: boolean };

export type UpdateCustomRoleMutationVariables = Exact<{
  id: string | number;
  input: Types.UpdateCustomRoleInput;
}>;


export type UpdateCustomRoleMutation = { updateCustomRole: { id: string, name: string, description: string | null, scopes: Array<string> } };

export type UpdateMcpProjectMutationVariables = Exact<{
  id: string | number;
  input: Types.UpdateMcpProjectInput;
}>;


export type UpdateMcpProjectMutation = { updateMcpProject: { id: string, mcpServerId: string, projectDeploymentId: string, projectVersion: number | null } | null };

export type UpdateMcpProjectWorkflowMutationVariables = Exact<{
  id: string | number;
  input: Types.McpProjectWorkflowUpdateInput;
}>;


export type UpdateMcpProjectWorkflowMutation = { updateMcpProjectWorkflow: { id: string, enabled: boolean, mcpProjectId: any, projectDeploymentWorkflowId: any, parameters: any } | null };

export type UpdateMcpServerMutationVariables = Exact<{
  id: string | number;
  input: Types.McpServerUpdateInput;
}>;


export type UpdateMcpServerMutation = { updateMcpServer: { id: string, name: string, enabled: boolean } | null };

export type UpdateMcpServerTagsMutationVariables = Exact<{
  id: string | number;
  tags: Array<Types.TagInput> | Types.TagInput;
}>;


export type UpdateMcpServerTagsMutation = { updateMcpServerTags: Array<{ id: string } | null> | null };

export type UpdateOrganizationConnectionMutationVariables = Exact<{
  connectionId: string | number;
  name: string;
  tagIds?: Array<string | number> | string | number | null | undefined;
  version: number;
}>;


export type UpdateOrganizationConnectionMutation = { updateOrganizationConnection: boolean };

export type UpdateWorkspaceApiKeyMutationVariables = Exact<{
  apiKeyId: string | number;
  name: string;
}>;


export type UpdateWorkspaceApiKeyMutation = { updateWorkspaceApiKey: boolean };

export type UpdateWorkspaceMcpToolEnabledMutationVariables = Exact<{
  id: string | number;
  enabled: boolean;
}>;


export type UpdateWorkspaceMcpToolEnabledMutation = { updateWorkspaceMcpToolEnabled: { id: string, enabled: boolean } | null };

export type UpdateWorkspaceUserRoleMutationVariables = Exact<{
  workspaceId: string | number;
  userId: string | number;
  role: Types.WorkspaceRole;
}>;


export type UpdateWorkspaceUserRoleMutation = { updateWorkspaceUserRole: { id: string | null, workspaceRole: Types.WorkspaceRole | null } };

export type WorkflowChatProjectDeploymentWorkflowQueryVariables = Exact<{
  id: string;
}>;


export type WorkflowChatProjectDeploymentWorkflowQuery = { projectDeploymentWorkflow: { projectWorkflow: { sseStreamResponse: boolean, workflow: { label: string } } } | null };

export type WorkflowTemplateQueryVariables = Exact<{
  id: string;
  sharedWorkflow: boolean;
}>;


export type WorkflowTemplateQuery = { workflowTemplate: { description: string | null, projectVersion: number | null, publicUrl: string | null, workflow: { description: string | null, label: string, tasks: Array<{ clusterElements: any, clusterRoot: boolean, description: string | null, label: string | null, metadata: any, name: string, node: string | null, parameters: any, type: string }>, triggers: Array<{ description: string | null, label: string | null, name: string, parameters: any, type: string }> }, components: Array<{ icon: string | null, name: string, title: string | null, version: number | null, connection: { componentName: string, version: number } | null }> } | null };

export type WorkspaceApiKeysQueryVariables = Exact<{
  workspaceId: string | number;
  environmentId: string | number;
}>;


export type WorkspaceApiKeysQuery = { workspaceApiKeys: Array<{ id: string | null, name: string | null, secretKey: string | null, lastUsedDate: any, createdBy: string | null, createdDate: any, lastModifiedBy: string | null, lastModifiedDate: any }> };

export type WorkspaceChatWorkflowsQueryVariables = Exact<{
  workspaceId: string | number;
  environmentId: string | number;
}>;


export type WorkspaceChatWorkflowsQuery = { workspaceChatWorkflows: Array<{ projectDeploymentId: string, projectWorkflowId: string, projectId: string, projectName: string, workflowExecutionId: string, workflowId: string, workflowLabel: string }> };

export type WorkspaceMcpServerTagsQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type WorkspaceMcpServerTagsQuery = { workspaceMcpServerTags: Array<{ id: string, name: string } | null> | null };

export type WorkspaceMcpServersQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type WorkspaceMcpServersQuery = { workspaceMcpServers: Array<{ id: string, name: string, type: Types.PlatformType, environmentId: string, enabled: boolean, enforceToolAuthorization: boolean, authenticationRequired: boolean, url: string, lastModifiedDate: any, mcpComponents: Array<{ id: string, mcpServerId: string, componentName: string, componentVersion: number, title: string | null, mcpTools: Array<{ id: string } | null> | null } | null> | null, tags: Array<{ id: string, name: string } | null> | null } | null> | null };

export type WorkspaceUsersQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type WorkspaceUsersQuery = { workspaceUsers: Array<{ id: string | null, workspaceId: string, userId: string, workspaceRole: Types.WorkspaceRole | null, customRoleId: string | null, inherited: boolean, createdDate: string | null, environment: Types.EnvironmentEnum | null, user: { email: string, firstName: string | null, lastName: string | null } | null }> };

export type CreateDataSyncMutationVariables = Exact<{
  input: Types.CreateDataSyncInput;
}>;


export type CreateDataSyncMutation = { createDataSync: { id: string, projectId: string } };

export type DataSyncQueryVariables = Exact<{
  id: string | number;
}>;


export type DataSyncQuery = { dataSync: { id: string, name: string, title: string, description: string | null, workspaceId: string | null, projectId: string, projectWorkflowUuid: string, triggerType: Types.DataSyncTriggerType, triggerParameters: any, lastPublishedVersion: number, lastModifiedDate: string | null, draftWorkflowId: string, elements: Array<{ id: string, kind: Types.DataSyncElementKind, componentName: string, componentVersion: number, operationName: string, parameters: any, connectionId: string | null }> } | null };

export type DataSyncDeploymentsQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type DataSyncDeploymentsQuery = { dataSyncDeployments: Array<{ id: string, name: string, dataSyncId: string, dataSyncTitle: string, projectId: string, environmentId: number, enabled: boolean, projectVersion: number, triggerType: Types.DataSyncTriggerType, workflowId: string, lastExecutionDate: string | null }> };

export type DataSyncsQueryVariables = Exact<{
  workspaceId: string | number;
}>;


export type DataSyncsQuery = { dataSyncs: Array<{ id: string, name: string, title: string, description: string | null, projectId: string, projectWorkflowUuid: string, triggerType: Types.DataSyncTriggerType, triggerParameters: any, lastPublishedVersion: number, lastModifiedDate: string | null, elements: Array<{ id: string, kind: Types.DataSyncElementKind, componentName: string, componentVersion: number, operationName: string }> }> };

export type DeleteDataSyncMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteDataSyncMutation = { deleteDataSync: boolean };

export type RunDataSyncDeploymentMutationVariables = Exact<{
  id: string | number;
  projectDeploymentId: string | number;
}>;


export type RunDataSyncDeploymentMutation = { runDataSyncDeployment: string };

export type SetDataSyncElementMutationVariables = Exact<{
  input: Types.SetDataSyncElementInput;
}>;


export type SetDataSyncElementMutation = { setDataSyncElement: { id: string, kind: Types.DataSyncElementKind, componentName: string, componentVersion: number, operationName: string, parameters: any, connectionId: string | null } };

export type UpdateDataSyncMutationVariables = Exact<{
  input: Types.UpdateDataSyncInput;
}>;


export type UpdateDataSyncMutation = { updateDataSync: { id: string, title: string, description: string | null } };

export type UpdateDataSyncElementMutationVariables = Exact<{
  input: Types.UpdateDataSyncElementInput;
}>;


export type UpdateDataSyncElementMutation = { updateDataSyncElement: boolean };

export type UpdateDataSyncTriggerMutationVariables = Exact<{
  input: Types.UpdateDataSyncTriggerInput;
}>;


export type UpdateDataSyncTriggerMutation = { updateDataSyncTrigger: boolean };

export type AddDataTableColumnMutationVariables = Exact<{
  input: Types.AddColumnInput;
}>;


export type AddDataTableColumnMutation = { addDataTableColumn: boolean };

export type CreateDataTableMutationVariables = Exact<{
  input: Types.CreateDataTableInput;
}>;


export type CreateDataTableMutation = { createDataTable: boolean };

export type DataTableFileStorageUsageQueryVariables = Exact<{
  workspaceId: string | number;
  environmentId: string | number;
}>;


export type DataTableFileStorageUsageQuery = { dataTableFileStorageUsage: { limitBytes: any, percentage: number, unlimited: boolean, usedBytes: any } };

export type DataTableLinkOptionsQueryVariables = Exact<{
  environmentId: string | number;
  tableId: string | number;
  columnName: string;
  search?: string | null | undefined;
  limit?: number | null | undefined;
}>;


export type DataTableLinkOptionsQuery = { dataTableLinkOptions: Array<{ id: string, label: string }> };

export type DataTableRowsQueryVariables = Exact<{
  environmentId: string | number;
  tableId: string | number;
  expand?: Array<string> | string | null | undefined;
}>;


export type DataTableRowsQuery = { dataTableRows: Array<{ id: string, values: any }> };

export type DataTableRowsPageQueryVariables = Exact<{
  environmentId: string | number;
  tableId: string | number;
  limit?: number | null | undefined;
  offset?: number | null | undefined;
  expand?: Array<string> | string | null | undefined;
}>;


export type DataTableRowsPageQuery = { dataTableRowsPage: { hasMore: boolean, nextOffset: number | null, items: Array<{ id: string, values: any }> } };

export type DataTableStorageUsageQueryVariables = Exact<{ [key: string]: never; }>;


export type DataTableStorageUsageQuery = { dataTableStorageUsage: { limitBytes: any, percentage: number, unlimited: boolean, usedBytes: any } };

export type DataTableTagsQueryVariables = Exact<{
  environmentId: string | number;
  workspaceId: string | number;
}>;


export type DataTableTagsQuery = { dataTableTags: Array<{ id: string, name: string }> };

export type DataTableTagsByTableQueryVariables = Exact<{
  environmentId: string | number;
  workspaceId: string | number;
}>;


export type DataTableTagsByTableQuery = { dataTableTagsByTable: Array<{ tableId: string, tags: Array<{ id: string, name: string }> }> };

export type DataTablesQueryVariables = Exact<{
  environmentId: string | number;
  workspaceId: string | number;
}>;


export type DataTablesQuery = { dataTables: Array<{ id: string, baseName: string, lastModifiedDate: any, columns: Array<{ id: string, name: string, type: Types.ColumnType, link: { targetDataTableId: string, targetDataTableName: string, onDelete: Types.LinkDeleteRule, displayColumnName: string | null } | null }> }> };

export type DeleteDataTableRowMutationVariables = Exact<{
  input: Types.DeleteRowInput;
}>;


export type DeleteDataTableRowMutation = { deleteDataTableRow: boolean };

export type DropDataTableMutationVariables = Exact<{
  input: Types.RemoveTableInput;
}>;


export type DropDataTableMutation = { dropDataTable: boolean };

export type DuplicateDataTableMutationVariables = Exact<{
  input: Types.DuplicateDataTableInput;
}>;


export type DuplicateDataTableMutation = { duplicateDataTable: boolean };

export type ExportDataTableCsvQueryVariables = Exact<{
  environmentId: string | number;
  tableId: string | number;
}>;


export type ExportDataTableCsvQuery = { exportDataTableCsv: string };

export type ImportDataTableCsvMutationVariables = Exact<{
  input: Types.ImportCsvInput;
}>;


export type ImportDataTableCsvMutation = { importDataTableCsv: boolean };

export type InsertDataTableRowMutationVariables = Exact<{
  input: Types.InsertRowInput;
}>;


export type InsertDataTableRowMutation = { insertDataTableRow: { id: string, values: any } };

export type RemoveDataTableColumnMutationVariables = Exact<{
  input: Types.RemoveColumnInput;
}>;


export type RemoveDataTableColumnMutation = { removeDataTableColumn: boolean };

export type RenameDataTableMutationVariables = Exact<{
  input: Types.RenameDataTableInput;
}>;


export type RenameDataTableMutation = { renameDataTable: boolean };

export type RenameDataTableColumnMutationVariables = Exact<{
  input: Types.RenameColumnInput;
}>;


export type RenameDataTableColumnMutation = { renameDataTableColumn: boolean };

export type UpdateDataTableRowMutationVariables = Exact<{
  input: Types.UpdateRowInput;
}>;


export type UpdateDataTableRowMutation = { updateDataTableRow: { id: string, values: any } };

export type UpdateDataTableTagsMutationVariables = Exact<{
  input: Types.UpdateDataTableTagsInput;
}>;


export type UpdateDataTableTagsMutation = { updateDataTableTags: boolean };

export type CreateKnowledgeBaseMutationVariables = Exact<{
  knowledgeBase: Types.KnowledgeBaseInput;
  environmentId: string | number;
  workspaceId: string | number;
}>;


export type CreateKnowledgeBaseMutation = { createKnowledgeBase: { id: string, name: string } | null };

export type DeleteKnowledgeBaseMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteKnowledgeBaseMutation = { deleteKnowledgeBase: boolean | null };

export type DeleteKnowledgeBaseDocumentMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteKnowledgeBaseDocumentMutation = { deleteKnowledgeBaseDocument: boolean | null };

export type DeleteKnowledgeBaseDocumentChunkMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteKnowledgeBaseDocumentChunkMutation = { deleteKnowledgeBaseDocumentChunk: boolean | null };

export type KnowledgeBaseQueryVariables = Exact<{
  id: string | number;
}>;


export type KnowledgeBaseQuery = { knowledgeBase: { id: string, name: string, description: string | null, maxChunkSize: number | null, minChunkSizeChars: number | null, overlap: number | null, createdDate: any, lastModifiedDate: any, documents: Array<{ id: string, name: string, status: number, tags: Array<string> | null, createdDate: any, document: { name: string, extension: string | null, mimeType: string | null, url: string } | null, chunks: Array<{ id: string, knowledgeBaseDocumentId: string } | null> | null } | null> | null } | null };

export type KnowledgeBaseDocumentChunksQueryVariables = Exact<{
  id: string | number;
}>;


export type KnowledgeBaseDocumentChunksQuery = { knowledgeBaseDocumentChunks: Array<{ id: string, knowledgeBaseDocumentId: string, content: string | null, metadata: any } | null> | null };

export type KnowledgeBaseDocumentStatusQueryVariables = Exact<{
  id: string | number;
}>;


export type KnowledgeBaseDocumentStatusQuery = { knowledgeBaseDocumentStatus: { documentId: string, status: number, timestamp: any, message: string | null } | null };

export type KnowledgeBaseDocumentTagsQueryVariables = Exact<{
  knowledgeBaseId: string | number;
}>;


export type KnowledgeBaseDocumentTagsQuery = { knowledgeBaseDocumentTags: Array<string> | null };

export type KnowledgeBaseDocumentTagsByDocumentQueryVariables = Exact<{
  knowledgeBaseId: string | number;
}>;


export type KnowledgeBaseDocumentTagsByDocumentQuery = { knowledgeBaseDocumentTagsByDocument: Array<{ knowledgeBaseDocumentId: string, tags: Array<string> }> | null };

export type KnowledgeBaseEmbeddingActiveQueryVariables = Exact<{
  environment: number;
}>;


export type KnowledgeBaseEmbeddingActiveQuery = { knowledgeBaseEmbeddingActive: boolean };

export type KnowledgeBaseStorageUsageQueryVariables = Exact<{ [key: string]: never; }>;


export type KnowledgeBaseStorageUsageQuery = { knowledgeBaseStorageUsage: { limitBytes: any, percentage: number, unlimited: boolean, usedBytes: any } };

export type KnowledgeBaseTagsQueryVariables = Exact<{
  environmentId: string | number;
  workspaceId: string | number;
}>;


export type KnowledgeBaseTagsQuery = { knowledgeBaseTags: Array<{ id: string, name: string }> | null };

export type KnowledgeBaseTagsByKnowledgeBaseQueryVariables = Exact<{
  environmentId: string | number;
  workspaceId: string | number;
}>;


export type KnowledgeBaseTagsByKnowledgeBaseQuery = { knowledgeBaseTagsByKnowledgeBase: Array<{ knowledgeBaseId: string, tags: Array<{ id: string, name: string }> }> | null };

export type KnowledgeBasesQueryVariables = Exact<{
  environmentId: string | number;
  workspaceId: string | number;
}>;


export type KnowledgeBasesQuery = { knowledgeBases: Array<{ id: string, name: string, description: string | null, maxChunkSize: number | null, minChunkSizeChars: number | null, overlap: number | null, createdDate: any, lastModifiedDate: any } | null> | null };

export type SearchKnowledgeBaseQueryVariables = Exact<{
  id: string | number;
  query: string;
  metadataFilters?: string | null | undefined;
}>;


export type SearchKnowledgeBaseQuery = { searchKnowledgeBase: Array<{ id: string, knowledgeBaseDocumentId: string, content: string | null, metadata: any, score: number | null } | null> | null };

export type UpdateKnowledgeBaseMutationVariables = Exact<{
  id: string | number;
  knowledgeBase: Types.KnowledgeBaseInput;
}>;


export type UpdateKnowledgeBaseMutation = { updateKnowledgeBase: { id: string, name: string, description: string | null, maxChunkSize: number | null, minChunkSizeChars: number | null, overlap: number | null } | null };

export type UpdateKnowledgeBaseDocumentChunkMutationVariables = Exact<{
  id: string | number;
  knowledgeBaseDocumentChunk: Types.KnowledgeBaseDocumentChunkInput;
}>;


export type UpdateKnowledgeBaseDocumentChunkMutation = { updateKnowledgeBaseDocumentChunk: { id: string, knowledgeBaseDocumentId: string, content: string | null, metadata: any } | null };

export type UpdateKnowledgeBaseDocumentTagsMutationVariables = Exact<{
  input: Types.UpdateKnowledgeBaseDocumentTagsInput;
}>;


export type UpdateKnowledgeBaseDocumentTagsMutation = { updateKnowledgeBaseDocumentTags: boolean };

export type UpdateKnowledgeBaseTagsMutationVariables = Exact<{
  input: Types.UpdateKnowledgeBaseTagsInput;
}>;


export type UpdateKnowledgeBaseTagsMutation = { updateKnowledgeBaseTags: boolean };

export type AutomationSearchQueryVariables = Exact<{
  query: string;
  limit?: number | null | undefined;
  types?: Array<Types.SearchAssetType> | Types.SearchAssetType | null | undefined;
  workspaceId?: string | number | null | undefined;
  environmentId?: string | number | null | undefined;
}>;


export type AutomationSearchQuery = { automationSearch: Array<
    | { id: string, name: string, description: string | null, type: Types.SearchAssetType }
    | { projectId: string, projectName: string, id: string, name: string, description: string | null, type: Types.SearchAssetType }
    | { id: string, name: string, description: string | null, type: Types.SearchAssetType }
    | { id: string, name: string, description: string | null, type: Types.SearchAssetType }
    | { id: string, name: string, description: string | null, type: Types.SearchAssetType }
    | { id: string, name: string, description: string | null, type: Types.SearchAssetType }
    | { projectId: string, projectName: string, id: string, name: string, description: string | null, type: Types.SearchAssetType }
    | { id: string, name: string, description: string | null, type: Types.SearchAssetType }
    | { knowledgeBaseId: string, id: string, name: string, description: string | null, type: Types.SearchAssetType }
    | { id: string, name: string, description: string | null, type: Types.SearchAssetType }
    | { id: string, name: string, description: string | null, type: Types.SearchAssetType }
    | { id: string, name: string, description: string | null, type: Types.SearchAssetType }
    | { projectWorkflowId: string | null, id: string, name: string, description: string | null, type: Types.SearchAssetType }
    | { projectId: string, projectName: string, label: string, id: string, name: string, description: string | null, type: Types.SearchAssetType }
  > };

export type CodeWorkflowSourceQueryVariables = Exact<{
  projectId: string | number;
}>;


export type CodeWorkflowSourceQuery = { codeWorkflowSource: string };

export type CreateCodeWorkflowMutationVariables = Exact<{
  workspaceId: string | number;
  name: string;
  language: Types.CodeWorkflowLanguage;
  description?: string | null | undefined;
  categoryId?: string | number | null | undefined;
  tags?: Array<string> | string | null | undefined;
}>;


export type CreateCodeWorkflowMutation = { createCodeWorkflow: string };

export type UpdateCodeWorkflowSourceMutationVariables = Exact<{
  projectId: string | number;
  content: string;
}>;


export type UpdateCodeWorkflowSourceMutation = { updateCodeWorkflowSource: boolean };

export type DeleteEmbeddedAiAutoMemoryMutationVariables = Exact<{
  id: string | number;
  principalType: Types.AiAutoMemoryPrincipalType;
  principalId: string | number;
  environment: number;
}>;


export type DeleteEmbeddedAiAutoMemoryMutation = { deleteEmbeddedAiAutoMemory: boolean };

export type EmbeddedAiAutoMemoriesQueryVariables = Exact<{
  environment: number;
  connectedUserId?: string | number | null | undefined;
}>;


export type EmbeddedAiAutoMemoriesQuery = { embeddedAiAutoMemories: Array<{ id: string, name: string, title: string, description: string | null, content: string, environmentId: any, version: any, createdAt: any, updatedAt: any, principalType: Types.AiAutoMemoryPrincipalType, principalId: any, connectedUser: { id: string, name: string | null, email: string | null, externalId: string } | null, integration: { id: string, name: string | null, componentName: string | null } | null, automation: { id: string, name: string | null } | null }> };

export type EmbeddedAiAutoMemoryConnectedUsersQueryVariables = Exact<{
  environment: number;
}>;


export type EmbeddedAiAutoMemoryConnectedUsersQuery = { embeddedAiAutoMemoryConnectedUsers: Array<{ id: string, name: string | null, email: string | null, externalId: string, memoryCount: number }> };

export type UpdateEmbeddedAiAutoMemoryMutationVariables = Exact<{
  input: Types.UpdateEmbeddedAiAutoMemoryInput;
}>;


export type UpdateEmbeddedAiAutoMemoryMutation = { updateEmbeddedAiAutoMemory: { id: string, version: any } };

export type AddEmbeddedUserMutationVariables = Exact<{
  userId: string | number;
  role: Types.WorkspaceRole;
}>;


export type AddEmbeddedUserMutation = { addEmbeddedUser: { id: string | null, userId: string, embeddedRole: Types.WorkspaceRole | null, customRoleId: string | null, user: { email: string, firstName: string | null, lastName: string | null } | null } };

export type AddEmbeddedUserByEmailMutationVariables = Exact<{
  email: string;
  role: Types.WorkspaceRole;
}>;


export type AddEmbeddedUserByEmailMutation = { addEmbeddedUserByEmail: { id: string | null, userId: string, embeddedRole: Types.WorkspaceRole | null, customRoleId: string | null, user: { email: string, firstName: string | null, lastName: string | null } | null } };

export type AutomationProjectCategoriesQueryVariables = Exact<{ [key: string]: never; }>;


export type AutomationProjectCategoriesQuery = { automationProjectCategories: Array<{ id: string, name: string }> };

export type AutomationProjectCodeWorkflowSourceQueryVariables = Exact<{
  automationProjectId: string | number;
}>;


export type AutomationProjectCodeWorkflowSourceQuery = { automationProjectCodeWorkflowSource: { content: string, language: Types.CodeWorkflowLanguage } };

export type CreateAutomationProjectCodeWorkflowMutationVariables = Exact<{
  name: string;
  language: Types.CodeWorkflowLanguage;
  description?: string | null | undefined;
  category?: string | null | undefined;
  tags?: Array<string> | string | null | undefined;
  permissionExpression?: string | null | undefined;
}>;


export type CreateAutomationProjectCodeWorkflowMutation = { createAutomationProjectCodeWorkflow: string };

export type UpdateAutomationProjectCodeWorkflowSourceMutationVariables = Exact<{
  automationProjectId: string | number;
  content: string;
}>;


export type UpdateAutomationProjectCodeWorkflowSourceMutation = { updateAutomationProjectCodeWorkflowSource: boolean };

export type AutomationProjectConfigurationConnectedUsersQueryVariables = Exact<{
  id: string | number;
}>;


export type AutomationProjectConfigurationConnectedUsersQuery = { automationProjectConfigurationConnectedUsers: Array<{ connectedUserId: string, externalId: string, name: string | null, email: string | null }> };

export type AutomationProjectConfigurationDeleteImpactQueryVariables = Exact<{
  id: string | number;
}>;


export type AutomationProjectConfigurationDeleteImpactQuery = { automationProjectConfigurationDeleteImpact: { connectedUserCount: number, referenceWorkflowCount: number } };

export type AutomationProjectConfigurationMoveImpactQueryVariables = Exact<{
  sourceId: string | number;
  targetId: string | number;
  connectedUserIds: Array<string | number> | string | number;
}>;


export type AutomationProjectConfigurationMoveImpactQuery = { automationProjectConfigurationMoveImpact: { workflows: Array<{ workflowUuid: string, label: string, newRequiredInputs: Array<string>, newRequiredConnections: Array<string>, affectedConnectedUserCount: number, awaitsConfiguration: boolean }>, skipped: Array<{ connectedUserId: string, reason: string, workflowLabels: Array<string> }> } };

export type AutomationProjectConfigurationUpgradeImpactQueryVariables = Exact<{
  targetId: string | number;
  connectedUserIds: Array<string | number> | string | number;
}>;


export type AutomationProjectConfigurationUpgradeImpactQuery = { automationProjectConfigurationUpgradeImpact: { workflows: Array<{ workflowUuid: string, label: string, newRequiredInputs: Array<string>, newRequiredConnections: Array<string>, affectedConnectedUserCount: number, awaitsConfiguration: boolean }>, skipped: Array<{ connectedUserId: string, reason: string, workflowLabels: Array<string> }> } };

export type AutomationProjectConfigurationVersionImpactQueryVariables = Exact<{
  id: string | number;
  projectVersion: number;
}>;


export type AutomationProjectConfigurationVersionImpactQuery = { automationProjectConfigurationVersionImpact: { workflows: Array<{ workflowUuid: string, label: string, newRequiredInputs: Array<string>, newRequiredConnections: Array<string>, affectedConnectedUserCount: number, awaitsConfiguration: boolean }> } };

export type AutomationProjectConfigurationWorkflowInputOptionsQueryVariables = Exact<{
  id: string | number;
  workflowUuid: string | number;
  projectVersion?: number | null | undefined;
  inputName: string;
  propertyName: string;
  connectionId: string | number;
  lookupDependsOnValues?: any;
  searchText?: string | null | undefined;
}>;


export type AutomationProjectConfigurationWorkflowInputOptionsQuery = { automationProjectConfigurationWorkflowInputOptions: Array<{ label: string | null, value: string, description: string | null }> };

export type AutomationProjectConfigurationWorkflowProvidableValuesQueryVariables = Exact<{
  id: string | number;
  workflowUuid: string | number;
  projectVersion?: number | null | undefined;
}>;


export type AutomationProjectConfigurationWorkflowProvidableValuesQuery = { automationProjectConfigurationWorkflowProvidableValues: { providedConnections: any, providedInputs: any, connectionSlots: Array<{ componentName: string, title: string, required: boolean, providableConnections: Array<{ id: string, name: string }> }>, inputs: Array<{ name: string, label: string | null, type: string | null, required: boolean, internalOnly: boolean, componentName: string | null, componentVersion: number | null, groupName: string | null, optionConnections: Array<{ id: string, name: string }> }> } };

export type AutomationProjectConfigurationsQueryVariables = Exact<{
  projectId: string | number;
  environmentId?: string | number | null | undefined;
}>;


export type AutomationProjectConfigurationsQuery = { automationProjectConfigurations: Array<{ id: string, projectId: string, environmentId: string, name: string, permissionExpression: string | null, connectedUserCount: number, projectVersion: number, enabled: boolean, automationHubVisible: boolean, lastModifiedDate: string | null, lastExecutionDate: string | null, workflows: Array<{ workflowUuid: string, workflowId: string, label: string | null, enabled: boolean, lastExecutionDate: string | null, providedConnections: any, providedInputs: any, awaitedInputLabels: Array<string> }> }> };

export type AutomationProjectTagsQueryVariables = Exact<{ [key: string]: never; }>;


export type AutomationProjectTagsQuery = { automationProjectTags: Array<{ id: string, name: string }> };

export type AutomationProjectVersionWorkflowChangeQueryVariables = Exact<{
  id: string | number;
  projectVersion: number;
  workflowUuid: string;
}>;


export type AutomationProjectVersionWorkflowChangeQuery = { automationProjectVersionWorkflowChange: { workflowUuid: string, label: string | null, changeType: Types.WorkflowChangeType, baseVersion: number | null, version: number, oldDefinition: string | null, newDefinition: string | null, changes: Array<{ kind: Types.WorkflowNodeChangeKind, target: Types.WorkflowNodeChangeTarget, name: string | null, type: string | null, label: string | null, parentPath: string | null, valueChanges: Array<{ path: string, oldValue: string | null, newValue: string | null }> }> } };

export type AutomationProjectVersionWorkflowChangesQueryVariables = Exact<{
  id: string | number;
  projectVersion: number;
}>;


export type AutomationProjectVersionWorkflowChangesQuery = { automationProjectVersionWorkflowChanges: { baseVersion: number | null, version: number, workflows: Array<{ workflowUuid: string, label: string | null, changeType: Types.WorkflowChangeType, changeCount: number }> } };

export type AutomationProjectVersionWorkflowsQueryVariables = Exact<{
  id: string | number;
  projectVersion: number;
}>;


export type AutomationProjectVersionWorkflowsQuery = { automationProjectVersionWorkflows: Array<{ workflowUuid: string, label: string | null }> };

export type AutomationProjectVersionsQueryVariables = Exact<{
  id: string | number;
}>;


export type AutomationProjectVersionsQuery = { automationProjectVersions: Array<{ version: number, status: string, publishedDate: string | null, description: string | null }> };

export type AutomationProjectWorkflowInputOptionsQueryVariables = Exact<{
  projectId: string | number;
  environmentId: string | number;
  projectVersion: number;
  workflowUuid: string | number;
  inputName: string;
  propertyName: string;
  connectionId: string | number;
  lookupDependsOnValues?: any;
  searchText?: string | null | undefined;
}>;


export type AutomationProjectWorkflowInputOptionsQuery = { automationProjectWorkflowInputOptions: Array<{ label: string | null, value: string, description: string | null }> };

export type AutomationProjectWorkflowProvidableValuesQueryVariables = Exact<{
  projectId: string | number;
  environmentId: string | number;
  projectVersion: number;
  workflowUuid: string | number;
}>;


export type AutomationProjectWorkflowProvidableValuesQuery = { automationProjectWorkflowProvidableValues: { providedConnections: any, providedInputs: any, connectionSlots: Array<{ componentName: string, title: string, required: boolean, providableConnections: Array<{ id: string, name: string }> }>, inputs: Array<{ name: string, label: string | null, type: string | null, required: boolean, internalOnly: boolean, componentName: string | null, componentVersion: number | null, groupName: string | null, optionConnections: Array<{ id: string, name: string }> }> } };

export type AutomationProjectsQueryVariables = Exact<{
  environmentId?: string | number | null | undefined;
}>;


export type AutomationProjectsQuery = { automationProjects: Array<{ id: string, name: string, description: string | null, categoryId: string | null, tagIds: Array<string>, published: boolean, version: number, lastPublishedVersion: number | null, permissionExpression: string | null, codeWorkflowProject: boolean, codeWorkflowLanguage: Types.CodeWorkflowLanguage | null, codeWorkflowDraftPublishable: boolean | null, configurationCount: number, lastPublishedDate: string | null, unpublishedChanges: boolean, workflowTemplates: Array<{ workflowUuid: string, workflowId: string, label: string | null, description: string | null, permissionExpression: string | null, multipleCopiesAllowed: boolean, referencesAllowed: boolean, lastModifiedDate: string | null, triggers: Array<{ name: string, title: string | null, icon: string | null }>, components: Array<{ name: string, title: string | null, icon: string | null }> }> }> };

export type CreateAutomationProjectMutationVariables = Exact<{
  name: string;
  description?: string | null | undefined;
  category?: string | null | undefined;
  tags?: Array<string> | string | null | undefined;
  permissionExpression?: string | null | undefined;
}>;


export type CreateAutomationProjectMutation = { createAutomationProject: string };

export type UpdateAutomationProjectMutationVariables = Exact<{
  id: string | number;
  name: string;
  description?: string | null | undefined;
  category?: string | null | undefined;
  tags?: Array<string> | string | null | undefined;
  permissionExpression?: string | null | undefined;
}>;


export type UpdateAutomationProjectMutation = { updateAutomationProject: boolean };

export type DeleteAutomationProjectMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteAutomationProjectMutation = { deleteAutomationProject: boolean };

export type CreateAutomationProjectWorkflowMutationVariables = Exact<{
  projectId: string | number;
  definition?: string | null | undefined;
  permissionExpression?: string | null | undefined;
}>;


export type CreateAutomationProjectWorkflowMutation = { createAutomationProjectWorkflow: string };

export type UpdateAutomationProjectWorkflowMutationVariables = Exact<{
  workflowUuid: string | number;
  label: string;
  description?: string | null | undefined;
}>;


export type UpdateAutomationProjectWorkflowMutation = { updateAutomationProjectWorkflow: boolean };

export type UpdateAutomationProjectWorkflowMultipleCopiesAllowedMutationVariables = Exact<{
  workflowUuid: string | number;
  multipleCopiesAllowed: boolean;
}>;


export type UpdateAutomationProjectWorkflowMultipleCopiesAllowedMutation = { updateAutomationProjectWorkflowMultipleCopiesAllowed: boolean };

export type UpdateAutomationProjectWorkflowReferencesAllowedMutationVariables = Exact<{
  workflowUuid: string | number;
  referencesAllowed: boolean;
}>;


export type UpdateAutomationProjectWorkflowReferencesAllowedMutation = { updateAutomationProjectWorkflowReferencesAllowed: boolean };

export type UpdateAutomationProjectWorkflowPermissionExpressionMutationVariables = Exact<{
  workflowUuid: string | number;
  permissionExpression?: string | null | undefined;
}>;


export type UpdateAutomationProjectWorkflowPermissionExpressionMutation = { updateAutomationProjectWorkflowPermissionExpression: boolean };

export type DeleteAutomationProjectWorkflowMutationVariables = Exact<{
  workflowUuid: string | number;
}>;


export type DeleteAutomationProjectWorkflowMutation = { deleteAutomationProjectWorkflow: boolean };

export type PublishAutomationProjectMutationVariables = Exact<{
  id: string | number;
  description?: string | null | undefined;
}>;


export type PublishAutomationProjectMutation = { publishAutomationProject: boolean };

export type ChangeAutomationProjectConfigurationConnectedUserVersionMutationVariables = Exact<{
  sourceId: string | number;
  connectedUserId: string | number;
  projectVersion: number;
  targetId?: string | number | null | undefined;
  workflowInputs?: Array<Types.ConfigurationMoveWorkflowInputs> | Types.ConfigurationMoveWorkflowInputs | null | undefined;
}>;


export type ChangeAutomationProjectConfigurationConnectedUserVersionMutation = { changeAutomationProjectConfigurationConnectedUserVersion: { movedConnectedUserIds: Array<string>, needsAttentionConnectedUserIds: Array<string>, skipped: Array<{ connectedUserId: string, reason: string, workflowLabels: Array<string> }> } };

export type ConnectedUserCatalogWorkflowCopiesQueryVariables = Exact<{
  automationUuids: Array<string | number> | string | number;
  environmentId: string | number;
}>;


export type ConnectedUserCatalogWorkflowCopiesQuery = { connectedUserCatalogWorkflowCopies: Array<{ copiedFromWorkflowUuid: string, workflowUuid: string, externalUserId: string, connectedUserName: string | null, connectedUserEmail: string | null, enabled: boolean }> };

export type ConnectedUserCodeWorkflowReferencesQueryVariables = Exact<{
  automationUuids: Array<string | number> | string | number;
  environmentId: string | number;
}>;


export type ConnectedUserCodeWorkflowReferencesQuery = { connectedUserCodeWorkflowReferences: Array<{ automationUuid: string, externalUserId: string, environment: string, enabled: boolean, dangling: boolean, danglingReason: string | null }> };

export type ConnectedUserMcpServersQueryVariables = Exact<{
  connectedUserId: string | number;
}>;


export type ConnectedUserMcpServersQuery = { connectedUserMcpServers: Array<{ id: string, name: string, enabled: boolean, environmentId: string, lastModifiedDate: string | null, tools: Array<{ id: string, componentName: string, componentVersion: number, integrationInstanceId: string, name: string, enabled: boolean }>, workflows: Array<{ id: string, integrationInstanceId: string, componentName: string, integrationVersion: number, workflowId: string, name: string, description: string | null, enabled: boolean, lastExecutionDate: string | null }>, automations: Array<{ id: string, connectedUserProjectWorkflowId: string, automationName: string, workflowUuid: string, name: string, description: string | null, enabled: boolean, available: boolean, lastExecutionDate: string | null }> }> };

export type ConnectedUserProjectWorkflowReferenceValuesQueryVariables = Exact<{
  id: string | number;
}>;


export type ConnectedUserProjectWorkflowReferenceValuesQuery = { connectedUserProjectWorkflowReferenceValues: { inputs: any, connections: Array<{ componentName: string, connectionId: string }> } };

export type ConnectedUserProjectsQueryVariables = Exact<{
  connectedUserId?: string | number | null | undefined;
  environmentId?: string | number | null | undefined;
}>;


export type ConnectedUserProjectsQuery = { connectedUserProjects: Array<{ id: string, environmentId: string, lastExecutionDate: string | null, projectId: string, projectVersion: number | null, connectedUser: { id: string, environmentId: string, externalId: string }, connectedUserProjectWorkflows: Array<{ id: string, attentionReason: string | null, automationUuid: string | null, connectedUserId: string, copiedFromWorkflowUuid: string | null, enabled: boolean, lastExecutionDate: string | null, projectId: string, provisionedBy: string | null, staticWebhookUrl: string | null, toolOnly: boolean, workflowUuid: string, workflowVersion: number | null, workflow: { id: string, label: string, triggers: Array<{ name: string, type: string, parameters: any }> } }>, automationProjectConfigurations: Array<{ projectId: string, configurationId: string, configurationName: string, configurationProjectVersion: number, configurationEnabled: boolean, enabled: boolean }> }> };

export type ConnectedUserTriggerSubscriptionsQueryVariables = Exact<{
  connectedUserId: string | number;
}>;


export type ConnectedUserTriggerSubscriptionsQuery = { connectedUserTriggerSubscriptions: Array<{ componentName: string, componentVersion: number, createdDate: any, errorCode: string | null, errorMessage: string | null, externalId: string | null, id: string, lastDeliveryError: string | null, lastDeliveryStatus: string | null, lastEventDate: any, name: string | null, staticWebhookUrl: string | null, status: Types.TriggerSubscriptionStatus, triggerName: string, webhookUrl: string | null }> };

export type CreateAutomationProjectConfigurationMutationVariables = Exact<{
  projectId: string | number;
  environmentId: string | number;
  name: string;
  permissionExpression?: string | null | undefined;
  projectVersion: number;
  enabled: boolean;
  automationHubVisible: boolean;
}>;


export type CreateAutomationProjectConfigurationMutation = { createAutomationProjectConfiguration: string };

export type CreateEmbeddedApiKeyMutationVariables = Exact<{
  input: Types.CreateEmbeddedApiKeyInput;
}>;


export type CreateEmbeddedApiKeyMutation = { createEmbeddedApiKey: string | null };

export type CreateEmbeddedMcpComponentMutationVariables = Exact<{
  input: Types.EmbeddedMcpComponentWithToolsInput;
  integrationId: string | number;
}>;


export type CreateEmbeddedMcpComponentMutation = { createEmbeddedMcpComponent: { id: string, componentName: string, componentVersion: number, title: string | null, mcpServerId: string, connectionId: string | null, createdBy: string | null, createdDate: any, integrationId: string | null, lastModifiedBy: string | null, lastModifiedDate: any, version: number | null } | null };

export type CreateEmbeddedMcpServerMutationVariables = Exact<{
  input: Types.CreateEmbeddedMcpServerInput;
}>;


export type CreateEmbeddedMcpServerMutation = { createEmbeddedMcpServer: { enabled: boolean, environmentId: string, id: string, name: string, type: Types.PlatformType } | null };

export type CreateMcpAutomationProjectConfigurationMutationVariables = Exact<{
  input: Types.CreateMcpAutomationProjectConfigurationInput;
}>;


export type CreateMcpAutomationProjectConfigurationMutation = { createMcpAutomationProjectConfiguration: { id: string, mcpServerId: string, automationProjectConfigurationId: string, automationProjectConfigurationName: string, automationProjectConfigurationEnabled: boolean, projectId: string, projectVersion: number, workflows: Array<{ id: string, workflowUuid: string, label: string | null, parameters: any, enabled: boolean, available: boolean }> } };

export type CreateMcpIntegrationInstanceConfigurationMutationVariables = Exact<{
  input: Types.CreateMcpIntegrationInstanceConfigurationInput;
}>;


export type CreateMcpIntegrationInstanceConfigurationMutation = { createMcpIntegrationInstanceConfiguration: { id: string, integrationInstanceConfigurationId: string, mcpServerId: string } | null };

export type DeleteAutomationProjectConfigurationMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteAutomationProjectConfigurationMutation = { deleteAutomationProjectConfiguration: boolean };

export type DeleteConnectedUserMcpServerMutationVariables = Exact<{
  connectedUserId: string | number;
  mcpServerId: string | number;
}>;


export type DeleteConnectedUserMcpServerMutation = { deleteConnectedUserMcpServer: boolean | null };

export type DeleteConnectedUserProjectWorkflowMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteConnectedUserProjectWorkflowMutation = { deleteConnectedUserProjectWorkflow: boolean | null };

export type DeleteEmbeddedApiKeyMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteEmbeddedApiKeyMutation = { deleteEmbeddedApiKey: boolean | null };

export type DeleteEmbeddedMcpComponentMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteEmbeddedMcpComponentMutation = { deleteEmbeddedMcpComponent: boolean | null };

export type DeleteEmbeddedMcpServerMutationVariables = Exact<{
  mcpServerId: string | number;
}>;


export type DeleteEmbeddedMcpServerMutation = { deleteEmbeddedMcpServer: boolean | null };

export type DeleteEmbeddedMcpToolMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteEmbeddedMcpToolMutation = { deleteEmbeddedMcpTool: boolean | null };

export type DeleteMcpAutomationProjectConfigurationMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteMcpAutomationProjectConfigurationMutation = { deleteMcpAutomationProjectConfiguration: boolean | null };

export type DeleteMcpAutomationProjectConfigurationWorkflowMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteMcpAutomationProjectConfigurationWorkflowMutation = { deleteMcpAutomationProjectConfigurationWorkflow: boolean | null };

export type DeleteMcpIntegrationInstanceConfigurationMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteMcpIntegrationInstanceConfigurationMutation = { deleteMcpIntegrationInstanceConfiguration: boolean | null };

export type DeleteMcpIntegrationInstanceConfigurationWorkflowMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteMcpIntegrationInstanceConfigurationWorkflowMutation = { deleteMcpIntegrationInstanceConfigurationWorkflow: boolean | null };

export type DeleteTriggerSubscriptionMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteTriggerSubscriptionMutation = { deleteTriggerSubscription: boolean | null };

export type DuplicateAutomationProjectMutationVariables = Exact<{
  id: string | number;
}>;


export type DuplicateAutomationProjectMutation = { duplicateAutomationProject: string };

export type DuplicateAutomationProjectWorkflowMutationVariables = Exact<{
  workflowUuid: string | number;
}>;


export type DuplicateAutomationProjectWorkflowMutation = { duplicateAutomationProjectWorkflow: string };

export type EmbeddedApiKeysQueryVariables = Exact<{
  environmentId: string | number;
}>;


export type EmbeddedApiKeysQuery = { embeddedApiKeys: Array<{ id: string | null, name: string | null, secretKey: string | null, lastUsedDate: any, createdBy: string | null, createdDate: any, lastModifiedBy: string | null, lastModifiedDate: any } | null> | null };

export type EmbeddedGettingStartedQueryVariables = Exact<{ [key: string]: never; }>;


export type EmbeddedGettingStartedQuery = { embeddedGettingStarted: { apiBaseUrl: string | null, apiKeyCreated: boolean, completed: boolean, componentName: string | null, componentVersion: number | null, firstCallMade: boolean, integrationConfigurationCreated: boolean, integrationConfigurationEnabled: boolean, integrationCreated: boolean, integrationHasWorkflows: boolean, integrationId: any, integrationInstanceConfigurationId: any, integrationPublished: boolean, testUserAdded: boolean, testUserConnected: boolean, testUserExternalId: string | null, testUserId: any, lastFailedCall: { createdDate: any, errorMessage: string | null, status: string } | null } };

export type EmbeddedGettingStartedCompletedQueryVariables = Exact<{ [key: string]: never; }>;


export type EmbeddedGettingStartedCompletedQuery = { embeddedGettingStartedCompleted: boolean };

export type EmbeddedMcpComponentsByServerIdQueryVariables = Exact<{
  mcpServerId: string | number;
}>;


export type EmbeddedMcpComponentsByServerIdQuery = { embeddedMcpComponentsByServerId: Array<{ id: string, componentName: string, componentVersion: number, title: string | null, connectionId: string | null, integrationId: string | null, lastModifiedDate: any, mcpServerId: string, version: number | null, mcpTools: Array<{ id: string, enabled: boolean, mcpComponentId: string, name: string, parameters: any, title: string | null, version: number | null } | null> | null } | null> | null };

export type EmbeddedMcpServerTagsQueryVariables = Exact<{ [key: string]: never; }>;


export type EmbeddedMcpServerTagsQuery = { embeddedMcpServerTags: Array<{ id: string, name: string } | null> | null };

export type EmbeddedMcpServersQueryVariables = Exact<{ [key: string]: never; }>;


export type EmbeddedMcpServersQuery = { embeddedMcpServers: Array<{ id: string, enabled: boolean, environmentId: string, lastModifiedDate: any, name: string, type: Types.PlatformType, url: string, mcpComponents: Array<{ componentName: string, componentVersion: number, connectionId: string | null, id: string, lastModifiedDate: any, mcpServerId: string, title: string | null, mcpTools: Array<{ id: string, mcpComponentId: string, name: string, title: string | null, parameters: any } | null> | null } | null> | null, tags: Array<{ id: string, name: string } | null> | null } | null> | null };

export type EmbeddedMcpToolsByComponentIdQueryVariables = Exact<{
  mcpComponentId: string | number;
}>;


export type EmbeddedMcpToolsByComponentIdQuery = { embeddedMcpToolsByComponentId: Array<{ id: string, enabled: boolean, name: string, title: string | null, mcpComponentId: string, parameters: any, version: number | null } | null> | null };

export type EmbeddedUsersQueryVariables = Exact<{ [key: string]: never; }>;


export type EmbeddedUsersQuery = { embeddedUsers: Array<{ id: string | null, userId: string, embeddedRole: Types.WorkspaceRole | null, customRoleId: string | null, inherited: boolean, createdDate: string | null, environment: Types.EnvironmentEnum | null, user: { email: string, firstName: string | null, lastName: string | null } | null }> };

export type EnableAutomationProjectConfigurationMutationVariables = Exact<{
  id: string | number;
  enable: boolean;
}>;


export type EnableAutomationProjectConfigurationMutation = { enableAutomationProjectConfiguration: boolean };

export type EnableAutomationProjectConfigurationWorkflowMutationVariables = Exact<{
  id: string | number;
  workflowUuid: string | number;
  enable: boolean;
}>;


export type EnableAutomationProjectConfigurationWorkflowMutation = { enableAutomationProjectConfigurationWorkflow: boolean };

export type EnableConnectedUserAutomationProjectConfigurationMutationVariables = Exact<{
  connectedUserId: string | number;
  projectId: string | number;
  enable: boolean;
}>;


export type EnableConnectedUserAutomationProjectConfigurationMutation = { enableConnectedUserAutomationProjectConfiguration: boolean };

export type EnableConnectedUserMcpAutomationMutationVariables = Exact<{
  connectedUserId: string | number;
  id: string | number;
  enable: boolean;
}>;


export type EnableConnectedUserMcpAutomationMutation = { enableConnectedUserMcpAutomation: { id: string, enabled: boolean } | null };

export type EnableConnectedUserMcpServerMutationVariables = Exact<{
  connectedUserId: string | number;
  mcpServerId: string | number;
  enable: boolean;
}>;


export type EnableConnectedUserMcpServerMutation = { enableConnectedUserMcpServer: boolean | null };

export type EnableConnectedUserMcpToolMutationVariables = Exact<{
  id: string | number;
  enable: boolean;
}>;


export type EnableConnectedUserMcpToolMutation = { enableConnectedUserMcpTool: boolean | null };

export type EnableConnectedUserMcpWorkflowMutationVariables = Exact<{
  id: string | number;
  enable: boolean;
}>;


export type EnableConnectedUserMcpWorkflowMutation = { enableConnectedUserMcpWorkflow: boolean | null };

export type EnableConnectedUserProjectWorkflowMutationVariables = Exact<{
  id: string | number;
  enable: boolean;
}>;


export type EnableConnectedUserProjectWorkflowMutation = { enableConnectedUserProjectWorkflow: boolean | null };

export type EnableTriggerSubscriptionMutationVariables = Exact<{
  id: string | number;
  enable: boolean;
}>;


export type EnableTriggerSubscriptionMutation = { enableTriggerSubscription: boolean | null };

export type IntegrationConnectionWorkflowsQueryVariables = Exact<{
  connectionId: string | number;
}>;


export type IntegrationConnectionWorkflowsQuery = { integrationConnectionWorkflows: Array<{ id: string, parentId: string, parentName: string, parentType: Types.IntegrationConnectionWorkflowParentType, parentVersion: number, usage: Types.IntegrationConnectionWorkflowUsage, workflowId: string, workflowName: string, workflowUuid: string | null }> };

export type IntegrationVersionWorkflowChangeQueryVariables = Exact<{
  integrationId: string | number;
  integrationVersion: number;
  workflowUuid: string;
}>;


export type IntegrationVersionWorkflowChangeQuery = { integrationVersionWorkflowChange: { workflowUuid: string, label: string | null, changeType: Types.WorkflowChangeType, baseVersion: number | null, version: number, oldDefinition: string | null, newDefinition: string | null, changes: Array<{ kind: Types.WorkflowNodeChangeKind, target: Types.WorkflowNodeChangeTarget, name: string | null, type: string | null, label: string | null, parentPath: string | null, valueChanges: Array<{ path: string, oldValue: string | null, newValue: string | null }> }> } };

export type IntegrationVersionWorkflowChangesQueryVariables = Exact<{
  integrationId: string | number;
  integrationVersion: number;
}>;


export type IntegrationVersionWorkflowChangesQuery = { integrationVersionWorkflowChanges: { baseVersion: number | null, version: number, workflows: Array<{ workflowUuid: string, label: string | null, changeType: Types.WorkflowChangeType, changeCount: number }> } };

export type IntegrationWorkflowsQueryVariables = Exact<{ [key: string]: never; }>;


export type IntegrationWorkflowsQuery = { integrationWorkflows: Array<{ id: string, label: string, description: string | null, integrationWorkflowId: string, workflowUuid: string | null, workflowTaskComponentNames: Array<string>, workflowTriggerComponentNames: Array<string>, createdBy: string | null, createdDate: any, lastModifiedBy: string | null, lastModifiedDate: any }> };

export type IntegrationWorkflowsByIntegrationIdQueryVariables = Exact<{
  integrationId: string | number;
}>;


export type IntegrationWorkflowsByIntegrationIdQuery = { integrationWorkflowsByIntegrationId: Array<{ id: string, label: string, description: string | null, integrationWorkflowId: string, workflowUuid: string | null, permissionExpression: string | null, workflowTaskComponentNames: Array<string>, workflowTriggerComponentNames: Array<string>, createdBy: string | null, createdDate: any, lastModifiedBy: string | null, lastModifiedDate: any }> };

export type McpAutomationProjectConfigurationToolWorkflowUuidsQueryVariables = Exact<{
  automationProjectConfigurationId: string | number;
}>;


export type McpAutomationProjectConfigurationToolWorkflowUuidsQuery = { mcpAutomationProjectConfigurationToolWorkflowUuids: Array<string> };

export type McpAutomationProjectConfigurationWorkflowPropertiesQueryVariables = Exact<{
  mcpAutomationProjectConfigurationWorkflowId: string | number;
}>;


export type McpAutomationProjectConfigurationWorkflowPropertiesQuery = { mcpAutomationProjectConfigurationWorkflowProperties: Array<
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any }
    | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, maxLength: number | null, minLength: number | null, placeholder: string | null, regex: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
   | null> | null };

export type McpAutomationProjectConfigurationsByServerIdQueryVariables = Exact<{
  mcpServerId: string | number;
}>;


export type McpAutomationProjectConfigurationsByServerIdQuery = { mcpAutomationProjectConfigurationsByServerId: Array<{ id: string, mcpServerId: string, automationProjectConfigurationId: string, automationProjectConfigurationName: string, automationProjectConfigurationEnabled: boolean, projectId: string, projectName: string, projectVersion: number, workflows: Array<{ id: string, workflowUuid: string, workflowId: string | null, label: string | null, parameters: any, enabled: boolean, available: boolean }> }> };

export type McpComponentDefinitionsQueryVariables = Exact<{ [key: string]: never; }>;


export type McpComponentDefinitionsQuery = { mcpComponentDefinitions: Array<{ clusterElementsCount: any, description: string | null, icon: string | null, name: string, title: string | null, version: number | null }> };

export type McpComponentIntegrationsQueryVariables = Exact<{ [key: string]: never; }>;


export type McpComponentIntegrationsQuery = { mcpComponentIntegrations: Array<{ componentName: string, id: string, name: string }> };

export type McpIntegrationInstanceConfigurationWorkflowPropertiesQueryVariables = Exact<{
  mcpIntegrationInstanceConfigurationWorkflowId: string | number;
}>;


export type McpIntegrationInstanceConfigurationWorkflowPropertiesQuery = { mcpIntegrationInstanceConfigurationWorkflowProperties: Array<
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null, items: Array<
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any }
        | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
      > | null }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any, properties: Array<
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any }
        | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
      > | null }
    | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, maxLength: number | null, minLength: number | null, placeholder: string | null, regex: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
   | null> | null };

export type McpIntegrationInstanceConfigurationsQueryVariables = Exact<{ [key: string]: never; }>;


export type McpIntegrationInstanceConfigurationsQuery = { mcpIntegrationInstanceConfigurations: Array<{ id: string, integrationInstanceConfigurationId: string, mcpServerId: string, integration: { id: string, name: string } | null, mcpIntegrationInstanceConfigurationWorkflows: Array<{ integrationInstanceConfigurationWorkflow: { workflowId: string } | null } | null> | null } | null> | null };

export type McpIntegrationInstanceConfigurationsByServerIdQueryVariables = Exact<{
  mcpServerId?: string | number | null | undefined;
}>;


export type McpIntegrationInstanceConfigurationsByServerIdQuery = { mcpIntegrationInstanceConfigurationsByServerId: Array<{ id: string, integrationInstanceConfigurationId: string, integrationInstanceConfigurationName: string | null, integrationVersion: number | null, lastModifiedDate: any, mcpServerId: string, integration: { componentName: string, id: string, name: string } | null, mcpIntegrationInstanceConfigurationWorkflows: Array<{ id: string, enabled: boolean, integrationInstanceConfigurationWorkflowId: any, mcpIntegrationInstanceConfigurationId: any, parameters: any, integrationInstanceConfigurationWorkflow: { id: string, enabled: boolean, inputs: any, integrationInstanceConfigurationId: string, version: number, workflowId: string, connections: Array<{ connectionId: string | null, workflowConnectionKey: string, workflowNodeName: string }> } | null, workflow: { id: string, label: string } | null } | null> | null } | null> | null };

export type MoveAutomationProjectConfigurationConnectedUsersMutationVariables = Exact<{
  sourceId: string | number;
  targetId: string | number;
  connectedUserIds: Array<string | number> | string | number;
  workflowInputs?: Array<Types.ConfigurationMoveWorkflowInputs> | Types.ConfigurationMoveWorkflowInputs | null | undefined;
}>;


export type MoveAutomationProjectConfigurationConnectedUsersMutation = { moveAutomationProjectConfigurationConnectedUsers: { movedConnectedUserIds: Array<string>, needsAttentionConnectedUserIds: Array<string>, skipped: Array<{ connectedUserId: string, reason: string, workflowLabels: Array<string> }> } };

export type MyEmbeddedScopesQueryVariables = Exact<{
  environment?: Types.EnvironmentEnum | null | undefined;
}>;


export type MyEmbeddedScopesQuery = { myEmbeddedScopes: Array<string> };

export type ProvisionConnectedUserMcpServerMutationVariables = Exact<{
  connectedUserId: string | number;
  mcpServerId: string | number;
}>;


export type ProvisionConnectedUserMcpServerMutation = { provisionConnectedUserMcpServer: boolean | null };

export type ProvisionConnectedUserProjectWorkflowsMutationVariables = Exact<{
  connectedUserId: string | number;
  configurationId: string | number;
  workflows: Array<Types.ProvisionConnectedUserProjectWorkflowInput> | Types.ProvisionConnectedUserProjectWorkflowInput;
}>;


export type ProvisionConnectedUserProjectWorkflowsMutation = { provisionConnectedUserProjectWorkflows: boolean | null };

export type ProvisionableConnectedUserMcpServersQueryVariables = Exact<{
  connectedUserId: string | number;
}>;


export type ProvisionableConnectedUserMcpServersQuery = { provisionableConnectedUserMcpServers: Array<{ id: string, name: string, provisioned: boolean, coveredComponentNames: Array<string>, missingComponentNames: Array<string>, coveredAutomationNames: Array<string>, missingAutomationNames: Array<string> }> };

export type ProvisionableConnectedUserProjectsQueryVariables = Exact<{
  connectedUserId: string | number;
}>;


export type ProvisionableConnectedUserProjectsQuery = { provisionableConnectedUserProjects: Array<{ projectId: string, name: string, projectVersion: number, assignedConfigurationId: string | null, workflows: Array<{ workflowUuid: string, label: string | null, provisioned: boolean, dangling: boolean, inputs: Array<{ name: string, label: string | null, type: string | null, required: boolean }> }>, configurations: Array<{ id: string, name: string, projectVersion: number, selfServe: boolean, workflows: Array<{ workflowUuid: string, label: string | null, provisioned: boolean, dangling: boolean, inputs: Array<{ name: string, label: string | null, type: string | null, required: boolean }>, components: Array<{ name: string, title: string | null, icon: string | null }> }> }> }> };

export type RemoveEmbeddedUserMutationVariables = Exact<{
  userId: string | number;
}>;


export type RemoveEmbeddedUserMutation = { removeEmbeddedUser: boolean };

export type RemoveEmbeddedUserEnvironmentRoleMutationVariables = Exact<{
  userId: string | number;
  environment: Types.EnvironmentEnum;
}>;


export type RemoveEmbeddedUserEnvironmentRoleMutation = { removeEmbeddedUserEnvironmentRole: boolean };

export type RestoreAutomationProjectVersionMutationVariables = Exact<{
  id: string | number;
  projectVersion: number;
}>;


export type RestoreAutomationProjectVersionMutation = { restoreAutomationProjectVersion: boolean };

export type RotateTriggerSubscriptionWebhookSecretMutationVariables = Exact<{
  environmentId: string | number;
}>;


export type RotateTriggerSubscriptionWebhookSecretMutation = { rotateTriggerSubscriptionWebhookSecret: { signingSecret: string | null, webhookUrl: string | null } };

export type SendTriggerSubscriptionTestEventMutationVariables = Exact<{
  environmentId: string | number;
}>;


export type SendTriggerSubscriptionTestEventMutation = { sendTriggerSubscriptionTestEvent: { error: string | null, statusCode: number | null, success: boolean } };

export type SetEmbeddedUserEnvironmentRoleMutationVariables = Exact<{
  userId: string | number;
  environment: Types.EnvironmentEnum;
  role: Types.WorkspaceRole;
}>;


export type SetEmbeddedUserEnvironmentRoleMutation = { setEmbeddedUserEnvironmentRole: { id: string | null, userId: string, embeddedRole: Types.WorkspaceRole | null, customRoleId: string | null, environment: Types.EnvironmentEnum | null } };

export type ToolEligibleAutomationProjectConfigurationWorkflowPropertiesQueryVariables = Exact<{
  automationProjectConfigurationId: string | number;
  workflowUuid: string;
}>;


export type ToolEligibleAutomationProjectConfigurationWorkflowPropertiesQuery = { toolEligibleAutomationProjectConfigurationWorkflowProperties: Array<
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null, items: Array<
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any }
        | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
      > | null }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any, properties: Array<
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any }
        | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
      > | null }
    | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, maxLength: number | null, minLength: number | null, placeholder: string | null, regex: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
   | null> | null };

export type ToolEligibleIntegrationInstanceConfigurationWorkflowPropertiesQueryVariables = Exact<{
  integrationInstanceConfigurationId: string | number;
  workflowId: string;
}>;


export type ToolEligibleIntegrationInstanceConfigurationWorkflowPropertiesQuery = { toolEligibleIntegrationInstanceConfigurationWorkflowProperties: Array<
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null, items: Array<
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any }
        | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
      > | null }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any, properties: Array<
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any }
        | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
      > | null }
    | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, maxLength: number | null, minLength: number | null, placeholder: string | null, regex: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
   | null> | null };

export type ToolEligibleIntegrationInstanceConfigurationWorkflowsQueryVariables = Exact<{
  integrationInstanceConfigurationId: string | number;
}>;


export type ToolEligibleIntegrationInstanceConfigurationWorkflowsQuery = { toolEligibleIntegrationInstanceConfigurationWorkflows: Array<{ id: string, integrationWorkflowId: string, label: string }> };

export type ToolEligibleIntegrationVersionWorkflowsQueryVariables = Exact<{
  integrationId: string | number;
  integrationVersion: number;
}>;


export type ToolEligibleIntegrationVersionWorkflowsQuery = { toolEligibleIntegrationVersionWorkflows: Array<{ id: string, integrationWorkflowId: string, label: string }> };

export type TriggerSubscriptionComponentNamesQueryVariables = Exact<{
  environmentId: string | number;
}>;


export type TriggerSubscriptionComponentNamesQuery = { triggerSubscriptionComponentNames: Array<string> };

export type TriggerSubscriptionWebhookSettingsQueryVariables = Exact<{
  environmentId: string | number;
}>;


export type TriggerSubscriptionWebhookSettingsQuery = { triggerSubscriptionWebhookSettings: { signingSecret: string | null, webhookUrl: string | null } };

export type TriggerSubscriptionsQueryVariables = Exact<{
  environmentId: string | number;
  connectedUserId?: string | number | null | undefined;
  componentName?: string | null | undefined;
  status?: Types.TriggerSubscriptionStatus | null | undefined;
  pageNumber?: number | null | undefined;
}>;


export type TriggerSubscriptionsQuery = { triggerSubscriptions: { number: number, size: number, totalElements: number, totalPages: number, content: Array<{ connectedUser: { email: string | null, externalId: string, id: string, name: string | null } | null, triggerSubscription: { componentName: string, componentVersion: number, createdDate: any, errorCode: string | null, errorMessage: string | null, externalId: string | null, id: string, lastDeliveryError: string | null, lastDeliveryStatus: string | null, lastEventDate: any, name: string | null, staticWebhookUrl: string | null, status: Types.TriggerSubscriptionStatus, triggerName: string, webhookUrl: string | null } }> } };

export type UpdateAutomationProjectConfigurationMutationVariables = Exact<{
  id: string | number;
  name: string;
  permissionExpression?: string | null | undefined;
  projectVersion: number;
  enabled: boolean;
  automationHubVisible: boolean;
}>;


export type UpdateAutomationProjectConfigurationMutation = { updateAutomationProjectConfiguration: boolean };

export type UpdateAutomationProjectConfigurationWorkflowMutationVariables = Exact<{
  id: string | number;
  workflowUuid: string | number;
  providedConnections?: any;
  providedInputs?: any;
}>;


export type UpdateAutomationProjectConfigurationWorkflowMutation = { updateAutomationProjectConfigurationWorkflow: boolean };

export type UpdateEmbeddedApiKeyMutationVariables = Exact<{
  input: Types.UpdateEmbeddedApiKeyInput;
}>;


export type UpdateEmbeddedApiKeyMutation = { updateEmbeddedApiKey: { id: string | null, name: string | null } | null };

export type UpdateEmbeddedMcpComponentMutationVariables = Exact<{
  id: string | number;
  input: Types.EmbeddedMcpComponentWithToolsInput;
  integrationId?: string | number | null | undefined;
}>;


export type UpdateEmbeddedMcpComponentMutation = { updateEmbeddedMcpComponent: { id: string, componentName: string, componentVersion: number, title: string | null, mcpServerId: string, connectionId: string | null, createdBy: string | null, createdDate: any, integrationId: string | null, lastModifiedBy: string | null, lastModifiedDate: any, version: number | null } | null };

export type UpdateEmbeddedMcpServerMutationVariables = Exact<{
  id: string | number;
  input: Types.EmbeddedMcpServerUpdateInput;
}>;


export type UpdateEmbeddedMcpServerMutation = { updateEmbeddedMcpServer: { id: string, name: string, enabled: boolean } | null };

export type UpdateEmbeddedMcpServerTagsMutationVariables = Exact<{
  id: string | number;
  tags: Array<Types.TagInput> | Types.TagInput;
}>;


export type UpdateEmbeddedMcpServerTagsMutation = { updateEmbeddedMcpServerTags: Array<{ id: string } | null> | null };

export type UpdateEmbeddedMcpServerUrlMutationVariables = Exact<{
  id: string | number;
}>;


export type UpdateEmbeddedMcpServerUrlMutation = { updateEmbeddedMcpServerUrl: { id: string, url: string } | null };

export type UpdateEmbeddedMcpToolMutationVariables = Exact<{
  id: string | number;
  input: Types.McpToolInput;
}>;


export type UpdateEmbeddedMcpToolMutation = { updateEmbeddedMcpTool: { id: string, name: string, mcpComponentId: string, parameters: any, version: number | null } | null };

export type UpdateEmbeddedMcpToolEnabledMutationVariables = Exact<{
  id: string | number;
  enabled: boolean;
}>;


export type UpdateEmbeddedMcpToolEnabledMutation = { updateEmbeddedMcpToolEnabled: { id: string, enabled: boolean } | null };

export type UpdateEmbeddedUserRoleMutationVariables = Exact<{
  userId: string | number;
  role: Types.WorkspaceRole;
}>;


export type UpdateEmbeddedUserRoleMutation = { updateEmbeddedUserRole: { id: string | null, embeddedRole: Types.WorkspaceRole | null } };

export type UpdateIntegrationWorkflowPermissionExpressionMutationVariables = Exact<{
  integrationWorkflowId: string | number;
  permissionExpression?: string | null | undefined;
}>;


export type UpdateIntegrationWorkflowPermissionExpressionMutation = { updateIntegrationWorkflowPermissionExpression: { id: string, permissionExpression: string | null } | null };

export type UpdateMcpAutomationProjectConfigurationMutationVariables = Exact<{
  id: string | number;
  input: Types.UpdateMcpAutomationProjectConfigurationInput;
}>;


export type UpdateMcpAutomationProjectConfigurationMutation = { updateMcpAutomationProjectConfiguration: { id: string, mcpServerId: string, automationProjectConfigurationId: string, automationProjectConfigurationName: string, automationProjectConfigurationEnabled: boolean, projectId: string, projectVersion: number, workflows: Array<{ id: string, workflowUuid: string, label: string | null, parameters: any, enabled: boolean, available: boolean }> } };

export type UpdateMcpAutomationProjectConfigurationWorkflowEnabledMutationVariables = Exact<{
  id: string | number;
  enabled: boolean;
}>;


export type UpdateMcpAutomationProjectConfigurationWorkflowEnabledMutation = { updateMcpAutomationProjectConfigurationWorkflowEnabled: { id: string, enabled: boolean, available: boolean } };

export type UpdateMcpAutomationProjectConfigurationWorkflowParametersMutationVariables = Exact<{
  id: string | number;
  parameters: any;
}>;


export type UpdateMcpAutomationProjectConfigurationWorkflowParametersMutation = { updateMcpAutomationProjectConfigurationWorkflowParameters: { id: string, parameters: any } };

export type UpdateMcpIntegrationInstanceConfigurationMutationVariables = Exact<{
  id: string | number;
  input: Types.UpdateMcpIntegrationInstanceConfigurationInput;
}>;


export type UpdateMcpIntegrationInstanceConfigurationMutation = { updateMcpIntegrationInstanceConfiguration: { id: string, integrationInstanceConfigurationId: string, mcpServerId: string } | null };

export type UpdateMcpIntegrationInstanceConfigurationWorkflowMutationVariables = Exact<{
  id: string | number;
  input: Types.McpIntegrationInstanceConfigurationWorkflowUpdateInput;
}>;


export type UpdateMcpIntegrationInstanceConfigurationWorkflowMutation = { updateMcpIntegrationInstanceConfigurationWorkflow: { id: string, enabled: boolean, mcpIntegrationInstanceConfigurationId: any, integrationInstanceConfigurationWorkflowId: any, parameters: any } | null };

export type UpdateTriggerSubscriptionWebhookUrlMutationVariables = Exact<{
  environmentId: string | number;
  webhookUrl: string;
}>;


export type UpdateTriggerSubscriptionWebhookUrlMutation = { updateTriggerSubscriptionWebhookUrl: { signingSecret: string | null, webhookUrl: string | null } };

export type UpgradeAutomationProjectConfigurationConnectedUsersMutationVariables = Exact<{
  targetId: string | number;
  connectedUserIds: Array<string | number> | string | number;
  workflowInputs?: Array<Types.ConfigurationMoveWorkflowInputs> | Types.ConfigurationMoveWorkflowInputs | null | undefined;
}>;


export type UpgradeAutomationProjectConfigurationConnectedUsersMutation = { upgradeAutomationProjectConfigurationConnectedUsers: { movedConnectedUserIds: Array<string>, needsAttentionConnectedUserIds: Array<string>, skipped: Array<{ connectedUserId: string, reason: string, workflowLabels: Array<string> }> } };

export type EmbeddedSearchQueryVariables = Exact<{
  query: string;
  limit?: number | null | undefined;
  types?: Array<Types.EmbeddedSearchAssetType> | Types.EmbeddedSearchAssetType | null | undefined;
  environmentId?: string | number | null | undefined;
}>;


export type EmbeddedSearchQuery = { embeddedSearch: Array<
    | { projectId: string, projectName: string, id: string, name: string, description: string | null, type: Types.EmbeddedSearchAssetType }
    | { id: string, name: string, description: string | null, type: Types.EmbeddedSearchAssetType }
    | { codeWorkflow: boolean, projectId: string, projectName: string, workflowUuid: string, id: string, name: string, description: string | null, type: Types.EmbeddedSearchAssetType }
    | { id: string, name: string, description: string | null, type: Types.EmbeddedSearchAssetType }
    | { id: string, name: string, description: string | null, type: Types.EmbeddedSearchAssetType }
    | { id: string, name: string, description: string | null, type: Types.EmbeddedSearchAssetType }
    | { integrationId: string, id: string, name: string, description: string | null, type: Types.EmbeddedSearchAssetType }
    | { id: string, name: string, description: string | null, type: Types.EmbeddedSearchAssetType }
    | { codeWorkflow: boolean, integrationId: string, integrationName: string, id: string, name: string, description: string | null, type: Types.EmbeddedSearchAssetType }
  > };

export type ExternalInvocationLogsQueryVariables = Exact<{
  type: Types.PlatformType;
  environmentId?: string | number | null | undefined;
  source?: string | null | undefined;
  status?: string | null | undefined;
  mcpServerId?: any;
  a2aServerId?: any;
  connectedUserId?: any;
  integrationInstanceId?: any;
  appId?: any;
  fromDate?: any;
  toDate?: any;
  page?: number | null | undefined;
}>;


export type ExternalInvocationLogsQuery = { externalInvocationLogs: { number: number, size: number, totalElements: number, totalPages: number, content: Array<{ id: string, source: string, kind: string, invocationName: string | null, componentName: string | null, componentVersion: number | null, operationName: string | null, connectionId: any, environment: number | null, externalUserId: string | null, connectedUserId: any, integrationInstanceId: any, mcpServerId: any, a2aServerId: any, jobId: any, appId: any, workflowName: string | null, status: string, errorType: string | null, errorMessage: string | null, durationMs: number, createdDate: any }> } };

export type WorkspaceExternalInvocationLogsQueryVariables = Exact<{
  type: Types.PlatformType;
  workspaceId: string | number;
  environmentId: string | number;
  source?: string | null | undefined;
  status?: string | null | undefined;
  mcpServerId?: any;
  a2aServerId?: any;
  connectedUserId?: any;
  integrationInstanceId?: any;
  appId?: any;
  appInstanceId?: any;
  fromDate?: any;
  toDate?: any;
  page?: number | null | undefined;
}>;


export type WorkspaceExternalInvocationLogsQuery = { workspaceExternalInvocationLogs: { number: number, size: number, totalElements: number, totalPages: number, content: Array<{ id: string, source: string, kind: string, invocationName: string | null, componentName: string | null, componentVersion: number | null, operationName: string | null, connectionId: any, environment: number | null, externalUserId: string | null, connectedUserId: any, integrationInstanceId: any, mcpServerId: any, a2aServerId: any, jobId: any, appId: any, appInstanceId: any, userId: any, userName: string | null, workflowName: string | null, status: string, errorType: string | null, errorMessage: string | null, durationMs: number, createdDate: any }> } };

export type CreateIntegrationCodeWorkflowMutationVariables = Exact<{
  componentName: string;
  language: Types.CodeWorkflowLanguage;
  name?: string | null | undefined;
  description?: string | null | undefined;
  categoryId?: string | number | null | undefined;
  tags?: Array<string> | string | null | undefined;
  permissionExpression?: string | null | undefined;
}>;


export type CreateIntegrationCodeWorkflowMutation = { createIntegrationCodeWorkflow: string };

export type IntegrationCodeWorkflowSourceQueryVariables = Exact<{
  integrationId: string | number;
}>;


export type IntegrationCodeWorkflowSourceQuery = { integrationCodeWorkflowSource: string };

export type UpdateIntegrationCodeWorkflowSourceMutationVariables = Exact<{
  integrationId: string | number;
  content: string;
}>;


export type UpdateIntegrationCodeWorkflowSourceMutation = { updateIntegrationCodeWorkflowSource: boolean };

export type AiDefaultModelQueryVariables = Exact<{
  environment: string | number;
}>;


export type AiDefaultModelQuery = { aiDefaultModel: { provider: string, model: string } | null };

export type AiProviderCatalogQueryVariables = Exact<{
  environment: string | number;
}>;


export type AiProviderCatalogQuery = { aiProviderCatalog: Array<{ key: string, componentName: string, name: string, icon: string | null, enabled: boolean, supportsModelById: boolean, reasoningEffortLevels: Array<Types.ReasoningEffort>, models: Array<{ name: string, label: string, supportsReasoningEffort: boolean, supportsReasoningEffortOff: boolean }> }> };

export type ApiConnectorQueryVariables = Exact<{
  id: string | number;
}>;


export type ApiConnectorQuery = { apiConnector: { id: string, name: string, title: string | null, description: string | null, icon: string | null, connectorVersion: number, enabled: boolean | null, specification: string | null, definition: string | null, createdBy: string | null, createdDate: any, lastModifiedBy: string | null, lastModifiedDate: any, version: number | null, endpoints: Array<{ id: string, name: string, description: string | null, path: string | null, httpMethod: Types.HttpMethod | null }> | null } | null };

export type ApiConnectorsQueryVariables = Exact<{ [key: string]: never; }>;


export type ApiConnectorsQuery = { apiConnectors: Array<{ id: string, name: string, title: string | null, description: string | null, icon: string | null, connectorVersion: number, enabled: boolean | null, specification: string | null, definition: string | null, createdBy: string | null, createdDate: any, lastModifiedBy: string | null, lastModifiedDate: any, version: number | null, endpoints: Array<{ id: string, name: string, description: string | null, path: string | null, httpMethod: Types.HttpMethod | null }> | null }> };

export type CancelGenerationJobMutationVariables = Exact<{
  jobId: string;
}>;


export type CancelGenerationJobMutation = { cancelGenerationJob: boolean };

export type DeleteApiConnectorMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteApiConnectorMutation = { deleteApiConnector: boolean };

export type EnableApiConnectorMutationVariables = Exact<{
  id: string | number;
  enable: boolean;
}>;


export type EnableApiConnectorMutation = { enableApiConnector: boolean };

export type GenerateSpecificationMutationVariables = Exact<{
  input: Types.GenerateSpecificationInput;
}>;


export type GenerateSpecificationMutation = { generateSpecification: { specification: string | null } };

export type GenerationJobStatusQueryVariables = Exact<{
  jobId: string;
}>;


export type GenerationJobStatusQuery = { generationJobStatus: { jobId: string, status: Types.GenerationJobStatusEnum, specification: string | null, errorMessage: string | null } | null };

export type ImportOpenApiSpecificationMutationVariables = Exact<{
  input: Types.ImportOpenApiSpecificationInput;
}>;


export type ImportOpenApiSpecificationMutation = { importOpenApiSpecification: { id: string, name: string, title: string | null, description: string | null, icon: string | null, connectorVersion: number, enabled: boolean | null, specification: string | null, definition: string | null, createdBy: string | null, createdDate: any, lastModifiedBy: string | null, lastModifiedDate: any, version: number | null, endpoints: Array<{ id: string, name: string, description: string | null, path: string | null, httpMethod: Types.HttpMethod | null }> | null } };

export type StartGenerateFromDocumentationPreviewMutationVariables = Exact<{
  input: Types.GenerateFromDocumentationInput;
}>;


export type StartGenerateFromDocumentationPreviewMutation = { startGenerateFromDocumentationPreview: { jobId: string, status: Types.GenerationJobStatusEnum, specification: string | null, errorMessage: string | null } };

export type UpdateApiConnectorMutationVariables = Exact<{
  id: string | number;
  input: Types.UpdateApiConnectorInput;
}>;


export type UpdateApiConnectorMutation = { updateApiConnector: { id: string, name: string, title: string | null, description: string | null, icon: string | null, connectorVersion: number, enabled: boolean | null, specification: string | null, definition: string | null, createdBy: string | null, createdDate: any, lastModifiedBy: string | null, lastModifiedDate: any, version: number | null, endpoints: Array<{ id: string, name: string, description: string | null, path: string | null, httpMethod: Types.HttpMethod | null }> | null } };

export type EditorJobFileLogsQueryVariables = Exact<{
  jobId: string | number;
  filter?: Types.LogFilterInput | null | undefined;
  page?: number | null | undefined;
  size?: number | null | undefined;
}>;


export type EditorJobFileLogsQuery = { editorJobFileLogs: { totalElements: number, totalPages: number, pageNumber: number, pageSize: number, hasNext: boolean, hasPrevious: boolean, content: Array<{ timestamp: string, level: Types.LogLevel, componentName: string, componentOperationName: string | null, taskExecutionId: string, triggerExecutionId: string | null, clusterElementCallId: string | null, clusterElementWorkflowNodeName: string | null, message: string, exceptionType: string | null, exceptionMessage: string | null, stackTrace: string | null }> } };

export type EditorJobFileLogsExistQueryVariables = Exact<{
  jobId: string | number;
}>;


export type EditorJobFileLogsExistQuery = { editorJobFileLogsExist: boolean };

export type EditorTaskExecutionFileLogsQueryVariables = Exact<{
  jobId: string | number;
  taskExecutionId: string | number;
}>;


export type EditorTaskExecutionFileLogsQuery = { editorTaskExecutionFileLogs: Array<{ timestamp: string, level: Types.LogLevel, componentName: string, componentOperationName: string | null, taskExecutionId: string, triggerExecutionId: string | null, message: string, exceptionType: string | null, exceptionMessage: string | null, stackTrace: string | null }> };

export type JobFileLogsQueryVariables = Exact<{
  jobId: string | number;
  filter?: Types.LogFilterInput | null | undefined;
  page?: number | null | undefined;
  size?: number | null | undefined;
}>;


export type JobFileLogsQuery = { jobFileLogs: { totalElements: number, totalPages: number, pageNumber: number, pageSize: number, hasNext: boolean, hasPrevious: boolean, content: Array<{ timestamp: string, level: Types.LogLevel, componentName: string, componentOperationName: string | null, taskExecutionId: string, triggerExecutionId: string | null, clusterElementCallId: string | null, clusterElementWorkflowNodeName: string | null, message: string, exceptionType: string | null, exceptionMessage: string | null, stackTrace: string | null }> } };

export type JobFileLogsExistQueryVariables = Exact<{
  jobId: string | number;
}>;


export type JobFileLogsExistQuery = { jobFileLogsExist: boolean };

export type TaskExecutionFileLogsQueryVariables = Exact<{
  jobId: string | number;
  taskExecutionId: string | number;
}>;


export type TaskExecutionFileLogsQuery = { taskExecutionFileLogs: Array<{ timestamp: string, level: Types.LogLevel, componentName: string, componentOperationName: string | null, taskExecutionId: string, triggerExecutionId: string | null, message: string, exceptionType: string | null, exceptionMessage: string | null, stackTrace: string | null }> };

export type TriggerExecutionFileLogsQueryVariables = Exact<{
  triggerExecutionId: string | number;
  filter?: Types.LogFilterInput | null | undefined;
  page?: number | null | undefined;
  size?: number | null | undefined;
}>;


export type TriggerExecutionFileLogsQuery = { triggerExecutionFileLogs: { totalElements: number, totalPages: number, pageNumber: number, pageSize: number, hasNext: boolean, hasPrevious: boolean, content: Array<{ timestamp: string, level: Types.LogLevel, componentName: string, componentOperationName: string | null, taskExecutionId: string, triggerExecutionId: string | null, message: string, exceptionType: string | null, exceptionMessage: string | null, stackTrace: string | null }> } };

export type TriggerExecutionFileLogsExistQueryVariables = Exact<{
  triggerExecutionId: string | number;
}>;


export type TriggerExecutionFileLogsExistQuery = { triggerExecutionFileLogsExist: boolean };

export type ComponentOperationPoliciesQueryVariables = Exact<{
  componentName: string;
}>;


export type ComponentOperationPoliciesQuery = { componentOperationPolicies: Array<{ componentName: string, operationType: Types.ComponentPolicyOperationType, operationName: string }> };

export type ComponentPoliciesQueryVariables = Exact<{
  search?: string | null | undefined;
  pageNumber: number;
  pageSize: number;
}>;


export type ComponentPoliciesQuery = { componentPolicies: { number: number, totalElements: number, totalPages: number, content: Array<{ name: string, title: string | null, description: string | null, icon: string | null, version: number, enabled: boolean }> } };

export type UpdateComponentOperationPolicyMutationVariables = Exact<{
  componentName: string;
  operationType: Types.ComponentPolicyOperationType;
  operationName: string;
  enabled: boolean;
}>;


export type UpdateComponentOperationPolicyMutation = { updateComponentOperationPolicy: boolean };

export type UpdateComponentPolicyMutationVariables = Exact<{
  name: string;
  enabled: boolean;
}>;


export type UpdateComponentPolicyMutation = { updateComponentPolicy: { name: string, title: string | null, icon: string | null, version: number, enabled: boolean } };

export type ComponentRuleSettingsQueryVariables = Exact<{
  workspaceId?: string | number | null | undefined;
}>;


export type ComponentRuleSettingsQuery = { componentRuleSettings: { observeMode: boolean, approvalExpiresInHours: number, inherited: boolean } };

export type ComponentRulesQueryVariables = Exact<{
  componentName?: string | null | undefined;
  workspaceId?: string | number | null | undefined;
}>;


export type ComponentRulesQuery = { componentRules: Array<{ id: string, componentName: string, componentTitle: string | null, componentIcon: string | null, toolName: string | null, toolRiskLevel: Types.RiskLevel | null, phase: Types.ComponentRulePhase, ruleAction: Types.ComponentRuleActionType, condition: string, description: string | null, enabled: boolean, strict: boolean, workspaceId: string | null, approvalChannels: Array<{ clusterElementName: string, componentName: string, componentVersion: number, connectionId: string | null, parameters: any }> }> };

export type DeleteComponentRuleMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteComponentRuleMutation = { deleteComponentRule: boolean };

export type ResetComponentRuleSettingsMutationVariables = Exact<{
  workspaceId: string | number;
}>;


export type ResetComponentRuleSettingsMutation = { resetComponentRuleSettings: { observeMode: boolean, approvalExpiresInHours: number, inherited: boolean } };

export type SaveComponentRuleMutationVariables = Exact<{
  id?: string | number | null | undefined;
  componentName: string;
  toolName?: string | null | undefined;
  phase: Types.ComponentRulePhase;
  ruleAction: Types.ComponentRuleActionType;
  condition: string;
  description?: string | null | undefined;
  enabled: boolean;
  strict: boolean;
  approvalChannels?: Array<Types.ComponentRuleApprovalChannelInput> | Types.ComponentRuleApprovalChannelInput | null | undefined;
  workspaceId?: string | number | null | undefined;
}>;


export type SaveComponentRuleMutation = { saveComponentRule: { id: string, componentName: string, componentTitle: string | null, componentIcon: string | null, toolName: string | null, toolRiskLevel: Types.RiskLevel | null, phase: Types.ComponentRulePhase, ruleAction: Types.ComponentRuleActionType, condition: string, description: string | null, enabled: boolean, strict: boolean, workspaceId: string | null, approvalChannels: Array<{ clusterElementName: string, componentName: string, componentVersion: number, connectionId: string | null, parameters: any }> } };

export type UpdateComponentRuleSettingsMutationVariables = Exact<{
  observeMode: boolean;
  approvalExpiresInHours: number;
  workspaceId?: string | number | null | undefined;
}>;


export type UpdateComponentRuleSettingsMutation = { updateComponentRuleSettings: { observeMode: boolean, approvalExpiresInHours: number, inherited: boolean } };

export type AdminApiKeysQueryVariables = Exact<{ [key: string]: never; }>;


export type AdminApiKeysQuery = { adminApiKeys: Array<{ id: string | null, name: string | null, secretKey: string | null, lastUsedDate: any, createdBy: string | null, createdDate: any, lastModifiedBy: string | null, lastModifiedDate: any } | null> | null };

export type ApiKeysQueryVariables = Exact<{
  environmentId: string | number;
  type: Types.PlatformType;
}>;


export type ApiKeysQuery = { apiKeys: Array<{ id: string | null, name: string | null, secretKey: string | null, lastUsedDate: any, createdBy: string | null, createdDate: any, lastModifiedBy: string | null, lastModifiedDate: any } | null> | null };

export type ClusterElementComponentConnectionsQueryVariables = Exact<{
  workflowId: string;
  workflowNodeName: string;
  clusterElementType: string;
  clusterElementWorkflowNodeName: string;
}>;


export type ClusterElementComponentConnectionsQuery = { clusterElementComponentConnections: Array<{ componentName: string, componentVersion: number, key: string, required: boolean, workflowNodeName: string }> };

export type ClusterElementDefinitionQueryVariables = Exact<{
  componentName: string;
  componentVersion: number;
  clusterElementName: string;
}>;


export type ClusterElementDefinitionQuery = { clusterElementDefinition: { componentName: string | null, componentVersion: number | null, description: string | null, name: string, title: string | null, properties: Array<
      | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null, items: Array<
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null }
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, dateDefaultValue: string | null }
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, dateTimeDefaultValue: string | null }
          | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, propertiesDataSource: { propertiesLookupDependsOn: Array<string> | null } | null }
          | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any, properties: Array<
              | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null }
              | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
              | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, dateDefaultValue: string | null }
              | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, dateTimeDefaultValue: string | null }
              | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, propertiesDataSource: { propertiesLookupDependsOn: Array<string> | null } | null }
              | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
              | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
              | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
              | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
              | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
              | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
              | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
              | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, timeDefaultValue: string | null }
            > | null }
          | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
          | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, timeDefaultValue: string | null }
        > | null }
      | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
      | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, dateDefaultValue: string | null }
      | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, dateTimeDefaultValue: string | null }
      | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, propertiesDataSource: { propertiesLookupDependsOn: Array<string> | null } | null }
      | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
      | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
      | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
      | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
      | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null, properties: Array<
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, arrayDefaultValue: Array<any> | null }
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, booleanDefaultValue: boolean | null }
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, dateDefaultValue: string | null }
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, dateTimeDefaultValue: string | null }
          | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, propertiesDataSource: { propertiesLookupDependsOn: Array<string> | null } | null }
          | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, integerDefaultValue: any, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, numberDefaultValue: number | null, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, objectDefaultValue: any }
          | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
          | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
          | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, timeDefaultValue: string | null }
        > | null }
      | { controlType: Types.ControlType, defaultValue: string | null, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
      | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
      | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, timeDefaultValue: string | null }
    > } };

export type ClusterElementMissingRequiredPropertiesQueryVariables = Exact<{
  workflowId: string;
  workflowNodeName: string;
  clusterElementType: string;
  clusterElementWorkflowNodeName: string;
}>;


export type ClusterElementMissingRequiredPropertiesQuery = { clusterElementMissingRequiredProperties: Array<string> };

export type ClusterElementDynamicPropertiesQueryVariables = Exact<{
  componentName: string;
  componentVersion: number;
  clusterElementName: string;
  propertyName: string;
  connectionId?: any;
  inputParameters?: any;
  lookupDependsOnPaths?: Array<string> | string | null | undefined;
  mcpComponentId?: string | number | null | undefined;
  mcpServerId?: string | number | null | undefined;
}>;


export type ClusterElementDynamicPropertiesQuery = { clusterElementDynamicProperties: Array<
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null, items: Array<
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, propertiesDataSource: { propertiesLookupDependsOn: Array<string> | null } | null }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
      > | null }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, propertiesDataSource: { propertiesLookupDependsOn: Array<string> | null } | null }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null, properties: Array<
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, propertiesDataSource: { propertiesLookupDependsOn: Array<string> | null } | null }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
        | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
        | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
      > | null }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType, options: Array<{ description: string | null, label: string | null, value: any }> | null, optionsDataSource: { optionsLookupDependsOn: Array<string> | null } | null }
    | { advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
    | { controlType: Types.ControlType, label: string | null, placeholder: string | null, advancedOption: boolean | null, description: string | null, displayCondition: string | null, expressionEnabled: boolean | null, hidden: boolean | null, name: string | null, required: boolean | null, type: Types.PropertyType }
  > };

export type ClusterElementOptionsQueryVariables = Exact<{
  componentName: string;
  componentVersion: number;
  clusterElementName: string;
  propertyName: string;
  connectionId?: any;
  inputParameters?: any;
  lookupDependsOnPaths?: Array<string> | string | null | undefined;
  mcpComponentId?: string | number | null | undefined;
  mcpServerId?: string | number | null | undefined;
}>;


export type ClusterElementOptionsQuery = { clusterElementOptions: Array<{ description: string | null, label: string | null, value: any }> };

export type ClusterElementScriptInputQueryVariables = Exact<{
  workflowId: string;
  workflowNodeName: string;
  clusterElementType: string;
  clusterElementWorkflowNodeName: string;
  environmentId: any;
}>;


export type ClusterElementScriptInputQuery = { clusterElementScriptInput: any };

export type ComponentDefinitionSearchQueryVariables = Exact<{
  platformType: Types.PlatformType;
  query: string;
}>;


export type ComponentDefinitionSearchQuery = { componentDefinitionSearch: Array<{ name: string, title: string | null, icon: string | null, description: string | null, version: number | null, actionsCount: number | null, triggersCount: number | null, clusterElementsCount: any, clusterRoot: boolean | null, deprecated: boolean | null, componentCategories: Array<{ name: string, label: string | null }> | null, actions: Array<{ deprecated: boolean | null, name: string, title: string | null, description: string | null }> | null, triggers: Array<{ name: string, title: string | null, description: string | null }> | null, clusterElements: Array<{ type: { name: string | null, label: string | null } | null }> | null }> };

export type ComponentPropertyDisplayConditionsQueryVariables = Exact<{
  componentName: string;
  componentVersion: number;
  operationName: string;
  operationType: Types.ComponentOperationType;
  parameters?: any;
}>;


export type ComponentPropertyDisplayConditionsQuery = { componentPropertyDisplayConditions: any };

export type CreateApiKeyMutationVariables = Exact<{
  name: string;
  environmentId?: string | number | null | undefined;
  type?: Types.PlatformType | null | undefined;
}>;


export type CreateApiKeyMutation = { createApiKey: string };

export type CreateMcpComponentMutationVariables = Exact<{
  input: Types.McpComponentInput;
}>;


export type CreateMcpComponentMutation = { createMcpComponent: { id: string, componentName: string, componentVersion: number, title: string | null, mcpServerId: string, connectionId: string | null } | null };

export type CreateMcpComponentWithToolsMutationVariables = Exact<{
  input: Types.McpComponentWithToolsInput;
}>;


export type CreateMcpComponentWithToolsMutation = { createMcpComponentWithTools: { id: string, componentName: string, componentVersion: number, title: string | null, mcpServerId: string, connectionId: string | null, createdBy: string | null, createdDate: any, lastModifiedBy: string | null, lastModifiedDate: any, version: number | null } | null };

export type CreateMcpToolMutationVariables = Exact<{
  input: Types.McpToolInput;
}>;


export type CreateMcpToolMutation = { createMcpTool: { id: string, name: string, mcpComponentId: string, parameters: any } | null };

export type DeleteApiKeyMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteApiKeyMutation = { deleteApiKey: boolean };

export type DeleteMcpComponentMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteMcpComponentMutation = { deleteMcpComponent: boolean | null };

export type DeleteMcpToolMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteMcpToolMutation = { deleteMcpTool: boolean | null };

export type EnvironmentsQueryVariables = Exact<{ [key: string]: never; }>;


export type EnvironmentsQuery = { environments: Array<{ id: string, name: string } | null> | null };

export type EvaluatorFunctionDefinitionsQueryVariables = Exact<{ [key: string]: never; }>;


export type EvaluatorFunctionDefinitionsQuery = { evaluatorFunctionDefinitions: Array<{ name: string, title: string, description: string, summary: string, category: Types.EvaluatorFunctionCategory, returnType: Types.EvaluatorFunctionType, example: string, parameters: Array<{ name: string, description: string, type: Types.EvaluatorFunctionType, required: boolean }> }> };

export type ManagementMcpServerCanonicalUrlQueryVariables = Exact<{ [key: string]: never; }>;


export type ManagementMcpServerCanonicalUrlQuery = { managementMcpServerCanonicalUrl: string };

export type ManagementMcpServerUrlQueryVariables = Exact<{ [key: string]: never; }>;


export type ManagementMcpServerUrlQuery = { managementMcpServerUrl: string | null };

export type ManagementMcpToolSectionsQueryVariables = Exact<{ [key: string]: never; }>;


export type ManagementMcpToolSectionsQuery = { managementMcpToolSections: Array<{ alwaysOn: boolean, description: string, enabled: boolean, id: Types.ManagementMcpToolSectionId, title: string, areas: Array<{ alwaysOn: boolean, description: string, enabled: boolean, id: Types.ManagementMcpToolAreaId, title: string, tools: Array<{ adminOnly: boolean, area: Types.ManagementMcpToolAreaId, description: string | null, enabled: boolean, name: string, section: Types.ManagementMcpToolSectionId, title: string }> }>, tools: Array<{ adminOnly: boolean, area: Types.ManagementMcpToolAreaId, description: string | null, enabled: boolean, name: string, section: Types.ManagementMcpToolSectionId, title: string }> }> };

export type McpComponentsByServerIdQueryVariables = Exact<{
  mcpServerId: string | number;
}>;


export type McpComponentsByServerIdQuery = { mcpComponentsByServerId: Array<{ id: string, componentName: string, componentVersion: number, title: string | null, connectionId: string | null, lastModifiedDate: any, mcpServerId: string, requiredAuthorities: Array<string>, version: number | null, mcpServerCatalogEntry: { component: string | null, slug: string, title: string } | null, mcpTools: Array<{ id: string, enabled: boolean, mcpComponentId: string, name: string, parameters: any, title: string | null, version: number | null } | null> | null } | null> | null };

export type McpServerMcpClientToolsQueryVariables = Exact<{
  mcpServerId: string | number;
  connectionId: string | number;
}>;


export type McpServerMcpClientToolsQuery = { mcpServerMcpClientTools: Array<{ name: string, title: string | null, description: string | null, readOnly: boolean }> };

export type McpToolsByComponentIdQueryVariables = Exact<{
  mcpComponentId: string | number;
}>;


export type McpToolsByComponentIdQuery = { mcpToolsByComponentId: Array<{ id: string, enabled: boolean, name: string, title: string | null, mcpComponentId: string, parameters: any, version: number | null } | null> | null };

export type SaveClusterElementTestConfigurationConnectionMutationVariables = Exact<{
  workflowId: string;
  workflowNodeName: string;
  clusterElementType: string;
  clusterElementWorkflowNodeName: string;
  workflowConnectionKey: string;
  connectionId: any;
  environmentId: any;
}>;


export type SaveClusterElementTestConfigurationConnectionMutation = { saveClusterElementTestConfigurationConnection: boolean | null };

export type SaveClusterElementTestOutputMutationVariables = Exact<{
  workflowId: string;
  workflowNodeName: string;
  clusterElementType: string;
  clusterElementWorkflowNodeName: string;
  environmentId: any;
  inputParameters?: any;
}>;


export type SaveClusterElementTestOutputMutation = { saveClusterElementTestOutput: { id: any, workflowId: string, workflowNodeName: string } | null };

export type SaveWorkflowTestConfigurationConnectionMutationVariables = Exact<{
  workflowId: string;
  workflowNodeName: string;
  workflowConnectionKey: string;
  connectionId: any;
  environmentId: any;
}>;


export type SaveWorkflowTestConfigurationConnectionMutation = { saveWorkflowTestConfigurationConnection: boolean | null };

export type StopScriptTestMutationVariables = Exact<{
  executionId: string;
}>;


export type StopScriptTestMutation = { stopScriptTest: boolean };

export type TestClusterElementScriptMutationVariables = Exact<{
  workflowId: string;
  workflowNodeName: string;
  clusterElementType: string;
  clusterElementWorkflowNodeName: string;
  environmentId: any;
  executionId?: string | null | undefined;
  inputParameters?: any;
}>;


export type TestClusterElementScriptMutation = { testClusterElementScript: { output: any, error: { message: string | null, stackTrace: Array<string | null> | null } | null } };

export type TestWorkflowNodeScriptMutationVariables = Exact<{
  workflowId: string;
  workflowNodeName: string;
  environmentId: any;
  executionId?: string | null | undefined;
  inputParameters?: any;
}>;


export type TestWorkflowNodeScriptMutation = { testWorkflowNodeScript: { output: any, error: { message: string | null, stackTrace: Array<string | null> | null } | null } };

export type UpdateApiKeyMutationVariables = Exact<{
  id: string | number;
  name: string;
}>;


export type UpdateApiKeyMutation = { updateApiKey: boolean };

export type UpdateManagementMcpServerUrlMutationVariables = Exact<{ [key: string]: never; }>;


export type UpdateManagementMcpServerUrlMutation = { updateManagementMcpServerUrl: string };

export type UpdateManagementMcpToolAreaEnabledMutationVariables = Exact<{
  area: Types.ManagementMcpToolAreaId;
  enabled: boolean;
}>;


export type UpdateManagementMcpToolAreaEnabledMutation = { updateManagementMcpToolAreaEnabled: boolean };

export type UpdateManagementMcpToolEnabledMutationVariables = Exact<{
  enabled: boolean;
  toolName: string;
}>;


export type UpdateManagementMcpToolEnabledMutation = { updateManagementMcpToolEnabled: boolean };

export type UpdateManagementMcpToolSectionEnabledMutationVariables = Exact<{
  section: Types.ManagementMcpToolSectionId;
  enabled: boolean;
}>;


export type UpdateManagementMcpToolSectionEnabledMutation = { updateManagementMcpToolSectionEnabled: boolean };

export type UpdateMcpComponentWithToolsMutationVariables = Exact<{
  id: string | number;
  input: Types.McpComponentWithToolsInput;
}>;


export type UpdateMcpComponentWithToolsMutation = { updateMcpComponentWithTools: { id: string, componentName: string, componentVersion: number, title: string | null, mcpServerId: string, connectionId: string | null, createdBy: string | null, createdDate: any, lastModifiedBy: string | null, lastModifiedDate: any, version: number | null } | null };

export type UpdateMcpServerUrlMutationVariables = Exact<{
  id: string | number;
}>;


export type UpdateMcpServerUrlMutation = { updateMcpServerUrl: string };

export type UpdateMcpToolMutationVariables = Exact<{
  id: string | number;
  input: Types.McpToolInput;
}>;


export type UpdateMcpToolMutation = { updateMcpTool: { id: string, name: string, mcpComponentId: string, parameters: any, version: number | null } | null };

export type ValidateWorkflowQueryVariables = Exact<{
  workflowDefinition: string;
  workflowId?: string | null | undefined;
  environmentId?: any;
}>;


export type ValidateWorkflowQuery = { validateWorkflow: { errors: Array<string>, warnings: Array<string>, nodeIssues: Array<{ nodeName: string, propertyPath: string | null, kind: Types.WorkflowIssueKind, severity: Types.WorkflowIssueSeverity, message: string }> } };

export type ValidateWorkflowByIdQueryVariables = Exact<{
  workflowId: string;
}>;


export type ValidateWorkflowByIdQuery = { validateWorkflowById: { errors: Array<string>, warnings: Array<string> } };

export type WorkflowNodeComponentConnectionsQueryVariables = Exact<{
  workflowId: string;
  workflowNodeName: string;
}>;


export type WorkflowNodeComponentConnectionsQuery = { workflowNodeComponentConnections: Array<{ componentName: string, componentVersion: number, key: string, required: boolean, workflowNodeName: string }> };

export type WorkflowNodeMcpClientToolsQueryVariables = Exact<{
  workflowId: string;
  workflowNodeName: string;
  clusterElementWorkflowNodeName: string;
  environmentId: string | number;
}>;


export type WorkflowNodeMcpClientToolsQuery = { workflowNodeMcpClientTools: Array<{ name: string, title: string | null, description: string | null, readOnly: boolean }> };

export type WorkflowNodeMissingRequiredPropertiesQueryVariables = Exact<{
  workflowId: string;
  workflowNodeName: string;
}>;


export type WorkflowNodeMissingRequiredPropertiesQuery = { workflowNodeMissingRequiredProperties: Array<string> };

export type WorkflowNodeScriptInputQueryVariables = Exact<{
  workflowId: string;
  workflowNodeName: string;
  environmentId: any;
}>;


export type WorkflowNodeScriptInputQuery = { workflowNodeScriptInput: any };

export type ExplainPropertyValueMutationVariables = Exact<{
  input: Types.ExplainPropertyValueInput;
}>;


export type ExplainPropertyValueMutation = { explainPropertyValue: { explanation: string, error: string | null } };

export type GeneratePropertyValueMutationVariables = Exact<{
  input: Types.GeneratePropertyValueInput;
}>;


export type GeneratePropertyValueMutation = { generatePropertyValue: { value: string, valid: boolean, message: string | null } };

export type GenerateWorkflowDescriptionMutationVariables = Exact<{
  input: Types.GenerateWorkflowDescriptionInput;
}>;


export type GenerateWorkflowDescriptionMutation = { generateWorkflowDescription: { value: string } };

export type CreateCustomComponentMutationVariables = Exact<{
  name: string;
  language: Types.CustomComponentLanguage;
}>;


export type CreateCustomComponentMutation = { createCustomComponent: { id: string, name: string, language: Types.CustomComponentLanguage | null } };

export type CustomComponentQueryVariables = Exact<{
  id: string | number;
}>;


export type CustomComponentQuery = { customComponent: { id: string, name: string, title: string | null, description: string | null, icon: string | null, componentVersion: number | null, enabled: boolean | null, language: Types.CustomComponentLanguage | null, createdBy: string | null, createdDate: any, lastModifiedBy: string | null, lastModifiedDate: any, status: Types.CustomComponentStatus | null, publishedDate: any, version: number | null } | null };

export type CustomComponentDefinitionQueryVariables = Exact<{
  id: string | number;
}>;


export type CustomComponentDefinitionQuery = { customComponentDefinition: { actions: Array<{ name: string, title: string | null, description: string | null }>, triggers: Array<{ name: string, title: string | null, description: string | null }> } | null };

export type CustomComponentSourceQueryVariables = Exact<{
  id: string | number;
}>;


export type CustomComponentSourceQuery = { customComponentSource: string };

export type CustomComponentsQueryVariables = Exact<{ [key: string]: never; }>;


export type CustomComponentsQuery = { customComponents: Array<{ id: string, name: string, title: string | null, description: string | null, icon: string | null, componentVersion: number | null, enabled: boolean | null, language: Types.CustomComponentLanguage | null, createdBy: string | null, createdDate: any, lastModifiedBy: string | null, lastModifiedDate: any, status: Types.CustomComponentStatus | null, publishedDate: any, version: number | null }> };

export type DeleteCustomComponentMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteCustomComponentMutation = { deleteCustomComponent: boolean };

export type EnableCustomComponentMutationVariables = Exact<{
  id: string | number;
  enable: boolean;
}>;


export type EnableCustomComponentMutation = { enableCustomComponent: boolean };

export type PublishCustomComponentMutationVariables = Exact<{
  id: string | number;
}>;


export type PublishCustomComponentMutation = { publishCustomComponent: { id: string, publishedDate: any, status: Types.CustomComponentStatus | null } };

export type UpdateCustomComponentSourceMutationVariables = Exact<{
  id: string | number;
  content: string;
}>;


export type UpdateCustomComponentSourceMutation = { updateCustomComponentSource: { id: string, componentVersion: number | null, status: Types.CustomComponentStatus | null } };

export type McpServerCatalogQueryVariables = Exact<{ [key: string]: never; }>;


export type McpServerCatalogQuery = { mcpServerCatalog: Array<{ slug: string, title: string, description: string | null, url: string, urlParameters: Array<string> | null, transportType: string, websiteUrl: string | null, component: string | null, authentication: { type: string, dynamicClientRegistration: boolean | null, clientIdMetadataDocument: boolean | null, authorizationUrl: string | null, tokenUrl: string | null, pkce: boolean | null, scopes: Array<string> | null, headers: Array<{ name: string, description: string | null, secret: boolean | null, prefix: string | null }> | null } }> };

export type DeleteRegisteredClientMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteRegisteredClientMutation = { deleteRegisteredClient: boolean };

export type Oauth2ConsentClientQueryVariables = Exact<{
  clientId: string;
}>;


export type Oauth2ConsentClientQuery = { oauth2ConsentClient: { clientId: string, clientName: string | null, redirectHosts: Array<string> } | null };

export type RegisteredClientGrantsQueryVariables = Exact<{
  registeredClientId: string | number;
}>;


export type RegisteredClientGrantsQuery = { registeredClientGrants: Array<{ authorizedAt: any, expiresAt: any, lastIssuedAt: any, mcpServers: Array<string | null> | null, principalName: string | null, scopes: Array<string | null> | null } | null> | null };

export type RegisteredClientsQueryVariables = Exact<{ [key: string]: never; }>;


export type RegisteredClientsQuery = { registeredClients: Array<{ authorizationGrantTypes: Array<string | null> | null, clientId: string | null, clientIdIssuedAt: any, clientName: string | null, deletable: boolean | null, grantCount: number | null, grantedScopes: Array<string | null> | null, id: string | null, redirectUris: Array<string | null> | null, scopes: Array<string | null> | null } | null> | null };

export type RevokeRegisteredClientGrantMutationVariables = Exact<{
  registeredClientId: string | number;
  principalName: string;
}>;


export type RevokeRegisteredClientGrantMutation = { revokeRegisteredClientGrant: boolean };

export type RevokeRegisteredClientGrantsMutationVariables = Exact<{
  registeredClientId: string | number;
}>;


export type RevokeRegisteredClientGrantsMutation = { revokeRegisteredClientGrants: boolean };

export type AuthoritiesQueryVariables = Exact<{ [key: string]: never; }>;


export type AuthoritiesQuery = { authorities: Array<string> };

export type CreateIdentityProviderMutationVariables = Exact<{
  input: Types.IdentityProviderInput;
}>;


export type CreateIdentityProviderMutation = { createIdentityProvider: { autoProvision: boolean, clientId: string | null, createdBy: string | null, createdDate: any, defaultAuthority: string, domains: Array<string>, enabled: boolean, enforced: boolean, id: string, issuerUri: string | null, lastModifiedBy: string | null, lastModifiedDate: any, metadataUri: string | null, mfaMethod: string | null, mfaRequired: boolean, name: string, nameIdFormat: string | null, scopes: string | null, signingCertificate: string | null, type: string } };

export type DeleteIdentityProviderMutationVariables = Exact<{
  id: string | number;
}>;


export type DeleteIdentityProviderMutation = { deleteIdentityProvider: boolean };

export type DeleteUserMutationVariables = Exact<{
  login: string;
}>;


export type DeleteUserMutation = { deleteUser: boolean };

export type GenerateIdentityProviderScimKeyMutationVariables = Exact<{
  id: string | number;
}>;


export type GenerateIdentityProviderScimKeyMutation = { generateIdentityProviderScimKey: string };

export type IdentityProviderQueryVariables = Exact<{
  id: string | number;
}>;


export type IdentityProviderQuery = { identityProvider: { autoProvision: boolean, clientId: string | null, createdBy: string | null, createdDate: any, defaultAuthority: string, domains: Array<string>, enabled: boolean, enforced: boolean, id: string, issuerUri: string | null, lastModifiedBy: string | null, lastModifiedDate: any, metadataUri: string | null, mfaMethod: string | null, mfaRequired: boolean, name: string, nameIdFormat: string | null, registrationId: string, scimKeyConfigured: boolean, scopes: string | null, signingCertificate: string | null, type: string } | null };

export type IdentityProvidersQueryVariables = Exact<{ [key: string]: never; }>;


export type IdentityProvidersQuery = { identityProviders: Array<{ autoProvision: boolean, clientId: string | null, createdBy: string | null, createdDate: any, defaultAuthority: string, domains: Array<string>, enabled: boolean, enforced: boolean, id: string, issuerUri: string | null, lastModifiedBy: string | null, lastModifiedDate: any, metadataUri: string | null, mfaMethod: string | null, mfaRequired: boolean, name: string, nameIdFormat: string | null, registrationId: string, scimKeyConfigured: boolean, scopes: string | null, signingCertificate: string | null, type: string } | null> };

export type InviteUserMutationVariables = Exact<{
  email: string;
  role: string;
  workspaces?: Array<Types.WorkspaceAssignmentInput> | Types.WorkspaceAssignmentInput | null | undefined;
}>;


export type InviteUserMutation = { inviteUser: boolean };

export type RevokeIdentityProviderScimKeyMutationVariables = Exact<{
  id: string | number;
}>;


export type RevokeIdentityProviderScimKeyMutation = { revokeIdentityProviderScimKey: boolean };

export type UpdateIdentityProviderMutationVariables = Exact<{
  id: string | number;
  input: Types.IdentityProviderInput;
}>;


export type UpdateIdentityProviderMutation = { updateIdentityProvider: { autoProvision: boolean, clientId: string | null, createdBy: string | null, createdDate: any, defaultAuthority: string, domains: Array<string>, enabled: boolean, enforced: boolean, id: string, issuerUri: string | null, lastModifiedBy: string | null, lastModifiedDate: any, metadataUri: string | null, mfaMethod: string | null, mfaRequired: boolean, name: string, nameIdFormat: string | null, scopes: string | null, signingCertificate: string | null, type: string } };

export type UpdateUserMutationVariables = Exact<{
  login: string;
  role: string;
}>;


export type UpdateUserMutation = { updateUser: { id: string | null, login: string | null, email: string | null, firstName: string | null, lastName: string | null, activated: boolean | null, authorities: Array<string | null> | null } };

export type UsersQueryVariables = Exact<{
  pageNumber?: number | null | undefined;
  pageSize?: number | null | undefined;
}>;


export type UsersQuery = { users: { number: number, size: number, totalElements: number, totalPages: number, content: Array<{ id: string | null, login: string | null, email: string | null, externalId: string | null, firstName: string | null, lastName: string | null, activated: boolean | null, authorities: Array<string | null> | null } | null> } | null };

export type DeleteWebSearchProviderMutationVariables = Exact<{
  environment: string | number;
  name: string;
}>;


export type DeleteWebSearchProviderMutation = { deleteWebSearchProvider: boolean | null };

export type EnableWebSearchProviderMutationVariables = Exact<{
  enabled: boolean;
  environment: string | number;
  name: string;
}>;


export type EnableWebSearchProviderMutation = { enableWebSearchProvider: boolean | null };

export type TestWebSearchProviderMutationVariables = Exact<{
  apiKey?: string | null | undefined;
  baseUrl?: string | null | undefined;
  environment: string | number;
  name: string;
}>;


export type TestWebSearchProviderMutation = { testWebSearchProvider: { errorMessage: string | null, success: boolean } };

export type UpdateWebSearchProviderMutationVariables = Exact<{
  apiKey?: string | null | undefined;
  baseUrl?: string | null | undefined;
  environment: string | number;
  name: string;
}>;


export type UpdateWebSearchProviderMutation = { updateWebSearchProvider: boolean | null };

export type WebSearchProvidersQueryVariables = Exact<{
  environment: string | number;
}>;


export type WebSearchProvidersQuery = { webSearchProviders: Array<{ apiKeyFromProperties: boolean, baseUrl: string, defaultBaseUrl: string, description: string, enabled: boolean, icon: string | null, label: string, maskedApiKey: string | null, name: string }> };


export class TypedDocumentString<TResult, TVariables>
  extends String
  implements DocumentTypeDecoration<TResult, TVariables>
{
  __apiType?: NonNullable<DocumentTypeDecoration<TResult, TVariables>['__apiType']>;
  private value: string;
  public __meta__?: Record<string, any> | undefined;

  constructor(value: string, __meta__?: Record<string, any> | undefined) {
    super(value);
    this.value = value;
    this.__meta__ = __meta__;
  }

  override toString(): string & DocumentTypeDecoration<TResult, TVariables> {
    return this.value;
  }
}
export const AppAgentAbilitiesFieldsFragmentDoc = new TypedDocumentString(`
    fragment AppAgentAbilitiesFields on AppAgentAbilities {
  state
  source
  label
  chatMemory
  mayAskByItself
  notesAndSkillChangesOff
  rulesRead
  tools {
    kind
    label
    componentName
    name
    approval
    block
    viaAgent
    depth
    state
  }
}
    `, {"fragmentName":"AppAgentAbilitiesFields"});
export const AppAgentFieldsFragmentDoc = new TypedDocumentString(`
    fragment AppAgentFields on AppAgent {
  key
  projectUuid
  projectName
  workflowUuid
  projectDeploymentId
  usedAsWorkflow
  abilities {
    ...AppAgentAbilitiesFields
  }
}
    fragment AppAgentAbilitiesFields on AppAgentAbilities {
  state
  source
  label
  chatMemory
  mayAskByItself
  notesAndSkillChangesOff
  rulesRead
  tools {
    kind
    label
    componentName
    name
    approval
    block
    viaAgent
    depth
    state
  }
}`, {"fragmentName":"AppAgentFields"});
export const AppConfirmedNeedsFieldsFragmentDoc = new TypedDocumentString(`
    fragment AppConfirmedNeedsFields on AppConfirmedNeeds {
  appInstanceId
  needs {
    kind
    key
    needHash
    need
    coveredByOtherRow
    fillingId
    liveNeeds
    movedLinkColumns
    usedByLiveVersion
  }
}
    `, {"fragmentName":"AppConfirmedNeedsFields"});
export const AppNeedsFieldsFragmentDoc = new TypedDocumentString(`
    fragment AppNeedsFields on AppNeeds {
  agents {
    key
    projectUuid
    workflowUuid
    label
  }
  workflows {
    key
    projectUuid
    workflowUuid
    inputSchema
    outputSchema
  }
  tables {
    key
    tableName
    columns {
      name
      type
    }
    operations
    ownerColumn
    writableColumns
    serverSetValues {
      column
      type
      value
    }
    links {
      column
      tableName
      columns {
        name
        type
      }
      labelColumn
    }
  }
  connections {
    key
    componentName
    connectionVersion
    actionNames
    toolNames
    proxyEnabled
    proxyAllowedMethods
  }
  apiCollections {
    key
    name
    endpoints
  }
}
    `, {"fragmentName":"AppNeedsFields"});
export const AppPreviewFieldsFragmentDoc = new TypedDocumentString(`
    fragment AppPreviewFields on AppPreview {
  appInstance {
    id
    environmentId
    workspaceId
    secretKeyHint
    secretKeyLastUsedDate
    userAuthMode
  }
  workflowProjectDeploymentId
  choices {
    appInstanceId
    needs {
      kind
      key
      needHash
      fillingId
      movedLinkColumns
    }
  }
  missingNeeds
}
    `, {"fragmentName":"AppPreviewFields"});
export const AppReleaseFieldsFragmentDoc = new TypedDocumentString(`
    fragment AppReleaseFields on AppDeployment {
  id
  appVersion {
    id
    projectVersion
    gitRef
    gitCommitSha
  }
  provider
  url
  status
  errorMessage
  current
  gitCommitSha
  createdBy
  createdDate
  finishedDate
}
    `, {"fragmentName":"AppReleaseFields"});
export const EnvironmentPromotionPreviewDocument = new TypedDocumentString(`
    query environmentPromotionPreview($resourceType: PromotionResourceType!, $sourceEnvironmentId: ID!, $sourceId: ID!, $targetEnvironmentId: ID!) {
  environmentPromotionPreview(
    resourceType: $resourceType
    sourceEnvironmentId: $sourceEnvironmentId
    sourceId: $sourceId
    targetEnvironmentId: $targetEnvironmentId
  ) {
    changes {
      assetType
      destructive
      detail
      key
      kind
      name
      parentName
    }
    connections {
      componentName
      connectionVersion
      existingTargetConnectionIds
      sourceConnectionId
      sourceConnectionName
      suggestedTargetConnectionId
      targetCandidates {
        connectionId
        name
      }
      usedBy
    }
    destructiveChangesHash
    existingTargetId
    existingTargetName
    linkCandidates {
      name
      targetId
    }
    resourceType
    sourceEnvironmentId
    sourceId
    targetEnvironmentId
    warnings
  }
}
    `);

export const useEnvironmentPromotionPreviewQuery = <
      TData = EnvironmentPromotionPreviewQuery,
      TError = unknown
    >(
      variables: EnvironmentPromotionPreviewQueryVariables,
      options?: Omit<UseQueryOptions<EnvironmentPromotionPreviewQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EnvironmentPromotionPreviewQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EnvironmentPromotionPreviewQuery, TError, TData>(
      {
    queryKey: ['environmentPromotionPreview', variables],
    queryFn: fetcher<EnvironmentPromotionPreviewQuery, EnvironmentPromotionPreviewQueryVariables>(EnvironmentPromotionPreviewDocument, variables),
    ...options
  }
    )};

export const LinkEnvironmentPromotionTargetDocument = new TypedDocumentString(`
    mutation linkEnvironmentPromotionTarget($input: LinkEnvironmentPromotionTargetInput!) {
  linkEnvironmentPromotionTarget(input: $input)
}
    `);

export const useLinkEnvironmentPromotionTargetMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<LinkEnvironmentPromotionTargetMutation, TError, LinkEnvironmentPromotionTargetMutationVariables, TContext>) => {
    
    return useMutation<LinkEnvironmentPromotionTargetMutation, TError, LinkEnvironmentPromotionTargetMutationVariables, TContext>(
      {
    mutationKey: ['linkEnvironmentPromotionTarget'],
    mutationFn: (variables?: LinkEnvironmentPromotionTargetMutationVariables) => fetcher<LinkEnvironmentPromotionTargetMutation, LinkEnvironmentPromotionTargetMutationVariables>(LinkEnvironmentPromotionTargetDocument, variables)(),
    ...options
  }
    )};

export const PromoteToEnvironmentDocument = new TypedDocumentString(`
    mutation promoteToEnvironment($input: PromoteToEnvironmentInput!) {
  promoteToEnvironment(input: $input) {
    created
    targetId
    targetUrl
    unresolvedConnectionIds
    warnings
  }
}
    `);

export const usePromoteToEnvironmentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<PromoteToEnvironmentMutation, TError, PromoteToEnvironmentMutationVariables, TContext>) => {
    
    return useMutation<PromoteToEnvironmentMutation, TError, PromoteToEnvironmentMutationVariables, TContext>(
      {
    mutationKey: ['promoteToEnvironment'],
    mutationFn: (variables?: PromoteToEnvironmentMutationVariables) => fetcher<PromoteToEnvironmentMutation, PromoteToEnvironmentMutationVariables>(PromoteToEnvironmentDocument, variables)(),
    ...options
  }
    )};

export const AiAgentEvalResultDocument = new TypedDocumentString(`
    query aiAgentEvalResult($id: ID!) {
  aiAgentEvalResult(id: $id) {
    id
    scenario {
      id
      name
      type
      userMessage
      expectedOutput
      personaPrompt
      maxTurns
      judges {
        id
        name
        type
        configuration
        createdDate
        lastModifiedDate
      }
      createdDate
      lastModifiedDate
    }
    status
    score
    conclusion
    errorMessage
    transcriptFile
    verdicts {
      id
      judgeName
      judgeType
      judgeScope
      status
      reasonCode
      score
      explanation
    }
    createdDate
  }
}
    `);

export const useAiAgentEvalResultQuery = <
      TData = AiAgentEvalResultQuery,
      TError = unknown
    >(
      variables: AiAgentEvalResultQueryVariables,
      options?: Omit<UseQueryOptions<AiAgentEvalResultQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiAgentEvalResultQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiAgentEvalResultQuery, TError, TData>(
      {
    queryKey: ['aiAgentEvalResult', variables],
    queryFn: fetcher<AiAgentEvalResultQuery, AiAgentEvalResultQueryVariables>(AiAgentEvalResultDocument, variables),
    ...options
  }
    )};

export const AiAgentEvalResultTranscriptDocument = new TypedDocumentString(`
    query aiAgentEvalResultTranscript($id: ID!) {
  aiAgentEvalResultTranscript(id: $id)
}
    `);

export const useAiAgentEvalResultTranscriptQuery = <
      TData = AiAgentEvalResultTranscriptQuery,
      TError = unknown
    >(
      variables: AiAgentEvalResultTranscriptQueryVariables,
      options?: Omit<UseQueryOptions<AiAgentEvalResultTranscriptQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiAgentEvalResultTranscriptQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiAgentEvalResultTranscriptQuery, TError, TData>(
      {
    queryKey: ['aiAgentEvalResultTranscript', variables],
    queryFn: fetcher<AiAgentEvalResultTranscriptQuery, AiAgentEvalResultTranscriptQueryVariables>(AiAgentEvalResultTranscriptDocument, variables),
    ...options
  }
    )};

export const AiAgentEvalRunDocument = new TypedDocumentString(`
    query aiAgentEvalRun($id: ID!) {
  aiAgentEvalRun(id: $id) {
    id
    name
    status
    averageScore
    totalScenarios
    completedScenarios
    agentVersion
    totalInputTokens
    totalOutputTokens
    startedDate
    completedDate
    results {
      id
      scenario {
        id
        name
        type
        userMessage
        expectedOutput
        personaPrompt
        maxTurns
        judges {
          id
          name
          type
          configuration
          createdDate
          lastModifiedDate
        }
        createdDate
        lastModifiedDate
      }
      status
      score
      conclusion
      errorMessage
      transcriptFile
      inputTokens
      outputTokens
      runIndex
      verdicts {
        id
        judgeName
        judgeType
        judgeScope
        status
        reasonCode
        score
        explanation
      }
      createdDate
    }
    createdDate
  }
}
    `);

export const useAiAgentEvalRunQuery = <
      TData = AiAgentEvalRunQuery,
      TError = unknown
    >(
      variables: AiAgentEvalRunQueryVariables,
      options?: Omit<UseQueryOptions<AiAgentEvalRunQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiAgentEvalRunQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiAgentEvalRunQuery, TError, TData>(
      {
    queryKey: ['aiAgentEvalRun', variables],
    queryFn: fetcher<AiAgentEvalRunQuery, AiAgentEvalRunQueryVariables>(AiAgentEvalRunDocument, variables),
    ...options
  }
    )};

export const AiAgentEvalRunsDocument = new TypedDocumentString(`
    query aiAgentEvalRuns($agentEvalTestId: ID!, $limit: Int, $offset: Int) {
  aiAgentEvalRuns(
    agentEvalTestId: $agentEvalTestId
    limit: $limit
    offset: $offset
  ) {
    id
    name
    status
    averageScore
    totalScenarios
    completedScenarios
    startedDate
    completedDate
    createdDate
  }
}
    `);

export const useAiAgentEvalRunsQuery = <
      TData = AiAgentEvalRunsQuery,
      TError = unknown
    >(
      variables: AiAgentEvalRunsQueryVariables,
      options?: Omit<UseQueryOptions<AiAgentEvalRunsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiAgentEvalRunsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiAgentEvalRunsQuery, TError, TData>(
      {
    queryKey: ['aiAgentEvalRuns', variables],
    queryFn: fetcher<AiAgentEvalRunsQuery, AiAgentEvalRunsQueryVariables>(AiAgentEvalRunsDocument, variables),
    ...options
  }
    )};

export const AiAgentEvalTestDocument = new TypedDocumentString(`
    query aiAgentEvalTest($id: ID!) {
  aiAgentEvalTest(id: $id) {
    id
    name
    description
    scenarios {
      id
      name
      type
      userMessage
      expectedOutput
      personaPrompt
      maxTurns
      numberOfRuns
      judges {
        id
        name
        type
        configuration
        createdDate
        lastModifiedDate
      }
      toolSimulations {
        id
        responsePrompt
        simulationModel
        toolName
        createdDate
        lastModifiedDate
      }
      createdDate
      lastModifiedDate
    }
    createdDate
    lastModifiedDate
  }
}
    `);

export const useAiAgentEvalTestQuery = <
      TData = AiAgentEvalTestQuery,
      TError = unknown
    >(
      variables: AiAgentEvalTestQueryVariables,
      options?: Omit<UseQueryOptions<AiAgentEvalTestQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiAgentEvalTestQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiAgentEvalTestQuery, TError, TData>(
      {
    queryKey: ['aiAgentEvalTest', variables],
    queryFn: fetcher<AiAgentEvalTestQuery, AiAgentEvalTestQueryVariables>(AiAgentEvalTestDocument, variables),
    ...options
  }
    )};

export const AiAgentEvalTestsDocument = new TypedDocumentString(`
    query aiAgentEvalTests($workflowId: String!, $workflowNodeName: String!) {
  aiAgentEvalTests(workflowId: $workflowId, workflowNodeName: $workflowNodeName) {
    id
    name
    description
    scenarios {
      id
      name
      type
      userMessage
      expectedOutput
      personaPrompt
      maxTurns
      numberOfRuns
      toolSimulations {
        id
        toolName
        responsePrompt
        simulationModel
      }
      judges {
        id
        name
        type
        configuration
        createdDate
        lastModifiedDate
      }
      createdDate
      lastModifiedDate
    }
    createdDate
    lastModifiedDate
  }
}
    `);

export const useAiAgentEvalTestsQuery = <
      TData = AiAgentEvalTestsQuery,
      TError = unknown
    >(
      variables: AiAgentEvalTestsQueryVariables,
      options?: Omit<UseQueryOptions<AiAgentEvalTestsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiAgentEvalTestsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiAgentEvalTestsQuery, TError, TData>(
      {
    queryKey: ['aiAgentEvalTests', variables],
    queryFn: fetcher<AiAgentEvalTestsQuery, AiAgentEvalTestsQueryVariables>(AiAgentEvalTestsDocument, variables),
    ...options
  }
    )};

export const AiAgentJudgesDocument = new TypedDocumentString(`
    query aiAgentJudges($workflowId: String!, $workflowNodeName: String!) {
  aiAgentJudges(workflowId: $workflowId, workflowNodeName: $workflowNodeName) {
    id
    name
    type
    configuration
    createdDate
    lastModifiedDate
  }
}
    `);

export const useAiAgentJudgesQuery = <
      TData = AiAgentJudgesQuery,
      TError = unknown
    >(
      variables: AiAgentJudgesQueryVariables,
      options?: Omit<UseQueryOptions<AiAgentJudgesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiAgentJudgesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiAgentJudgesQuery, TError, TData>(
      {
    queryKey: ['aiAgentJudges', variables],
    queryFn: fetcher<AiAgentJudgesQuery, AiAgentJudgesQueryVariables>(AiAgentJudgesDocument, variables),
    ...options
  }
    )};

export const CancelAiAgentEvalRunDocument = new TypedDocumentString(`
    mutation cancelAiAgentEvalRun($id: ID!) {
  cancelAiAgentEvalRun(id: $id) {
    id
    status
  }
}
    `);

export const useCancelAiAgentEvalRunMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CancelAiAgentEvalRunMutation, TError, CancelAiAgentEvalRunMutationVariables, TContext>) => {
    
    return useMutation<CancelAiAgentEvalRunMutation, TError, CancelAiAgentEvalRunMutationVariables, TContext>(
      {
    mutationKey: ['cancelAiAgentEvalRun'],
    mutationFn: (variables?: CancelAiAgentEvalRunMutationVariables) => fetcher<CancelAiAgentEvalRunMutation, CancelAiAgentEvalRunMutationVariables>(CancelAiAgentEvalRunDocument, variables)(),
    ...options
  }
    )};

export const CreateAiAgentEvalScenarioDocument = new TypedDocumentString(`
    mutation createAiAgentEvalScenario($agentEvalTestId: ID!, $name: String!, $type: AiAgentScenarioType!, $userMessage: String, $expectedOutput: String, $personaPrompt: String, $maxTurns: Int, $numberOfRuns: Int) {
  createAiAgentEvalScenario(
    agentEvalTestId: $agentEvalTestId
    name: $name
    type: $type
    userMessage: $userMessage
    expectedOutput: $expectedOutput
    personaPrompt: $personaPrompt
    maxTurns: $maxTurns
    numberOfRuns: $numberOfRuns
  ) {
    id
    name
    type
    userMessage
    expectedOutput
    personaPrompt
    maxTurns
    numberOfRuns
    judges {
      id
      name
      type
      configuration
      createdDate
      lastModifiedDate
    }
    createdDate
    lastModifiedDate
  }
}
    `);

export const useCreateAiAgentEvalScenarioMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateAiAgentEvalScenarioMutation, TError, CreateAiAgentEvalScenarioMutationVariables, TContext>) => {
    
    return useMutation<CreateAiAgentEvalScenarioMutation, TError, CreateAiAgentEvalScenarioMutationVariables, TContext>(
      {
    mutationKey: ['createAiAgentEvalScenario'],
    mutationFn: (variables?: CreateAiAgentEvalScenarioMutationVariables) => fetcher<CreateAiAgentEvalScenarioMutation, CreateAiAgentEvalScenarioMutationVariables>(CreateAiAgentEvalScenarioDocument, variables)(),
    ...options
  }
    )};

export const CreateAiAgentEvalTestDocument = new TypedDocumentString(`
    mutation createAiAgentEvalTest($workflowId: String!, $workflowNodeName: String!, $name: String!, $description: String) {
  createAiAgentEvalTest(
    workflowId: $workflowId
    workflowNodeName: $workflowNodeName
    name: $name
    description: $description
  ) {
    id
    name
    description
    createdDate
    lastModifiedDate
  }
}
    `);

export const useCreateAiAgentEvalTestMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateAiAgentEvalTestMutation, TError, CreateAiAgentEvalTestMutationVariables, TContext>) => {
    
    return useMutation<CreateAiAgentEvalTestMutation, TError, CreateAiAgentEvalTestMutationVariables, TContext>(
      {
    mutationKey: ['createAiAgentEvalTest'],
    mutationFn: (variables?: CreateAiAgentEvalTestMutationVariables) => fetcher<CreateAiAgentEvalTestMutation, CreateAiAgentEvalTestMutationVariables>(CreateAiAgentEvalTestDocument, variables)(),
    ...options
  }
    )};

export const CreateAiAgentJudgeDocument = new TypedDocumentString(`
    mutation createAiAgentJudge($workflowId: String!, $workflowNodeName: String!, $name: String!, $type: AiAgentJudgeType!, $configuration: Map!) {
  createAiAgentJudge(
    workflowId: $workflowId
    workflowNodeName: $workflowNodeName
    name: $name
    type: $type
    configuration: $configuration
  ) {
    id
    name
    type
    configuration
    createdDate
    lastModifiedDate
  }
}
    `);

export const useCreateAiAgentJudgeMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateAiAgentJudgeMutation, TError, CreateAiAgentJudgeMutationVariables, TContext>) => {
    
    return useMutation<CreateAiAgentJudgeMutation, TError, CreateAiAgentJudgeMutationVariables, TContext>(
      {
    mutationKey: ['createAiAgentJudge'],
    mutationFn: (variables?: CreateAiAgentJudgeMutationVariables) => fetcher<CreateAiAgentJudgeMutation, CreateAiAgentJudgeMutationVariables>(CreateAiAgentJudgeDocument, variables)(),
    ...options
  }
    )};

export const CreateAiAgentScenarioJudgeDocument = new TypedDocumentString(`
    mutation createAiAgentScenarioJudge($agentEvalScenarioId: ID!, $name: String!, $type: AiAgentJudgeType!, $configuration: Map!) {
  createAiAgentScenarioJudge(
    agentEvalScenarioId: $agentEvalScenarioId
    name: $name
    type: $type
    configuration: $configuration
  ) {
    id
    name
    type
    configuration
    createdDate
    lastModifiedDate
  }
}
    `);

export const useCreateAiAgentScenarioJudgeMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateAiAgentScenarioJudgeMutation, TError, CreateAiAgentScenarioJudgeMutationVariables, TContext>) => {
    
    return useMutation<CreateAiAgentScenarioJudgeMutation, TError, CreateAiAgentScenarioJudgeMutationVariables, TContext>(
      {
    mutationKey: ['createAiAgentScenarioJudge'],
    mutationFn: (variables?: CreateAiAgentScenarioJudgeMutationVariables) => fetcher<CreateAiAgentScenarioJudgeMutation, CreateAiAgentScenarioJudgeMutationVariables>(CreateAiAgentScenarioJudgeDocument, variables)(),
    ...options
  }
    )};

export const CreateAiAgentScenarioToolSimulationDocument = new TypedDocumentString(`
    mutation createAiAgentScenarioToolSimulation($agentEvalScenarioId: ID!, $toolName: String!, $responsePrompt: String!, $simulationModel: String) {
  createAiAgentScenarioToolSimulation(
    agentEvalScenarioId: $agentEvalScenarioId
    toolName: $toolName
    responsePrompt: $responsePrompt
    simulationModel: $simulationModel
  ) {
    id
    toolName
    responsePrompt
    simulationModel
  }
}
    `);

export const useCreateAiAgentScenarioToolSimulationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateAiAgentScenarioToolSimulationMutation, TError, CreateAiAgentScenarioToolSimulationMutationVariables, TContext>) => {
    
    return useMutation<CreateAiAgentScenarioToolSimulationMutation, TError, CreateAiAgentScenarioToolSimulationMutationVariables, TContext>(
      {
    mutationKey: ['createAiAgentScenarioToolSimulation'],
    mutationFn: (variables?: CreateAiAgentScenarioToolSimulationMutationVariables) => fetcher<CreateAiAgentScenarioToolSimulationMutation, CreateAiAgentScenarioToolSimulationMutationVariables>(CreateAiAgentScenarioToolSimulationDocument, variables)(),
    ...options
  }
    )};

export const DeleteAiAgentEvalScenarioDocument = new TypedDocumentString(`
    mutation deleteAiAgentEvalScenario($id: ID!) {
  deleteAiAgentEvalScenario(id: $id)
}
    `);

export const useDeleteAiAgentEvalScenarioMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAiAgentEvalScenarioMutation, TError, DeleteAiAgentEvalScenarioMutationVariables, TContext>) => {
    
    return useMutation<DeleteAiAgentEvalScenarioMutation, TError, DeleteAiAgentEvalScenarioMutationVariables, TContext>(
      {
    mutationKey: ['deleteAiAgentEvalScenario'],
    mutationFn: (variables?: DeleteAiAgentEvalScenarioMutationVariables) => fetcher<DeleteAiAgentEvalScenarioMutation, DeleteAiAgentEvalScenarioMutationVariables>(DeleteAiAgentEvalScenarioDocument, variables)(),
    ...options
  }
    )};

export const DeleteAiAgentEvalTestDocument = new TypedDocumentString(`
    mutation deleteAiAgentEvalTest($id: ID!) {
  deleteAiAgentEvalTest(id: $id)
}
    `);

export const useDeleteAiAgentEvalTestMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAiAgentEvalTestMutation, TError, DeleteAiAgentEvalTestMutationVariables, TContext>) => {
    
    return useMutation<DeleteAiAgentEvalTestMutation, TError, DeleteAiAgentEvalTestMutationVariables, TContext>(
      {
    mutationKey: ['deleteAiAgentEvalTest'],
    mutationFn: (variables?: DeleteAiAgentEvalTestMutationVariables) => fetcher<DeleteAiAgentEvalTestMutation, DeleteAiAgentEvalTestMutationVariables>(DeleteAiAgentEvalTestDocument, variables)(),
    ...options
  }
    )};

export const DeleteAiAgentJudgeDocument = new TypedDocumentString(`
    mutation deleteAiAgentJudge($id: ID!) {
  deleteAiAgentJudge(id: $id)
}
    `);

export const useDeleteAiAgentJudgeMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAiAgentJudgeMutation, TError, DeleteAiAgentJudgeMutationVariables, TContext>) => {
    
    return useMutation<DeleteAiAgentJudgeMutation, TError, DeleteAiAgentJudgeMutationVariables, TContext>(
      {
    mutationKey: ['deleteAiAgentJudge'],
    mutationFn: (variables?: DeleteAiAgentJudgeMutationVariables) => fetcher<DeleteAiAgentJudgeMutation, DeleteAiAgentJudgeMutationVariables>(DeleteAiAgentJudgeDocument, variables)(),
    ...options
  }
    )};

export const DeleteAiAgentScenarioJudgeDocument = new TypedDocumentString(`
    mutation deleteAiAgentScenarioJudge($id: ID!) {
  deleteAiAgentScenarioJudge(id: $id)
}
    `);

export const useDeleteAiAgentScenarioJudgeMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAiAgentScenarioJudgeMutation, TError, DeleteAiAgentScenarioJudgeMutationVariables, TContext>) => {
    
    return useMutation<DeleteAiAgentScenarioJudgeMutation, TError, DeleteAiAgentScenarioJudgeMutationVariables, TContext>(
      {
    mutationKey: ['deleteAiAgentScenarioJudge'],
    mutationFn: (variables?: DeleteAiAgentScenarioJudgeMutationVariables) => fetcher<DeleteAiAgentScenarioJudgeMutation, DeleteAiAgentScenarioJudgeMutationVariables>(DeleteAiAgentScenarioJudgeDocument, variables)(),
    ...options
  }
    )};

export const DeleteAiAgentScenarioToolSimulationDocument = new TypedDocumentString(`
    mutation deleteAiAgentScenarioToolSimulation($id: ID!) {
  deleteAiAgentScenarioToolSimulation(id: $id)
}
    `);

export const useDeleteAiAgentScenarioToolSimulationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAiAgentScenarioToolSimulationMutation, TError, DeleteAiAgentScenarioToolSimulationMutationVariables, TContext>) => {
    
    return useMutation<DeleteAiAgentScenarioToolSimulationMutation, TError, DeleteAiAgentScenarioToolSimulationMutationVariables, TContext>(
      {
    mutationKey: ['deleteAiAgentScenarioToolSimulation'],
    mutationFn: (variables?: DeleteAiAgentScenarioToolSimulationMutationVariables) => fetcher<DeleteAiAgentScenarioToolSimulationMutation, DeleteAiAgentScenarioToolSimulationMutationVariables>(DeleteAiAgentScenarioToolSimulationDocument, variables)(),
    ...options
  }
    )};

export const StartAiAgentEvalRunDocument = new TypedDocumentString(`
    mutation startAiAgentEvalRun($agentEvalTestId: ID!, $name: String!, $environmentId: ID!, $scenarioIds: [ID!], $aiAgentJudgeIds: [ID!]) {
  startAiAgentEvalRun(
    agentEvalTestId: $agentEvalTestId
    name: $name
    environmentId: $environmentId
    scenarioIds: $scenarioIds
    aiAgentJudgeIds: $aiAgentJudgeIds
  ) {
    id
    name
    status
    totalScenarios
    completedScenarios
    agentVersion
    createdDate
  }
}
    `);

export const useStartAiAgentEvalRunMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<StartAiAgentEvalRunMutation, TError, StartAiAgentEvalRunMutationVariables, TContext>) => {
    
    return useMutation<StartAiAgentEvalRunMutation, TError, StartAiAgentEvalRunMutationVariables, TContext>(
      {
    mutationKey: ['startAiAgentEvalRun'],
    mutationFn: (variables?: StartAiAgentEvalRunMutationVariables) => fetcher<StartAiAgentEvalRunMutation, StartAiAgentEvalRunMutationVariables>(StartAiAgentEvalRunDocument, variables)(),
    ...options
  }
    )};

export const UpdateAiAgentEvalScenarioDocument = new TypedDocumentString(`
    mutation updateAiAgentEvalScenario($id: ID!, $name: String, $userMessage: String, $expectedOutput: String, $personaPrompt: String, $maxTurns: Int, $numberOfRuns: Int) {
  updateAiAgentEvalScenario(
    id: $id
    name: $name
    userMessage: $userMessage
    expectedOutput: $expectedOutput
    personaPrompt: $personaPrompt
    maxTurns: $maxTurns
    numberOfRuns: $numberOfRuns
  ) {
    id
    name
    type
    userMessage
    expectedOutput
    personaPrompt
    maxTurns
    numberOfRuns
    judges {
      id
      name
      type
      configuration
      createdDate
      lastModifiedDate
    }
    createdDate
    lastModifiedDate
  }
}
    `);

export const useUpdateAiAgentEvalScenarioMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAiAgentEvalScenarioMutation, TError, UpdateAiAgentEvalScenarioMutationVariables, TContext>) => {
    
    return useMutation<UpdateAiAgentEvalScenarioMutation, TError, UpdateAiAgentEvalScenarioMutationVariables, TContext>(
      {
    mutationKey: ['updateAiAgentEvalScenario'],
    mutationFn: (variables?: UpdateAiAgentEvalScenarioMutationVariables) => fetcher<UpdateAiAgentEvalScenarioMutation, UpdateAiAgentEvalScenarioMutationVariables>(UpdateAiAgentEvalScenarioDocument, variables)(),
    ...options
  }
    )};

export const UpdateAiAgentEvalTestDocument = new TypedDocumentString(`
    mutation updateAiAgentEvalTest($id: ID!, $name: String, $description: String) {
  updateAiAgentEvalTest(id: $id, name: $name, description: $description) {
    id
    name
    description
    createdDate
    lastModifiedDate
  }
}
    `);

export const useUpdateAiAgentEvalTestMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAiAgentEvalTestMutation, TError, UpdateAiAgentEvalTestMutationVariables, TContext>) => {
    
    return useMutation<UpdateAiAgentEvalTestMutation, TError, UpdateAiAgentEvalTestMutationVariables, TContext>(
      {
    mutationKey: ['updateAiAgentEvalTest'],
    mutationFn: (variables?: UpdateAiAgentEvalTestMutationVariables) => fetcher<UpdateAiAgentEvalTestMutation, UpdateAiAgentEvalTestMutationVariables>(UpdateAiAgentEvalTestDocument, variables)(),
    ...options
  }
    )};

export const UpdateAiAgentJudgeDocument = new TypedDocumentString(`
    mutation updateAiAgentJudge($id: ID!, $name: String, $configuration: Map) {
  updateAiAgentJudge(id: $id, name: $name, configuration: $configuration) {
    id
    name
    type
    configuration
    createdDate
    lastModifiedDate
  }
}
    `);

export const useUpdateAiAgentJudgeMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAiAgentJudgeMutation, TError, UpdateAiAgentJudgeMutationVariables, TContext>) => {
    
    return useMutation<UpdateAiAgentJudgeMutation, TError, UpdateAiAgentJudgeMutationVariables, TContext>(
      {
    mutationKey: ['updateAiAgentJudge'],
    mutationFn: (variables?: UpdateAiAgentJudgeMutationVariables) => fetcher<UpdateAiAgentJudgeMutation, UpdateAiAgentJudgeMutationVariables>(UpdateAiAgentJudgeDocument, variables)(),
    ...options
  }
    )};

export const UpdateAiAgentScenarioJudgeDocument = new TypedDocumentString(`
    mutation updateAiAgentScenarioJudge($id: ID!, $name: String, $configuration: Map) {
  updateAiAgentScenarioJudge(id: $id, name: $name, configuration: $configuration) {
    id
    name
    type
    configuration
    createdDate
    lastModifiedDate
  }
}
    `);

export const useUpdateAiAgentScenarioJudgeMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAiAgentScenarioJudgeMutation, TError, UpdateAiAgentScenarioJudgeMutationVariables, TContext>) => {
    
    return useMutation<UpdateAiAgentScenarioJudgeMutation, TError, UpdateAiAgentScenarioJudgeMutationVariables, TContext>(
      {
    mutationKey: ['updateAiAgentScenarioJudge'],
    mutationFn: (variables?: UpdateAiAgentScenarioJudgeMutationVariables) => fetcher<UpdateAiAgentScenarioJudgeMutation, UpdateAiAgentScenarioJudgeMutationVariables>(UpdateAiAgentScenarioJudgeDocument, variables)(),
    ...options
  }
    )};

export const UpdateAiAgentScenarioToolSimulationDocument = new TypedDocumentString(`
    mutation updateAiAgentScenarioToolSimulation($id: ID!, $toolName: String, $responsePrompt: String, $simulationModel: String) {
  updateAiAgentScenarioToolSimulation(
    id: $id
    toolName: $toolName
    responsePrompt: $responsePrompt
    simulationModel: $simulationModel
  ) {
    id
    toolName
    responsePrompt
    simulationModel
  }
}
    `);

export const useUpdateAiAgentScenarioToolSimulationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAiAgentScenarioToolSimulationMutation, TError, UpdateAiAgentScenarioToolSimulationMutationVariables, TContext>) => {
    
    return useMutation<UpdateAiAgentScenarioToolSimulationMutation, TError, UpdateAiAgentScenarioToolSimulationMutationVariables, TContext>(
      {
    mutationKey: ['updateAiAgentScenarioToolSimulation'],
    mutationFn: (variables?: UpdateAiAgentScenarioToolSimulationMutationVariables) => fetcher<UpdateAiAgentScenarioToolSimulationMutation, UpdateAiAgentScenarioToolSimulationMutationVariables>(UpdateAiAgentScenarioToolSimulationDocument, variables)(),
    ...options
  }
    )};

export const DeleteAiHubChatArtifactDocument = new TypedDocumentString(`
    mutation deleteAiHubChatArtifact($input: DeleteAiHubChatArtifactInput!) {
  deleteAiHubChatArtifact(input: $input)
}
    `);

export const useDeleteAiHubChatArtifactMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAiHubChatArtifactMutation, TError, DeleteAiHubChatArtifactMutationVariables, TContext>) => {
    
    return useMutation<DeleteAiHubChatArtifactMutation, TError, DeleteAiHubChatArtifactMutationVariables, TContext>(
      {
    mutationKey: ['deleteAiHubChatArtifact'],
    mutationFn: (variables?: DeleteAiHubChatArtifactMutationVariables) => fetcher<DeleteAiHubChatArtifactMutation, DeleteAiHubChatArtifactMutationVariables>(DeleteAiHubChatArtifactDocument, variables)(),
    ...options
  }
    )};

export const RecordReferencedAiHubChatArtifactDocument = new TypedDocumentString(`
    mutation recordReferencedAiHubChatArtifact($input: RecordReferencedAiHubChatArtifactInput!) {
  recordReferencedAiHubChatArtifact(input: $input) {
    id
    chatId
    type
    action
    artifactId
    artifactName
    createdAt
  }
}
    `);

export const useRecordReferencedAiHubChatArtifactMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RecordReferencedAiHubChatArtifactMutation, TError, RecordReferencedAiHubChatArtifactMutationVariables, TContext>) => {
    
    return useMutation<RecordReferencedAiHubChatArtifactMutation, TError, RecordReferencedAiHubChatArtifactMutationVariables, TContext>(
      {
    mutationKey: ['recordReferencedAiHubChatArtifact'],
    mutationFn: (variables?: RecordReferencedAiHubChatArtifactMutationVariables) => fetcher<RecordReferencedAiHubChatArtifactMutation, RecordReferencedAiHubChatArtifactMutationVariables>(RecordReferencedAiHubChatArtifactDocument, variables)(),
    ...options
  }
    )};

export const AiHubChatActiveRunIdDocument = new TypedDocumentString(`
    query aiHubChatActiveRunId($workspaceId: ID!, $id: ID!) {
  aiHubChatActiveRunId(workspaceId: $workspaceId, id: $id)
}
    `);

export const useAiHubChatActiveRunIdQuery = <
      TData = AiHubChatActiveRunIdQuery,
      TError = unknown
    >(
      variables: AiHubChatActiveRunIdQueryVariables,
      options?: Omit<UseQueryOptions<AiHubChatActiveRunIdQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiHubChatActiveRunIdQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiHubChatActiveRunIdQuery, TError, TData>(
      {
    queryKey: ['aiHubChatActiveRunId', variables],
    queryFn: fetcher<AiHubChatActiveRunIdQuery, AiHubChatActiveRunIdQueryVariables>(AiHubChatActiveRunIdDocument, variables),
    ...options
  }
    )};

export const AiHubChatArtifactsByAiHubChatDocument = new TypedDocumentString(`
    query aiHubChatArtifactsByAiHubChat($workspaceId: ID!, $id: ID!) {
  aiHubChatArtifactsByAiHubChat(workspaceId: $workspaceId, id: $id) {
    id
    chatId
    type
    action
    artifactId
    artifactName
    metadataJson
    createdAt
  }
}
    `);

export const useAiHubChatArtifactsByAiHubChatQuery = <
      TData = AiHubChatArtifactsByAiHubChatQuery,
      TError = unknown
    >(
      variables: AiHubChatArtifactsByAiHubChatQueryVariables,
      options?: Omit<UseQueryOptions<AiHubChatArtifactsByAiHubChatQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiHubChatArtifactsByAiHubChatQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiHubChatArtifactsByAiHubChatQuery, TError, TData>(
      {
    queryKey: ['aiHubChatArtifactsByAiHubChat', variables],
    queryFn: fetcher<AiHubChatArtifactsByAiHubChatQuery, AiHubChatArtifactsByAiHubChatQueryVariables>(AiHubChatArtifactsByAiHubChatDocument, variables),
    ...options
  }
    )};

export const AiHubChatMessagesDocument = new TypedDocumentString(`
    query aiHubChatMessages($workspaceId: ID!, $id: ID!) {
  aiHubChatMessages(workspaceId: $workspaceId, id: $id) {
    id
    role
    content
    referencedResourcesJson
    timestamp
    toolEventsJson
  }
}
    `);

export const useAiHubChatMessagesQuery = <
      TData = AiHubChatMessagesQuery,
      TError = unknown
    >(
      variables: AiHubChatMessagesQueryVariables,
      options?: Omit<UseQueryOptions<AiHubChatMessagesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiHubChatMessagesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiHubChatMessagesQuery, TError, TData>(
      {
    queryKey: ['aiHubChatMessages', variables],
    queryFn: fetcher<AiHubChatMessagesQuery, AiHubChatMessagesQueryVariables>(AiHubChatMessagesDocument, variables),
    ...options
  }
    )};

export const AiHubChatsDocument = new TypedDocumentString(`
    query aiHubChats($workspaceId: ID!, $environment: Int!, $status: AiHubChatStatus) {
  aiHubChats(
    workspaceId: $workspaceId
    environment: $environment
    status: $status
  ) {
    id
    threadId
    title
    lastPreview
    status
    isOwner
    kind
    workflowExecutionId
  }
}
    `);

export const useAiHubChatsQuery = <
      TData = AiHubChatsQuery,
      TError = unknown
    >(
      variables: AiHubChatsQueryVariables,
      options?: Omit<UseQueryOptions<AiHubChatsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiHubChatsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiHubChatsQuery, TError, TData>(
      {
    queryKey: ['aiHubChats', variables],
    queryFn: fetcher<AiHubChatsQuery, AiHubChatsQueryVariables>(AiHubChatsDocument, variables),
    ...options
  }
    )};

export const AiHubRunningChatIdsDocument = new TypedDocumentString(`
    query aiHubRunningChatIds($workspaceId: ID!, $environment: Int!) {
  aiHubRunningChatIds(workspaceId: $workspaceId, environment: $environment)
}
    `);

export const useAiHubRunningChatIdsQuery = <
      TData = AiHubRunningChatIdsQuery,
      TError = unknown
    >(
      variables: AiHubRunningChatIdsQueryVariables,
      options?: Omit<UseQueryOptions<AiHubRunningChatIdsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiHubRunningChatIdsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiHubRunningChatIdsQuery, TError, TData>(
      {
    queryKey: ['aiHubRunningChatIds', variables],
    queryFn: fetcher<AiHubRunningChatIdsQuery, AiHubRunningChatIdsQueryVariables>(AiHubRunningChatIdsDocument, variables),
    ...options
  }
    )};

export const CancelAiHubRunDocument = new TypedDocumentString(`
    mutation cancelAiHubRun($workspaceId: ID!, $id: ID!, $runId: String) {
  cancelAiHubRun(workspaceId: $workspaceId, id: $id, runId: $runId)
}
    `);

export const useCancelAiHubRunMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CancelAiHubRunMutation, TError, CancelAiHubRunMutationVariables, TContext>) => {
    
    return useMutation<CancelAiHubRunMutation, TError, CancelAiHubRunMutationVariables, TContext>(
      {
    mutationKey: ['cancelAiHubRun'],
    mutationFn: (variables?: CancelAiHubRunMutationVariables) => fetcher<CancelAiHubRunMutation, CancelAiHubRunMutationVariables>(CancelAiHubRunDocument, variables)(),
    ...options
  }
    )};

export const CreateAiHubChatDocument = new TypedDocumentString(`
    mutation createAiHubChat($workspaceId: ID!, $environment: Int!, $threadId: String!) {
  createAiHubChat(
    workspaceId: $workspaceId
    environment: $environment
    threadId: $threadId
  ) {
    id
    threadId
    title
    lastPreview
    status
    isOwner
    kind
    workflowExecutionId
  }
}
    `);

export const useCreateAiHubChatMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateAiHubChatMutation, TError, CreateAiHubChatMutationVariables, TContext>) => {
    
    return useMutation<CreateAiHubChatMutation, TError, CreateAiHubChatMutationVariables, TContext>(
      {
    mutationKey: ['createAiHubChat'],
    mutationFn: (variables?: CreateAiHubChatMutationVariables) => fetcher<CreateAiHubChatMutation, CreateAiHubChatMutationVariables>(CreateAiHubChatDocument, variables)(),
    ...options
  }
    )};

export const CreateWorkflowChatAiHubChatDocument = new TypedDocumentString(`
    mutation createWorkflowChatAiHubChat($workspaceId: ID!, $environment: Int!, $workflowExecutionId: String!, $title: String) {
  createWorkflowChatAiHubChat(
    workspaceId: $workspaceId
    environment: $environment
    workflowExecutionId: $workflowExecutionId
    title: $title
  ) {
    id
    threadId
    title
    lastPreview
    status
    isOwner
    kind
    workflowExecutionId
  }
}
    `);

export const useCreateWorkflowChatAiHubChatMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateWorkflowChatAiHubChatMutation, TError, CreateWorkflowChatAiHubChatMutationVariables, TContext>) => {
    
    return useMutation<CreateWorkflowChatAiHubChatMutation, TError, CreateWorkflowChatAiHubChatMutationVariables, TContext>(
      {
    mutationKey: ['createWorkflowChatAiHubChat'],
    mutationFn: (variables?: CreateWorkflowChatAiHubChatMutationVariables) => fetcher<CreateWorkflowChatAiHubChatMutation, CreateWorkflowChatAiHubChatMutationVariables>(CreateWorkflowChatAiHubChatDocument, variables)(),
    ...options
  }
    )};

export const DecideAiHubWorkflowChatApprovalDocument = new TypedDocumentString(`
    mutation decideAiHubWorkflowChatApproval($workspaceId: ID!, $id: ID!, $resumeId: String!, $approved: Boolean, $data: Map) {
  decideAiHubWorkflowChatApproval(
    workspaceId: $workspaceId
    id: $id
    resumeId: $resumeId
    approved: $approved
    data: $data
  )
}
    `);

export const useDecideAiHubWorkflowChatApprovalMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DecideAiHubWorkflowChatApprovalMutation, TError, DecideAiHubWorkflowChatApprovalMutationVariables, TContext>) => {
    
    return useMutation<DecideAiHubWorkflowChatApprovalMutation, TError, DecideAiHubWorkflowChatApprovalMutationVariables, TContext>(
      {
    mutationKey: ['decideAiHubWorkflowChatApproval'],
    mutationFn: (variables?: DecideAiHubWorkflowChatApprovalMutationVariables) => fetcher<DecideAiHubWorkflowChatApprovalMutation, DecideAiHubWorkflowChatApprovalMutationVariables>(DecideAiHubWorkflowChatApprovalDocument, variables)(),
    ...options
  }
    )};

export const DeleteAiHubChatDocument = new TypedDocumentString(`
    mutation deleteAiHubChat($workspaceId: ID!, $id: ID!) {
  deleteAiHubChat(workspaceId: $workspaceId, id: $id)
}
    `);

export const useDeleteAiHubChatMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAiHubChatMutation, TError, DeleteAiHubChatMutationVariables, TContext>) => {
    
    return useMutation<DeleteAiHubChatMutation, TError, DeleteAiHubChatMutationVariables, TContext>(
      {
    mutationKey: ['deleteAiHubChat'],
    mutationFn: (variables?: DeleteAiHubChatMutationVariables) => fetcher<DeleteAiHubChatMutation, DeleteAiHubChatMutationVariables>(DeleteAiHubChatDocument, variables)(),
    ...options
  }
    )};

export const FollowAiHubWorkflowChatRequestsDocument = new TypedDocumentString(`
    mutation followAiHubWorkflowChatRequests($workspaceId: ID!, $id: ID!) {
  followAiHubWorkflowChatRequests(workspaceId: $workspaceId, id: $id) {
    closedResumeIds
    openResumeIds
    workingResumeIds
  }
}
    `);

export const useFollowAiHubWorkflowChatRequestsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<FollowAiHubWorkflowChatRequestsMutation, TError, FollowAiHubWorkflowChatRequestsMutationVariables, TContext>) => {
    
    return useMutation<FollowAiHubWorkflowChatRequestsMutation, TError, FollowAiHubWorkflowChatRequestsMutationVariables, TContext>(
      {
    mutationKey: ['followAiHubWorkflowChatRequests'],
    mutationFn: (variables?: FollowAiHubWorkflowChatRequestsMutationVariables) => fetcher<FollowAiHubWorkflowChatRequestsMutation, FollowAiHubWorkflowChatRequestsMutationVariables>(FollowAiHubWorkflowChatRequestsDocument, variables)(),
    ...options
  }
    )};

export const GenerateAiHubChatTitleDocument = new TypedDocumentString(`
    mutation generateAiHubChatTitle($workspaceId: ID!, $id: ID!) {
  generateAiHubChatTitle(workspaceId: $workspaceId, id: $id) {
    id
    threadId
    title
    lastPreview
    status
    isOwner
    kind
    workflowExecutionId
  }
}
    `);

export const useGenerateAiHubChatTitleMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<GenerateAiHubChatTitleMutation, TError, GenerateAiHubChatTitleMutationVariables, TContext>) => {
    
    return useMutation<GenerateAiHubChatTitleMutation, TError, GenerateAiHubChatTitleMutationVariables, TContext>(
      {
    mutationKey: ['generateAiHubChatTitle'],
    mutationFn: (variables?: GenerateAiHubChatTitleMutationVariables) => fetcher<GenerateAiHubChatTitleMutation, GenerateAiHubChatTitleMutationVariables>(GenerateAiHubChatTitleDocument, variables)(),
    ...options
  }
    )};

export const TruncateAiHubChatMessagesDocument = new TypedDocumentString(`
    mutation truncateAiHubChatMessages($workspaceId: ID!, $id: ID!, $messageId: String!, $keepMessage: Boolean!) {
  truncateAiHubChatMessages(
    workspaceId: $workspaceId
    id: $id
    messageId: $messageId
    keepMessage: $keepMessage
  )
}
    `);

export const useTruncateAiHubChatMessagesMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<TruncateAiHubChatMessagesMutation, TError, TruncateAiHubChatMessagesMutationVariables, TContext>) => {
    
    return useMutation<TruncateAiHubChatMessagesMutation, TError, TruncateAiHubChatMessagesMutationVariables, TContext>(
      {
    mutationKey: ['truncateAiHubChatMessages'],
    mutationFn: (variables?: TruncateAiHubChatMessagesMutationVariables) => fetcher<TruncateAiHubChatMessagesMutation, TruncateAiHubChatMessagesMutationVariables>(TruncateAiHubChatMessagesDocument, variables)(),
    ...options
  }
    )};

export const UpdateAiHubChatDocument = new TypedDocumentString(`
    mutation updateAiHubChat($input: AiHubChatPatchInput!) {
  updateAiHubChat(input: $input) {
    id
    threadId
    title
    lastPreview
    status
    isOwner
    kind
    workflowExecutionId
  }
}
    `);

export const useUpdateAiHubChatMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAiHubChatMutation, TError, UpdateAiHubChatMutationVariables, TContext>) => {
    
    return useMutation<UpdateAiHubChatMutation, TError, UpdateAiHubChatMutationVariables, TContext>(
      {
    mutationKey: ['updateAiHubChat'],
    mutationFn: (variables?: UpdateAiHubChatMutationVariables) => fetcher<UpdateAiHubChatMutation, UpdateAiHubChatMutationVariables>(UpdateAiHubChatDocument, variables)(),
    ...options
  }
    )};

export const AiHubDisabledToolsDocument = new TypedDocumentString(`
    query aiHubDisabledTools($workspaceId: ID!, $threadId: String) {
  aiHubDisabledTools(workspaceId: $workspaceId, threadId: $threadId) {
    id
    threadId
    componentName
    toolName
  }
}
    `);

export const useAiHubDisabledToolsQuery = <
      TData = AiHubDisabledToolsQuery,
      TError = unknown
    >(
      variables: AiHubDisabledToolsQueryVariables,
      options?: Omit<UseQueryOptions<AiHubDisabledToolsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiHubDisabledToolsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiHubDisabledToolsQuery, TError, TData>(
      {
    queryKey: ['aiHubDisabledTools', variables],
    queryFn: fetcher<AiHubDisabledToolsQuery, AiHubDisabledToolsQueryVariables>(AiHubDisabledToolsDocument, variables),
    ...options
  }
    )};

export const UpdateAiHubToolEnabledDocument = new TypedDocumentString(`
    mutation updateAiHubToolEnabled($workspaceId: ID!, $threadId: String, $componentName: String!, $toolName: String, $enabled: Boolean!) {
  updateAiHubToolEnabled(
    workspaceId: $workspaceId
    threadId: $threadId
    componentName: $componentName
    toolName: $toolName
    enabled: $enabled
  )
}
    `);

export const useUpdateAiHubToolEnabledMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAiHubToolEnabledMutation, TError, UpdateAiHubToolEnabledMutationVariables, TContext>) => {
    
    return useMutation<UpdateAiHubToolEnabledMutation, TError, UpdateAiHubToolEnabledMutationVariables, TContext>(
      {
    mutationKey: ['updateAiHubToolEnabled'],
    mutationFn: (variables?: UpdateAiHubToolEnabledMutationVariables) => fetcher<UpdateAiHubToolEnabledMutation, UpdateAiHubToolEnabledMutationVariables>(UpdateAiHubToolEnabledDocument, variables)(),
    ...options
  }
    )};

export const AiHubToolApprovalDefaultToolNamesDocument = new TypedDocumentString(`
    query aiHubToolApprovalDefaultToolNames {
  aiHubToolApprovalDefaultToolNames
}
    `);

export const useAiHubToolApprovalDefaultToolNamesQuery = <
      TData = AiHubToolApprovalDefaultToolNamesQuery,
      TError = unknown
    >(
      variables?: AiHubToolApprovalDefaultToolNamesQueryVariables,
      options?: Omit<UseQueryOptions<AiHubToolApprovalDefaultToolNamesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiHubToolApprovalDefaultToolNamesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiHubToolApprovalDefaultToolNamesQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['aiHubToolApprovalDefaultToolNames'] : ['aiHubToolApprovalDefaultToolNames', variables],
    queryFn: fetcher<AiHubToolApprovalDefaultToolNamesQuery, AiHubToolApprovalDefaultToolNamesQueryVariables>(AiHubToolApprovalDefaultToolNamesDocument, variables),
    ...options
  }
    )};

export const AiHubToolApprovalRulesDocument = new TypedDocumentString(`
    query aiHubToolApprovalRules($workspaceId: ID!) {
  aiHubToolApprovalRules(workspaceId: $workspaceId) {
    id
    workspaceId
    toolName
    mode
  }
}
    `);

export const useAiHubToolApprovalRulesQuery = <
      TData = AiHubToolApprovalRulesQuery,
      TError = unknown
    >(
      variables: AiHubToolApprovalRulesQueryVariables,
      options?: Omit<UseQueryOptions<AiHubToolApprovalRulesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiHubToolApprovalRulesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiHubToolApprovalRulesQuery, TError, TData>(
      {
    queryKey: ['aiHubToolApprovalRules', variables],
    queryFn: fetcher<AiHubToolApprovalRulesQuery, AiHubToolApprovalRulesQueryVariables>(AiHubToolApprovalRulesDocument, variables),
    ...options
  }
    )};

export const AiHubToolApprovalsDocument = new TypedDocumentString(`
    query aiHubToolApprovals($workspaceId: ID!, $chatId: ID!) {
  aiHubToolApprovals(workspaceId: $workspaceId, chatId: $chatId) {
    id
    chatId
    toolName
    componentName
    arguments
    status
    decidedByUserId
    comment
    expiresAt
    executionError
  }
}
    `);

export const useAiHubToolApprovalsQuery = <
      TData = AiHubToolApprovalsQuery,
      TError = unknown
    >(
      variables: AiHubToolApprovalsQueryVariables,
      options?: Omit<UseQueryOptions<AiHubToolApprovalsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiHubToolApprovalsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiHubToolApprovalsQuery, TError, TData>(
      {
    queryKey: ['aiHubToolApprovals', variables],
    queryFn: fetcher<AiHubToolApprovalsQuery, AiHubToolApprovalsQueryVariables>(AiHubToolApprovalsDocument, variables),
    ...options
  }
    )};

export const CreateAiHubToolApprovalRuleDocument = new TypedDocumentString(`
    mutation createAiHubToolApprovalRule($workspaceId: ID!, $toolName: String!, $mode: AiHubToolApprovalRuleMode!) {
  createAiHubToolApprovalRule(
    workspaceId: $workspaceId
    toolName: $toolName
    mode: $mode
  ) {
    id
    workspaceId
    toolName
    mode
  }
}
    `);

export const useCreateAiHubToolApprovalRuleMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateAiHubToolApprovalRuleMutation, TError, CreateAiHubToolApprovalRuleMutationVariables, TContext>) => {
    
    return useMutation<CreateAiHubToolApprovalRuleMutation, TError, CreateAiHubToolApprovalRuleMutationVariables, TContext>(
      {
    mutationKey: ['createAiHubToolApprovalRule'],
    mutationFn: (variables?: CreateAiHubToolApprovalRuleMutationVariables) => fetcher<CreateAiHubToolApprovalRuleMutation, CreateAiHubToolApprovalRuleMutationVariables>(CreateAiHubToolApprovalRuleDocument, variables)(),
    ...options
  }
    )};

export const DeleteAiHubToolApprovalRuleDocument = new TypedDocumentString(`
    mutation deleteAiHubToolApprovalRule($workspaceId: ID!, $ruleId: ID!) {
  deleteAiHubToolApprovalRule(workspaceId: $workspaceId, ruleId: $ruleId)
}
    `);

export const useDeleteAiHubToolApprovalRuleMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAiHubToolApprovalRuleMutation, TError, DeleteAiHubToolApprovalRuleMutationVariables, TContext>) => {
    
    return useMutation<DeleteAiHubToolApprovalRuleMutation, TError, DeleteAiHubToolApprovalRuleMutationVariables, TContext>(
      {
    mutationKey: ['deleteAiHubToolApprovalRule'],
    mutationFn: (variables?: DeleteAiHubToolApprovalRuleMutationVariables) => fetcher<DeleteAiHubToolApprovalRuleMutation, DeleteAiHubToolApprovalRuleMutationVariables>(DeleteAiHubToolApprovalRuleDocument, variables)(),
    ...options
  }
    )};

export const ResolveAiHubToolApprovalDocument = new TypedDocumentString(`
    mutation resolveAiHubToolApproval($workspaceId: ID!, $approvalId: ID!, $approved: Boolean!, $comment: String) {
  resolveAiHubToolApproval(
    workspaceId: $workspaceId
    approvalId: $approvalId
    approved: $approved
    comment: $comment
  ) {
    runId
    approval {
      id
      status
      executionError
    }
  }
}
    `);

export const useResolveAiHubToolApprovalMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<ResolveAiHubToolApprovalMutation, TError, ResolveAiHubToolApprovalMutationVariables, TContext>) => {
    
    return useMutation<ResolveAiHubToolApprovalMutation, TError, ResolveAiHubToolApprovalMutationVariables, TContext>(
      {
    mutationKey: ['resolveAiHubToolApproval'],
    mutationFn: (variables?: ResolveAiHubToolApprovalMutationVariables) => fetcher<ResolveAiHubToolApprovalMutation, ResolveAiHubToolApprovalMutationVariables>(ResolveAiHubToolApprovalDocument, variables)(),
    ...options
  }
    )};

export const AiAutoMemoriesDocument = new TypedDocumentString(`
    query aiAutoMemories($workspaceId: ID!, $environment: Int!, $principal: AiAutoMemoryPrincipalInput) {
  aiAutoMemories(
    workspaceId: $workspaceId
    environment: $environment
    principal: $principal
  ) {
    id
    workspaceId
    principalType
    principalId
    name
    title
    description
    environmentId
    createdAt
    updatedAt
    version
    workflowUuid
  }
}
    `);

export const useAiAutoMemoriesQuery = <
      TData = AiAutoMemoriesQuery,
      TError = unknown
    >(
      variables: AiAutoMemoriesQueryVariables,
      options?: Omit<UseQueryOptions<AiAutoMemoriesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiAutoMemoriesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiAutoMemoriesQuery, TError, TData>(
      {
    queryKey: ['aiAutoMemories', variables],
    queryFn: fetcher<AiAutoMemoriesQuery, AiAutoMemoriesQueryVariables>(AiAutoMemoriesDocument, variables),
    ...options
  }
    )};

export const AiAutoMemoryDocument = new TypedDocumentString(`
    query aiAutoMemory($workspaceId: ID!, $id: ID!, $environment: Int!, $principal: AiAutoMemoryPrincipalInput) {
  aiAutoMemory(
    workspaceId: $workspaceId
    id: $id
    environment: $environment
    principal: $principal
  ) {
    id
    workspaceId
    principalType
    principalId
    name
    title
    description
    content
    environmentId
    createdAt
    updatedAt
    version
    workflowUuid
  }
}
    `);

export const useAiAutoMemoryQuery = <
      TData = AiAutoMemoryQuery,
      TError = unknown
    >(
      variables: AiAutoMemoryQueryVariables,
      options?: Omit<UseQueryOptions<AiAutoMemoryQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiAutoMemoryQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiAutoMemoryQuery, TError, TData>(
      {
    queryKey: ['aiAutoMemory', variables],
    queryFn: fetcher<AiAutoMemoryQuery, AiAutoMemoryQueryVariables>(AiAutoMemoryDocument, variables),
    ...options
  }
    )};

export const AiAutoMemoryPrincipalsDocument = new TypedDocumentString(`
    query aiAutoMemoryPrincipals($workspaceId: ID!, $environment: Int!) {
  aiAutoMemoryPrincipals(workspaceId: $workspaceId, environment: $environment) {
    principalType
    principalId
    label
    memoryCount
  }
}
    `);

export const useAiAutoMemoryPrincipalsQuery = <
      TData = AiAutoMemoryPrincipalsQuery,
      TError = unknown
    >(
      variables: AiAutoMemoryPrincipalsQueryVariables,
      options?: Omit<UseQueryOptions<AiAutoMemoryPrincipalsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiAutoMemoryPrincipalsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiAutoMemoryPrincipalsQuery, TError, TData>(
      {
    queryKey: ['aiAutoMemoryPrincipals', variables],
    queryFn: fetcher<AiAutoMemoryPrincipalsQuery, AiAutoMemoryPrincipalsQueryVariables>(AiAutoMemoryPrincipalsDocument, variables),
    ...options
  }
    )};

export const DeleteAiAutoMemoryDocument = new TypedDocumentString(`
    mutation deleteAiAutoMemory($workspaceId: ID!, $id: ID!, $environment: Int!, $principal: AiAutoMemoryPrincipalInput) {
  deleteAiAutoMemory(
    workspaceId: $workspaceId
    id: $id
    environment: $environment
    principal: $principal
  )
}
    `);

export const useDeleteAiAutoMemoryMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAiAutoMemoryMutation, TError, DeleteAiAutoMemoryMutationVariables, TContext>) => {
    
    return useMutation<DeleteAiAutoMemoryMutation, TError, DeleteAiAutoMemoryMutationVariables, TContext>(
      {
    mutationKey: ['deleteAiAutoMemory'],
    mutationFn: (variables?: DeleteAiAutoMemoryMutationVariables) => fetcher<DeleteAiAutoMemoryMutation, DeleteAiAutoMemoryMutationVariables>(DeleteAiAutoMemoryDocument, variables)(),
    ...options
  }
    )};

export const UpdateAiAutoMemoryDocument = new TypedDocumentString(`
    mutation updateAiAutoMemory($input: UpdateAiAutoMemoryInput!) {
  updateAiAutoMemory(input: $input) {
    id
    workspaceId
    principalType
    principalId
    name
    title
    description
    content
    environmentId
    createdAt
    updatedAt
    version
  }
}
    `);

export const useUpdateAiAutoMemoryMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAiAutoMemoryMutation, TError, UpdateAiAutoMemoryMutationVariables, TContext>) => {
    
    return useMutation<UpdateAiAutoMemoryMutation, TError, UpdateAiAutoMemoryMutationVariables, TContext>(
      {
    mutationKey: ['updateAiAutoMemory'],
    mutationFn: (variables?: UpdateAiAutoMemoryMutationVariables) => fetcher<UpdateAiAutoMemoryMutation, UpdateAiAutoMemoryMutationVariables>(UpdateAiAutoMemoryDocument, variables)(),
    ...options
  }
    )};

export const AiSkillDocument = new TypedDocumentString(`
    query aiSkill($id: ID!) {
  aiSkill(id: $id) {
    id
    name
    description
    createdBy
    createdDate
    lastModifiedDate
  }
}
    `);

export const useAiSkillQuery = <
      TData = AiSkillQuery,
      TError = unknown
    >(
      variables: AiSkillQueryVariables,
      options?: Omit<UseQueryOptions<AiSkillQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiSkillQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiSkillQuery, TError, TData>(
      {
    queryKey: ['aiSkill', variables],
    queryFn: fetcher<AiSkillQuery, AiSkillQueryVariables>(AiSkillDocument, variables),
    ...options
  }
    )};

export const AiSkillFileContentDocument = new TypedDocumentString(`
    query aiSkillFileContent($id: ID!, $path: String!) {
  aiSkillFileContent(id: $id, path: $path)
}
    `);

export const useAiSkillFileContentQuery = <
      TData = AiSkillFileContentQuery,
      TError = unknown
    >(
      variables: AiSkillFileContentQueryVariables,
      options?: Omit<UseQueryOptions<AiSkillFileContentQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiSkillFileContentQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiSkillFileContentQuery, TError, TData>(
      {
    queryKey: ['aiSkillFileContent', variables],
    queryFn: fetcher<AiSkillFileContentQuery, AiSkillFileContentQueryVariables>(AiSkillFileContentDocument, variables),
    ...options
  }
    )};

export const AiSkillFilePathsDocument = new TypedDocumentString(`
    query aiSkillFilePaths($id: ID!) {
  aiSkillFilePaths(id: $id)
}
    `);

export const useAiSkillFilePathsQuery = <
      TData = AiSkillFilePathsQuery,
      TError = unknown
    >(
      variables: AiSkillFilePathsQueryVariables,
      options?: Omit<UseQueryOptions<AiSkillFilePathsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiSkillFilePathsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiSkillFilePathsQuery, TError, TData>(
      {
    queryKey: ['aiSkillFilePaths', variables],
    queryFn: fetcher<AiSkillFilePathsQuery, AiSkillFilePathsQueryVariables>(AiSkillFilePathsDocument, variables),
    ...options
  }
    )};

export const AiSkillTagsDocument = new TypedDocumentString(`
    query aiSkillTags {
  aiSkillTags {
    id
    name
  }
}
    `);

export const useAiSkillTagsQuery = <
      TData = AiSkillTagsQuery,
      TError = unknown
    >(
      variables?: AiSkillTagsQueryVariables,
      options?: Omit<UseQueryOptions<AiSkillTagsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiSkillTagsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiSkillTagsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['aiSkillTags'] : ['aiSkillTags', variables],
    queryFn: fetcher<AiSkillTagsQuery, AiSkillTagsQueryVariables>(AiSkillTagsDocument, variables),
    ...options
  }
    )};

export const AiSkillsDocument = new TypedDocumentString(`
    query aiSkills {
  aiSkills {
    id
    name
    description
    createdBy
    tags {
      id
      name
    }
    createdDate
    lastModifiedDate
  }
}
    `);

export const useAiSkillsQuery = <
      TData = AiSkillsQuery,
      TError = unknown
    >(
      variables?: AiSkillsQueryVariables,
      options?: Omit<UseQueryOptions<AiSkillsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiSkillsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiSkillsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['aiSkills'] : ['aiSkills', variables],
    queryFn: fetcher<AiSkillsQuery, AiSkillsQueryVariables>(AiSkillsDocument, variables),
    ...options
  }
    )};

export const CreateAdditionalFilesInSkillDocument = new TypedDocumentString(`
    mutation createAdditionalFilesInSkill($id: ID!, $additionalFiles: Map!) {
  createAdditionalFilesInSkill(id: $id, additionalFiles: $additionalFiles) {
    description
    id
    lastModifiedDate
    name
  }
}
    `);

export const useCreateAdditionalFilesInSkillMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateAdditionalFilesInSkillMutation, TError, CreateAdditionalFilesInSkillMutationVariables, TContext>) => {
    
    return useMutation<CreateAdditionalFilesInSkillMutation, TError, CreateAdditionalFilesInSkillMutationVariables, TContext>(
      {
    mutationKey: ['createAdditionalFilesInSkill'],
    mutationFn: (variables?: CreateAdditionalFilesInSkillMutationVariables) => fetcher<CreateAdditionalFilesInSkillMutation, CreateAdditionalFilesInSkillMutationVariables>(CreateAdditionalFilesInSkillDocument, variables)(),
    ...options
  }
    )};

export const CreateAiSkillDocument = new TypedDocumentString(`
    mutation createAiSkill($name: String!, $description: String, $filename: String!, $fileBytes: String!) {
  createAiSkill(
    name: $name
    description: $description
    filename: $filename
    fileBytes: $fileBytes
  ) {
    id
    name
    description
    createdDate
    lastModifiedDate
  }
}
    `);

export const useCreateAiSkillMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateAiSkillMutation, TError, CreateAiSkillMutationVariables, TContext>) => {
    
    return useMutation<CreateAiSkillMutation, TError, CreateAiSkillMutationVariables, TContext>(
      {
    mutationKey: ['createAiSkill'],
    mutationFn: (variables?: CreateAiSkillMutationVariables) => fetcher<CreateAiSkillMutation, CreateAiSkillMutationVariables>(CreateAiSkillDocument, variables)(),
    ...options
  }
    )};

export const CreateAiSkillFromInstructionsDocument = new TypedDocumentString(`
    mutation createAiSkillFromInstructions($name: String!, $description: String, $instructions: String!) {
  createAiSkillFromInstructions(
    name: $name
    description: $description
    instructions: $instructions
  ) {
    id
    name
    description
    createdDate
    lastModifiedDate
  }
}
    `);

export const useCreateAiSkillFromInstructionsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateAiSkillFromInstructionsMutation, TError, CreateAiSkillFromInstructionsMutationVariables, TContext>) => {
    
    return useMutation<CreateAiSkillFromInstructionsMutation, TError, CreateAiSkillFromInstructionsMutationVariables, TContext>(
      {
    mutationKey: ['createAiSkillFromInstructions'],
    mutationFn: (variables?: CreateAiSkillFromInstructionsMutationVariables) => fetcher<CreateAiSkillFromInstructionsMutation, CreateAiSkillFromInstructionsMutationVariables>(CreateAiSkillFromInstructionsDocument, variables)(),
    ...options
  }
    )};

export const DeleteAiSkillDocument = new TypedDocumentString(`
    mutation deleteAiSkill($id: ID!) {
  deleteAiSkill(id: $id)
}
    `);

export const useDeleteAiSkillMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAiSkillMutation, TError, DeleteAiSkillMutationVariables, TContext>) => {
    
    return useMutation<DeleteAiSkillMutation, TError, DeleteAiSkillMutationVariables, TContext>(
      {
    mutationKey: ['deleteAiSkill'],
    mutationFn: (variables?: DeleteAiSkillMutationVariables) => fetcher<DeleteAiSkillMutation, DeleteAiSkillMutationVariables>(DeleteAiSkillDocument, variables)(),
    ...options
  }
    )};

export const RemoveFileInSkillDocument = new TypedDocumentString(`
    mutation removeFileInSkill($id: ID!, $path: String!) {
  removeFileInSkill(id: $id, path: $path) {
    description
    id
    lastModifiedDate
    name
  }
}
    `);

export const useRemoveFileInSkillMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RemoveFileInSkillMutation, TError, RemoveFileInSkillMutationVariables, TContext>) => {
    
    return useMutation<RemoveFileInSkillMutation, TError, RemoveFileInSkillMutationVariables, TContext>(
      {
    mutationKey: ['removeFileInSkill'],
    mutationFn: (variables?: RemoveFileInSkillMutationVariables) => fetcher<RemoveFileInSkillMutation, RemoveFileInSkillMutationVariables>(RemoveFileInSkillDocument, variables)(),
    ...options
  }
    )};

export const UpdateAiSkillDocument = new TypedDocumentString(`
    mutation updateAiSkill($id: ID!, $name: String!, $description: String) {
  updateAiSkill(id: $id, name: $name, description: $description) {
    id
    name
    description
    createdDate
    lastModifiedDate
  }
}
    `);

export const useUpdateAiSkillMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAiSkillMutation, TError, UpdateAiSkillMutationVariables, TContext>) => {
    
    return useMutation<UpdateAiSkillMutation, TError, UpdateAiSkillMutationVariables, TContext>(
      {
    mutationKey: ['updateAiSkill'],
    mutationFn: (variables?: UpdateAiSkillMutationVariables) => fetcher<UpdateAiSkillMutation, UpdateAiSkillMutationVariables>(UpdateAiSkillDocument, variables)(),
    ...options
  }
    )};

export const UpdateAiSkillContentDocument = new TypedDocumentString(`
    mutation updateAiSkillContent($id: ID!, $path: String, $content: String!) {
  updateAiSkillContent(id: $id, path: $path, content: $content) {
    description
    id
    lastModifiedDate
    name
  }
}
    `);

export const useUpdateAiSkillContentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAiSkillContentMutation, TError, UpdateAiSkillContentMutationVariables, TContext>) => {
    
    return useMutation<UpdateAiSkillContentMutation, TError, UpdateAiSkillContentMutationVariables, TContext>(
      {
    mutationKey: ['updateAiSkillContent'],
    mutationFn: (variables?: UpdateAiSkillContentMutationVariables) => fetcher<UpdateAiSkillContentMutation, UpdateAiSkillContentMutationVariables>(UpdateAiSkillContentDocument, variables)(),
    ...options
  }
    )};

export const UpdateAiSkillTagsDocument = new TypedDocumentString(`
    mutation updateAiSkillTags($id: ID!, $tags: [AiSkillTagInput!]) {
  updateAiSkillTags(id: $id, tags: $tags) {
    id
  }
}
    `);

export const useUpdateAiSkillTagsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAiSkillTagsMutation, TError, UpdateAiSkillTagsMutationVariables, TContext>) => {
    
    return useMutation<UpdateAiSkillTagsMutation, TError, UpdateAiSkillTagsMutationVariables, TContext>(
      {
    mutationKey: ['updateAiSkillTags'],
    mutationFn: (variables?: UpdateAiSkillTagsMutationVariables) => fetcher<UpdateAiSkillTagsMutation, UpdateAiSkillTagsMutationVariables>(UpdateAiSkillTagsDocument, variables)(),
    ...options
  }
    )};

export const AuditEventsDocument = new TypedDocumentString(`
    query AuditEvents($eventType: String, $fromDate: Long, $toDate: Long, $search: String, $platform: PlatformType, $page: Int, $size: Int) {
  auditEvents(
    eventType: $eventType
    fromDate: $fromDate
    toDate: $toDate
    search: $search
    platform: $platform
    page: $page
    size: $size
  ) {
    content {
      data {
        key
        value
      }
      eventDate
      eventType
      id
      outcome
      platform
      principal
    }
    number
    size
    totalElements
    totalPages
  }
}
    `);

export const useAuditEventsQuery = <
      TData = AuditEventsQuery,
      TError = unknown
    >(
      variables?: AuditEventsQueryVariables,
      options?: Omit<UseQueryOptions<AuditEventsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AuditEventsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AuditEventsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['AuditEvents'] : ['AuditEvents', variables],
    queryFn: fetcher<AuditEventsQuery, AuditEventsQueryVariables>(AuditEventsDocument, variables),
    ...options
  }
    )};

export const AuditEventTypesDocument = new TypedDocumentString(`
    query AuditEventTypes {
  auditEventTypes
}
    `);

export const useAuditEventTypesQuery = <
      TData = AuditEventTypesQuery,
      TError = unknown
    >(
      variables?: AuditEventTypesQueryVariables,
      options?: Omit<UseQueryOptions<AuditEventTypesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AuditEventTypesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AuditEventTypesQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['AuditEventTypes'] : ['AuditEventTypes', variables],
    queryFn: fetcher<AuditEventTypesQuery, AuditEventTypesQueryVariables>(AuditEventTypesDocument, variables),
    ...options
  }
    )};

export const AddAiAgentChannelDocument = new TypedDocumentString(`
    mutation addAiAgentChannel($input: AddAiAgentChannelInput!) {
  addAiAgentChannel(input: $input) {
    id
    channelType
    position
    parameters
    connectionId
  }
}
    `);

export const useAddAiAgentChannelMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<AddAiAgentChannelMutation, TError, AddAiAgentChannelMutationVariables, TContext>) => {
    
    return useMutation<AddAiAgentChannelMutation, TError, AddAiAgentChannelMutationVariables, TContext>(
      {
    mutationKey: ['addAiAgentChannel'],
    mutationFn: (variables?: AddAiAgentChannelMutationVariables) => fetcher<AddAiAgentChannelMutation, AddAiAgentChannelMutationVariables>(AddAiAgentChannelDocument, variables)(),
    ...options
  }
    )};

export const AddAiAgentElementDocument = new TypedDocumentString(`
    mutation addAiAgentElement($input: AddAiAgentElementInput!) {
  addAiAgentElement(input: $input) {
    id
    kind
    referenceId
    position
    parameters
    connectionId
  }
}
    `);

export const useAddAiAgentElementMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<AddAiAgentElementMutation, TError, AddAiAgentElementMutationVariables, TContext>) => {
    
    return useMutation<AddAiAgentElementMutation, TError, AddAiAgentElementMutationVariables, TContext>(
      {
    mutationKey: ['addAiAgentElement'],
    mutationFn: (variables?: AddAiAgentElementMutationVariables) => fetcher<AddAiAgentElementMutation, AddAiAgentElementMutationVariables>(AddAiAgentElementDocument, variables)(),
    ...options
  }
    )};

export const AiAgentDocument = new TypedDocumentString(`
    query aiAgent($id: ID!) {
  aiAgent(id: $id) {
    id
    name
    title
    description
    instructions
    workspaceId
    projectId
    uuid
    projectWorkflowUuid
    unpublishedChanges
    lastPublishedVersion
    channels {
      id
      channelType
      position
      parameters
      connectionId
    }
    elements {
      id
      kind
      referenceId
      position
      parameters
      connectionId
    }
    respondents {
      activeAccount
      id
      name
      place
    }
    respondentsProblem
    settings
    lastModifiedDate
    draftWorkflowId
  }
}
    `);

export const useAiAgentQuery = <
      TData = AiAgentQuery,
      TError = unknown
    >(
      variables: AiAgentQueryVariables,
      options?: Omit<UseQueryOptions<AiAgentQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiAgentQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiAgentQuery, TError, TData>(
      {
    queryKey: ['aiAgent', variables],
    queryFn: fetcher<AiAgentQuery, AiAgentQueryVariables>(AiAgentDocument, variables),
    ...options
  }
    )};

export const AiAgentChannelDefinitionsDocument = new TypedDocumentString(`
    query aiAgentChannelDefinitions {
  aiAgentChannelDefinitions {
    approvalCapable
    channelType
    componentName
    componentVersion
    connectionRequired
    description
    icon
    pinned
    propertiesConfigurable
    replyActionName
    schedule
    title
    triggerName
  }
}
    `);

export const useAiAgentChannelDefinitionsQuery = <
      TData = AiAgentChannelDefinitionsQuery,
      TError = unknown
    >(
      variables?: AiAgentChannelDefinitionsQueryVariables,
      options?: Omit<UseQueryOptions<AiAgentChannelDefinitionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiAgentChannelDefinitionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiAgentChannelDefinitionsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['aiAgentChannelDefinitions'] : ['aiAgentChannelDefinitions', variables],
    queryFn: fetcher<AiAgentChannelDefinitionsQuery, AiAgentChannelDefinitionsQueryVariables>(AiAgentChannelDefinitionsDocument, variables),
    ...options
  }
    )};

export const AiAgentDeploymentsDocument = new TypedDocumentString(`
    query aiAgentDeployments($workspaceId: ID!) {
  aiAgentDeployments(workspaceId: $workspaceId) {
    id
    name
    agentId
    agentTitle
    projectId
    environmentId
    enabled
    projectVersion
    lastExecutionDate
    workflows {
      workflowId
      enabled
      triggers {
        name
        type
        parameters
        staticWebhookUrl
      }
    }
  }
}
    `);

export const useAiAgentDeploymentsQuery = <
      TData = AiAgentDeploymentsQuery,
      TError = unknown
    >(
      variables: AiAgentDeploymentsQueryVariables,
      options?: Omit<UseQueryOptions<AiAgentDeploymentsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiAgentDeploymentsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiAgentDeploymentsQuery, TError, TData>(
      {
    queryKey: ['aiAgentDeployments', variables],
    queryFn: fetcher<AiAgentDeploymentsQuery, AiAgentDeploymentsQueryVariables>(AiAgentDeploymentsDocument, variables),
    ...options
  }
    )};

export const AiAgentMcpClientToolsDocument = new TypedDocumentString(`
    query aiAgentMcpClientTools($agentId: ID!, $connectionId: ID!) {
  aiAgentMcpClientTools(agentId: $agentId, connectionId: $connectionId) {
    name
    title
    description
    readOnly
  }
}
    `);

export const useAiAgentMcpClientToolsQuery = <
      TData = AiAgentMcpClientToolsQuery,
      TError = unknown
    >(
      variables: AiAgentMcpClientToolsQueryVariables,
      options?: Omit<UseQueryOptions<AiAgentMcpClientToolsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiAgentMcpClientToolsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiAgentMcpClientToolsQuery, TError, TData>(
      {
    queryKey: ['aiAgentMcpClientTools', variables],
    queryFn: fetcher<AiAgentMcpClientToolsQuery, AiAgentMcpClientToolsQueryVariables>(AiAgentMcpClientToolsDocument, variables),
    ...options
  }
    )};

export const AiAgentsDocument = new TypedDocumentString(`
    query aiAgents($workspaceId: ID!) {
  aiAgents(workspaceId: $workspaceId) {
    id
    uuid
    name
    title
    description
    projectId
    projectWorkflowUuid
    unpublishedChanges
    lastPublishedVersion
    publishedDate
    createdDate
    lastModifiedDate
    elements {
      id
      kind
      parameters
    }
    channels {
      id
      channelType
      parameters
    }
  }
}
    `);

export const useAiAgentsQuery = <
      TData = AiAgentsQuery,
      TError = unknown
    >(
      variables: AiAgentsQueryVariables,
      options?: Omit<UseQueryOptions<AiAgentsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiAgentsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiAgentsQuery, TError, TData>(
      {
    queryKey: ['aiAgents', variables],
    queryFn: fetcher<AiAgentsQuery, AiAgentsQueryVariables>(AiAgentsDocument, variables),
    ...options
  }
    )};

export const CreateAiAgentDocument = new TypedDocumentString(`
    mutation createAiAgent($input: CreateAiAgentInput!) {
  createAiAgent(input: $input) {
    id
    projectId
  }
}
    `);

export const useCreateAiAgentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateAiAgentMutation, TError, CreateAiAgentMutationVariables, TContext>) => {
    
    return useMutation<CreateAiAgentMutation, TError, CreateAiAgentMutationVariables, TContext>(
      {
    mutationKey: ['createAiAgent'],
    mutationFn: (variables?: CreateAiAgentMutationVariables) => fetcher<CreateAiAgentMutation, CreateAiAgentMutationVariables>(CreateAiAgentDocument, variables)(),
    ...options
  }
    )};

export const DeleteAiAgentDocument = new TypedDocumentString(`
    mutation deleteAiAgent($id: ID!) {
  deleteAiAgent(id: $id)
}
    `);

export const useDeleteAiAgentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAiAgentMutation, TError, DeleteAiAgentMutationVariables, TContext>) => {
    
    return useMutation<DeleteAiAgentMutation, TError, DeleteAiAgentMutationVariables, TContext>(
      {
    mutationKey: ['deleteAiAgent'],
    mutationFn: (variables?: DeleteAiAgentMutationVariables) => fetcher<DeleteAiAgentMutation, DeleteAiAgentMutationVariables>(DeleteAiAgentDocument, variables)(),
    ...options
  }
    )};

export const DeleteAiAgentChannelDocument = new TypedDocumentString(`
    mutation deleteAiAgentChannel($id: ID!) {
  deleteAiAgentChannel(id: $id)
}
    `);

export const useDeleteAiAgentChannelMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAiAgentChannelMutation, TError, DeleteAiAgentChannelMutationVariables, TContext>) => {
    
    return useMutation<DeleteAiAgentChannelMutation, TError, DeleteAiAgentChannelMutationVariables, TContext>(
      {
    mutationKey: ['deleteAiAgentChannel'],
    mutationFn: (variables?: DeleteAiAgentChannelMutationVariables) => fetcher<DeleteAiAgentChannelMutation, DeleteAiAgentChannelMutationVariables>(DeleteAiAgentChannelDocument, variables)(),
    ...options
  }
    )};

export const DeleteAiAgentElementDocument = new TypedDocumentString(`
    mutation deleteAiAgentElement($id: ID!) {
  deleteAiAgentElement(id: $id)
}
    `);

export const useDeleteAiAgentElementMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAiAgentElementMutation, TError, DeleteAiAgentElementMutationVariables, TContext>) => {
    
    return useMutation<DeleteAiAgentElementMutation, TError, DeleteAiAgentElementMutationVariables, TContext>(
      {
    mutationKey: ['deleteAiAgentElement'],
    mutationFn: (variables?: DeleteAiAgentElementMutationVariables) => fetcher<DeleteAiAgentElementMutation, DeleteAiAgentElementMutationVariables>(DeleteAiAgentElementDocument, variables)(),
    ...options
  }
    )};

export const ExportAiAgentDocument = new TypedDocumentString(`
    query exportAiAgent($id: ID!) {
  exportAiAgent(id: $id)
}
    `);

export const useExportAiAgentQuery = <
      TData = ExportAiAgentQuery,
      TError = unknown
    >(
      variables: ExportAiAgentQueryVariables,
      options?: Omit<UseQueryOptions<ExportAiAgentQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ExportAiAgentQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ExportAiAgentQuery, TError, TData>(
      {
    queryKey: ['exportAiAgent', variables],
    queryFn: fetcher<ExportAiAgentQuery, ExportAiAgentQueryVariables>(ExportAiAgentDocument, variables),
    ...options
  }
    )};

export const ImportAiAgentDocument = new TypedDocumentString(`
    mutation importAiAgent($workspaceId: ID!, $json: String!, $projectId: ID) {
  importAiAgent(workspaceId: $workspaceId, json: $json, projectId: $projectId) {
    hasRespondents
    id
    projectId
    title
  }
}
    `);

export const useImportAiAgentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<ImportAiAgentMutation, TError, ImportAiAgentMutationVariables, TContext>) => {
    
    return useMutation<ImportAiAgentMutation, TError, ImportAiAgentMutationVariables, TContext>(
      {
    mutationKey: ['importAiAgent'],
    mutationFn: (variables?: ImportAiAgentMutationVariables) => fetcher<ImportAiAgentMutation, ImportAiAgentMutationVariables>(ImportAiAgentDocument, variables)(),
    ...options
  }
    )};

export const UpdateAiAgentDocument = new TypedDocumentString(`
    mutation updateAiAgent($input: UpdateAiAgentInput!) {
  updateAiAgent(input: $input) {
    id
  }
}
    `);

export const useUpdateAiAgentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAiAgentMutation, TError, UpdateAiAgentMutationVariables, TContext>) => {
    
    return useMutation<UpdateAiAgentMutation, TError, UpdateAiAgentMutationVariables, TContext>(
      {
    mutationKey: ['updateAiAgent'],
    mutationFn: (variables?: UpdateAiAgentMutationVariables) => fetcher<UpdateAiAgentMutation, UpdateAiAgentMutationVariables>(UpdateAiAgentDocument, variables)(),
    ...options
  }
    )};

export const UpdateAiAgentChannelDocument = new TypedDocumentString(`
    mutation updateAiAgentChannel($input: UpdateAiAgentChannelInput!) {
  updateAiAgentChannel(input: $input)
}
    `);

export const useUpdateAiAgentChannelMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAiAgentChannelMutation, TError, UpdateAiAgentChannelMutationVariables, TContext>) => {
    
    return useMutation<UpdateAiAgentChannelMutation, TError, UpdateAiAgentChannelMutationVariables, TContext>(
      {
    mutationKey: ['updateAiAgentChannel'],
    mutationFn: (variables?: UpdateAiAgentChannelMutationVariables) => fetcher<UpdateAiAgentChannelMutation, UpdateAiAgentChannelMutationVariables>(UpdateAiAgentChannelDocument, variables)(),
    ...options
  }
    )};

export const UpdateAiAgentElementDocument = new TypedDocumentString(`
    mutation updateAiAgentElement($input: UpdateAiAgentElementInput!) {
  updateAiAgentElement(input: $input)
}
    `);

export const useUpdateAiAgentElementMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAiAgentElementMutation, TError, UpdateAiAgentElementMutationVariables, TContext>) => {
    
    return useMutation<UpdateAiAgentElementMutation, TError, UpdateAiAgentElementMutationVariables, TContext>(
      {
    mutationKey: ['updateAiAgentElement'],
    mutationFn: (variables?: UpdateAiAgentElementMutationVariables) => fetcher<UpdateAiAgentElementMutation, UpdateAiAgentElementMutationVariables>(UpdateAiAgentElementDocument, variables)(),
    ...options
  }
    )};

export const UpdateAiAgentRespondentsDocument = new TypedDocumentString(`
    mutation updateAiAgentRespondents($id: ID!, $baseRespondents: [AiAgentRespondentInput!]!, $respondents: [AiAgentRespondentInput!]!) {
  updateAiAgentRespondents(
    id: $id
    baseRespondents: $baseRespondents
    respondents: $respondents
  )
}
    `);

export const useUpdateAiAgentRespondentsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAiAgentRespondentsMutation, TError, UpdateAiAgentRespondentsMutationVariables, TContext>) => {
    
    return useMutation<UpdateAiAgentRespondentsMutation, TError, UpdateAiAgentRespondentsMutationVariables, TContext>(
      {
    mutationKey: ['updateAiAgentRespondents'],
    mutationFn: (variables?: UpdateAiAgentRespondentsMutationVariables) => fetcher<UpdateAiAgentRespondentsMutation, UpdateAiAgentRespondentsMutationVariables>(UpdateAiAgentRespondentsDocument, variables)(),
    ...options
  }
    )};

export const UpdateAiAgentSettingsDocument = new TypedDocumentString(`
    mutation updateAiAgentSettings($id: ID!, $settings: Map!) {
  updateAiAgentSettings(id: $id, settings: $settings)
}
    `);

export const useUpdateAiAgentSettingsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAiAgentSettingsMutation, TError, UpdateAiAgentSettingsMutationVariables, TContext>) => {
    
    return useMutation<UpdateAiAgentSettingsMutation, TError, UpdateAiAgentSettingsMutationVariables, TContext>(
      {
    mutationKey: ['updateAiAgentSettings'],
    mutationFn: (variables?: UpdateAiAgentSettingsMutationVariables) => fetcher<UpdateAiAgentSettingsMutation, UpdateAiAgentSettingsMutationVariables>(UpdateAiAgentSettingsDocument, variables)(),
    ...options
  }
    )};

export const WorkspaceChatAgentsDocument = new TypedDocumentString(`
    query workspaceChatAgents($workspaceId: ID!, $environmentId: ID!) {
  workspaceChatAgents(workspaceId: $workspaceId, environmentId: $environmentId) {
    agentName
    agentTitle
    aiAgentId
    projectDeploymentId
    workflowExecutionId
    workflowLabel
  }
}
    `);

export const useWorkspaceChatAgentsQuery = <
      TData = WorkspaceChatAgentsQuery,
      TError = unknown
    >(
      variables: WorkspaceChatAgentsQueryVariables,
      options?: Omit<UseQueryOptions<WorkspaceChatAgentsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<WorkspaceChatAgentsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<WorkspaceChatAgentsQuery, TError, TData>(
      {
    queryKey: ['workspaceChatAgents', variables],
    queryFn: fetcher<WorkspaceChatAgentsQuery, WorkspaceChatAgentsQueryVariables>(WorkspaceChatAgentsDocument, variables),
    ...options
  }
    )};

export const AcceptAppDraftDocument = new TypedDocumentString(`
    mutation acceptAppDraft($appId: ID!, $sourceSha256: String, $acceptedSourceSha256: String, $needsSha256: String!) {
  acceptAppDraft(
    appId: $appId
    sourceSha256: $sourceSha256
    acceptedSourceSha256: $acceptedSourceSha256
    needsSha256: $needsSha256
  ) {
    appId
    accepted
    needsAccepted
    sourceAccepted
  }
}
    `);

export const useAcceptAppDraftMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<AcceptAppDraftMutation, TError, AcceptAppDraftMutationVariables, TContext>) => {
    
    return useMutation<AcceptAppDraftMutation, TError, AcceptAppDraftMutationVariables, TContext>(
      {
    mutationKey: ['acceptAppDraft'],
    mutationFn: (variables?: AcceptAppDraftMutationVariables) => fetcher<AcceptAppDraftMutation, AcceptAppDraftMutationVariables>(AcceptAppDraftDocument, variables)(),
    ...options
  }
    )};

export const AppDocument = new TypedDocumentString(`
    query app($id: ID!) {
  app(id: $id) {
    id
    uuid
    name
    description
    categoryId
    tagIds
    hasIcon
    portalDiscoverable
    projectId
    workspaceId
    kind
    ownerUserId
    status
    instances {
      id
      uuid
      app {
        id
        name
        description
        status
      }
      workspaceId
      environmentId
      name
      ownerUserId
      projectDeploymentId
      enabled
      inVersion
      projectVersion
      visibility
      hostingTarget
      url
      secretKeyHint
      secretKeyLastUsedDate
      userAuthMode
      currentAppDeploymentId
      deploymentConnectionId
      deploymentProviderAvailable
      createdBy
      createdDate
      lastModifiedBy
      lastModifiedDate
      version
    }
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    version
  }
}
    `);

export const useAppQuery = <
      TData = AppQuery,
      TError = unknown
    >(
      variables: AppQueryVariables,
      options?: Omit<UseQueryOptions<AppQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppQuery, TError, TData>(
      {
    queryKey: ['app', variables],
    queryFn: fetcher<AppQuery, AppQueryVariables>(AppDocument, variables),
    ...options
  }
    )};

export const AppAgentsDocument = new TypedDocumentString(`
    query appAgents($appId: ID!, $agents: [AppAgentNeedInput!]) {
  appAgents(appId: $appId, agents: $agents) {
    ...AppAgentFields
  }
}
    fragment AppAgentFields on AppAgent {
  key
  projectUuid
  projectName
  workflowUuid
  projectDeploymentId
  usedAsWorkflow
  abilities {
    ...AppAgentAbilitiesFields
  }
}
fragment AppAgentAbilitiesFields on AppAgentAbilities {
  state
  source
  label
  chatMemory
  mayAskByItself
  notesAndSkillChangesOff
  rulesRead
  tools {
    kind
    label
    componentName
    name
    approval
    block
    viaAgent
    depth
    state
  }
}`);

export const useAppAgentsQuery = <
      TData = AppAgentsQuery,
      TError = unknown
    >(
      variables: AppAgentsQueryVariables,
      options?: Omit<UseQueryOptions<AppAgentsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppAgentsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppAgentsQuery, TError, TData>(
      {
    queryKey: ['appAgents', variables],
    queryFn: fetcher<AppAgentsQuery, AppAgentsQueryVariables>(AppAgentsDocument, variables),
    ...options
  }
    )};

export const AppBindableAgentsDocument = new TypedDocumentString(`
    query appBindableAgents($appInstanceId: ID!) {
  appBindableAgents(appInstanceId: $appInstanceId) {
    projectDeploymentId
    projectDeploymentName
    projectName
    projectUuid
    workflowUuid
  }
}
    `);

export const useAppBindableAgentsQuery = <
      TData = AppBindableAgentsQuery,
      TError = unknown
    >(
      variables: AppBindableAgentsQueryVariables,
      options?: Omit<UseQueryOptions<AppBindableAgentsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppBindableAgentsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppBindableAgentsQuery, TError, TData>(
      {
    queryKey: ['appBindableAgents', variables],
    queryFn: fetcher<AppBindableAgentsQuery, AppBindableAgentsQueryVariables>(AppBindableAgentsDocument, variables),
    ...options
  }
    )};

export const AppBindableConnectionsDocument = new TypedDocumentString(`
    query appBindableConnections($appInstanceId: ID!) {
  appBindableConnections(appInstanceId: $appInstanceId) {
    id
    name
    componentName
    connectionVersion
    componentVersion
  }
}
    `);

export const useAppBindableConnectionsQuery = <
      TData = AppBindableConnectionsQuery,
      TError = unknown
    >(
      variables: AppBindableConnectionsQueryVariables,
      options?: Omit<UseQueryOptions<AppBindableConnectionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppBindableConnectionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppBindableConnectionsQuery, TError, TData>(
      {
    queryKey: ['appBindableConnections', variables],
    queryFn: fetcher<AppBindableConnectionsQuery, AppBindableConnectionsQueryVariables>(AppBindableConnectionsDocument, variables),
    ...options
  }
    )};

export const AppCategoriesDocument = new TypedDocumentString(`
    query appCategories($workspaceId: ID!) {
  appCategories(workspaceId: $workspaceId) {
    id
    name
  }
}
    `);

export const useAppCategoriesQuery = <
      TData = AppCategoriesQuery,
      TError = unknown
    >(
      variables: AppCategoriesQueryVariables,
      options?: Omit<UseQueryOptions<AppCategoriesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppCategoriesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppCategoriesQuery, TError, TData>(
      {
    queryKey: ['appCategories', variables],
    queryFn: fetcher<AppCategoriesQuery, AppCategoriesQueryVariables>(AppCategoriesDocument, variables),
    ...options
  }
    )};

export const AppComponentOperationsDocument = new TypedDocumentString(`
    query appComponentOperations($componentName: String!, $componentVersion: Int!) {
  appComponentOperations(
    componentName: $componentName
    componentVersion: $componentVersion
  ) {
    actionNames
    toolNames
  }
}
    `);

export const useAppComponentOperationsQuery = <
      TData = AppComponentOperationsQuery,
      TError = unknown
    >(
      variables: AppComponentOperationsQueryVariables,
      options?: Omit<UseQueryOptions<AppComponentOperationsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppComponentOperationsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppComponentOperationsQuery, TError, TData>(
      {
    queryKey: ['appComponentOperations', variables],
    queryFn: fetcher<AppComponentOperationsQuery, AppComponentOperationsQueryVariables>(AppComponentOperationsDocument, variables),
    ...options
  }
    )};

export const AppConfirmedNeedsDocument = new TypedDocumentString(`
    query appConfirmedNeeds($appInstanceId: ID!) {
  appConfirmedNeeds(appInstanceId: $appInstanceId) {
    ...AppConfirmedNeedsFields
  }
}
    fragment AppConfirmedNeedsFields on AppConfirmedNeeds {
  appInstanceId
  needs {
    kind
    key
    needHash
    need
    coveredByOtherRow
    fillingId
    liveNeeds
    movedLinkColumns
    usedByLiveVersion
  }
}`);

export const useAppConfirmedNeedsQuery = <
      TData = AppConfirmedNeedsQuery,
      TError = unknown
    >(
      variables: AppConfirmedNeedsQueryVariables,
      options?: Omit<UseQueryOptions<AppConfirmedNeedsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppConfirmedNeedsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppConfirmedNeedsQuery, TError, TData>(
      {
    queryKey: ['appConfirmedNeeds', variables],
    queryFn: fetcher<AppConfirmedNeedsQuery, AppConfirmedNeedsQueryVariables>(AppConfirmedNeedsDocument, variables),
    ...options
  }
    )};

export const AppDraftDocument = new TypedDocumentString(`
    query appDraft($appId: ID!) {
  appDraft(appId: $appId) {
    appId
    kind
    accepted
    acceptedDate
    needs {
      ...AppNeedsFields
    }
    needsSha256
    needsWithSchemasSha256
    needsAccepted
    proposal {
      proposedBy
      proposedDate
    }
    acceptedNeeds {
      ...AppNeedsFields
    }
    acceptedNeedsSha256
    sourceSha256
    sourceAccepted
    acceptedSourceSha256
    gitRef
    gitCommitSha
    acceptedGitRef
    acceptedGitCommitSha
  }
}
    fragment AppNeedsFields on AppNeeds {
  agents {
    key
    projectUuid
    workflowUuid
    label
  }
  workflows {
    key
    projectUuid
    workflowUuid
    inputSchema
    outputSchema
  }
  tables {
    key
    tableName
    columns {
      name
      type
    }
    operations
    ownerColumn
    writableColumns
    serverSetValues {
      column
      type
      value
    }
    links {
      column
      tableName
      columns {
        name
        type
      }
      labelColumn
    }
  }
  connections {
    key
    componentName
    connectionVersion
    actionNames
    toolNames
    proxyEnabled
    proxyAllowedMethods
  }
  apiCollections {
    key
    name
    endpoints
  }
}`);

export const useAppDraftQuery = <
      TData = AppDraftQuery,
      TError = unknown
    >(
      variables: AppDraftQueryVariables,
      options?: Omit<UseQueryOptions<AppDraftQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppDraftQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppDraftQuery, TError, TData>(
      {
    queryKey: ['appDraft', variables],
    queryFn: fetcher<AppDraftQuery, AppDraftQueryVariables>(AppDraftDocument, variables),
    ...options
  }
    )};

export const AppInstanceDocument = new TypedDocumentString(`
    query appInstance($id: ID!) {
  appInstance(id: $id) {
    id
    uuid
    app {
      id
      name
      description
      status
    }
    workspaceId
    environmentId
    name
    ownerUserId
    projectDeploymentId
    enabled
    inVersion
    projectVersion
    visibility
    hostingTarget
    url
    secretKeyHint
    secretKeyLastUsedDate
    userAuthMode
    currentAppDeploymentId
    deploymentConnectionId
    deploymentProviderAvailable
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    version
  }
}
    `);

export const useAppInstanceQuery = <
      TData = AppInstanceQuery,
      TError = unknown
    >(
      variables: AppInstanceQueryVariables,
      options?: Omit<UseQueryOptions<AppInstanceQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppInstanceQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppInstanceQuery, TError, TData>(
      {
    queryKey: ['appInstance', variables],
    queryFn: fetcher<AppInstanceQuery, AppInstanceQueryVariables>(AppInstanceDocument, variables),
    ...options
  }
    )};

export const AppInstanceAgentsDocument = new TypedDocumentString(`
    query appInstanceAgents($appInstanceId: ID!, $projectVersion: Int, $choices: AppNeedChoicesInput) {
  appInstanceAgents(
    appInstanceId: $appInstanceId
    projectVersion: $projectVersion
    choices: $choices
  ) {
    ...AppAgentFields
  }
}
    fragment AppAgentFields on AppAgent {
  key
  projectUuid
  projectName
  workflowUuid
  projectDeploymentId
  usedAsWorkflow
  abilities {
    ...AppAgentAbilitiesFields
  }
}
fragment AppAgentAbilitiesFields on AppAgentAbilities {
  state
  source
  label
  chatMemory
  mayAskByItself
  notesAndSkillChangesOff
  rulesRead
  tools {
    kind
    label
    componentName
    name
    approval
    block
    viaAgent
    depth
    state
  }
}`);

export const useAppInstanceAgentsQuery = <
      TData = AppInstanceAgentsQuery,
      TError = unknown
    >(
      variables: AppInstanceAgentsQueryVariables,
      options?: Omit<UseQueryOptions<AppInstanceAgentsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppInstanceAgentsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppInstanceAgentsQuery, TError, TData>(
      {
    queryKey: ['appInstanceAgents', variables],
    queryFn: fetcher<AppInstanceAgentsQuery, AppInstanceAgentsQueryVariables>(AppInstanceAgentsDocument, variables),
    ...options
  }
    )};

export const AppInstanceConfigurationDocument = new TypedDocumentString(`
    query appInstanceConfiguration($id: ID!) {
  appInstance(id: $id) {
    id
    configuration
  }
}
    `);

export const useAppInstanceConfigurationQuery = <
      TData = AppInstanceConfigurationQuery,
      TError = unknown
    >(
      variables: AppInstanceConfigurationQueryVariables,
      options?: Omit<UseQueryOptions<AppInstanceConfigurationQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppInstanceConfigurationQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppInstanceConfigurationQuery, TError, TData>(
      {
    queryKey: ['appInstanceConfiguration', variables],
    queryFn: fetcher<AppInstanceConfigurationQuery, AppInstanceConfigurationQueryVariables>(AppInstanceConfigurationDocument, variables),
    ...options
  }
    )};

export const AppInstanceDeploymentSettingsDocument = new TypedDocumentString(`
    query appInstanceDeploymentSettings($id: ID!) {
  appInstance(id: $id) {
    id
    environmentId
    hostingTarget
    deploymentConnectionId
    deploymentProviderAvailable
    deploymentSettings
  }
}
    `);

export const useAppInstanceDeploymentSettingsQuery = <
      TData = AppInstanceDeploymentSettingsQuery,
      TError = unknown
    >(
      variables: AppInstanceDeploymentSettingsQueryVariables,
      options?: Omit<UseQueryOptions<AppInstanceDeploymentSettingsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppInstanceDeploymentSettingsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppInstanceDeploymentSettingsQuery, TError, TData>(
      {
    queryKey: ['appInstanceDeploymentSettings', variables],
    queryFn: fetcher<AppInstanceDeploymentSettingsQuery, AppInstanceDeploymentSettingsQueryVariables>(AppInstanceDeploymentSettingsDocument, variables),
    ...options
  }
    )};

export const AppInstanceGrantsDocument = new TypedDocumentString(`
    query appInstanceGrants($workspaceId: ID!, $appInstanceId: ID!) {
  appInstanceGrants(workspaceId: $workspaceId, appInstanceId: $appInstanceId)
}
    `);

export const useAppInstanceGrantsQuery = <
      TData = AppInstanceGrantsQuery,
      TError = unknown
    >(
      variables: AppInstanceGrantsQueryVariables,
      options?: Omit<UseQueryOptions<AppInstanceGrantsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppInstanceGrantsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppInstanceGrantsQuery, TError, TData>(
      {
    queryKey: ['appInstanceGrants', variables],
    queryFn: fetcher<AppInstanceGrantsQuery, AppInstanceGrantsQueryVariables>(AppInstanceGrantsDocument, variables),
    ...options
  }
    )};

export const AppMissingNeedsDocument = new TypedDocumentString(`
    query appMissingNeeds($appInstanceId: ID!, $projectVersion: Int!) {
  appMissingNeeds(appInstanceId: $appInstanceId, projectVersion: $projectVersion) {
    key
    kind
    label
    need
    needHash
    linkColumn
  }
}
    `);

export const useAppMissingNeedsQuery = <
      TData = AppMissingNeedsQuery,
      TError = unknown
    >(
      variables: AppMissingNeedsQueryVariables,
      options?: Omit<UseQueryOptions<AppMissingNeedsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppMissingNeedsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppMissingNeedsQuery, TError, TData>(
      {
    queryKey: ['appMissingNeeds', variables],
    queryFn: fetcher<AppMissingNeedsQuery, AppMissingNeedsQueryVariables>(AppMissingNeedsDocument, variables),
    ...options
  }
    )};

export const AppPreviewDocument = new TypedDocumentString(`
    query appPreview($appId: ID!) {
  appPreview(appId: $appId) {
    ...AppPreviewFields
  }
}
    fragment AppPreviewFields on AppPreview {
  appInstance {
    id
    environmentId
    workspaceId
    secretKeyHint
    secretKeyLastUsedDate
    userAuthMode
  }
  workflowProjectDeploymentId
  choices {
    appInstanceId
    needs {
      kind
      key
      needHash
      fillingId
      movedLinkColumns
    }
  }
  missingNeeds
}`);

export const useAppPreviewQuery = <
      TData = AppPreviewQuery,
      TError = unknown
    >(
      variables: AppPreviewQueryVariables,
      options?: Omit<UseQueryOptions<AppPreviewQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppPreviewQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppPreviewQuery, TError, TData>(
      {
    queryKey: ['appPreview', variables],
    queryFn: fetcher<AppPreviewQuery, AppPreviewQueryVariables>(AppPreviewDocument, variables),
    ...options
  }
    )};

export const AppReleasesDocument = new TypedDocumentString(`
    query appReleases($appInstanceId: ID!, $limit: Int) {
  appReleases(appInstanceId: $appInstanceId, limit: $limit) {
    ...AppReleaseFields
  }
}
    fragment AppReleaseFields on AppDeployment {
  id
  appVersion {
    id
    projectVersion
    gitRef
    gitCommitSha
  }
  provider
  url
  status
  errorMessage
  current
  gitCommitSha
  createdBy
  createdDate
  finishedDate
}`);

export const useAppReleasesQuery = <
      TData = AppReleasesQuery,
      TError = unknown
    >(
      variables: AppReleasesQueryVariables,
      options?: Omit<UseQueryOptions<AppReleasesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppReleasesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppReleasesQuery, TError, TData>(
      {
    queryKey: ['appReleases', variables],
    queryFn: fetcher<AppReleasesQuery, AppReleasesQueryVariables>(AppReleasesDocument, variables),
    ...options
  }
    )};

export const AppTagsDocument = new TypedDocumentString(`
    query appTags($workspaceId: ID!) {
  appTags(workspaceId: $workspaceId) {
    id
    name
  }
}
    `);

export const useAppTagsQuery = <
      TData = AppTagsQuery,
      TError = unknown
    >(
      variables: AppTagsQueryVariables,
      options?: Omit<UseQueryOptions<AppTagsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppTagsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppTagsQuery, TError, TData>(
      {
    queryKey: ['appTags', variables],
    queryFn: fetcher<AppTagsQuery, AppTagsQueryVariables>(AppTagsDocument, variables),
    ...options
  }
    )};

export const AppUserAuthAvailableDocument = new TypedDocumentString(`
    query appUserAuthAvailable($workspaceId: ID!) {
  appUserAuthAvailable(workspaceId: $workspaceId)
}
    `);

export const useAppUserAuthAvailableQuery = <
      TData = AppUserAuthAvailableQuery,
      TError = unknown
    >(
      variables: AppUserAuthAvailableQueryVariables,
      options?: Omit<UseQueryOptions<AppUserAuthAvailableQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppUserAuthAvailableQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppUserAuthAvailableQuery, TError, TData>(
      {
    queryKey: ['appUserAuthAvailable', variables],
    queryFn: fetcher<AppUserAuthAvailableQuery, AppUserAuthAvailableQueryVariables>(AppUserAuthAvailableDocument, variables),
    ...options
  }
    )};

export const AppVersionsDocument = new TypedDocumentString(`
    query appVersions($appId: ID!) {
  appVersions(appId: $appId) {
    id
    appId
    projectVersion
    gitRef
    gitCommitSha
    neededAgents {
      key
      projectUuid
      workflowUuid
      label
    }
    neededTables {
      key
      operations
      ownerColumn
      callerIdColumns
    }
    neededWorkflows {
      projectUuid
      workflowUuid
    }
    createdBy
    createdDate
  }
}
    `);

export const useAppVersionsQuery = <
      TData = AppVersionsQuery,
      TError = unknown
    >(
      variables: AppVersionsQueryVariables,
      options?: Omit<UseQueryOptions<AppVersionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppVersionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppVersionsQuery, TError, TData>(
      {
    queryKey: ['appVersions', variables],
    queryFn: fetcher<AppVersionsQuery, AppVersionsQueryVariables>(AppVersionsDocument, variables),
    ...options
  }
    )};

export const AppsDocument = new TypedDocumentString(`
    query apps($workspaceId: ID!) {
  apps(workspaceId: $workspaceId) {
    id
    uuid
    name
    description
    categoryId
    tagIds
    hasIcon
    portalDiscoverable
    projectId
    workspaceId
    kind
    ownerUserId
    status
    instances {
      id
      uuid
      app {
        id
        name
        description
        status
      }
      workspaceId
      environmentId
      name
      ownerUserId
      projectDeploymentId
      enabled
      inVersion
      projectVersion
      visibility
      hostingTarget
      url
      secretKeyHint
      secretKeyLastUsedDate
      userAuthMode
      currentAppDeploymentId
      createdBy
      createdDate
      lastModifiedBy
      lastModifiedDate
      version
    }
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    version
  }
}
    `);

export const useAppsQuery = <
      TData = AppsQuery,
      TError = unknown
    >(
      variables: AppsQueryVariables,
      options?: Omit<UseQueryOptions<AppsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppsQuery, TError, TData>(
      {
    queryKey: ['apps', variables],
    queryFn: fetcher<AppsQuery, AppsQueryVariables>(AppsDocument, variables),
    ...options
  }
    )};

export const AppsLeavingDraftCountDocument = new TypedDocumentString(`
    query appsLeavingDraftCount($projectId: ID!, $projectVersion: Int!) {
  appsLeavingDraftCount(projectId: $projectId, projectVersion: $projectVersion)
}
    `);

export const useAppsLeavingDraftCountQuery = <
      TData = AppsLeavingDraftCountQuery,
      TError = unknown
    >(
      variables: AppsLeavingDraftCountQueryVariables,
      options?: Omit<UseQueryOptions<AppsLeavingDraftCountQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AppsLeavingDraftCountQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AppsLeavingDraftCountQuery, TError, TData>(
      {
    queryKey: ['appsLeavingDraftCount', variables],
    queryFn: fetcher<AppsLeavingDraftCountQuery, AppsLeavingDraftCountQueryVariables>(AppsLeavingDraftCountDocument, variables),
    ...options
  }
    )};

export const ByteChefAppBuilderStateDocument = new TypedDocumentString(`
    query byteChefAppBuilderState($appId: ID!) {
  byteChefAppBuilderState(appId: $appId) {
    appId
    previewInstanceId
    projectId
    name
    plan
    planSha256
    pendingWorkflowKeys
    tables {
      key
      tableName
      columns {
        name
        type
      }
      operations
      ownerColumn
      writableColumns
      serverSetColumns
      links {
        column
        tableName
        columns {
          name
          type
        }
        labelColumn
      }
    }
    workflows {
      key
      name
      inputSchema
      outputSchema
    }
    neededAgents {
      key
      abilities {
        ...AppAgentAbilitiesFields
      }
    }
    missingNeeds
    draftAccepted
    needsAccepted
    acceptedSourceSha256
    sourceUnread
    sourceUndoable
    workflowsDeployed
    planPublishOpen
    planDeploymentOpen
  }
}
    fragment AppAgentAbilitiesFields on AppAgentAbilities {
  state
  source
  label
  chatMemory
  mayAskByItself
  notesAndSkillChangesOff
  rulesRead
  tools {
    kind
    label
    componentName
    name
    approval
    block
    viaAgent
    depth
    state
  }
}`);

export const useByteChefAppBuilderStateQuery = <
      TData = ByteChefAppBuilderStateQuery,
      TError = unknown
    >(
      variables: ByteChefAppBuilderStateQueryVariables,
      options?: Omit<UseQueryOptions<ByteChefAppBuilderStateQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ByteChefAppBuilderStateQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ByteChefAppBuilderStateQuery, TError, TData>(
      {
    queryKey: ['byteChefAppBuilderState', variables],
    queryFn: fetcher<ByteChefAppBuilderStateQuery, ByteChefAppBuilderStateQueryVariables>(ByteChefAppBuilderStateDocument, variables),
    ...options
  }
    )};

export const ByteChefAppPlanNamesDocument = new TypedDocumentString(`
    query byteChefAppPlanNames($workspaceId: ID!, $appId: ID, $plan: Map!) {
  byteChefAppPlanNames(workspaceId: $workspaceId, appId: $appId, plan: $plan) {
    appName
    projectId
    projectName
    tableNames
    workflowNames
    agents {
      key
      label
      projectName
    }
  }
}
    `);

export const useByteChefAppPlanNamesQuery = <
      TData = ByteChefAppPlanNamesQuery,
      TError = unknown
    >(
      variables: ByteChefAppPlanNamesQueryVariables,
      options?: Omit<UseQueryOptions<ByteChefAppPlanNamesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ByteChefAppPlanNamesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ByteChefAppPlanNamesQuery, TError, TData>(
      {
    queryKey: ['byteChefAppPlanNames', variables],
    queryFn: fetcher<ByteChefAppPlanNamesQuery, ByteChefAppPlanNamesQueryVariables>(ByteChefAppPlanNamesDocument, variables),
    ...options
  }
    )};

export const ByteChefAppPlanReviewDocument = new TypedDocumentString(`
    query byteChefAppPlanReview($workspaceId: ID!, $appId: ID, $plan: Map!, $expectedPlanSha256: String) {
  byteChefAppPlanReview(
    workspaceId: $workspaceId
    appId: $appId
    plan: $plan
    expectedPlanSha256: $expectedPlanSha256
  ) {
    problems
    projectName
    tableNames
    fileColumnNames
    workflowNames
    triggeredWorkflowNames
    changes
    links {
      key
      column
      tableName
      columns
      labelColumn
      writable
      blocksDeletes
    }
    agents {
      key
      projectName
      abilities {
        ...AppAgentAbilitiesFields
      }
    }
    builtWorkflowKeys
    planPublishOpen
    planDeploymentOpen
  }
}
    fragment AppAgentAbilitiesFields on AppAgentAbilities {
  state
  source
  label
  chatMemory
  mayAskByItself
  notesAndSkillChangesOff
  rulesRead
  tools {
    kind
    label
    componentName
    name
    approval
    block
    viaAgent
    depth
    state
  }
}`);

export const useByteChefAppPlanReviewQuery = <
      TData = ByteChefAppPlanReviewQuery,
      TError = unknown
    >(
      variables: ByteChefAppPlanReviewQueryVariables,
      options?: Omit<UseQueryOptions<ByteChefAppPlanReviewQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ByteChefAppPlanReviewQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ByteChefAppPlanReviewQuery, TError, TData>(
      {
    queryKey: ['byteChefAppPlanReview', variables],
    queryFn: fetcher<ByteChefAppPlanReviewQuery, ByteChefAppPlanReviewQueryVariables>(ByteChefAppPlanReviewDocument, variables),
    ...options
  }
    )};

export const ByteChefAppPublishSourceDocument = new TypedDocumentString(`
    query byteChefAppPublishSource($appId: ID!) {
  byteChefAppPublishSource(appId: $appId) {
    appId
    appName
    publishedProjectVersion
    publishedSource
    publishedSourceMissing
    acceptedSource
    acceptedSha256
    publishedNeeds {
      ...AppNeedsFields
    }
    acceptedNeeds {
      ...AppNeedsFields
    }
    contentKey
  }
}
    fragment AppNeedsFields on AppNeeds {
  agents {
    key
    projectUuid
    workflowUuid
    label
  }
  workflows {
    key
    projectUuid
    workflowUuid
    inputSchema
    outputSchema
  }
  tables {
    key
    tableName
    columns {
      name
      type
    }
    operations
    ownerColumn
    writableColumns
    serverSetValues {
      column
      type
      value
    }
    links {
      column
      tableName
      columns {
        name
        type
      }
      labelColumn
    }
  }
  connections {
    key
    componentName
    connectionVersion
    actionNames
    toolNames
    proxyEnabled
    proxyAllowedMethods
  }
  apiCollections {
    key
    name
    endpoints
  }
}`);

export const useByteChefAppPublishSourceQuery = <
      TData = ByteChefAppPublishSourceQuery,
      TError = unknown
    >(
      variables: ByteChefAppPublishSourceQueryVariables,
      options?: Omit<UseQueryOptions<ByteChefAppPublishSourceQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ByteChefAppPublishSourceQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ByteChefAppPublishSourceQuery, TError, TData>(
      {
    queryKey: ['byteChefAppPublishSource', variables],
    queryFn: fetcher<ByteChefAppPublishSourceQuery, ByteChefAppPublishSourceQueryVariables>(ByteChefAppPublishSourceDocument, variables),
    ...options
  }
    )};

export const ByteChefAppSourceDiffDocument = new TypedDocumentString(`
    query byteChefAppSourceDiff($appId: ID!) {
  byteChefAppSourceDiff(appId: $appId) {
    assetFileId
    currentSource
    currentSha256
    accepted
    acceptedSha256
    acceptedSource
    acceptedSourceAvailable
  }
}
    `);

export const useByteChefAppSourceDiffQuery = <
      TData = ByteChefAppSourceDiffQuery,
      TError = unknown
    >(
      variables: ByteChefAppSourceDiffQueryVariables,
      options?: Omit<UseQueryOptions<ByteChefAppSourceDiffQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ByteChefAppSourceDiffQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ByteChefAppSourceDiffQuery, TError, TData>(
      {
    queryKey: ['byteChefAppSourceDiff', variables],
    queryFn: fetcher<ByteChefAppSourceDiffQuery, ByteChefAppSourceDiffQueryVariables>(ByteChefAppSourceDiffDocument, variables),
    ...options
  }
    )};

export const ByteChefAppsDocument = new TypedDocumentString(`
    query byteChefApps($workspaceId: ID!) {
  byteChefApps(workspaceId: $workspaceId) {
    appId
    projectId
    name
    pendingWorkflowKeys
  }
}
    `);

export const useByteChefAppsQuery = <
      TData = ByteChefAppsQuery,
      TError = unknown
    >(
      variables: ByteChefAppsQueryVariables,
      options?: Omit<UseQueryOptions<ByteChefAppsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ByteChefAppsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ByteChefAppsQuery, TError, TData>(
      {
    queryKey: ['byteChefApps', variables],
    queryFn: fetcher<ByteChefAppsQuery, ByteChefAppsQueryVariables>(ByteChefAppsDocument, variables),
    ...options
  }
    )};

export const CancelAppReleaseDocument = new TypedDocumentString(`
    mutation cancelAppRelease($appInstanceId: ID!, $appReleaseId: ID!) {
  cancelAppRelease(appInstanceId: $appInstanceId, appReleaseId: $appReleaseId) {
    id
    appInstanceId
    status
  }
}
    `);

export const useCancelAppReleaseMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CancelAppReleaseMutation, TError, CancelAppReleaseMutationVariables, TContext>) => {
    
    return useMutation<CancelAppReleaseMutation, TError, CancelAppReleaseMutationVariables, TContext>(
      {
    mutationKey: ['cancelAppRelease'],
    mutationFn: (variables?: CancelAppReleaseMutationVariables) => fetcher<CancelAppReleaseMutation, CancelAppReleaseMutationVariables>(CancelAppReleaseDocument, variables)(),
    ...options
  }
    )};

export const ConfirmAppNeedsDocument = new TypedDocumentString(`
    mutation confirmAppNeeds($appInstanceId: ID!, $projectVersion: Int!, $choices: AppNeedChoicesInput!) {
  confirmAppNeeds(
    appInstanceId: $appInstanceId
    projectVersion: $projectVersion
    choices: $choices
  ) {
    ...AppConfirmedNeedsFields
  }
}
    fragment AppConfirmedNeedsFields on AppConfirmedNeeds {
  appInstanceId
  needs {
    kind
    key
    needHash
    need
    coveredByOtherRow
    fillingId
    liveNeeds
    movedLinkColumns
    usedByLiveVersion
  }
}`);

export const useConfirmAppNeedsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<ConfirmAppNeedsMutation, TError, ConfirmAppNeedsMutationVariables, TContext>) => {
    
    return useMutation<ConfirmAppNeedsMutation, TError, ConfirmAppNeedsMutationVariables, TContext>(
      {
    mutationKey: ['confirmAppNeeds'],
    mutationFn: (variables?: ConfirmAppNeedsMutationVariables) => fetcher<ConfirmAppNeedsMutation, ConfirmAppNeedsMutationVariables>(ConfirmAppNeedsDocument, variables)(),
    ...options
  }
    )};

export const CreateAppDocument = new TypedDocumentString(`
    mutation createApp($projectId: ID!, $input: AppInput!) {
  createApp(projectId: $projectId, input: $input) {
    id
    name
    projectId
    kind
  }
}
    `);

export const useCreateAppMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateAppMutation, TError, CreateAppMutationVariables, TContext>) => {
    
    return useMutation<CreateAppMutation, TError, CreateAppMutationVariables, TContext>(
      {
    mutationKey: ['createApp'],
    mutationFn: (variables?: CreateAppMutationVariables) => fetcher<CreateAppMutation, CreateAppMutationVariables>(CreateAppDocument, variables)(),
    ...options
  }
    )};

export const DeleteAppDocument = new TypedDocumentString(`
    mutation deleteApp($id: ID!) {
  deleteApp(id: $id)
}
    `);

export const useDeleteAppMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAppMutation, TError, DeleteAppMutationVariables, TContext>) => {
    
    return useMutation<DeleteAppMutation, TError, DeleteAppMutationVariables, TContext>(
      {
    mutationKey: ['deleteApp'],
    mutationFn: (variables?: DeleteAppMutationVariables) => fetcher<DeleteAppMutation, DeleteAppMutationVariables>(DeleteAppDocument, variables)(),
    ...options
  }
    )};

export const DeleteDormantAppDocument = new TypedDocumentString(`
    mutation deleteDormantApp($appInstanceId: ID!) {
  deleteDormantApp(appInstanceId: $appInstanceId)
}
    `);

export const useDeleteDormantAppMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteDormantAppMutation, TError, DeleteDormantAppMutationVariables, TContext>) => {
    
    return useMutation<DeleteDormantAppMutation, TError, DeleteDormantAppMutationVariables, TContext>(
      {
    mutationKey: ['deleteDormantApp'],
    mutationFn: (variables?: DeleteDormantAppMutationVariables) => fetcher<DeleteDormantAppMutation, DeleteDormantAppMutationVariables>(DeleteDormantAppDocument, variables)(),
    ...options
  }
    )};

export const DiscardAppNeedsProposalDocument = new TypedDocumentString(`
    mutation discardAppNeedsProposal($appId: ID!, $expectedNeedsSha256: String!) {
  discardAppNeedsProposal(
    appId: $appId
    expectedNeedsSha256: $expectedNeedsSha256
  ) {
    appId
    accepted
    needsAccepted
  }
}
    `);

export const useDiscardAppNeedsProposalMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DiscardAppNeedsProposalMutation, TError, DiscardAppNeedsProposalMutationVariables, TContext>) => {
    
    return useMutation<DiscardAppNeedsProposalMutation, TError, DiscardAppNeedsProposalMutationVariables, TContext>(
      {
    mutationKey: ['discardAppNeedsProposal'],
    mutationFn: (variables?: DiscardAppNeedsProposalMutationVariables) => fetcher<DiscardAppNeedsProposalMutation, DiscardAppNeedsProposalMutationVariables>(DiscardAppNeedsProposalDocument, variables)(),
    ...options
  }
    )};

export const EnableAppInstanceDocument = new TypedDocumentString(`
    mutation enableAppInstance($id: ID!, $enable: Boolean!) {
  enableAppInstance(id: $id, enable: $enable) {
    id
    uuid
    app {
      id
      name
      description
      status
    }
    workspaceId
    environmentId
    name
    ownerUserId
    projectDeploymentId
    enabled
    inVersion
    projectVersion
    visibility
    hostingTarget
    url
    secretKeyHint
    secretKeyLastUsedDate
    userAuthMode
    currentAppDeploymentId
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    version
  }
}
    `);

export const useEnableAppInstanceMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<EnableAppInstanceMutation, TError, EnableAppInstanceMutationVariables, TContext>) => {
    
    return useMutation<EnableAppInstanceMutation, TError, EnableAppInstanceMutationVariables, TContext>(
      {
    mutationKey: ['enableAppInstance'],
    mutationFn: (variables?: EnableAppInstanceMutationVariables) => fetcher<EnableAppInstanceMutation, EnableAppInstanceMutationVariables>(EnableAppInstanceDocument, variables)(),
    ...options
  }
    )};

export const GrantAppInstanceAccessDocument = new TypedDocumentString(`
    mutation grantAppInstanceAccess($workspaceId: ID!, $appInstanceId: ID!, $userId: ID!) {
  grantAppInstanceAccess(
    workspaceId: $workspaceId
    appInstanceId: $appInstanceId
    userId: $userId
  )
}
    `);

export const useGrantAppInstanceAccessMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<GrantAppInstanceAccessMutation, TError, GrantAppInstanceAccessMutationVariables, TContext>) => {
    
    return useMutation<GrantAppInstanceAccessMutation, TError, GrantAppInstanceAccessMutationVariables, TContext>(
      {
    mutationKey: ['grantAppInstanceAccess'],
    mutationFn: (variables?: GrantAppInstanceAccessMutationVariables) => fetcher<GrantAppInstanceAccessMutation, GrantAppInstanceAccessMutationVariables>(GrantAppInstanceAccessDocument, variables)(),
    ...options
  }
    )};

export const PortalAppsDocument = new TypedDocumentString(`
    query portalApps($environmentId: ID!) {
  portalApps(environmentId: $environmentId) {
    id
    name
    description
    categoryId
    categoryName
    hasIcon
    favorite
    lastUsedDate
    instances {
      id
      name
      workspaceId
      workspaceName
      url
      lastUsedDate
      useCount
    }
  }
}
    `);

export const usePortalAppsQuery = <
      TData = PortalAppsQuery,
      TError = unknown
    >(
      variables: PortalAppsQueryVariables,
      options?: Omit<UseQueryOptions<PortalAppsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<PortalAppsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<PortalAppsQuery, TError, TData>(
      {
    queryKey: ['portalApps', variables],
    queryFn: fetcher<PortalAppsQuery, PortalAppsQueryVariables>(PortalAppsDocument, variables),
    ...options
  }
    )};

export const ProjectAppPublishReviewDocument = new TypedDocumentString(`
    query projectAppPublishReview($projectId: ID!) {
  projectAppPublishReview(projectId: $projectId) {
    appId
    name
    state
    details
    sourceSha256
    needsSha256
    needsAcceptedAfterSource
    contentKey
  }
}
    `);

export const useProjectAppPublishReviewQuery = <
      TData = ProjectAppPublishReviewQuery,
      TError = unknown
    >(
      variables: ProjectAppPublishReviewQueryVariables,
      options?: Omit<UseQueryOptions<ProjectAppPublishReviewQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ProjectAppPublishReviewQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ProjectAppPublishReviewQuery, TError, TData>(
      {
    queryKey: ['projectAppPublishReview', variables],
    queryFn: fetcher<ProjectAppPublishReviewQuery, ProjectAppPublishReviewQueryVariables>(ProjectAppPublishReviewDocument, variables),
    ...options
  }
    )};

export const ProjectAppsDocument = new TypedDocumentString(`
    query projectApps($projectId: ID!) {
  projectApps(projectId: $projectId) {
    id
    name
    description
    projectId
    kind
    status
    lastModifiedDate
  }
}
    `);

export const useProjectAppsQuery = <
      TData = ProjectAppsQuery,
      TError = unknown
    >(
      variables: ProjectAppsQueryVariables,
      options?: Omit<UseQueryOptions<ProjectAppsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ProjectAppsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ProjectAppsQuery, TError, TData>(
      {
    queryKey: ['projectApps', variables],
    queryFn: fetcher<ProjectAppsQuery, ProjectAppsQueryVariables>(ProjectAppsDocument, variables),
    ...options
  }
    )};

export const ProjectDeploymentAppsDocument = new TypedDocumentString(`
    query projectDeploymentApps($projectDeploymentId: ID!) {
  projectDeploymentApps(projectDeploymentId: $projectDeploymentId) {
    id
    app {
      id
      name
      status
    }
    workspaceId
    environmentId
    name
    projectDeploymentId
    enabled
    inVersion
    projectVersion
    visibility
    hostingTarget
    url
    secretKeyHint
    secretKeyLastUsedDate
    userAuthMode
    deploymentConnectionId
    deploymentProviderAvailable
    currentDeployment {
      ...AppReleaseFields
    }
    deployments(limit: 1) {
      ...AppReleaseFields
    }
    movedLinks {
      key
      linkColumn
    }
  }
}
    fragment AppReleaseFields on AppDeployment {
  id
  appVersion {
    id
    projectVersion
    gitRef
    gitCommitSha
  }
  provider
  url
  status
  errorMessage
  current
  gitCommitSha
  createdBy
  createdDate
  finishedDate
}`);

export const useProjectDeploymentAppsQuery = <
      TData = ProjectDeploymentAppsQuery,
      TError = unknown
    >(
      variables: ProjectDeploymentAppsQueryVariables,
      options?: Omit<UseQueryOptions<ProjectDeploymentAppsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ProjectDeploymentAppsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ProjectDeploymentAppsQuery, TError, TData>(
      {
    queryKey: ['projectDeploymentApps', variables],
    queryFn: fetcher<ProjectDeploymentAppsQuery, ProjectDeploymentAppsQueryVariables>(ProjectDeploymentAppsDocument, variables),
    ...options
  }
    )};

export const RecordAppLaunchDocument = new TypedDocumentString(`
    mutation recordAppLaunch($appInstanceId: ID!) {
  recordAppLaunch(appInstanceId: $appInstanceId)
}
    `);

export const useRecordAppLaunchMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RecordAppLaunchMutation, TError, RecordAppLaunchMutationVariables, TContext>) => {
    
    return useMutation<RecordAppLaunchMutation, TError, RecordAppLaunchMutationVariables, TContext>(
      {
    mutationKey: ['recordAppLaunch'],
    mutationFn: (variables?: RecordAppLaunchMutationVariables) => fetcher<RecordAppLaunchMutation, RecordAppLaunchMutationVariables>(RecordAppLaunchDocument, variables)(),
    ...options
  }
    )};

export const RetryAppReleaseDocument = new TypedDocumentString(`
    mutation retryAppRelease($appInstanceId: ID!) {
  retryAppRelease(appInstanceId: $appInstanceId) {
    id
    status
  }
}
    `);

export const useRetryAppReleaseMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RetryAppReleaseMutation, TError, RetryAppReleaseMutationVariables, TContext>) => {
    
    return useMutation<RetryAppReleaseMutation, TError, RetryAppReleaseMutationVariables, TContext>(
      {
    mutationKey: ['retryAppRelease'],
    mutationFn: (variables?: RetryAppReleaseMutationVariables) => fetcher<RetryAppReleaseMutation, RetryAppReleaseMutationVariables>(RetryAppReleaseDocument, variables)(),
    ...options
  }
    )};

export const RevokeAppInstanceAccessDocument = new TypedDocumentString(`
    mutation revokeAppInstanceAccess($workspaceId: ID!, $appInstanceId: ID!, $userId: ID!) {
  revokeAppInstanceAccess(
    workspaceId: $workspaceId
    appInstanceId: $appInstanceId
    userId: $userId
  )
}
    `);

export const useRevokeAppInstanceAccessMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RevokeAppInstanceAccessMutation, TError, RevokeAppInstanceAccessMutationVariables, TContext>) => {
    
    return useMutation<RevokeAppInstanceAccessMutation, TError, RevokeAppInstanceAccessMutationVariables, TContext>(
      {
    mutationKey: ['revokeAppInstanceAccess'],
    mutationFn: (variables?: RevokeAppInstanceAccessMutationVariables) => fetcher<RevokeAppInstanceAccessMutation, RevokeAppInstanceAccessMutationVariables>(RevokeAppInstanceAccessDocument, variables)(),
    ...options
  }
    )};

export const RotateAppInstanceSecretKeyDocument = new TypedDocumentString(`
    mutation rotateAppInstanceSecretKey($id: ID!) {
  rotateAppInstanceSecretKey(id: $id) {
    secretKey
    appInstance {
      id
      uuid
      app {
        id
        name
        description
        status
      }
      workspaceId
      environmentId
      name
      ownerUserId
      projectDeploymentId
      enabled
      inVersion
      projectVersion
      visibility
      hostingTarget
      url
      secretKeyHint
      secretKeyLastUsedDate
      userAuthMode
      currentAppDeploymentId
      createdBy
      createdDate
      lastModifiedBy
      lastModifiedDate
      version
    }
  }
}
    `);

export const useRotateAppInstanceSecretKeyMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RotateAppInstanceSecretKeyMutation, TError, RotateAppInstanceSecretKeyMutationVariables, TContext>) => {
    
    return useMutation<RotateAppInstanceSecretKeyMutation, TError, RotateAppInstanceSecretKeyMutationVariables, TContext>(
      {
    mutationKey: ['rotateAppInstanceSecretKey'],
    mutationFn: (variables?: RotateAppInstanceSecretKeyMutationVariables) => fetcher<RotateAppInstanceSecretKeyMutation, RotateAppInstanceSecretKeyMutationVariables>(RotateAppInstanceSecretKeyDocument, variables)(),
    ...options
  }
    )};

export const RotateAppPreviewKeyDocument = new TypedDocumentString(`
    mutation rotateAppPreviewKey($appId: ID!) {
  rotateAppPreviewKey(appId: $appId) {
    appInstance {
      id
      secretKeyHint
    }
    secretKey
  }
}
    `);

export const useRotateAppPreviewKeyMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RotateAppPreviewKeyMutation, TError, RotateAppPreviewKeyMutationVariables, TContext>) => {
    
    return useMutation<RotateAppPreviewKeyMutation, TError, RotateAppPreviewKeyMutationVariables, TContext>(
      {
    mutationKey: ['rotateAppPreviewKey'],
    mutationFn: (variables?: RotateAppPreviewKeyMutationVariables) => fetcher<RotateAppPreviewKeyMutation, RotateAppPreviewKeyMutationVariables>(RotateAppPreviewKeyDocument, variables)(),
    ...options
  }
    )};

export const SetAppCommitDocument = new TypedDocumentString(`
    mutation setAppCommit($appId: ID!, $gitRef: String, $gitCommitSha: String!) {
  setAppCommit(appId: $appId, gitRef: $gitRef, gitCommitSha: $gitCommitSha) {
    gitCommitSha
    gitRef
    needsAccepted
  }
}
    `);

export const useSetAppCommitMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<SetAppCommitMutation, TError, SetAppCommitMutationVariables, TContext>) => {
    
    return useMutation<SetAppCommitMutation, TError, SetAppCommitMutationVariables, TContext>(
      {
    mutationKey: ['setAppCommit'],
    mutationFn: (variables?: SetAppCommitMutationVariables) => fetcher<SetAppCommitMutation, SetAppCommitMutationVariables>(SetAppCommitDocument, variables)(),
    ...options
  }
    )};

export const SetAppFavoriteDocument = new TypedDocumentString(`
    mutation setAppFavorite($appId: ID!, $favorite: Boolean!) {
  setAppFavorite(appId: $appId, favorite: $favorite)
}
    `);

export const useSetAppFavoriteMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<SetAppFavoriteMutation, TError, SetAppFavoriteMutationVariables, TContext>) => {
    
    return useMutation<SetAppFavoriteMutation, TError, SetAppFavoriteMutationVariables, TContext>(
      {
    mutationKey: ['setAppFavorite'],
    mutationFn: (variables?: SetAppFavoriteMutationVariables) => fetcher<SetAppFavoriteMutation, SetAppFavoriteMutationVariables>(SetAppFavoriteDocument, variables)(),
    ...options
  }
    )};

export const SetAppInstanceVisibilityDocument = new TypedDocumentString(`
    mutation setAppInstanceVisibility($workspaceId: ID!, $appInstanceId: ID!, $visibility: ResourceVisibility!) {
  setAppInstanceVisibility(
    workspaceId: $workspaceId
    appInstanceId: $appInstanceId
    visibility: $visibility
  )
}
    `);

export const useSetAppInstanceVisibilityMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<SetAppInstanceVisibilityMutation, TError, SetAppInstanceVisibilityMutationVariables, TContext>) => {
    
    return useMutation<SetAppInstanceVisibilityMutation, TError, SetAppInstanceVisibilityMutationVariables, TContext>(
      {
    mutationKey: ['setAppInstanceVisibility'],
    mutationFn: (variables?: SetAppInstanceVisibilityMutationVariables) => fetcher<SetAppInstanceVisibilityMutation, SetAppInstanceVisibilityMutationVariables>(SetAppInstanceVisibilityDocument, variables)(),
    ...options
  }
    )};

export const SetAppPreviewChoicesDocument = new TypedDocumentString(`
    mutation setAppPreviewChoices($appId: ID!, $choices: AppNeedChoicesInput!, $workflowProjectDeploymentId: ID, $acceptedNeedsSha256: String) {
  setAppPreviewChoices(
    appId: $appId
    choices: $choices
    workflowProjectDeploymentId: $workflowProjectDeploymentId
    acceptedNeedsSha256: $acceptedNeedsSha256
  ) {
    ...AppPreviewFields
  }
}
    fragment AppPreviewFields on AppPreview {
  appInstance {
    id
    environmentId
    workspaceId
    secretKeyHint
    secretKeyLastUsedDate
    userAuthMode
  }
  workflowProjectDeploymentId
  choices {
    appInstanceId
    needs {
      kind
      key
      needHash
      fillingId
      movedLinkColumns
    }
  }
  missingNeeds
}`);

export const useSetAppPreviewChoicesMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<SetAppPreviewChoicesMutation, TError, SetAppPreviewChoicesMutationVariables, TContext>) => {
    
    return useMutation<SetAppPreviewChoicesMutation, TError, SetAppPreviewChoicesMutationVariables, TContext>(
      {
    mutationKey: ['setAppPreviewChoices'],
    mutationFn: (variables?: SetAppPreviewChoicesMutationVariables) => fetcher<SetAppPreviewChoicesMutation, SetAppPreviewChoicesMutationVariables>(SetAppPreviewChoicesDocument, variables)(),
    ...options
  }
    )};

export const SetByteChefAppSourceDraftDocument = new TypedDocumentString(`
    mutation setByteChefAppSourceDraft($appId: ID!, $assetFileId: ID!) {
  setByteChefAppSourceDraft(appId: $appId, assetFileId: $assetFileId)
}
    `);

export const useSetByteChefAppSourceDraftMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<SetByteChefAppSourceDraftMutation, TError, SetByteChefAppSourceDraftMutationVariables, TContext>) => {
    
    return useMutation<SetByteChefAppSourceDraftMutation, TError, SetByteChefAppSourceDraftMutationVariables, TContext>(
      {
    mutationKey: ['setByteChefAppSourceDraft'],
    mutationFn: (variables?: SetByteChefAppSourceDraftMutationVariables) => fetcher<SetByteChefAppSourceDraftMutation, SetByteChefAppSourceDraftMutationVariables>(SetByteChefAppSourceDraftDocument, variables)(),
    ...options
  }
    )};

export const UndoByteChefAppSourceDocument = new TypedDocumentString(`
    mutation undoByteChefAppSource($appId: ID!, $expectedSha256: String!) {
  undoByteChefAppSource(appId: $appId, expectedSha256: $expectedSha256)
}
    `);

export const useUndoByteChefAppSourceMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UndoByteChefAppSourceMutation, TError, UndoByteChefAppSourceMutationVariables, TContext>) => {
    
    return useMutation<UndoByteChefAppSourceMutation, TError, UndoByteChefAppSourceMutationVariables, TContext>(
      {
    mutationKey: ['undoByteChefAppSource'],
    mutationFn: (variables?: UndoByteChefAppSourceMutationVariables) => fetcher<UndoByteChefAppSourceMutation, UndoByteChefAppSourceMutationVariables>(UndoByteChefAppSourceDocument, variables)(),
    ...options
  }
    )};

export const UpdateAppDocument = new TypedDocumentString(`
    mutation updateApp($id: ID!, $input: AppUpdateInput!) {
  updateApp(id: $id, input: $input) {
    id
    uuid
    name
    description
    projectId
    workspaceId
    kind
    ownerUserId
    status
    instances {
      id
      uuid
      app {
        id
        name
        description
        status
      }
      workspaceId
      environmentId
      name
      ownerUserId
      projectDeploymentId
      enabled
      inVersion
      projectVersion
      visibility
      hostingTarget
      url
      secretKeyHint
      secretKeyLastUsedDate
      userAuthMode
      currentAppDeploymentId
      createdBy
      createdDate
      lastModifiedBy
      lastModifiedDate
      version
    }
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    version
  }
}
    `);

export const useUpdateAppMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAppMutation, TError, UpdateAppMutationVariables, TContext>) => {
    
    return useMutation<UpdateAppMutation, TError, UpdateAppMutationVariables, TContext>(
      {
    mutationKey: ['updateApp'],
    mutationFn: (variables?: UpdateAppMutationVariables) => fetcher<UpdateAppMutation, UpdateAppMutationVariables>(UpdateAppDocument, variables)(),
    ...options
  }
    )};

export const UpdateAppInstanceDocument = new TypedDocumentString(`
    mutation updateAppInstance($id: ID!, $input: AppInstanceUpdateInput!) {
  updateAppInstance(id: $id, input: $input) {
    id
    uuid
    app {
      id
      name
      description
      status
    }
    workspaceId
    environmentId
    name
    ownerUserId
    projectDeploymentId
    enabled
    inVersion
    projectVersion
    visibility
    hostingTarget
    url
    secretKeyHint
    secretKeyLastUsedDate
    userAuthMode
    currentAppDeploymentId
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    version
  }
}
    `);

export const useUpdateAppInstanceMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAppInstanceMutation, TError, UpdateAppInstanceMutationVariables, TContext>) => {
    
    return useMutation<UpdateAppInstanceMutation, TError, UpdateAppInstanceMutationVariables, TContext>(
      {
    mutationKey: ['updateAppInstance'],
    mutationFn: (variables?: UpdateAppInstanceMutationVariables) => fetcher<UpdateAppInstanceMutation, UpdateAppInstanceMutationVariables>(UpdateAppInstanceDocument, variables)(),
    ...options
  }
    )};

export const UpdateAppInstanceConfigurationDocument = new TypedDocumentString(`
    mutation updateAppInstanceConfiguration($id: ID!, $configuration: Map!) {
  updateAppInstanceConfiguration(id: $id, configuration: $configuration) {
    id
    configuration
  }
}
    `);

export const useUpdateAppInstanceConfigurationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAppInstanceConfigurationMutation, TError, UpdateAppInstanceConfigurationMutationVariables, TContext>) => {
    
    return useMutation<UpdateAppInstanceConfigurationMutation, TError, UpdateAppInstanceConfigurationMutationVariables, TContext>(
      {
    mutationKey: ['updateAppInstanceConfiguration'],
    mutationFn: (variables?: UpdateAppInstanceConfigurationMutationVariables) => fetcher<UpdateAppInstanceConfigurationMutation, UpdateAppInstanceConfigurationMutationVariables>(UpdateAppInstanceConfigurationDocument, variables)(),
    ...options
  }
    )};

export const UpdateAppInstanceDeploymentSettingsDocument = new TypedDocumentString(`
    mutation updateAppInstanceDeploymentSettings($id: ID!, $input: AppInstanceDeploymentSettingsInput!) {
  updateAppInstanceDeploymentSettings(id: $id, input: $input) {
    id
    deploymentConnectionId
    deploymentSettings
  }
}
    `);

export const useUpdateAppInstanceDeploymentSettingsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAppInstanceDeploymentSettingsMutation, TError, UpdateAppInstanceDeploymentSettingsMutationVariables, TContext>) => {
    
    return useMutation<UpdateAppInstanceDeploymentSettingsMutation, TError, UpdateAppInstanceDeploymentSettingsMutationVariables, TContext>(
      {
    mutationKey: ['updateAppInstanceDeploymentSettings'],
    mutationFn: (variables?: UpdateAppInstanceDeploymentSettingsMutationVariables) => fetcher<UpdateAppInstanceDeploymentSettingsMutation, UpdateAppInstanceDeploymentSettingsMutationVariables>(UpdateAppInstanceDeploymentSettingsDocument, variables)(),
    ...options
  }
    )};

export const UpdateAppInstanceUserAuthDocument = new TypedDocumentString(`
    mutation updateAppInstanceUserAuth($id: ID!, $userAuthMode: AppUserAuthMode!) {
  updateAppInstanceUserAuth(id: $id, userAuthMode: $userAuthMode) {
    id
    uuid
    app {
      id
      name
      description
      status
    }
    workspaceId
    environmentId
    name
    ownerUserId
    projectDeploymentId
    enabled
    inVersion
    projectVersion
    visibility
    hostingTarget
    url
    secretKeyHint
    secretKeyLastUsedDate
    userAuthMode
    currentAppDeploymentId
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    version
  }
}
    `);

export const useUpdateAppInstanceUserAuthMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAppInstanceUserAuthMutation, TError, UpdateAppInstanceUserAuthMutationVariables, TContext>) => {
    
    return useMutation<UpdateAppInstanceUserAuthMutation, TError, UpdateAppInstanceUserAuthMutationVariables, TContext>(
      {
    mutationKey: ['updateAppInstanceUserAuth'],
    mutationFn: (variables?: UpdateAppInstanceUserAuthMutationVariables) => fetcher<UpdateAppInstanceUserAuthMutation, UpdateAppInstanceUserAuthMutationVariables>(UpdateAppInstanceUserAuthDocument, variables)(),
    ...options
  }
    )};

export const UpdateAppNeedsDocument = new TypedDocumentString(`
    mutation updateAppNeeds($appId: ID!, $needs: AppNeedsInput!, $expectedNeedsSha256: String) {
  updateAppNeeds(
    appId: $appId
    needs: $needs
    expectedNeedsSha256: $expectedNeedsSha256
  ) {
    appId
    accepted
    needsSha256
    needsAccepted
  }
}
    `);

export const useUpdateAppNeedsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAppNeedsMutation, TError, UpdateAppNeedsMutationVariables, TContext>) => {
    
    return useMutation<UpdateAppNeedsMutation, TError, UpdateAppNeedsMutationVariables, TContext>(
      {
    mutationKey: ['updateAppNeeds'],
    mutationFn: (variables?: UpdateAppNeedsMutationVariables) => fetcher<UpdateAppNeedsMutation, UpdateAppNeedsMutationVariables>(UpdateAppNeedsDocument, variables)(),
    ...options
  }
    )};

export const UpdateAppPreviewUserAuthDocument = new TypedDocumentString(`
    mutation updateAppPreviewUserAuth($appId: ID!, $userAuthMode: AppUserAuthMode!) {
  updateAppPreviewUserAuth(appId: $appId, userAuthMode: $userAuthMode) {
    ...AppPreviewFields
  }
}
    fragment AppPreviewFields on AppPreview {
  appInstance {
    id
    environmentId
    workspaceId
    secretKeyHint
    secretKeyLastUsedDate
    userAuthMode
  }
  workflowProjectDeploymentId
  choices {
    appInstanceId
    needs {
      kind
      key
      needHash
      fillingId
      movedLinkColumns
    }
  }
  missingNeeds
}`);

export const useUpdateAppPreviewUserAuthMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAppPreviewUserAuthMutation, TError, UpdateAppPreviewUserAuthMutationVariables, TContext>) => {
    
    return useMutation<UpdateAppPreviewUserAuthMutation, TError, UpdateAppPreviewUserAuthMutationVariables, TContext>(
      {
    mutationKey: ['updateAppPreviewUserAuth'],
    mutationFn: (variables?: UpdateAppPreviewUserAuthMutationVariables) => fetcher<UpdateAppPreviewUserAuthMutation, UpdateAppPreviewUserAuthMutationVariables>(UpdateAppPreviewUserAuthDocument, variables)(),
    ...options
  }
    )};

export const UpdateAppStatusDocument = new TypedDocumentString(`
    mutation updateAppStatus($id: ID!, $status: AppStatus!) {
  updateAppStatus(id: $id, status: $status) {
    id
    uuid
    name
    description
    projectId
    workspaceId
    kind
    ownerUserId
    status
    instances {
      id
      uuid
      app {
        id
        name
        description
        status
      }
      workspaceId
      environmentId
      name
      ownerUserId
      projectDeploymentId
      enabled
      inVersion
      projectVersion
      visibility
      hostingTarget
      url
      secretKeyHint
      secretKeyLastUsedDate
      userAuthMode
      currentAppDeploymentId
      createdBy
      createdDate
      lastModifiedBy
      lastModifiedDate
      version
    }
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    version
  }
}
    `);

export const useUpdateAppStatusMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAppStatusMutation, TError, UpdateAppStatusMutationVariables, TContext>) => {
    
    return useMutation<UpdateAppStatusMutation, TError, UpdateAppStatusMutationVariables, TContext>(
      {
    mutationKey: ['updateAppStatus'],
    mutationFn: (variables?: UpdateAppStatusMutationVariables) => fetcher<UpdateAppStatusMutation, UpdateAppStatusMutationVariables>(UpdateAppStatusDocument, variables)(),
    ...options
  }
    )};

export const UpdateAppTagsDocument = new TypedDocumentString(`
    mutation updateAppTags($id: ID!, $tags: [TagInput!]!) {
  updateAppTags(id: $id, tags: $tags) {
    id
    tagIds
  }
}
    `);

export const useUpdateAppTagsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAppTagsMutation, TError, UpdateAppTagsMutationVariables, TContext>) => {
    
    return useMutation<UpdateAppTagsMutation, TError, UpdateAppTagsMutationVariables, TContext>(
      {
    mutationKey: ['updateAppTags'],
    mutationFn: (variables?: UpdateAppTagsMutationVariables) => fetcher<UpdateAppTagsMutation, UpdateAppTagsMutationVariables>(UpdateAppTagsDocument, variables)(),
    ...options
  }
    )};

export const WithdrawAppNeedDocument = new TypedDocumentString(`
    mutation withdrawAppNeed($appInstanceId: ID!, $kind: AppNeedKind!, $key: String!, $needHash: String!) {
  withdrawAppNeed(
    appInstanceId: $appInstanceId
    kind: $kind
    key: $key
    needHash: $needHash
  ) {
    ...AppConfirmedNeedsFields
  }
}
    fragment AppConfirmedNeedsFields on AppConfirmedNeeds {
  appInstanceId
  needs {
    kind
    key
    needHash
    need
    coveredByOtherRow
    fillingId
    liveNeeds
    movedLinkColumns
    usedByLiveVersion
  }
}`);

export const useWithdrawAppNeedMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<WithdrawAppNeedMutation, TError, WithdrawAppNeedMutationVariables, TContext>) => {
    
    return useMutation<WithdrawAppNeedMutation, TError, WithdrawAppNeedMutationVariables, TContext>(
      {
    mutationKey: ['withdrawAppNeed'],
    mutationFn: (variables?: WithdrawAppNeedMutationVariables) => fetcher<WithdrawAppNeedMutation, WithdrawAppNeedMutationVariables>(WithdrawAppNeedDocument, variables)(),
    ...options
  }
    )};

export const WorkspaceAppAgentsDocument = new TypedDocumentString(`
    query workspaceAppAgents($workspaceId: ID!, $projectId: ID) {
  workspaceAppAgents(workspaceId: $workspaceId, projectId: $projectId) {
    projectId
    projectUuid
    projectName
    workflowUuid
    label
  }
}
    `);

export const useWorkspaceAppAgentsQuery = <
      TData = WorkspaceAppAgentsQuery,
      TError = unknown
    >(
      variables: WorkspaceAppAgentsQueryVariables,
      options?: Omit<UseQueryOptions<WorkspaceAppAgentsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<WorkspaceAppAgentsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<WorkspaceAppAgentsQuery, TError, TData>(
      {
    queryKey: ['workspaceAppAgents', variables],
    queryFn: fetcher<WorkspaceAppAgentsQuery, WorkspaceAppAgentsQueryVariables>(WorkspaceAppAgentsDocument, variables),
    ...options
  }
    )};

export const WorkspaceAppsDocument = new TypedDocumentString(`
    query workspaceApps($workspaceId: ID!) {
  apps(workspaceId: $workspaceId) {
    id
    name
    projectId
    kind
    lastModifiedDate
  }
}
    `);

export const useWorkspaceAppsQuery = <
      TData = WorkspaceAppsQuery,
      TError = unknown
    >(
      variables: WorkspaceAppsQueryVariables,
      options?: Omit<UseQueryOptions<WorkspaceAppsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<WorkspaceAppsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<WorkspaceAppsQuery, TError, TData>(
      {
    queryKey: ['workspaceApps', variables],
    queryFn: fetcher<WorkspaceAppsQuery, WorkspaceAppsQueryVariables>(WorkspaceAppsDocument, variables),
    ...options
  }
    )};

export const ApprovalTaskDocument = new TypedDocumentString(`
    query approvalTask($id: ID!) {
  approvalTask(id: $id) {
    assigneeId
    createdBy
    createdDate
    description
    dueDate
    id
    jobResumeId
    lastModifiedBy
    lastModifiedDate
    name
    priority
    status
    version
  }
}
    `);

export const useApprovalTaskQuery = <
      TData = ApprovalTaskQuery,
      TError = unknown
    >(
      variables: ApprovalTaskQueryVariables,
      options?: Omit<UseQueryOptions<ApprovalTaskQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ApprovalTaskQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ApprovalTaskQuery, TError, TData>(
      {
    queryKey: ['approvalTask', variables],
    queryFn: fetcher<ApprovalTaskQuery, ApprovalTaskQueryVariables>(ApprovalTaskDocument, variables),
    ...options
  }
    )};

export const ApprovalTaskDecisionRouteDocument = new TypedDocumentString(`
    query approvalTaskDecisionRoute($id: ID!) {
  approvalTask(id: $id) {
    id
    decisionRoute
  }
}
    `);

export const useApprovalTaskDecisionRouteQuery = <
      TData = ApprovalTaskDecisionRouteQuery,
      TError = unknown
    >(
      variables: ApprovalTaskDecisionRouteQueryVariables,
      options?: Omit<UseQueryOptions<ApprovalTaskDecisionRouteQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ApprovalTaskDecisionRouteQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ApprovalTaskDecisionRouteQuery, TError, TData>(
      {
    queryKey: ['approvalTaskDecisionRoute', variables],
    queryFn: fetcher<ApprovalTaskDecisionRouteQuery, ApprovalTaskDecisionRouteQueryVariables>(ApprovalTaskDecisionRouteDocument, variables),
    ...options
  }
    )};

export const ApprovalTasksDocument = new TypedDocumentString(`
    query approvalTasks($environmentId: Int) {
  approvalTasks(environmentId: $environmentId) {
    assigneeId
    createdBy
    createdDate
    description
    dueDate
    id
    jobResumeId
    lastModifiedBy
    lastModifiedDate
    name
    priority
    status
    version
  }
}
    `);

export const useApprovalTasksQuery = <
      TData = ApprovalTasksQuery,
      TError = unknown
    >(
      variables?: ApprovalTasksQueryVariables,
      options?: Omit<UseQueryOptions<ApprovalTasksQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ApprovalTasksQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ApprovalTasksQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['approvalTasks'] : ['approvalTasks', variables],
    queryFn: fetcher<ApprovalTasksQuery, ApprovalTasksQueryVariables>(ApprovalTasksDocument, variables),
    ...options
  }
    )};

export const DecideApprovalTaskDocument = new TypedDocumentString(`
    mutation decideApprovalTask($id: ID!, $approved: Boolean!, $comment: String) {
  decideApprovalTask(id: $id, approved: $approved, comment: $comment) {
    id
    status
  }
}
    `);

export const useDecideApprovalTaskMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DecideApprovalTaskMutation, TError, DecideApprovalTaskMutationVariables, TContext>) => {
    
    return useMutation<DecideApprovalTaskMutation, TError, DecideApprovalTaskMutationVariables, TContext>(
      {
    mutationKey: ['decideApprovalTask'],
    mutationFn: (variables?: DecideApprovalTaskMutationVariables) => fetcher<DecideApprovalTaskMutation, DecideApprovalTaskMutationVariables>(DecideApprovalTaskDocument, variables)(),
    ...options
  }
    )};

export const DeleteApprovalTaskDocument = new TypedDocumentString(`
    mutation deleteApprovalTask($id: ID!) {
  deleteApprovalTask(id: $id)
}
    `);

export const useDeleteApprovalTaskMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteApprovalTaskMutation, TError, DeleteApprovalTaskMutationVariables, TContext>) => {
    
    return useMutation<DeleteApprovalTaskMutation, TError, DeleteApprovalTaskMutationVariables, TContext>(
      {
    mutationKey: ['deleteApprovalTask'],
    mutationFn: (variables?: DeleteApprovalTaskMutationVariables) => fetcher<DeleteApprovalTaskMutation, DeleteApprovalTaskMutationVariables>(DeleteApprovalTaskDocument, variables)(),
    ...options
  }
    )};

export const PendingApprovalsDocument = new TypedDocumentString(`
    query pendingApprovals($environmentId: Int) {
  pendingApprovals(environmentId: $environmentId) {
    createdDate
    expiresAt
    formUrl
    jobId
    workflowLabel
  }
}
    `);

export const usePendingApprovalsQuery = <
      TData = PendingApprovalsQuery,
      TError = unknown
    >(
      variables?: PendingApprovalsQueryVariables,
      options?: Omit<UseQueryOptions<PendingApprovalsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<PendingApprovalsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<PendingApprovalsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['pendingApprovals'] : ['pendingApprovals', variables],
    queryFn: fetcher<PendingApprovalsQuery, PendingApprovalsQueryVariables>(PendingApprovalsDocument, variables),
    ...options
  }
    )};

export const UpdateApprovalTaskDocument = new TypedDocumentString(`
    mutation updateApprovalTask($approvalTask: ApprovalTaskInput!) {
  updateApprovalTask(approvalTask: $approvalTask) {
    assigneeId
    description
    dueDate
    id
    name
    priority
    status
    version
  }
}
    `);

export const useUpdateApprovalTaskMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateApprovalTaskMutation, TError, UpdateApprovalTaskMutationVariables, TContext>) => {
    
    return useMutation<UpdateApprovalTaskMutation, TError, UpdateApprovalTaskMutationVariables, TContext>(
      {
    mutationKey: ['updateApprovalTask'],
    mutationFn: (variables?: UpdateApprovalTaskMutationVariables) => fetcher<UpdateApprovalTaskMutation, UpdateApprovalTaskMutationVariables>(UpdateApprovalTaskDocument, variables)(),
    ...options
  }
    )};

export const DeleteAssetFileDocument = new TypedDocumentString(`
    mutation DeleteAssetFile($id: ID!) {
  deleteAssetFile(id: $id)
}
    `);

export const useDeleteAssetFileMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAssetFileMutation, TError, DeleteAssetFileMutationVariables, TContext>) => {
    
    return useMutation<DeleteAssetFileMutation, TError, DeleteAssetFileMutationVariables, TContext>(
      {
    mutationKey: ['DeleteAssetFile'],
    mutationFn: (variables?: DeleteAssetFileMutationVariables) => fetcher<DeleteAssetFileMutation, DeleteAssetFileMutationVariables>(DeleteAssetFileDocument, variables)(),
    ...options
  }
    )};

export const DisableAssetFilePublicLinkDocument = new TypedDocumentString(`
    mutation DisableAssetFilePublicLink($id: ID!) {
  disableAssetFilePublicLink(id: $id) {
    id
    publicLinkUrl
  }
}
    `);

export const useDisableAssetFilePublicLinkMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DisableAssetFilePublicLinkMutation, TError, DisableAssetFilePublicLinkMutationVariables, TContext>) => {
    
    return useMutation<DisableAssetFilePublicLinkMutation, TError, DisableAssetFilePublicLinkMutationVariables, TContext>(
      {
    mutationKey: ['DisableAssetFilePublicLink'],
    mutationFn: (variables?: DisableAssetFilePublicLinkMutationVariables) => fetcher<DisableAssetFilePublicLinkMutation, DisableAssetFilePublicLinkMutationVariables>(DisableAssetFilePublicLinkDocument, variables)(),
    ...options
  }
    )};

export const EnableAssetFilePublicLinkDocument = new TypedDocumentString(`
    mutation EnableAssetFilePublicLink($id: ID!) {
  enableAssetFilePublicLink(id: $id) {
    id
    publicLinkUrl
  }
}
    `);

export const useEnableAssetFilePublicLinkMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<EnableAssetFilePublicLinkMutation, TError, EnableAssetFilePublicLinkMutationVariables, TContext>) => {
    
    return useMutation<EnableAssetFilePublicLinkMutation, TError, EnableAssetFilePublicLinkMutationVariables, TContext>(
      {
    mutationKey: ['EnableAssetFilePublicLink'],
    mutationFn: (variables?: EnableAssetFilePublicLinkMutationVariables) => fetcher<EnableAssetFilePublicLinkMutation, EnableAssetFilePublicLinkMutationVariables>(EnableAssetFilePublicLinkDocument, variables)(),
    ...options
  }
    )};

export const GetAssetFileDocument = new TypedDocumentString(`
    query GetAssetFile($id: ID!) {
  assetFile(id: $id) {
    createdBy
    createdDate
    description
    downloadUrl
    environmentId
    id
    lastModifiedBy
    lastModifiedDate
    mimeType
    name
    publicLinkUrl
    sizeBytes
    source
    tags {
      id
      name
    }
  }
}
    `);

export const useGetAssetFileQuery = <
      TData = GetAssetFileQuery,
      TError = unknown
    >(
      variables: GetAssetFileQueryVariables,
      options?: Omit<UseQueryOptions<GetAssetFileQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<GetAssetFileQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<GetAssetFileQuery, TError, TData>(
      {
    queryKey: ['GetAssetFile', variables],
    queryFn: fetcher<GetAssetFileQuery, GetAssetFileQueryVariables>(GetAssetFileDocument, variables),
    ...options
  }
    )};

export const GetAssetFileTagsDocument = new TypedDocumentString(`
    query GetAssetFileTags($workspaceId: ID!) {
  assetFileTags(workspaceId: $workspaceId) {
    id
    name
  }
}
    `);

export const useGetAssetFileTagsQuery = <
      TData = GetAssetFileTagsQuery,
      TError = unknown
    >(
      variables: GetAssetFileTagsQueryVariables,
      options?: Omit<UseQueryOptions<GetAssetFileTagsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<GetAssetFileTagsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<GetAssetFileTagsQuery, TError, TData>(
      {
    queryKey: ['GetAssetFileTags', variables],
    queryFn: fetcher<GetAssetFileTagsQuery, GetAssetFileTagsQueryVariables>(GetAssetFileTagsDocument, variables),
    ...options
  }
    )};

export const GetAssetFileTextContentDocument = new TypedDocumentString(`
    query GetAssetFileTextContent($id: ID!) {
  assetFileTextContent(id: $id)
}
    `);

export const useGetAssetFileTextContentQuery = <
      TData = GetAssetFileTextContentQuery,
      TError = unknown
    >(
      variables: GetAssetFileTextContentQueryVariables,
      options?: Omit<UseQueryOptions<GetAssetFileTextContentQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<GetAssetFileTextContentQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<GetAssetFileTextContentQuery, TError, TData>(
      {
    queryKey: ['GetAssetFileTextContent', variables],
    queryFn: fetcher<GetAssetFileTextContentQuery, GetAssetFileTextContentQueryVariables>(GetAssetFileTextContentDocument, variables),
    ...options
  }
    )};

export const GetAssetFileVersionsDocument = new TypedDocumentString(`
    query GetAssetFileVersions($id: ID!) {
  assetFileVersions(id: $id) {
    createdBy
    createdDate
    id
    mimeType
    sizeBytes
    versionNumber
  }
}
    `);

export const useGetAssetFileVersionsQuery = <
      TData = GetAssetFileVersionsQuery,
      TError = unknown
    >(
      variables: GetAssetFileVersionsQueryVariables,
      options?: Omit<UseQueryOptions<GetAssetFileVersionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<GetAssetFileVersionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<GetAssetFileVersionsQuery, TError, TData>(
      {
    queryKey: ['GetAssetFileVersions', variables],
    queryFn: fetcher<GetAssetFileVersionsQuery, GetAssetFileVersionsQueryVariables>(GetAssetFileVersionsDocument, variables),
    ...options
  }
    )};

export const GetAssetFilesDocument = new TypedDocumentString(`
    query GetAssetFiles($workspaceId: ID!, $environment: Int, $tagIds: [ID!], $mimeTypePrefix: String) {
  assetFiles(
    workspaceId: $workspaceId
    environment: $environment
    tagIds: $tagIds
    mimeTypePrefix: $mimeTypePrefix
  ) {
    createdBy
    createdDate
    description
    downloadUrl
    environmentId
    id
    lastModifiedBy
    lastModifiedDate
    mimeType
    name
    publicLinkUrl
    sizeBytes
    source
    tags {
      id
      name
    }
  }
}
    `);

export const useGetAssetFilesQuery = <
      TData = GetAssetFilesQuery,
      TError = unknown
    >(
      variables: GetAssetFilesQueryVariables,
      options?: Omit<UseQueryOptions<GetAssetFilesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<GetAssetFilesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<GetAssetFilesQuery, TError, TData>(
      {
    queryKey: ['GetAssetFiles', variables],
    queryFn: fetcher<GetAssetFilesQuery, GetAssetFilesQueryVariables>(GetAssetFilesDocument, variables),
    ...options
  }
    )};

export const RestoreAssetFileVersionDocument = new TypedDocumentString(`
    mutation RestoreAssetFileVersion($id: ID!, $versionId: ID!) {
  restoreAssetFileVersion(id: $id, versionId: $versionId) {
    id
    lastModifiedDate
    mimeType
    name
    sizeBytes
  }
}
    `);

export const useRestoreAssetFileVersionMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RestoreAssetFileVersionMutation, TError, RestoreAssetFileVersionMutationVariables, TContext>) => {
    
    return useMutation<RestoreAssetFileVersionMutation, TError, RestoreAssetFileVersionMutationVariables, TContext>(
      {
    mutationKey: ['RestoreAssetFileVersion'],
    mutationFn: (variables?: RestoreAssetFileVersionMutationVariables) => fetcher<RestoreAssetFileVersionMutation, RestoreAssetFileVersionMutationVariables>(RestoreAssetFileVersionDocument, variables)(),
    ...options
  }
    )};

export const UpdateAssetFileDocument = new TypedDocumentString(`
    mutation UpdateAssetFile($input: UpdateAssetFileInput!) {
  updateAssetFile(input: $input) {
    createdBy
    createdDate
    description
    downloadUrl
    id
    lastModifiedBy
    lastModifiedDate
    mimeType
    name
    sizeBytes
    source
  }
}
    `);

export const useUpdateAssetFileMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAssetFileMutation, TError, UpdateAssetFileMutationVariables, TContext>) => {
    
    return useMutation<UpdateAssetFileMutation, TError, UpdateAssetFileMutationVariables, TContext>(
      {
    mutationKey: ['UpdateAssetFile'],
    mutationFn: (variables?: UpdateAssetFileMutationVariables) => fetcher<UpdateAssetFileMutation, UpdateAssetFileMutationVariables>(UpdateAssetFileDocument, variables)(),
    ...options
  }
    )};

export const UpdateAssetFileTagsDocument = new TypedDocumentString(`
    mutation UpdateAssetFileTags($input: UpdateAssetFileTagsInput!) {
  updateAssetFileTags(input: $input) {
    id
    tags {
      id
      name
    }
  }
}
    `);

export const useUpdateAssetFileTagsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAssetFileTagsMutation, TError, UpdateAssetFileTagsMutationVariables, TContext>) => {
    
    return useMutation<UpdateAssetFileTagsMutation, TError, UpdateAssetFileTagsMutationVariables, TContext>(
      {
    mutationKey: ['UpdateAssetFileTags'],
    mutationFn: (variables?: UpdateAssetFileTagsMutationVariables) => fetcher<UpdateAssetFileTagsMutation, UpdateAssetFileTagsMutationVariables>(UpdateAssetFileTagsDocument, variables)(),
    ...options
  }
    )};

export const UpdateAssetFileTextContentDocument = new TypedDocumentString(`
    mutation UpdateAssetFileTextContent($id: ID!, $content: String!) {
  updateAssetFileTextContent(id: $id, content: $content) {
    id
    lastModifiedDate
    sizeBytes
  }
}
    `);

export const useUpdateAssetFileTextContentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAssetFileTextContentMutation, TError, UpdateAssetFileTextContentMutationVariables, TContext>) => {
    
    return useMutation<UpdateAssetFileTextContentMutation, TError, UpdateAssetFileTextContentMutationVariables, TContext>(
      {
    mutationKey: ['UpdateAssetFileTextContent'],
    mutationFn: (variables?: UpdateAssetFileTextContentMutationVariables) => fetcher<UpdateAssetFileTextContentMutation, UpdateAssetFileTextContentMutationVariables>(UpdateAssetFileTextContentDocument, variables)(),
    ...options
  }
    )};

export const A2aEligibleProjectVersionWorkflowsDocument = new TypedDocumentString(`
    query a2aEligibleProjectVersionWorkflows($projectId: ID!, $projectVersion: Int!) {
  a2aEligibleProjectVersionWorkflows(
    projectId: $projectId
    projectVersion: $projectVersion
  ) {
    id
    workflow {
      id
      label
    }
  }
}
    `);

export const useA2aEligibleProjectVersionWorkflowsQuery = <
      TData = A2aEligibleProjectVersionWorkflowsQuery,
      TError = unknown
    >(
      variables: A2aEligibleProjectVersionWorkflowsQueryVariables,
      options?: Omit<UseQueryOptions<A2aEligibleProjectVersionWorkflowsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<A2aEligibleProjectVersionWorkflowsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<A2aEligibleProjectVersionWorkflowsQuery, TError, TData>(
      {
    queryKey: ['a2aEligibleProjectVersionWorkflows', variables],
    queryFn: fetcher<A2aEligibleProjectVersionWorkflowsQuery, A2aEligibleProjectVersionWorkflowsQueryVariables>(A2aEligibleProjectVersionWorkflowsDocument, variables),
    ...options
  }
    )};

export const A2aProjectWorkflowsByA2aProjectIdDocument = new TypedDocumentString(`
    query a2aProjectWorkflowsByA2aProjectId($a2aProjectId: ID!) {
  a2aProjectWorkflowsByA2aProjectId(a2aProjectId: $a2aProjectId) {
    enabled
    id
    projectDeploymentWorkflowEnabled
    skillDescription
    skillName
    workflowId
    workflowLabel
  }
}
    `);

export const useA2aProjectWorkflowsByA2aProjectIdQuery = <
      TData = A2aProjectWorkflowsByA2aProjectIdQuery,
      TError = unknown
    >(
      variables: A2aProjectWorkflowsByA2aProjectIdQueryVariables,
      options?: Omit<UseQueryOptions<A2aProjectWorkflowsByA2aProjectIdQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<A2aProjectWorkflowsByA2aProjectIdQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<A2aProjectWorkflowsByA2aProjectIdQuery, TError, TData>(
      {
    queryKey: ['a2aProjectWorkflowsByA2aProjectId', variables],
    queryFn: fetcher<A2aProjectWorkflowsByA2aProjectIdQuery, A2aProjectWorkflowsByA2aProjectIdQueryVariables>(A2aProjectWorkflowsByA2aProjectIdDocument, variables),
    ...options
  }
    )};

export const A2aProjectsDocument = new TypedDocumentString(`
    query a2aProjects($workspaceId: ID!) {
  a2aProjects(workspaceId: $workspaceId) {
    a2aServerId
    id
    projectId
  }
}
    `);

export const useA2aProjectsQuery = <
      TData = A2aProjectsQuery,
      TError = unknown
    >(
      variables: A2aProjectsQueryVariables,
      options?: Omit<UseQueryOptions<A2aProjectsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<A2aProjectsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<A2aProjectsQuery, TError, TData>(
      {
    queryKey: ['a2aProjects', variables],
    queryFn: fetcher<A2aProjectsQuery, A2aProjectsQueryVariables>(A2aProjectsDocument, variables),
    ...options
  }
    )};

export const A2aProjectsByServerIdDocument = new TypedDocumentString(`
    query a2aProjectsByServerId($a2aServerId: ID!) {
  a2aProjectsByServerId(a2aServerId: $a2aServerId) {
    id
    lastModifiedDate
    projectDeploymentId
    projectId
    projectVersion
    workflowIds
  }
}
    `);

export const useA2aProjectsByServerIdQuery = <
      TData = A2aProjectsByServerIdQuery,
      TError = unknown
    >(
      variables: A2aProjectsByServerIdQueryVariables,
      options?: Omit<UseQueryOptions<A2aProjectsByServerIdQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<A2aProjectsByServerIdQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<A2aProjectsByServerIdQuery, TError, TData>(
      {
    queryKey: ['a2aProjectsByServerId', variables],
    queryFn: fetcher<A2aProjectsByServerIdQuery, A2aProjectsByServerIdQueryVariables>(A2aProjectsByServerIdDocument, variables),
    ...options
  }
    )};

export const A2aServerTagsDocument = new TypedDocumentString(`
    query a2aServerTags($workspaceId: ID!) {
  a2aServerTags(workspaceId: $workspaceId) {
    id
    name
  }
}
    `);

export const useA2aServerTagsQuery = <
      TData = A2aServerTagsQuery,
      TError = unknown
    >(
      variables: A2aServerTagsQueryVariables,
      options?: Omit<UseQueryOptions<A2aServerTagsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<A2aServerTagsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<A2aServerTagsQuery, TError, TData>(
      {
    queryKey: ['a2aServerTags', variables],
    queryFn: fetcher<A2aServerTagsQuery, A2aServerTagsQueryVariables>(A2aServerTagsDocument, variables),
    ...options
  }
    )};

export const A2aServersDocument = new TypedDocumentString(`
    query a2aServers($workspaceId: ID!) {
  a2aServers(workspaceId: $workspaceId) {
    authenticationRequired
    description
    enabled
    environmentId
    id
    lastModifiedDate
    name
    secretKey
    tags {
      id
      name
    }
  }
}
    `);

export const useA2aServersQuery = <
      TData = A2aServersQuery,
      TError = unknown
    >(
      variables: A2aServersQueryVariables,
      options?: Omit<UseQueryOptions<A2aServersQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<A2aServersQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<A2aServersQuery, TError, TData>(
      {
    queryKey: ['a2aServers', variables],
    queryFn: fetcher<A2aServersQuery, A2aServersQueryVariables>(A2aServersDocument, variables),
    ...options
  }
    )};

export const AddWorkspaceUserDocument = new TypedDocumentString(`
    mutation AddWorkspaceUser($workspaceId: ID!, $userId: ID!, $role: WorkspaceRole, $customRoleId: ID) {
  addWorkspaceUser(
    workspaceId: $workspaceId
    userId: $userId
    role: $role
    customRoleId: $customRoleId
  ) {
    id
    workspaceId
    userId
    workspaceRole
    customRoleId
    user {
      email
      firstName
      lastName
    }
  }
}
    `);

export const useAddWorkspaceUserMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<AddWorkspaceUserMutation, TError, AddWorkspaceUserMutationVariables, TContext>) => {
    
    return useMutation<AddWorkspaceUserMutation, TError, AddWorkspaceUserMutationVariables, TContext>(
      {
    mutationKey: ['AddWorkspaceUser'],
    mutationFn: (variables?: AddWorkspaceUserMutationVariables) => fetcher<AddWorkspaceUserMutation, AddWorkspaceUserMutationVariables>(AddWorkspaceUserDocument, variables)(),
    ...options
  }
    )};

export const AffectedWorkflowsDocument = new TypedDocumentString(`
    query affectedWorkflows($workspaceId: ID!, $userLogin: String!) {
  affectedWorkflows(workspaceId: $workspaceId, userLogin: $userLogin) {
    workflowId
    workflowName
    connectionIds
  }
}
    `);

export const useAffectedWorkflowsQuery = <
      TData = AffectedWorkflowsQuery,
      TError = unknown
    >(
      variables: AffectedWorkflowsQueryVariables,
      options?: Omit<UseQueryOptions<AffectedWorkflowsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AffectedWorkflowsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AffectedWorkflowsQuery, TError, TData>(
      {
    queryKey: ['affectedWorkflows', variables],
    queryFn: fetcher<AffectedWorkflowsQuery, AffectedWorkflowsQueryVariables>(AffectedWorkflowsDocument, variables),
    ...options
  }
    )};

export const AssignWorkspaceUserCustomRoleDocument = new TypedDocumentString(`
    mutation AssignWorkspaceUserCustomRole($workspaceId: ID!, $userId: ID!, $customRoleId: ID!) {
  assignWorkspaceUserCustomRole(
    workspaceId: $workspaceId
    userId: $userId
    customRoleId: $customRoleId
  ) {
    id
    userId
    workspaceRole
    customRoleId
  }
}
    `);

export const useAssignWorkspaceUserCustomRoleMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<AssignWorkspaceUserCustomRoleMutation, TError, AssignWorkspaceUserCustomRoleMutationVariables, TContext>) => {
    
    return useMutation<AssignWorkspaceUserCustomRoleMutation, TError, AssignWorkspaceUserCustomRoleMutationVariables, TContext>(
      {
    mutationKey: ['AssignWorkspaceUserCustomRole'],
    mutationFn: (variables?: AssignWorkspaceUserCustomRoleMutationVariables) => fetcher<AssignWorkspaceUserCustomRoleMutation, AssignWorkspaceUserCustomRoleMutationVariables>(AssignWorkspaceUserCustomRoleDocument, variables)(),
    ...options
  }
    )};

export const AutomationGettingStartedDocument = new TypedDocumentString(`
    query automationGettingStarted($workspaceId: ID!) {
  automationGettingStarted(workspaceId: $workspaceId) {
    aiHubAvailable
    aiHubUsed
    completed
    deployed
    firstRun {
      date
      errorMessage
      jobId
      projectDeploymentEnabled
      projectDeploymentId
      status
    }
    httpClientAdded
    lastFailedRun {
      date
      errorMessage
      jobId
      projectDeploymentEnabled
      projectDeploymentId
      status
    }
    live
    loggerAdded
    mcpAvailable
    mcpUsed
    projectCreated
    published
    workflowCompleted
    workflowCreated
  }
}
    `);

export const useAutomationGettingStartedQuery = <
      TData = AutomationGettingStartedQuery,
      TError = unknown
    >(
      variables: AutomationGettingStartedQueryVariables,
      options?: Omit<UseQueryOptions<AutomationGettingStartedQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationGettingStartedQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationGettingStartedQuery, TError, TData>(
      {
    queryKey: ['automationGettingStarted', variables],
    queryFn: fetcher<AutomationGettingStartedQuery, AutomationGettingStartedQueryVariables>(AutomationGettingStartedDocument, variables),
    ...options
  }
    )};

export const AutomationGettingStartedCompletedDocument = new TypedDocumentString(`
    query automationGettingStartedCompleted($workspaceId: ID!) {
  automationGettingStartedCompleted(workspaceId: $workspaceId)
}
    `);

export const useAutomationGettingStartedCompletedQuery = <
      TData = AutomationGettingStartedCompletedQuery,
      TError = unknown
    >(
      variables: AutomationGettingStartedCompletedQueryVariables,
      options?: Omit<UseQueryOptions<AutomationGettingStartedCompletedQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationGettingStartedCompletedQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationGettingStartedCompletedQuery, TError, TData>(
      {
    queryKey: ['automationGettingStartedCompleted', variables],
    queryFn: fetcher<AutomationGettingStartedCompletedQuery, AutomationGettingStartedCompletedQueryVariables>(AutomationGettingStartedCompletedDocument, variables),
    ...options
  }
    )};

export const BuiltInRolesDocument = new TypedDocumentString(`
    query BuiltInRoles {
  builtInRoles {
    name
    scopes
  }
}
    `);

export const useBuiltInRolesQuery = <
      TData = BuiltInRolesQuery,
      TError = unknown
    >(
      variables?: BuiltInRolesQueryVariables,
      options?: Omit<UseQueryOptions<BuiltInRolesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<BuiltInRolesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<BuiltInRolesQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['BuiltInRoles'] : ['BuiltInRoles', variables],
    queryFn: fetcher<BuiltInRolesQuery, BuiltInRolesQueryVariables>(BuiltInRolesDocument, variables),
    ...options
  }
    )};

export const ConnectionGrantsDocument = new TypedDocumentString(`
    query ConnectionGrants($workspaceId: ID!, $connectionId: ID!) {
  connectionGrants(workspaceId: $workspaceId, connectionId: $connectionId)
}
    `);

export const useConnectionGrantsQuery = <
      TData = ConnectionGrantsQuery,
      TError = unknown
    >(
      variables: ConnectionGrantsQueryVariables,
      options?: Omit<UseQueryOptions<ConnectionGrantsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ConnectionGrantsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ConnectionGrantsQuery, TError, TData>(
      {
    queryKey: ['ConnectionGrants', variables],
    queryFn: fetcher<ConnectionGrantsQuery, ConnectionGrantsQueryVariables>(ConnectionGrantsDocument, variables),
    ...options
  }
    )};

export const ConnectionWorkflowsDocument = new TypedDocumentString(`
    query ConnectionWorkflows($connectionId: ID!) {
  connectionWorkflows(connectionId: $connectionId) {
    id
    projectId
    projectName
    projectVersion
    usage
    workflowId
    workflowName
    workflowUuid
  }
}
    `);

export const useConnectionWorkflowsQuery = <
      TData = ConnectionWorkflowsQuery,
      TError = unknown
    >(
      variables: ConnectionWorkflowsQueryVariables,
      options?: Omit<UseQueryOptions<ConnectionWorkflowsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ConnectionWorkflowsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ConnectionWorkflowsQuery, TError, TData>(
      {
    queryKey: ['ConnectionWorkflows', variables],
    queryFn: fetcher<ConnectionWorkflowsQuery, ConnectionWorkflowsQueryVariables>(ConnectionWorkflowsDocument, variables),
    ...options
  }
    )};

export const CreateA2aProjectDocument = new TypedDocumentString(`
    mutation createA2aProject($input: CreateA2aProjectInput!) {
  createA2aProject(input: $input) {
    id
  }
}
    `);

export const useCreateA2aProjectMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateA2aProjectMutation, TError, CreateA2aProjectMutationVariables, TContext>) => {
    
    return useMutation<CreateA2aProjectMutation, TError, CreateA2aProjectMutationVariables, TContext>(
      {
    mutationKey: ['createA2aProject'],
    mutationFn: (variables?: CreateA2aProjectMutationVariables) => fetcher<CreateA2aProjectMutation, CreateA2aProjectMutationVariables>(CreateA2aProjectDocument, variables)(),
    ...options
  }
    )};

export const CreateA2aServerDocument = new TypedDocumentString(`
    mutation createA2aServer($input: CreateA2aServerInput!) {
  createA2aServer(input: $input) {
    id
  }
}
    `);

export const useCreateA2aServerMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateA2aServerMutation, TError, CreateA2aServerMutationVariables, TContext>) => {
    
    return useMutation<CreateA2aServerMutation, TError, CreateA2aServerMutationVariables, TContext>(
      {
    mutationKey: ['createA2aServer'],
    mutationFn: (variables?: CreateA2aServerMutationVariables) => fetcher<CreateA2aServerMutation, CreateA2aServerMutationVariables>(CreateA2aServerDocument, variables)(),
    ...options
  }
    )};

export const CreateCustomRoleDocument = new TypedDocumentString(`
    mutation CreateCustomRole($input: CreateCustomRoleInput!) {
  createCustomRole(input: $input) {
    id
    name
    description
    scopes
  }
}
    `);

export const useCreateCustomRoleMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateCustomRoleMutation, TError, CreateCustomRoleMutationVariables, TContext>) => {
    
    return useMutation<CreateCustomRoleMutation, TError, CreateCustomRoleMutationVariables, TContext>(
      {
    mutationKey: ['CreateCustomRole'],
    mutationFn: (variables?: CreateCustomRoleMutationVariables) => fetcher<CreateCustomRoleMutation, CreateCustomRoleMutationVariables>(CreateCustomRoleDocument, variables)(),
    ...options
  }
    )};

export const CreateMcpProjectDocument = new TypedDocumentString(`
    mutation createMcpProject($input: CreateMcpProjectInput!) {
  createMcpProject(input: $input) {
    id
    mcpServerId
    projectDeploymentId
    projectVersion
  }
}
    `);

export const useCreateMcpProjectMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateMcpProjectMutation, TError, CreateMcpProjectMutationVariables, TContext>) => {
    
    return useMutation<CreateMcpProjectMutation, TError, CreateMcpProjectMutationVariables, TContext>(
      {
    mutationKey: ['createMcpProject'],
    mutationFn: (variables?: CreateMcpProjectMutationVariables) => fetcher<CreateMcpProjectMutation, CreateMcpProjectMutationVariables>(CreateMcpProjectDocument, variables)(),
    ...options
  }
    )};

export const CreateOrganizationConnectionDocument = new TypedDocumentString(`
    mutation createOrganizationConnection($input: CreateOrganizationConnectionInput!) {
  createOrganizationConnection(input: $input)
}
    `);

export const useCreateOrganizationConnectionMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateOrganizationConnectionMutation, TError, CreateOrganizationConnectionMutationVariables, TContext>) => {
    
    return useMutation<CreateOrganizationConnectionMutation, TError, CreateOrganizationConnectionMutationVariables, TContext>(
      {
    mutationKey: ['createOrganizationConnection'],
    mutationFn: (variables?: CreateOrganizationConnectionMutationVariables) => fetcher<CreateOrganizationConnectionMutation, CreateOrganizationConnectionMutationVariables>(CreateOrganizationConnectionDocument, variables)(),
    ...options
  }
    )};

export const CreateWorkspaceApiKeyDocument = new TypedDocumentString(`
    mutation createWorkspaceApiKey($workspaceId: ID!, $name: String!, $environmentId: ID!) {
  createWorkspaceApiKey(
    workspaceId: $workspaceId
    name: $name
    environmentId: $environmentId
  )
}
    `);

export const useCreateWorkspaceApiKeyMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateWorkspaceApiKeyMutation, TError, CreateWorkspaceApiKeyMutationVariables, TContext>) => {
    
    return useMutation<CreateWorkspaceApiKeyMutation, TError, CreateWorkspaceApiKeyMutationVariables, TContext>(
      {
    mutationKey: ['createWorkspaceApiKey'],
    mutationFn: (variables?: CreateWorkspaceApiKeyMutationVariables) => fetcher<CreateWorkspaceApiKeyMutation, CreateWorkspaceApiKeyMutationVariables>(CreateWorkspaceApiKeyDocument, variables)(),
    ...options
  }
    )};

export const CreateMcpServerDocument = new TypedDocumentString(`
    mutation createMcpServer($input: CreateWorkspaceMcpServerInput!) {
  createWorkspaceMcpServer(input: $input) {
    id
    name
    type
    environmentId
    enabled
  }
}
    `);

export const useCreateMcpServerMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateMcpServerMutation, TError, CreateMcpServerMutationVariables, TContext>) => {
    
    return useMutation<CreateMcpServerMutation, TError, CreateMcpServerMutationVariables, TContext>(
      {
    mutationKey: ['createMcpServer'],
    mutationFn: (variables?: CreateMcpServerMutationVariables) => fetcher<CreateMcpServerMutation, CreateMcpServerMutationVariables>(CreateMcpServerDocument, variables)(),
    ...options
  }
    )};

export const CustomRolesDocument = new TypedDocumentString(`
    query CustomRoles($workspaceId: ID) {
  customRoles(workspaceId: $workspaceId) {
    id
    name
    description
    scopes
  }
}
    `);

export const useCustomRolesQuery = <
      TData = CustomRolesQuery,
      TError = unknown
    >(
      variables?: CustomRolesQueryVariables,
      options?: Omit<UseQueryOptions<CustomRolesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<CustomRolesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<CustomRolesQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['CustomRoles'] : ['CustomRoles', variables],
    queryFn: fetcher<CustomRolesQuery, CustomRolesQueryVariables>(CustomRolesDocument, variables),
    ...options
  }
    )};

export const DeleteA2aProjectDocument = new TypedDocumentString(`
    mutation deleteA2aProject($id: ID!) {
  deleteA2aProject(id: $id)
}
    `);

export const useDeleteA2aProjectMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteA2aProjectMutation, TError, DeleteA2aProjectMutationVariables, TContext>) => {
    
    return useMutation<DeleteA2aProjectMutation, TError, DeleteA2aProjectMutationVariables, TContext>(
      {
    mutationKey: ['deleteA2aProject'],
    mutationFn: (variables?: DeleteA2aProjectMutationVariables) => fetcher<DeleteA2aProjectMutation, DeleteA2aProjectMutationVariables>(DeleteA2aProjectDocument, variables)(),
    ...options
  }
    )};

export const DeleteA2aServerDocument = new TypedDocumentString(`
    mutation deleteA2aServer($id: ID!) {
  deleteA2aServer(id: $id)
}
    `);

export const useDeleteA2aServerMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteA2aServerMutation, TError, DeleteA2aServerMutationVariables, TContext>) => {
    
    return useMutation<DeleteA2aServerMutation, TError, DeleteA2aServerMutationVariables, TContext>(
      {
    mutationKey: ['deleteA2aServer'],
    mutationFn: (variables?: DeleteA2aServerMutationVariables) => fetcher<DeleteA2aServerMutation, DeleteA2aServerMutationVariables>(DeleteA2aServerDocument, variables)(),
    ...options
  }
    )};

export const DeleteCustomRoleDocument = new TypedDocumentString(`
    mutation DeleteCustomRole($id: ID!) {
  deleteCustomRole(id: $id)
}
    `);

export const useDeleteCustomRoleMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteCustomRoleMutation, TError, DeleteCustomRoleMutationVariables, TContext>) => {
    
    return useMutation<DeleteCustomRoleMutation, TError, DeleteCustomRoleMutationVariables, TContext>(
      {
    mutationKey: ['DeleteCustomRole'],
    mutationFn: (variables?: DeleteCustomRoleMutationVariables) => fetcher<DeleteCustomRoleMutation, DeleteCustomRoleMutationVariables>(DeleteCustomRoleDocument, variables)(),
    ...options
  }
    )};

export const DeleteMcpProjectDocument = new TypedDocumentString(`
    mutation deleteMcpProject($id: ID!) {
  deleteMcpProject(id: $id)
}
    `);

export const useDeleteMcpProjectMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteMcpProjectMutation, TError, DeleteMcpProjectMutationVariables, TContext>) => {
    
    return useMutation<DeleteMcpProjectMutation, TError, DeleteMcpProjectMutationVariables, TContext>(
      {
    mutationKey: ['deleteMcpProject'],
    mutationFn: (variables?: DeleteMcpProjectMutationVariables) => fetcher<DeleteMcpProjectMutation, DeleteMcpProjectMutationVariables>(DeleteMcpProjectDocument, variables)(),
    ...options
  }
    )};

export const DeleteMcpProjectWorkflowDocument = new TypedDocumentString(`
    mutation deleteMcpProjectWorkflow($id: ID!) {
  deleteMcpProjectWorkflow(id: $id)
}
    `);

export const useDeleteMcpProjectWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteMcpProjectWorkflowMutation, TError, DeleteMcpProjectWorkflowMutationVariables, TContext>) => {
    
    return useMutation<DeleteMcpProjectWorkflowMutation, TError, DeleteMcpProjectWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['deleteMcpProjectWorkflow'],
    mutationFn: (variables?: DeleteMcpProjectWorkflowMutationVariables) => fetcher<DeleteMcpProjectWorkflowMutation, DeleteMcpProjectWorkflowMutationVariables>(DeleteMcpProjectWorkflowDocument, variables)(),
    ...options
  }
    )};

export const DeleteOrganizationConnectionDocument = new TypedDocumentString(`
    mutation deleteOrganizationConnection($connectionId: ID!) {
  deleteOrganizationConnection(connectionId: $connectionId)
}
    `);

export const useDeleteOrganizationConnectionMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteOrganizationConnectionMutation, TError, DeleteOrganizationConnectionMutationVariables, TContext>) => {
    
    return useMutation<DeleteOrganizationConnectionMutation, TError, DeleteOrganizationConnectionMutationVariables, TContext>(
      {
    mutationKey: ['deleteOrganizationConnection'],
    mutationFn: (variables?: DeleteOrganizationConnectionMutationVariables) => fetcher<DeleteOrganizationConnectionMutation, DeleteOrganizationConnectionMutationVariables>(DeleteOrganizationConnectionDocument, variables)(),
    ...options
  }
    )};

export const DeleteSharedProjectDocument = new TypedDocumentString(`
    mutation deleteSharedProject($id: ID!) {
  deleteSharedProject(id: $id)
}
    `);

export const useDeleteSharedProjectMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteSharedProjectMutation, TError, DeleteSharedProjectMutationVariables, TContext>) => {
    
    return useMutation<DeleteSharedProjectMutation, TError, DeleteSharedProjectMutationVariables, TContext>(
      {
    mutationKey: ['deleteSharedProject'],
    mutationFn: (variables?: DeleteSharedProjectMutationVariables) => fetcher<DeleteSharedProjectMutation, DeleteSharedProjectMutationVariables>(DeleteSharedProjectDocument, variables)(),
    ...options
  }
    )};

export const DeleteSharedWorkflowDocument = new TypedDocumentString(`
    mutation deleteSharedWorkflow($workflowId: String!) {
  deleteSharedWorkflow(workflowId: $workflowId)
}
    `);

export const useDeleteSharedWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteSharedWorkflowMutation, TError, DeleteSharedWorkflowMutationVariables, TContext>) => {
    
    return useMutation<DeleteSharedWorkflowMutation, TError, DeleteSharedWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['deleteSharedWorkflow'],
    mutationFn: (variables?: DeleteSharedWorkflowMutationVariables) => fetcher<DeleteSharedWorkflowMutation, DeleteSharedWorkflowMutationVariables>(DeleteSharedWorkflowDocument, variables)(),
    ...options
  }
    )};

export const DeleteWorkspaceApiKeyDocument = new TypedDocumentString(`
    mutation deleteWorkspaceApiKey($apiKeyId: ID!) {
  deleteWorkspaceApiKey(apiKeyId: $apiKeyId)
}
    `);

export const useDeleteWorkspaceApiKeyMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteWorkspaceApiKeyMutation, TError, DeleteWorkspaceApiKeyMutationVariables, TContext>) => {
    
    return useMutation<DeleteWorkspaceApiKeyMutation, TError, DeleteWorkspaceApiKeyMutationVariables, TContext>(
      {
    mutationKey: ['deleteWorkspaceApiKey'],
    mutationFn: (variables?: DeleteWorkspaceApiKeyMutationVariables) => fetcher<DeleteWorkspaceApiKeyMutation, DeleteWorkspaceApiKeyMutationVariables>(DeleteWorkspaceApiKeyDocument, variables)(),
    ...options
  }
    )};

export const DeleteWorkspaceMcpServerDocument = new TypedDocumentString(`
    mutation deleteWorkspaceMcpServer($id: ID!) {
  deleteWorkspaceMcpServer(mcpServerId: $id)
}
    `);

export const useDeleteWorkspaceMcpServerMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteWorkspaceMcpServerMutation, TError, DeleteWorkspaceMcpServerMutationVariables, TContext>) => {
    
    return useMutation<DeleteWorkspaceMcpServerMutation, TError, DeleteWorkspaceMcpServerMutationVariables, TContext>(
      {
    mutationKey: ['deleteWorkspaceMcpServer'],
    mutationFn: (variables?: DeleteWorkspaceMcpServerMutationVariables) => fetcher<DeleteWorkspaceMcpServerMutation, DeleteWorkspaceMcpServerMutationVariables>(DeleteWorkspaceMcpServerDocument, variables)(),
    ...options
  }
    )};

export const DisconnectConnectionDocument = new TypedDocumentString(`
    mutation DisconnectConnection($connectionId: ID!) {
  disconnectConnection(connectionId: $connectionId)
}
    `);

export const useDisconnectConnectionMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DisconnectConnectionMutation, TError, DisconnectConnectionMutationVariables, TContext>) => {
    
    return useMutation<DisconnectConnectionMutation, TError, DisconnectConnectionMutationVariables, TContext>(
      {
    mutationKey: ['DisconnectConnection'],
    mutationFn: (variables?: DisconnectConnectionMutationVariables) => fetcher<DisconnectConnectionMutation, DisconnectConnectionMutationVariables>(DisconnectConnectionDocument, variables)(),
    ...options
  }
    )};

export const DisconnectConnectionFromWorkflowDocument = new TypedDocumentString(`
    mutation DisconnectConnectionFromWorkflow($connectionId: ID!, $id: ID!, $usage: ConnectionWorkflowUsage!) {
  disconnectConnectionFromWorkflow(
    connectionId: $connectionId
    id: $id
    usage: $usage
  )
}
    `);

export const useDisconnectConnectionFromWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DisconnectConnectionFromWorkflowMutation, TError, DisconnectConnectionFromWorkflowMutationVariables, TContext>) => {
    
    return useMutation<DisconnectConnectionFromWorkflowMutation, TError, DisconnectConnectionFromWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['DisconnectConnectionFromWorkflow'],
    mutationFn: (variables?: DisconnectConnectionFromWorkflowMutationVariables) => fetcher<DisconnectConnectionFromWorkflowMutation, DisconnectConnectionFromWorkflowMutationVariables>(DisconnectConnectionFromWorkflowDocument, variables)(),
    ...options
  }
    )};

export const ExportSharedProjectDocument = new TypedDocumentString(`
    mutation exportSharedProject($id: ID!, $description: String) {
  exportSharedProject(id: $id, description: $description)
}
    `);

export const useExportSharedProjectMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<ExportSharedProjectMutation, TError, ExportSharedProjectMutationVariables, TContext>) => {
    
    return useMutation<ExportSharedProjectMutation, TError, ExportSharedProjectMutationVariables, TContext>(
      {
    mutationKey: ['exportSharedProject'],
    mutationFn: (variables?: ExportSharedProjectMutationVariables) => fetcher<ExportSharedProjectMutation, ExportSharedProjectMutationVariables>(ExportSharedProjectDocument, variables)(),
    ...options
  }
    )};

export const ExportSharedWorkflowDocument = new TypedDocumentString(`
    mutation exportSharedWorkflow($workflowId: String!, $description: String) {
  exportSharedWorkflow(workflowId: $workflowId, description: $description)
}
    `);

export const useExportSharedWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<ExportSharedWorkflowMutation, TError, ExportSharedWorkflowMutationVariables, TContext>) => {
    
    return useMutation<ExportSharedWorkflowMutation, TError, ExportSharedWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['exportSharedWorkflow'],
    mutationFn: (variables?: ExportSharedWorkflowMutationVariables) => fetcher<ExportSharedWorkflowMutation, ExportSharedWorkflowMutationVariables>(ExportSharedWorkflowDocument, variables)(),
    ...options
  }
    )};

export const GrantConnectionAccessDocument = new TypedDocumentString(`
    mutation GrantConnectionAccess($workspaceId: ID!, $connectionId: ID!, $userId: ID!) {
  grantConnectionAccess(
    workspaceId: $workspaceId
    connectionId: $connectionId
    userId: $userId
  )
}
    `);

export const useGrantConnectionAccessMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<GrantConnectionAccessMutation, TError, GrantConnectionAccessMutationVariables, TContext>) => {
    
    return useMutation<GrantConnectionAccessMutation, TError, GrantConnectionAccessMutationVariables, TContext>(
      {
    mutationKey: ['GrantConnectionAccess'],
    mutationFn: (variables?: GrantConnectionAccessMutationVariables) => fetcher<GrantConnectionAccessMutation, GrantConnectionAccessMutationVariables>(GrantConnectionAccessDocument, variables)(),
    ...options
  }
    )};

export const GrantProjectAccessDocument = new TypedDocumentString(`
    mutation GrantProjectAccess($workspaceId: ID!, $projectId: ID!, $userId: ID!) {
  grantProjectAccess(
    workspaceId: $workspaceId
    projectId: $projectId
    userId: $userId
  )
}
    `);

export const useGrantProjectAccessMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<GrantProjectAccessMutation, TError, GrantProjectAccessMutationVariables, TContext>) => {
    
    return useMutation<GrantProjectAccessMutation, TError, GrantProjectAccessMutationVariables, TContext>(
      {
    mutationKey: ['GrantProjectAccess'],
    mutationFn: (variables?: GrantProjectAccessMutationVariables) => fetcher<GrantProjectAccessMutation, GrantProjectAccessMutationVariables>(GrantProjectAccessDocument, variables)(),
    ...options
  }
    )};

export const ImportProjectTemplateDocument = new TypedDocumentString(`
    mutation importProjectTemplate($id: String!, $workspaceId: ID!, $sharedProject: Boolean!) {
  importProjectTemplate(
    id: $id
    workspaceId: $workspaceId
    sharedProject: $sharedProject
  )
}
    `);

export const useImportProjectTemplateMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<ImportProjectTemplateMutation, TError, ImportProjectTemplateMutationVariables, TContext>) => {
    
    return useMutation<ImportProjectTemplateMutation, TError, ImportProjectTemplateMutationVariables, TContext>(
      {
    mutationKey: ['importProjectTemplate'],
    mutationFn: (variables?: ImportProjectTemplateMutationVariables) => fetcher<ImportProjectTemplateMutation, ImportProjectTemplateMutationVariables>(ImportProjectTemplateDocument, variables)(),
    ...options
  }
    )};

export const ImportWorkflowTemplateDocument = new TypedDocumentString(`
    mutation importWorkflowTemplate($workflowUuid: String!, $projectId: ID!, $sharedWorkflow: Boolean!) {
  importWorkflowTemplate(
    id: $workflowUuid
    projectId: $projectId
    sharedWorkflow: $sharedWorkflow
  )
}
    `);

export const useImportWorkflowTemplateMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<ImportWorkflowTemplateMutation, TError, ImportWorkflowTemplateMutationVariables, TContext>) => {
    
    return useMutation<ImportWorkflowTemplateMutation, TError, ImportWorkflowTemplateMutationVariables, TContext>(
      {
    mutationKey: ['importWorkflowTemplate'],
    mutationFn: (variables?: ImportWorkflowTemplateMutationVariables) => fetcher<ImportWorkflowTemplateMutation, ImportWorkflowTemplateMutationVariables>(ImportWorkflowTemplateDocument, variables)(),
    ...options
  }
    )};

export const InviteWorkspaceUserDocument = new TypedDocumentString(`
    mutation inviteWorkspaceUser($workspaceId: ID!, $email: String!, $role: WorkspaceRole, $customRoleId: ID) {
  inviteWorkspaceUser(
    workspaceId: $workspaceId
    email: $email
    role: $role
    customRoleId: $customRoleId
  ) {
    id
    userId
    workspaceId
    workspaceRole
    customRoleId
  }
}
    `);

export const useInviteWorkspaceUserMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<InviteWorkspaceUserMutation, TError, InviteWorkspaceUserMutationVariables, TContext>) => {
    
    return useMutation<InviteWorkspaceUserMutation, TError, InviteWorkspaceUserMutationVariables, TContext>(
      {
    mutationKey: ['inviteWorkspaceUser'],
    mutationFn: (variables?: InviteWorkspaceUserMutationVariables) => fetcher<InviteWorkspaceUserMutation, InviteWorkspaceUserMutationVariables>(InviteWorkspaceUserDocument, variables)(),
    ...options
  }
    )};

export const McpProjectWorkflowPropertiesDocument = new TypedDocumentString(`
    query mcpProjectWorkflowProperties($mcpProjectWorkflowId: ID!) {
  mcpProjectWorkflowProperties(mcpProjectWorkflowId: $mcpProjectWorkflowId) {
    advancedOption
    description
    displayCondition
    expressionEnabled
    hidden
    name
    required
    type
    ... on StringProperty {
      controlType
      defaultValue
      label
      maxLength
      minLength
      placeholder
      regex
    }
    ... on IntegerProperty {
      controlType
      integerDefaultValue: defaultValue
      label
      placeholder
    }
    ... on NumberProperty {
      controlType
      label
      numberDefaultValue: defaultValue
      placeholder
    }
    ... on BooleanProperty {
      booleanDefaultValue: defaultValue
      controlType
      label
      placeholder
    }
    ... on ArrayProperty {
      arrayDefaultValue: defaultValue
      controlType
      items {
        advancedOption
        description
        displayCondition
        expressionEnabled
        hidden
        name
        required
        type
        ... on StringProperty {
          controlType
          defaultValue
          label
          placeholder
        }
        ... on IntegerProperty {
          controlType
          integerDefaultValue: defaultValue
          label
          placeholder
        }
        ... on NumberProperty {
          controlType
          label
          numberDefaultValue: defaultValue
          placeholder
        }
        ... on BooleanProperty {
          booleanDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ArrayProperty {
          arrayDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ObjectProperty {
          controlType
          label
          objectDefaultValue: defaultValue
          placeholder
        }
      }
      label
      placeholder
    }
    ... on ObjectProperty {
      controlType
      label
      objectDefaultValue: defaultValue
      placeholder
      properties {
        advancedOption
        description
        displayCondition
        expressionEnabled
        hidden
        name
        required
        type
        ... on StringProperty {
          controlType
          defaultValue
          label
          placeholder
        }
        ... on IntegerProperty {
          controlType
          integerDefaultValue: defaultValue
          label
          placeholder
        }
        ... on NumberProperty {
          controlType
          label
          numberDefaultValue: defaultValue
          placeholder
        }
        ... on BooleanProperty {
          booleanDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ArrayProperty {
          arrayDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ObjectProperty {
          controlType
          label
          objectDefaultValue: defaultValue
          placeholder
        }
      }
    }
  }
}
    `);

export const useMcpProjectWorkflowPropertiesQuery = <
      TData = McpProjectWorkflowPropertiesQuery,
      TError = unknown
    >(
      variables: McpProjectWorkflowPropertiesQueryVariables,
      options?: Omit<UseQueryOptions<McpProjectWorkflowPropertiesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<McpProjectWorkflowPropertiesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<McpProjectWorkflowPropertiesQuery, TError, TData>(
      {
    queryKey: ['mcpProjectWorkflowProperties', variables],
    queryFn: fetcher<McpProjectWorkflowPropertiesQuery, McpProjectWorkflowPropertiesQueryVariables>(McpProjectWorkflowPropertiesDocument, variables),
    ...options
  }
    )};

export const McpProjectsDocument = new TypedDocumentString(`
    query mcpProjects($workspaceId: ID!) {
  mcpProjects(workspaceId: $workspaceId) {
    id
    mcpServerId
    project {
      id
      name
    }
  }
}
    `);

export const useMcpProjectsQuery = <
      TData = McpProjectsQuery,
      TError = unknown
    >(
      variables: McpProjectsQueryVariables,
      options?: Omit<UseQueryOptions<McpProjectsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<McpProjectsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<McpProjectsQuery, TError, TData>(
      {
    queryKey: ['mcpProjects', variables],
    queryFn: fetcher<McpProjectsQuery, McpProjectsQueryVariables>(McpProjectsDocument, variables),
    ...options
  }
    )};

export const McpProjectsByServerIdDocument = new TypedDocumentString(`
    query mcpProjectsByServerId($mcpServerId: ID!) {
  mcpProjectsByServerId(mcpServerId: $mcpServerId) {
    id
    projectDeploymentId
    mcpServerId
    project {
      id
      name
      category {
        id
        name
      }
      tags {
        id
        name
      }
    }
    mcpProjectWorkflows {
      id
      enabled
      mcpProjectId
      projectDeploymentWorkflowId
      parameters
      projectDeploymentWorkflow {
        id
        connections {
          connectionId
          workflowConnectionKey
          workflowNodeName
        }
        enabled
        inputs
        projectDeploymentId
        version
        workflowId
      }
      workflow {
        id
        label
      }
      createdBy
      createdDate
      lastModifiedBy
      lastModifiedDate
      version
    }
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    version
    projectVersion
  }
}
    `);

export const useMcpProjectsByServerIdQuery = <
      TData = McpProjectsByServerIdQuery,
      TError = unknown
    >(
      variables: McpProjectsByServerIdQueryVariables,
      options?: Omit<UseQueryOptions<McpProjectsByServerIdQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<McpProjectsByServerIdQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<McpProjectsByServerIdQuery, TError, TData>(
      {
    queryKey: ['mcpProjectsByServerId', variables],
    queryFn: fetcher<McpProjectsByServerIdQuery, McpProjectsByServerIdQueryVariables>(McpProjectsByServerIdDocument, variables),
    ...options
  }
    )};

export const MyWorkspaceRoleDocument = new TypedDocumentString(`
    query MyWorkspaceRole($workspaceId: ID!) {
  myWorkspaceRole(workspaceId: $workspaceId)
}
    `);

export const useMyWorkspaceRoleQuery = <
      TData = MyWorkspaceRoleQuery,
      TError = unknown
    >(
      variables: MyWorkspaceRoleQueryVariables,
      options?: Omit<UseQueryOptions<MyWorkspaceRoleQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<MyWorkspaceRoleQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<MyWorkspaceRoleQuery, TError, TData>(
      {
    queryKey: ['MyWorkspaceRole', variables],
    queryFn: fetcher<MyWorkspaceRoleQuery, MyWorkspaceRoleQueryVariables>(MyWorkspaceRoleDocument, variables),
    ...options
  }
    )};

export const MyWorkspaceScopesDocument = new TypedDocumentString(`
    query MyWorkspaceScopes($workspaceId: ID!, $environment: EnvironmentEnum) {
  myWorkspaceScopes(workspaceId: $workspaceId, environment: $environment)
}
    `);

export const useMyWorkspaceScopesQuery = <
      TData = MyWorkspaceScopesQuery,
      TError = unknown
    >(
      variables: MyWorkspaceScopesQueryVariables,
      options?: Omit<UseQueryOptions<MyWorkspaceScopesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<MyWorkspaceScopesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<MyWorkspaceScopesQuery, TError, TData>(
      {
    queryKey: ['MyWorkspaceScopes', variables],
    queryFn: fetcher<MyWorkspaceScopesQuery, MyWorkspaceScopesQueryVariables>(MyWorkspaceScopesDocument, variables),
    ...options
  }
    )};

export const OrganizationConnectionsDocument = new TypedDocumentString(`
    query organizationConnections($environmentId: ID) {
  organizationConnections(environmentId: $environmentId) {
    id
    name
    componentName
    environmentId
    visibility
    createdBy
    createdDate
    lastModifiedDate
  }
}
    `);

export const useOrganizationConnectionsQuery = <
      TData = OrganizationConnectionsQuery,
      TError = unknown
    >(
      variables?: OrganizationConnectionsQueryVariables,
      options?: Omit<UseQueryOptions<OrganizationConnectionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<OrganizationConnectionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<OrganizationConnectionsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['organizationConnections'] : ['organizationConnections', variables],
    queryFn: fetcher<OrganizationConnectionsQuery, OrganizationConnectionsQueryVariables>(OrganizationConnectionsDocument, variables),
    ...options
  }
    )};

export const PermissionScopeGroupsDocument = new TypedDocumentString(`
    query PermissionScopeGroups {
  permissionScopeGroups {
    name
    scopes
  }
}
    `);

export const usePermissionScopeGroupsQuery = <
      TData = PermissionScopeGroupsQuery,
      TError = unknown
    >(
      variables?: PermissionScopeGroupsQueryVariables,
      options?: Omit<UseQueryOptions<PermissionScopeGroupsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<PermissionScopeGroupsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<PermissionScopeGroupsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['PermissionScopeGroups'] : ['PermissionScopeGroups', variables],
    queryFn: fetcher<PermissionScopeGroupsQuery, PermissionScopeGroupsQueryVariables>(PermissionScopeGroupsDocument, variables),
    ...options
  }
    )};

export const PreBuiltProjectTemplatesDocument = new TypedDocumentString(`
    query preBuiltProjectTemplates($query: String, $category: String) {
  preBuiltProjectTemplates(query: $query, category: $category) {
    authorName
    categories
    components {
      key
      value {
        connection {
          authorizationRequired
          componentName
          version
        }
        icon
        name
        title
        version
      }
    }
    description
    featured
    id
    project {
      name
      description
    }
    projectVersion
    publicUrl
    workflows {
      id
      label
    }
  }
}
    `);

export const usePreBuiltProjectTemplatesQuery = <
      TData = PreBuiltProjectTemplatesQuery,
      TError = unknown
    >(
      variables?: PreBuiltProjectTemplatesQueryVariables,
      options?: Omit<UseQueryOptions<PreBuiltProjectTemplatesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<PreBuiltProjectTemplatesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<PreBuiltProjectTemplatesQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['preBuiltProjectTemplates'] : ['preBuiltProjectTemplates', variables],
    queryFn: fetcher<PreBuiltProjectTemplatesQuery, PreBuiltProjectTemplatesQueryVariables>(PreBuiltProjectTemplatesDocument, variables),
    ...options
  }
    )};

export const PreBuiltWorkflowTemplatesDocument = new TypedDocumentString(`
    query preBuiltWorkflowTemplates($query: String, $category: String) {
  preBuiltWorkflowTemplates(query: $query, category: $category) {
    authorName
    categories
    components {
      connection {
        version
      }
      icon
      name
      title
      version
    }
    description
    id
    projectVersion
    publicUrl
    workflow {
      label
      description
    }
  }
}
    `);

export const usePreBuiltWorkflowTemplatesQuery = <
      TData = PreBuiltWorkflowTemplatesQuery,
      TError = unknown
    >(
      variables?: PreBuiltWorkflowTemplatesQueryVariables,
      options?: Omit<UseQueryOptions<PreBuiltWorkflowTemplatesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<PreBuiltWorkflowTemplatesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<PreBuiltWorkflowTemplatesQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['preBuiltWorkflowTemplates'] : ['preBuiltWorkflowTemplates', variables],
    queryFn: fetcher<PreBuiltWorkflowTemplatesQuery, PreBuiltWorkflowTemplatesQueryVariables>(PreBuiltWorkflowTemplatesDocument, variables),
    ...options
  }
    )};

export const ProjectByIdDocument = new TypedDocumentString(`
    query projectById($id: ID!) {
  project(id: $id) {
    id
    name
  }
}
    `);

export const useProjectByIdQuery = <
      TData = ProjectByIdQuery,
      TError = unknown
    >(
      variables: ProjectByIdQueryVariables,
      options?: Omit<UseQueryOptions<ProjectByIdQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ProjectByIdQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ProjectByIdQuery, TError, TData>(
      {
    queryKey: ['projectById', variables],
    queryFn: fetcher<ProjectByIdQuery, ProjectByIdQueryVariables>(ProjectByIdDocument, variables),
    ...options
  }
    )};

export const ProjectGrantsDocument = new TypedDocumentString(`
    query ProjectGrants($workspaceId: ID!, $projectId: ID!) {
  projectGrants(workspaceId: $workspaceId, projectId: $projectId)
}
    `);

export const useProjectGrantsQuery = <
      TData = ProjectGrantsQuery,
      TError = unknown
    >(
      variables: ProjectGrantsQueryVariables,
      options?: Omit<UseQueryOptions<ProjectGrantsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ProjectGrantsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ProjectGrantsQuery, TError, TData>(
      {
    queryKey: ['ProjectGrants', variables],
    queryFn: fetcher<ProjectGrantsQuery, ProjectGrantsQueryVariables>(ProjectGrantsDocument, variables),
    ...options
  }
    )};

export const ProjectTemplateDocument = new TypedDocumentString(`
    query projectTemplate($id: String!, $sharedProject: Boolean!) {
  projectTemplate(id: $id, sharedProject: $sharedProject) {
    authorName
    components {
      key
      value {
        connection {
          authorizationRequired
          componentName
          version
        }
        icon
        name
        title
        version
      }
    }
    description
    project {
      name
    }
    projectVersion
    publicUrl
    workflows {
      description
      id
      label
      workflow {
        description
        label
        tasks {
          clusterElements
          clusterRoot
          description
          label
          metadata
          name
          node
          parameters
          type
        }
        triggers {
          description
          label
          name
          parameters
          type
        }
      }
    }
  }
}
    `);

export const useProjectTemplateQuery = <
      TData = ProjectTemplateQuery,
      TError = unknown
    >(
      variables: ProjectTemplateQueryVariables,
      options?: Omit<UseQueryOptions<ProjectTemplateQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ProjectTemplateQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ProjectTemplateQuery, TError, TData>(
      {
    queryKey: ['projectTemplate', variables],
    queryFn: fetcher<ProjectTemplateQuery, ProjectTemplateQueryVariables>(ProjectTemplateDocument, variables),
    ...options
  }
    )};

export const ProjectVersionWorkflowChangeDocument = new TypedDocumentString(`
    query projectVersionWorkflowChange($projectId: ID!, $projectVersion: Int!, $workflowUuid: String!) {
  projectVersionWorkflowChange(
    projectId: $projectId
    projectVersion: $projectVersion
    workflowUuid: $workflowUuid
  ) {
    workflowUuid
    label
    changeType
    baseVersion
    version
    oldDefinition
    newDefinition
    changes {
      kind
      target
      name
      type
      label
      parentPath
      valueChanges {
        path
        oldValue
        newValue
      }
    }
  }
}
    `);

export const useProjectVersionWorkflowChangeQuery = <
      TData = ProjectVersionWorkflowChangeQuery,
      TError = unknown
    >(
      variables: ProjectVersionWorkflowChangeQueryVariables,
      options?: Omit<UseQueryOptions<ProjectVersionWorkflowChangeQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ProjectVersionWorkflowChangeQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ProjectVersionWorkflowChangeQuery, TError, TData>(
      {
    queryKey: ['projectVersionWorkflowChange', variables],
    queryFn: fetcher<ProjectVersionWorkflowChangeQuery, ProjectVersionWorkflowChangeQueryVariables>(ProjectVersionWorkflowChangeDocument, variables),
    ...options
  }
    )};

export const ProjectVersionWorkflowChangesDocument = new TypedDocumentString(`
    query projectVersionWorkflowChanges($projectId: ID!, $projectVersion: Int!) {
  projectVersionWorkflowChanges(
    projectId: $projectId
    projectVersion: $projectVersion
  ) {
    baseVersion
    version
    workflows {
      workflowUuid
      label
      changeType
      changeCount
    }
  }
}
    `);

export const useProjectVersionWorkflowChangesQuery = <
      TData = ProjectVersionWorkflowChangesQuery,
      TError = unknown
    >(
      variables: ProjectVersionWorkflowChangesQueryVariables,
      options?: Omit<UseQueryOptions<ProjectVersionWorkflowChangesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ProjectVersionWorkflowChangesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ProjectVersionWorkflowChangesQuery, TError, TData>(
      {
    queryKey: ['projectVersionWorkflowChanges', variables],
    queryFn: fetcher<ProjectVersionWorkflowChangesQuery, ProjectVersionWorkflowChangesQueryVariables>(ProjectVersionWorkflowChangesDocument, variables),
    ...options
  }
    )};

export const ReassignAllConnectionsDocument = new TypedDocumentString(`
    mutation reassignAllConnections($workspaceId: ID!, $userLogin: String!, $newOwnerLogin: String!) {
  reassignAllConnections(
    workspaceId: $workspaceId
    userLogin: $userLogin
    newOwnerLogin: $newOwnerLogin
  )
}
    `);

export const useReassignAllConnectionsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<ReassignAllConnectionsMutation, TError, ReassignAllConnectionsMutationVariables, TContext>) => {
    
    return useMutation<ReassignAllConnectionsMutation, TError, ReassignAllConnectionsMutationVariables, TContext>(
      {
    mutationKey: ['reassignAllConnections'],
    mutationFn: (variables?: ReassignAllConnectionsMutationVariables) => fetcher<ReassignAllConnectionsMutation, ReassignAllConnectionsMutationVariables>(ReassignAllConnectionsDocument, variables)(),
    ...options
  }
    )};

export const RemoveWorkspaceUserDocument = new TypedDocumentString(`
    mutation RemoveWorkspaceUser($workspaceId: ID!, $userId: ID!) {
  removeWorkspaceUser(workspaceId: $workspaceId, userId: $userId)
}
    `);

export const useRemoveWorkspaceUserMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RemoveWorkspaceUserMutation, TError, RemoveWorkspaceUserMutationVariables, TContext>) => {
    
    return useMutation<RemoveWorkspaceUserMutation, TError, RemoveWorkspaceUserMutationVariables, TContext>(
      {
    mutationKey: ['RemoveWorkspaceUser'],
    mutationFn: (variables?: RemoveWorkspaceUserMutationVariables) => fetcher<RemoveWorkspaceUserMutation, RemoveWorkspaceUserMutationVariables>(RemoveWorkspaceUserDocument, variables)(),
    ...options
  }
    )};

export const RemoveWorkspaceUserEnvironmentRoleDocument = new TypedDocumentString(`
    mutation RemoveWorkspaceUserEnvironmentRole($workspaceId: ID!, $userId: ID!, $environment: EnvironmentEnum!) {
  removeWorkspaceUserEnvironmentRole(
    workspaceId: $workspaceId
    userId: $userId
    environment: $environment
  )
}
    `);

export const useRemoveWorkspaceUserEnvironmentRoleMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RemoveWorkspaceUserEnvironmentRoleMutation, TError, RemoveWorkspaceUserEnvironmentRoleMutationVariables, TContext>) => {
    
    return useMutation<RemoveWorkspaceUserEnvironmentRoleMutation, TError, RemoveWorkspaceUserEnvironmentRoleMutationVariables, TContext>(
      {
    mutationKey: ['RemoveWorkspaceUserEnvironmentRole'],
    mutationFn: (variables?: RemoveWorkspaceUserEnvironmentRoleMutationVariables) => fetcher<RemoveWorkspaceUserEnvironmentRoleMutation, RemoveWorkspaceUserEnvironmentRoleMutationVariables>(RemoveWorkspaceUserEnvironmentRoleDocument, variables)(),
    ...options
  }
    )};

export const RevokeConnectionAccessDocument = new TypedDocumentString(`
    mutation RevokeConnectionAccess($workspaceId: ID!, $connectionId: ID!, $userId: ID!) {
  revokeConnectionAccess(
    workspaceId: $workspaceId
    connectionId: $connectionId
    userId: $userId
  )
}
    `);

export const useRevokeConnectionAccessMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RevokeConnectionAccessMutation, TError, RevokeConnectionAccessMutationVariables, TContext>) => {
    
    return useMutation<RevokeConnectionAccessMutation, TError, RevokeConnectionAccessMutationVariables, TContext>(
      {
    mutationKey: ['RevokeConnectionAccess'],
    mutationFn: (variables?: RevokeConnectionAccessMutationVariables) => fetcher<RevokeConnectionAccessMutation, RevokeConnectionAccessMutationVariables>(RevokeConnectionAccessDocument, variables)(),
    ...options
  }
    )};

export const RevokeProjectAccessDocument = new TypedDocumentString(`
    mutation RevokeProjectAccess($workspaceId: ID!, $projectId: ID!, $userId: ID!) {
  revokeProjectAccess(
    workspaceId: $workspaceId
    projectId: $projectId
    userId: $userId
  )
}
    `);

export const useRevokeProjectAccessMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RevokeProjectAccessMutation, TError, RevokeProjectAccessMutationVariables, TContext>) => {
    
    return useMutation<RevokeProjectAccessMutation, TError, RevokeProjectAccessMutationVariables, TContext>(
      {
    mutationKey: ['RevokeProjectAccess'],
    mutationFn: (variables?: RevokeProjectAccessMutationVariables) => fetcher<RevokeProjectAccessMutation, RevokeProjectAccessMutationVariables>(RevokeProjectAccessDocument, variables)(),
    ...options
  }
    )};

export const SetConnectionVisibilityDocument = new TypedDocumentString(`
    mutation SetConnectionVisibility($workspaceId: ID!, $connectionId: ID!, $visibility: ResourceVisibility!) {
  setConnectionVisibility(
    workspaceId: $workspaceId
    connectionId: $connectionId
    visibility: $visibility
  )
}
    `);

export const useSetConnectionVisibilityMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<SetConnectionVisibilityMutation, TError, SetConnectionVisibilityMutationVariables, TContext>) => {
    
    return useMutation<SetConnectionVisibilityMutation, TError, SetConnectionVisibilityMutationVariables, TContext>(
      {
    mutationKey: ['SetConnectionVisibility'],
    mutationFn: (variables?: SetConnectionVisibilityMutationVariables) => fetcher<SetConnectionVisibilityMutation, SetConnectionVisibilityMutationVariables>(SetConnectionVisibilityDocument, variables)(),
    ...options
  }
    )};

export const SetProjectVisibilityDocument = new TypedDocumentString(`
    mutation SetProjectVisibility($workspaceId: ID!, $projectId: ID!, $visibility: ResourceVisibility!) {
  setProjectVisibility(
    workspaceId: $workspaceId
    projectId: $projectId
    visibility: $visibility
  )
}
    `);

export const useSetProjectVisibilityMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<SetProjectVisibilityMutation, TError, SetProjectVisibilityMutationVariables, TContext>) => {
    
    return useMutation<SetProjectVisibilityMutation, TError, SetProjectVisibilityMutationVariables, TContext>(
      {
    mutationKey: ['SetProjectVisibility'],
    mutationFn: (variables?: SetProjectVisibilityMutationVariables) => fetcher<SetProjectVisibilityMutation, SetProjectVisibilityMutationVariables>(SetProjectVisibilityDocument, variables)(),
    ...options
  }
    )};

export const SetWorkspaceUserEnvironmentRoleDocument = new TypedDocumentString(`
    mutation SetWorkspaceUserEnvironmentRole($workspaceId: ID!, $userId: ID!, $environment: EnvironmentEnum!, $role: WorkspaceRole, $customRoleId: ID) {
  setWorkspaceUserEnvironmentRole(
    workspaceId: $workspaceId
    userId: $userId
    environment: $environment
    role: $role
    customRoleId: $customRoleId
  ) {
    id
    userId
    workspaceRole
    customRoleId
    environment
  }
}
    `);

export const useSetWorkspaceUserEnvironmentRoleMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<SetWorkspaceUserEnvironmentRoleMutation, TError, SetWorkspaceUserEnvironmentRoleMutationVariables, TContext>) => {
    
    return useMutation<SetWorkspaceUserEnvironmentRoleMutation, TError, SetWorkspaceUserEnvironmentRoleMutationVariables, TContext>(
      {
    mutationKey: ['SetWorkspaceUserEnvironmentRole'],
    mutationFn: (variables?: SetWorkspaceUserEnvironmentRoleMutationVariables) => fetcher<SetWorkspaceUserEnvironmentRoleMutation, SetWorkspaceUserEnvironmentRoleMutationVariables>(SetWorkspaceUserEnvironmentRoleDocument, variables)(),
    ...options
  }
    )};

export const SharedProjectDocument = new TypedDocumentString(`
    query sharedProject($projectUuid: String!) {
  sharedProject(projectUuid: $projectUuid) {
    description
    exported
    projectVersion
    publicUrl
  }
}
    `);

export const useSharedProjectQuery = <
      TData = SharedProjectQuery,
      TError = unknown
    >(
      variables: SharedProjectQueryVariables,
      options?: Omit<UseQueryOptions<SharedProjectQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<SharedProjectQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<SharedProjectQuery, TError, TData>(
      {
    queryKey: ['sharedProject', variables],
    queryFn: fetcher<SharedProjectQuery, SharedProjectQueryVariables>(SharedProjectDocument, variables),
    ...options
  }
    )};

export const SharedWorkflowDocument = new TypedDocumentString(`
    query sharedWorkflow($workflowUuid: String!) {
  sharedWorkflow(workflowUuid: $workflowUuid) {
    description
    exported
    projectVersion
    publicUrl
  }
}
    `);

export const useSharedWorkflowQuery = <
      TData = SharedWorkflowQuery,
      TError = unknown
    >(
      variables: SharedWorkflowQueryVariables,
      options?: Omit<UseQueryOptions<SharedWorkflowQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<SharedWorkflowQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<SharedWorkflowQuery, TError, TData>(
      {
    queryKey: ['sharedWorkflow', variables],
    queryFn: fetcher<SharedWorkflowQuery, SharedWorkflowQueryVariables>(SharedWorkflowDocument, variables),
    ...options
  }
    )};

export const ToolEligibleProjectVersionWorkflowsDocument = new TypedDocumentString(`
    query toolEligibleProjectVersionWorkflows($projectId: ID!, $projectVersion: Int!) {
  toolEligibleProjectVersionWorkflows(
    projectId: $projectId
    projectVersion: $projectVersion
  ) {
    id
    workflow {
      id
      label
    }
  }
}
    `);

export const useToolEligibleProjectVersionWorkflowsQuery = <
      TData = ToolEligibleProjectVersionWorkflowsQuery,
      TError = unknown
    >(
      variables: ToolEligibleProjectVersionWorkflowsQueryVariables,
      options?: Omit<UseQueryOptions<ToolEligibleProjectVersionWorkflowsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ToolEligibleProjectVersionWorkflowsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ToolEligibleProjectVersionWorkflowsQuery, TError, TData>(
      {
    queryKey: ['toolEligibleProjectVersionWorkflows', variables],
    queryFn: fetcher<ToolEligibleProjectVersionWorkflowsQuery, ToolEligibleProjectVersionWorkflowsQueryVariables>(ToolEligibleProjectVersionWorkflowsDocument, variables),
    ...options
  }
    )};

export const ToolEligibleWorkflowPropertiesDocument = new TypedDocumentString(`
    query toolEligibleWorkflowProperties($projectId: ID!, $workflowId: String!) {
  toolEligibleWorkflowProperties(projectId: $projectId, workflowId: $workflowId) {
    advancedOption
    description
    displayCondition
    expressionEnabled
    hidden
    name
    required
    type
    ... on StringProperty {
      controlType
      defaultValue
      label
      maxLength
      minLength
      placeholder
      regex
    }
    ... on IntegerProperty {
      controlType
      integerDefaultValue: defaultValue
      label
      placeholder
    }
    ... on NumberProperty {
      controlType
      label
      numberDefaultValue: defaultValue
      placeholder
    }
    ... on BooleanProperty {
      booleanDefaultValue: defaultValue
      controlType
      label
      placeholder
    }
    ... on ArrayProperty {
      arrayDefaultValue: defaultValue
      controlType
      items {
        advancedOption
        description
        displayCondition
        expressionEnabled
        hidden
        name
        required
        type
        ... on StringProperty {
          controlType
          defaultValue
          label
          placeholder
        }
        ... on IntegerProperty {
          controlType
          integerDefaultValue: defaultValue
          label
          placeholder
        }
        ... on NumberProperty {
          controlType
          label
          numberDefaultValue: defaultValue
          placeholder
        }
        ... on BooleanProperty {
          booleanDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ArrayProperty {
          arrayDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ObjectProperty {
          controlType
          label
          objectDefaultValue: defaultValue
          placeholder
        }
      }
      label
      placeholder
    }
    ... on ObjectProperty {
      controlType
      label
      objectDefaultValue: defaultValue
      placeholder
      properties {
        advancedOption
        description
        displayCondition
        expressionEnabled
        hidden
        name
        required
        type
        ... on StringProperty {
          controlType
          defaultValue
          label
          placeholder
        }
        ... on IntegerProperty {
          controlType
          integerDefaultValue: defaultValue
          label
          placeholder
        }
        ... on NumberProperty {
          controlType
          label
          numberDefaultValue: defaultValue
          placeholder
        }
        ... on BooleanProperty {
          booleanDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ArrayProperty {
          arrayDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ObjectProperty {
          controlType
          label
          objectDefaultValue: defaultValue
          placeholder
        }
      }
    }
  }
}
    `);

export const useToolEligibleWorkflowPropertiesQuery = <
      TData = ToolEligibleWorkflowPropertiesQuery,
      TError = unknown
    >(
      variables: ToolEligibleWorkflowPropertiesQueryVariables,
      options?: Omit<UseQueryOptions<ToolEligibleWorkflowPropertiesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ToolEligibleWorkflowPropertiesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ToolEligibleWorkflowPropertiesQuery, TError, TData>(
      {
    queryKey: ['toolEligibleWorkflowProperties', variables],
    queryFn: fetcher<ToolEligibleWorkflowPropertiesQuery, ToolEligibleWorkflowPropertiesQueryVariables>(ToolEligibleWorkflowPropertiesDocument, variables),
    ...options
  }
    )};

export const UnresolvedConnectionsDocument = new TypedDocumentString(`
    query unresolvedConnections($workspaceId: ID!, $userLogin: String!) {
  unresolvedConnections(workspaceId: $workspaceId, userLogin: $userLogin) {
    connectionId
    connectionName
    visibility
    environmentId
    dependentWorkflowCount
  }
}
    `);

export const useUnresolvedConnectionsQuery = <
      TData = UnresolvedConnectionsQuery,
      TError = unknown
    >(
      variables: UnresolvedConnectionsQueryVariables,
      options?: Omit<UseQueryOptions<UnresolvedConnectionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<UnresolvedConnectionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<UnresolvedConnectionsQuery, TError, TData>(
      {
    queryKey: ['unresolvedConnections', variables],
    queryFn: fetcher<UnresolvedConnectionsQuery, UnresolvedConnectionsQueryVariables>(UnresolvedConnectionsDocument, variables),
    ...options
  }
    )};

export const UpdateA2aProjectDocument = new TypedDocumentString(`
    mutation updateA2aProject($id: ID!, $input: UpdateA2aProjectInput!) {
  updateA2aProject(id: $id, input: $input) {
    id
  }
}
    `);

export const useUpdateA2aProjectMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateA2aProjectMutation, TError, UpdateA2aProjectMutationVariables, TContext>) => {
    
    return useMutation<UpdateA2aProjectMutation, TError, UpdateA2aProjectMutationVariables, TContext>(
      {
    mutationKey: ['updateA2aProject'],
    mutationFn: (variables?: UpdateA2aProjectMutationVariables) => fetcher<UpdateA2aProjectMutation, UpdateA2aProjectMutationVariables>(UpdateA2aProjectDocument, variables)(),
    ...options
  }
    )};

export const UpdateA2aProjectWorkflowEnabledDocument = new TypedDocumentString(`
    mutation updateA2aProjectWorkflowEnabled($id: ID!, $enabled: Boolean!) {
  updateA2aProjectWorkflowEnabled(id: $id, enabled: $enabled) {
    enabled
    id
  }
}
    `);

export const useUpdateA2aProjectWorkflowEnabledMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateA2aProjectWorkflowEnabledMutation, TError, UpdateA2aProjectWorkflowEnabledMutationVariables, TContext>) => {
    
    return useMutation<UpdateA2aProjectWorkflowEnabledMutation, TError, UpdateA2aProjectWorkflowEnabledMutationVariables, TContext>(
      {
    mutationKey: ['updateA2aProjectWorkflowEnabled'],
    mutationFn: (variables?: UpdateA2aProjectWorkflowEnabledMutationVariables) => fetcher<UpdateA2aProjectWorkflowEnabledMutation, UpdateA2aProjectWorkflowEnabledMutationVariables>(UpdateA2aProjectWorkflowEnabledDocument, variables)(),
    ...options
  }
    )};

export const UpdateA2aProjectWorkflowParametersDocument = new TypedDocumentString(`
    mutation updateA2aProjectWorkflowParameters($id: ID!, $input: A2aProjectWorkflowParametersInput!) {
  updateA2aProjectWorkflowParameters(id: $id, input: $input) {
    id
  }
}
    `);

export const useUpdateA2aProjectWorkflowParametersMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateA2aProjectWorkflowParametersMutation, TError, UpdateA2aProjectWorkflowParametersMutationVariables, TContext>) => {
    
    return useMutation<UpdateA2aProjectWorkflowParametersMutation, TError, UpdateA2aProjectWorkflowParametersMutationVariables, TContext>(
      {
    mutationKey: ['updateA2aProjectWorkflowParameters'],
    mutationFn: (variables?: UpdateA2aProjectWorkflowParametersMutationVariables) => fetcher<UpdateA2aProjectWorkflowParametersMutation, UpdateA2aProjectWorkflowParametersMutationVariables>(UpdateA2aProjectWorkflowParametersDocument, variables)(),
    ...options
  }
    )};

export const UpdateA2aServerDocument = new TypedDocumentString(`
    mutation updateA2aServer($id: ID!, $input: UpdateA2aServerInput!) {
  updateA2aServer(id: $id, input: $input) {
    id
  }
}
    `);

export const useUpdateA2aServerMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateA2aServerMutation, TError, UpdateA2aServerMutationVariables, TContext>) => {
    
    return useMutation<UpdateA2aServerMutation, TError, UpdateA2aServerMutationVariables, TContext>(
      {
    mutationKey: ['updateA2aServer'],
    mutationFn: (variables?: UpdateA2aServerMutationVariables) => fetcher<UpdateA2aServerMutation, UpdateA2aServerMutationVariables>(UpdateA2aServerDocument, variables)(),
    ...options
  }
    )};

export const UpdateA2aServerTagsDocument = new TypedDocumentString(`
    mutation updateA2aServerTags($id: ID!, $tags: [TagInput!]!) {
  updateA2aServerTags(id: $id, tags: $tags) {
    id
  }
}
    `);

export const useUpdateA2aServerTagsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateA2aServerTagsMutation, TError, UpdateA2aServerTagsMutationVariables, TContext>) => {
    
    return useMutation<UpdateA2aServerTagsMutation, TError, UpdateA2aServerTagsMutationVariables, TContext>(
      {
    mutationKey: ['updateA2aServerTags'],
    mutationFn: (variables?: UpdateA2aServerTagsMutationVariables) => fetcher<UpdateA2aServerTagsMutation, UpdateA2aServerTagsMutationVariables>(UpdateA2aServerTagsDocument, variables)(),
    ...options
  }
    )};

export const UpdateConnectionCredentialsDocument = new TypedDocumentString(`
    mutation UpdateConnectionCredentials($input: UpdateConnectionCredentialsInput!) {
  updateConnectionCredentials(input: $input)
}
    `);

export const useUpdateConnectionCredentialsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateConnectionCredentialsMutation, TError, UpdateConnectionCredentialsMutationVariables, TContext>) => {
    
    return useMutation<UpdateConnectionCredentialsMutation, TError, UpdateConnectionCredentialsMutationVariables, TContext>(
      {
    mutationKey: ['UpdateConnectionCredentials'],
    mutationFn: (variables?: UpdateConnectionCredentialsMutationVariables) => fetcher<UpdateConnectionCredentialsMutation, UpdateConnectionCredentialsMutationVariables>(UpdateConnectionCredentialsDocument, variables)(),
    ...options
  }
    )};

export const UpdateCustomRoleDocument = new TypedDocumentString(`
    mutation UpdateCustomRole($id: ID!, $input: UpdateCustomRoleInput!) {
  updateCustomRole(id: $id, input: $input) {
    id
    name
    description
    scopes
  }
}
    `);

export const useUpdateCustomRoleMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateCustomRoleMutation, TError, UpdateCustomRoleMutationVariables, TContext>) => {
    
    return useMutation<UpdateCustomRoleMutation, TError, UpdateCustomRoleMutationVariables, TContext>(
      {
    mutationKey: ['UpdateCustomRole'],
    mutationFn: (variables?: UpdateCustomRoleMutationVariables) => fetcher<UpdateCustomRoleMutation, UpdateCustomRoleMutationVariables>(UpdateCustomRoleDocument, variables)(),
    ...options
  }
    )};

export const UpdateMcpProjectDocument = new TypedDocumentString(`
    mutation updateMcpProject($id: ID!, $input: UpdateMcpProjectInput!) {
  updateMcpProject(id: $id, input: $input) {
    id
    mcpServerId
    projectDeploymentId
    projectVersion
  }
}
    `);

export const useUpdateMcpProjectMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateMcpProjectMutation, TError, UpdateMcpProjectMutationVariables, TContext>) => {
    
    return useMutation<UpdateMcpProjectMutation, TError, UpdateMcpProjectMutationVariables, TContext>(
      {
    mutationKey: ['updateMcpProject'],
    mutationFn: (variables?: UpdateMcpProjectMutationVariables) => fetcher<UpdateMcpProjectMutation, UpdateMcpProjectMutationVariables>(UpdateMcpProjectDocument, variables)(),
    ...options
  }
    )};

export const UpdateMcpProjectWorkflowDocument = new TypedDocumentString(`
    mutation updateMcpProjectWorkflow($id: ID!, $input: McpProjectWorkflowUpdateInput!) {
  updateMcpProjectWorkflow(id: $id, input: $input) {
    id
    enabled
    mcpProjectId
    projectDeploymentWorkflowId
    parameters
  }
}
    `);

export const useUpdateMcpProjectWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateMcpProjectWorkflowMutation, TError, UpdateMcpProjectWorkflowMutationVariables, TContext>) => {
    
    return useMutation<UpdateMcpProjectWorkflowMutation, TError, UpdateMcpProjectWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['updateMcpProjectWorkflow'],
    mutationFn: (variables?: UpdateMcpProjectWorkflowMutationVariables) => fetcher<UpdateMcpProjectWorkflowMutation, UpdateMcpProjectWorkflowMutationVariables>(UpdateMcpProjectWorkflowDocument, variables)(),
    ...options
  }
    )};

export const UpdateMcpServerDocument = new TypedDocumentString(`
    mutation updateMcpServer($id: ID!, $input: McpServerUpdateInput!) {
  updateMcpServer(id: $id, input: $input) {
    id
    name
    enabled
  }
}
    `);

export const useUpdateMcpServerMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateMcpServerMutation, TError, UpdateMcpServerMutationVariables, TContext>) => {
    
    return useMutation<UpdateMcpServerMutation, TError, UpdateMcpServerMutationVariables, TContext>(
      {
    mutationKey: ['updateMcpServer'],
    mutationFn: (variables?: UpdateMcpServerMutationVariables) => fetcher<UpdateMcpServerMutation, UpdateMcpServerMutationVariables>(UpdateMcpServerDocument, variables)(),
    ...options
  }
    )};

export const UpdateMcpServerTagsDocument = new TypedDocumentString(`
    mutation updateMcpServerTags($id: ID!, $tags: [TagInput!]!) {
  updateMcpServerTags(id: $id, tags: $tags) {
    id
  }
}
    `);

export const useUpdateMcpServerTagsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateMcpServerTagsMutation, TError, UpdateMcpServerTagsMutationVariables, TContext>) => {
    
    return useMutation<UpdateMcpServerTagsMutation, TError, UpdateMcpServerTagsMutationVariables, TContext>(
      {
    mutationKey: ['updateMcpServerTags'],
    mutationFn: (variables?: UpdateMcpServerTagsMutationVariables) => fetcher<UpdateMcpServerTagsMutation, UpdateMcpServerTagsMutationVariables>(UpdateMcpServerTagsDocument, variables)(),
    ...options
  }
    )};

export const UpdateOrganizationConnectionDocument = new TypedDocumentString(`
    mutation updateOrganizationConnection($connectionId: ID!, $name: String!, $tagIds: [ID!], $version: Int!) {
  updateOrganizationConnection(
    connectionId: $connectionId
    name: $name
    tagIds: $tagIds
    version: $version
  )
}
    `);

export const useUpdateOrganizationConnectionMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateOrganizationConnectionMutation, TError, UpdateOrganizationConnectionMutationVariables, TContext>) => {
    
    return useMutation<UpdateOrganizationConnectionMutation, TError, UpdateOrganizationConnectionMutationVariables, TContext>(
      {
    mutationKey: ['updateOrganizationConnection'],
    mutationFn: (variables?: UpdateOrganizationConnectionMutationVariables) => fetcher<UpdateOrganizationConnectionMutation, UpdateOrganizationConnectionMutationVariables>(UpdateOrganizationConnectionDocument, variables)(),
    ...options
  }
    )};

export const UpdateWorkspaceApiKeyDocument = new TypedDocumentString(`
    mutation updateWorkspaceApiKey($apiKeyId: ID!, $name: String!) {
  updateWorkspaceApiKey(apiKeyId: $apiKeyId, name: $name)
}
    `);

export const useUpdateWorkspaceApiKeyMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateWorkspaceApiKeyMutation, TError, UpdateWorkspaceApiKeyMutationVariables, TContext>) => {
    
    return useMutation<UpdateWorkspaceApiKeyMutation, TError, UpdateWorkspaceApiKeyMutationVariables, TContext>(
      {
    mutationKey: ['updateWorkspaceApiKey'],
    mutationFn: (variables?: UpdateWorkspaceApiKeyMutationVariables) => fetcher<UpdateWorkspaceApiKeyMutation, UpdateWorkspaceApiKeyMutationVariables>(UpdateWorkspaceApiKeyDocument, variables)(),
    ...options
  }
    )};

export const UpdateWorkspaceMcpToolEnabledDocument = new TypedDocumentString(`
    mutation updateWorkspaceMcpToolEnabled($id: ID!, $enabled: Boolean!) {
  updateWorkspaceMcpToolEnabled(id: $id, enabled: $enabled) {
    id
    enabled
  }
}
    `);

export const useUpdateWorkspaceMcpToolEnabledMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateWorkspaceMcpToolEnabledMutation, TError, UpdateWorkspaceMcpToolEnabledMutationVariables, TContext>) => {
    
    return useMutation<UpdateWorkspaceMcpToolEnabledMutation, TError, UpdateWorkspaceMcpToolEnabledMutationVariables, TContext>(
      {
    mutationKey: ['updateWorkspaceMcpToolEnabled'],
    mutationFn: (variables?: UpdateWorkspaceMcpToolEnabledMutationVariables) => fetcher<UpdateWorkspaceMcpToolEnabledMutation, UpdateWorkspaceMcpToolEnabledMutationVariables>(UpdateWorkspaceMcpToolEnabledDocument, variables)(),
    ...options
  }
    )};

export const UpdateWorkspaceUserRoleDocument = new TypedDocumentString(`
    mutation UpdateWorkspaceUserRole($workspaceId: ID!, $userId: ID!, $role: WorkspaceRole!) {
  updateWorkspaceUserRole(workspaceId: $workspaceId, userId: $userId, role: $role) {
    id
    workspaceRole
  }
}
    `);

export const useUpdateWorkspaceUserRoleMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateWorkspaceUserRoleMutation, TError, UpdateWorkspaceUserRoleMutationVariables, TContext>) => {
    
    return useMutation<UpdateWorkspaceUserRoleMutation, TError, UpdateWorkspaceUserRoleMutationVariables, TContext>(
      {
    mutationKey: ['UpdateWorkspaceUserRole'],
    mutationFn: (variables?: UpdateWorkspaceUserRoleMutationVariables) => fetcher<UpdateWorkspaceUserRoleMutation, UpdateWorkspaceUserRoleMutationVariables>(UpdateWorkspaceUserRoleDocument, variables)(),
    ...options
  }
    )};

export const WorkflowChatProjectDeploymentWorkflowDocument = new TypedDocumentString(`
    query workflowChatProjectDeploymentWorkflow($id: String!) {
  projectDeploymentWorkflow(id: $id) {
    projectWorkflow {
      sseStreamResponse
      workflow {
        label
      }
    }
  }
}
    `);

export const useWorkflowChatProjectDeploymentWorkflowQuery = <
      TData = WorkflowChatProjectDeploymentWorkflowQuery,
      TError = unknown
    >(
      variables: WorkflowChatProjectDeploymentWorkflowQueryVariables,
      options?: Omit<UseQueryOptions<WorkflowChatProjectDeploymentWorkflowQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<WorkflowChatProjectDeploymentWorkflowQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<WorkflowChatProjectDeploymentWorkflowQuery, TError, TData>(
      {
    queryKey: ['workflowChatProjectDeploymentWorkflow', variables],
    queryFn: fetcher<WorkflowChatProjectDeploymentWorkflowQuery, WorkflowChatProjectDeploymentWorkflowQueryVariables>(WorkflowChatProjectDeploymentWorkflowDocument, variables),
    ...options
  }
    )};

export const WorkflowTemplateDocument = new TypedDocumentString(`
    query workflowTemplate($id: String!, $sharedWorkflow: Boolean!) {
  workflowTemplate(id: $id, sharedWorkflow: $sharedWorkflow) {
    description
    projectVersion
    publicUrl
    workflow {
      description
      label
      tasks {
        clusterElements
        clusterRoot
        description
        label
        metadata
        name
        node
        parameters
        type
      }
      triggers {
        description
        label
        name
        parameters
        type
      }
    }
    components {
      connection {
        componentName
        version
      }
      icon
      name
      title
      version
    }
  }
}
    `);

export const useWorkflowTemplateQuery = <
      TData = WorkflowTemplateQuery,
      TError = unknown
    >(
      variables: WorkflowTemplateQueryVariables,
      options?: Omit<UseQueryOptions<WorkflowTemplateQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<WorkflowTemplateQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<WorkflowTemplateQuery, TError, TData>(
      {
    queryKey: ['workflowTemplate', variables],
    queryFn: fetcher<WorkflowTemplateQuery, WorkflowTemplateQueryVariables>(WorkflowTemplateDocument, variables),
    ...options
  }
    )};

export const WorkspaceApiKeysDocument = new TypedDocumentString(`
    query workspaceApiKeys($workspaceId: ID!, $environmentId: ID!) {
  workspaceApiKeys(workspaceId: $workspaceId, environmentId: $environmentId) {
    id
    name
    secretKey
    lastUsedDate
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
  }
}
    `);

export const useWorkspaceApiKeysQuery = <
      TData = WorkspaceApiKeysQuery,
      TError = unknown
    >(
      variables: WorkspaceApiKeysQueryVariables,
      options?: Omit<UseQueryOptions<WorkspaceApiKeysQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<WorkspaceApiKeysQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<WorkspaceApiKeysQuery, TError, TData>(
      {
    queryKey: ['workspaceApiKeys', variables],
    queryFn: fetcher<WorkspaceApiKeysQuery, WorkspaceApiKeysQueryVariables>(WorkspaceApiKeysDocument, variables),
    ...options
  }
    )};

export const WorkspaceChatWorkflowsDocument = new TypedDocumentString(`
    query workspaceChatWorkflows($workspaceId: ID!, $environmentId: ID!) {
  workspaceChatWorkflows(workspaceId: $workspaceId, environmentId: $environmentId) {
    projectDeploymentId
    projectWorkflowId
    projectId
    projectName
    workflowExecutionId
    workflowId
    workflowLabel
  }
}
    `);

export const useWorkspaceChatWorkflowsQuery = <
      TData = WorkspaceChatWorkflowsQuery,
      TError = unknown
    >(
      variables: WorkspaceChatWorkflowsQueryVariables,
      options?: Omit<UseQueryOptions<WorkspaceChatWorkflowsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<WorkspaceChatWorkflowsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<WorkspaceChatWorkflowsQuery, TError, TData>(
      {
    queryKey: ['workspaceChatWorkflows', variables],
    queryFn: fetcher<WorkspaceChatWorkflowsQuery, WorkspaceChatWorkflowsQueryVariables>(WorkspaceChatWorkflowsDocument, variables),
    ...options
  }
    )};

export const WorkspaceMcpServerTagsDocument = new TypedDocumentString(`
    query workspaceMcpServerTags($workspaceId: ID!) {
  workspaceMcpServerTags(workspaceId: $workspaceId) {
    id
    name
  }
}
    `);

export const useWorkspaceMcpServerTagsQuery = <
      TData = WorkspaceMcpServerTagsQuery,
      TError = unknown
    >(
      variables: WorkspaceMcpServerTagsQueryVariables,
      options?: Omit<UseQueryOptions<WorkspaceMcpServerTagsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<WorkspaceMcpServerTagsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<WorkspaceMcpServerTagsQuery, TError, TData>(
      {
    queryKey: ['workspaceMcpServerTags', variables],
    queryFn: fetcher<WorkspaceMcpServerTagsQuery, WorkspaceMcpServerTagsQueryVariables>(WorkspaceMcpServerTagsDocument, variables),
    ...options
  }
    )};

export const WorkspaceMcpServersDocument = new TypedDocumentString(`
    query workspaceMcpServers($workspaceId: ID!) {
  workspaceMcpServers(workspaceId: $workspaceId) {
    id
    name
    type
    environmentId
    enabled
    enforceToolAuthorization
    authenticationRequired
    url
    mcpComponents {
      id
      mcpServerId
      componentName
      componentVersion
      title
      mcpTools {
        id
      }
    }
    tags {
      id
      name
    }
    lastModifiedDate
  }
}
    `);

export const useWorkspaceMcpServersQuery = <
      TData = WorkspaceMcpServersQuery,
      TError = unknown
    >(
      variables: WorkspaceMcpServersQueryVariables,
      options?: Omit<UseQueryOptions<WorkspaceMcpServersQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<WorkspaceMcpServersQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<WorkspaceMcpServersQuery, TError, TData>(
      {
    queryKey: ['workspaceMcpServers', variables],
    queryFn: fetcher<WorkspaceMcpServersQuery, WorkspaceMcpServersQueryVariables>(WorkspaceMcpServersDocument, variables),
    ...options
  }
    )};

export const WorkspaceUsersDocument = new TypedDocumentString(`
    query WorkspaceUsers($workspaceId: ID!) {
  workspaceUsers(workspaceId: $workspaceId) {
    id
    workspaceId
    userId
    workspaceRole
    customRoleId
    inherited
    user {
      email
      firstName
      lastName
    }
    createdDate
    environment
  }
}
    `);

export const useWorkspaceUsersQuery = <
      TData = WorkspaceUsersQuery,
      TError = unknown
    >(
      variables: WorkspaceUsersQueryVariables,
      options?: Omit<UseQueryOptions<WorkspaceUsersQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<WorkspaceUsersQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<WorkspaceUsersQuery, TError, TData>(
      {
    queryKey: ['WorkspaceUsers', variables],
    queryFn: fetcher<WorkspaceUsersQuery, WorkspaceUsersQueryVariables>(WorkspaceUsersDocument, variables),
    ...options
  }
    )};

export const CreateDataSyncDocument = new TypedDocumentString(`
    mutation createDataSync($input: CreateDataSyncInput!) {
  createDataSync(input: $input) {
    id
    projectId
  }
}
    `);

export const useCreateDataSyncMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateDataSyncMutation, TError, CreateDataSyncMutationVariables, TContext>) => {
    
    return useMutation<CreateDataSyncMutation, TError, CreateDataSyncMutationVariables, TContext>(
      {
    mutationKey: ['createDataSync'],
    mutationFn: (variables?: CreateDataSyncMutationVariables) => fetcher<CreateDataSyncMutation, CreateDataSyncMutationVariables>(CreateDataSyncDocument, variables)(),
    ...options
  }
    )};

export const DataSyncDocument = new TypedDocumentString(`
    query dataSync($id: ID!) {
  dataSync(id: $id) {
    id
    name
    title
    description
    workspaceId
    projectId
    projectWorkflowUuid
    triggerType
    triggerParameters
    elements {
      id
      kind
      componentName
      componentVersion
      operationName
      parameters
      connectionId
    }
    lastPublishedVersion
    lastModifiedDate
    draftWorkflowId
  }
}
    `);

export const useDataSyncQuery = <
      TData = DataSyncQuery,
      TError = unknown
    >(
      variables: DataSyncQueryVariables,
      options?: Omit<UseQueryOptions<DataSyncQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<DataSyncQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<DataSyncQuery, TError, TData>(
      {
    queryKey: ['dataSync', variables],
    queryFn: fetcher<DataSyncQuery, DataSyncQueryVariables>(DataSyncDocument, variables),
    ...options
  }
    )};

export const DataSyncDeploymentsDocument = new TypedDocumentString(`
    query dataSyncDeployments($workspaceId: ID!) {
  dataSyncDeployments(workspaceId: $workspaceId) {
    id
    name
    dataSyncId
    dataSyncTitle
    projectId
    environmentId
    enabled
    projectVersion
    triggerType
    workflowId
    lastExecutionDate
  }
}
    `);

export const useDataSyncDeploymentsQuery = <
      TData = DataSyncDeploymentsQuery,
      TError = unknown
    >(
      variables: DataSyncDeploymentsQueryVariables,
      options?: Omit<UseQueryOptions<DataSyncDeploymentsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<DataSyncDeploymentsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<DataSyncDeploymentsQuery, TError, TData>(
      {
    queryKey: ['dataSyncDeployments', variables],
    queryFn: fetcher<DataSyncDeploymentsQuery, DataSyncDeploymentsQueryVariables>(DataSyncDeploymentsDocument, variables),
    ...options
  }
    )};

export const DataSyncsDocument = new TypedDocumentString(`
    query dataSyncs($workspaceId: ID!) {
  dataSyncs(workspaceId: $workspaceId) {
    id
    name
    title
    description
    projectId
    projectWorkflowUuid
    triggerType
    triggerParameters
    elements {
      id
      kind
      componentName
      componentVersion
      operationName
    }
    lastPublishedVersion
    lastModifiedDate
  }
}
    `);

export const useDataSyncsQuery = <
      TData = DataSyncsQuery,
      TError = unknown
    >(
      variables: DataSyncsQueryVariables,
      options?: Omit<UseQueryOptions<DataSyncsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<DataSyncsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<DataSyncsQuery, TError, TData>(
      {
    queryKey: ['dataSyncs', variables],
    queryFn: fetcher<DataSyncsQuery, DataSyncsQueryVariables>(DataSyncsDocument, variables),
    ...options
  }
    )};

export const DeleteDataSyncDocument = new TypedDocumentString(`
    mutation deleteDataSync($id: ID!) {
  deleteDataSync(id: $id)
}
    `);

export const useDeleteDataSyncMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteDataSyncMutation, TError, DeleteDataSyncMutationVariables, TContext>) => {
    
    return useMutation<DeleteDataSyncMutation, TError, DeleteDataSyncMutationVariables, TContext>(
      {
    mutationKey: ['deleteDataSync'],
    mutationFn: (variables?: DeleteDataSyncMutationVariables) => fetcher<DeleteDataSyncMutation, DeleteDataSyncMutationVariables>(DeleteDataSyncDocument, variables)(),
    ...options
  }
    )};

export const RunDataSyncDeploymentDocument = new TypedDocumentString(`
    mutation runDataSyncDeployment($id: ID!, $projectDeploymentId: ID!) {
  runDataSyncDeployment(id: $id, projectDeploymentId: $projectDeploymentId)
}
    `);

export const useRunDataSyncDeploymentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RunDataSyncDeploymentMutation, TError, RunDataSyncDeploymentMutationVariables, TContext>) => {
    
    return useMutation<RunDataSyncDeploymentMutation, TError, RunDataSyncDeploymentMutationVariables, TContext>(
      {
    mutationKey: ['runDataSyncDeployment'],
    mutationFn: (variables?: RunDataSyncDeploymentMutationVariables) => fetcher<RunDataSyncDeploymentMutation, RunDataSyncDeploymentMutationVariables>(RunDataSyncDeploymentDocument, variables)(),
    ...options
  }
    )};

export const SetDataSyncElementDocument = new TypedDocumentString(`
    mutation setDataSyncElement($input: SetDataSyncElementInput!) {
  setDataSyncElement(input: $input) {
    id
    kind
    componentName
    componentVersion
    operationName
    parameters
    connectionId
  }
}
    `);

export const useSetDataSyncElementMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<SetDataSyncElementMutation, TError, SetDataSyncElementMutationVariables, TContext>) => {
    
    return useMutation<SetDataSyncElementMutation, TError, SetDataSyncElementMutationVariables, TContext>(
      {
    mutationKey: ['setDataSyncElement'],
    mutationFn: (variables?: SetDataSyncElementMutationVariables) => fetcher<SetDataSyncElementMutation, SetDataSyncElementMutationVariables>(SetDataSyncElementDocument, variables)(),
    ...options
  }
    )};

export const UpdateDataSyncDocument = new TypedDocumentString(`
    mutation updateDataSync($input: UpdateDataSyncInput!) {
  updateDataSync(input: $input) {
    id
    title
    description
  }
}
    `);

export const useUpdateDataSyncMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateDataSyncMutation, TError, UpdateDataSyncMutationVariables, TContext>) => {
    
    return useMutation<UpdateDataSyncMutation, TError, UpdateDataSyncMutationVariables, TContext>(
      {
    mutationKey: ['updateDataSync'],
    mutationFn: (variables?: UpdateDataSyncMutationVariables) => fetcher<UpdateDataSyncMutation, UpdateDataSyncMutationVariables>(UpdateDataSyncDocument, variables)(),
    ...options
  }
    )};

export const UpdateDataSyncElementDocument = new TypedDocumentString(`
    mutation updateDataSyncElement($input: UpdateDataSyncElementInput!) {
  updateDataSyncElement(input: $input)
}
    `);

export const useUpdateDataSyncElementMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateDataSyncElementMutation, TError, UpdateDataSyncElementMutationVariables, TContext>) => {
    
    return useMutation<UpdateDataSyncElementMutation, TError, UpdateDataSyncElementMutationVariables, TContext>(
      {
    mutationKey: ['updateDataSyncElement'],
    mutationFn: (variables?: UpdateDataSyncElementMutationVariables) => fetcher<UpdateDataSyncElementMutation, UpdateDataSyncElementMutationVariables>(UpdateDataSyncElementDocument, variables)(),
    ...options
  }
    )};

export const UpdateDataSyncTriggerDocument = new TypedDocumentString(`
    mutation updateDataSyncTrigger($input: UpdateDataSyncTriggerInput!) {
  updateDataSyncTrigger(input: $input)
}
    `);

export const useUpdateDataSyncTriggerMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateDataSyncTriggerMutation, TError, UpdateDataSyncTriggerMutationVariables, TContext>) => {
    
    return useMutation<UpdateDataSyncTriggerMutation, TError, UpdateDataSyncTriggerMutationVariables, TContext>(
      {
    mutationKey: ['updateDataSyncTrigger'],
    mutationFn: (variables?: UpdateDataSyncTriggerMutationVariables) => fetcher<UpdateDataSyncTriggerMutation, UpdateDataSyncTriggerMutationVariables>(UpdateDataSyncTriggerDocument, variables)(),
    ...options
  }
    )};

export const AddDataTableColumnDocument = new TypedDocumentString(`
    mutation addDataTableColumn($input: AddColumnInput!) {
  addDataTableColumn(input: $input)
}
    `);

export const useAddDataTableColumnMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<AddDataTableColumnMutation, TError, AddDataTableColumnMutationVariables, TContext>) => {
    
    return useMutation<AddDataTableColumnMutation, TError, AddDataTableColumnMutationVariables, TContext>(
      {
    mutationKey: ['addDataTableColumn'],
    mutationFn: (variables?: AddDataTableColumnMutationVariables) => fetcher<AddDataTableColumnMutation, AddDataTableColumnMutationVariables>(AddDataTableColumnDocument, variables)(),
    ...options
  }
    )};

export const CreateDataTableDocument = new TypedDocumentString(`
    mutation createDataTable($input: CreateDataTableInput!) {
  createDataTable(input: $input)
}
    `);

export const useCreateDataTableMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateDataTableMutation, TError, CreateDataTableMutationVariables, TContext>) => {
    
    return useMutation<CreateDataTableMutation, TError, CreateDataTableMutationVariables, TContext>(
      {
    mutationKey: ['createDataTable'],
    mutationFn: (variables?: CreateDataTableMutationVariables) => fetcher<CreateDataTableMutation, CreateDataTableMutationVariables>(CreateDataTableDocument, variables)(),
    ...options
  }
    )};

export const DataTableFileStorageUsageDocument = new TypedDocumentString(`
    query DataTableFileStorageUsage($workspaceId: ID!, $environmentId: ID!) {
  dataTableFileStorageUsage(
    workspaceId: $workspaceId
    environmentId: $environmentId
  ) {
    limitBytes
    percentage
    unlimited
    usedBytes
  }
}
    `);

export const useDataTableFileStorageUsageQuery = <
      TData = DataTableFileStorageUsageQuery,
      TError = unknown
    >(
      variables: DataTableFileStorageUsageQueryVariables,
      options?: Omit<UseQueryOptions<DataTableFileStorageUsageQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<DataTableFileStorageUsageQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<DataTableFileStorageUsageQuery, TError, TData>(
      {
    queryKey: ['DataTableFileStorageUsage', variables],
    queryFn: fetcher<DataTableFileStorageUsageQuery, DataTableFileStorageUsageQueryVariables>(DataTableFileStorageUsageDocument, variables),
    ...options
  }
    )};

export const DataTableLinkOptionsDocument = new TypedDocumentString(`
    query dataTableLinkOptions($environmentId: ID!, $tableId: ID!, $columnName: String!, $search: String, $limit: Int) {
  dataTableLinkOptions(
    environmentId: $environmentId
    tableId: $tableId
    columnName: $columnName
    search: $search
    limit: $limit
  ) {
    id
    label
  }
}
    `);

export const useDataTableLinkOptionsQuery = <
      TData = DataTableLinkOptionsQuery,
      TError = unknown
    >(
      variables: DataTableLinkOptionsQueryVariables,
      options?: Omit<UseQueryOptions<DataTableLinkOptionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<DataTableLinkOptionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<DataTableLinkOptionsQuery, TError, TData>(
      {
    queryKey: ['dataTableLinkOptions', variables],
    queryFn: fetcher<DataTableLinkOptionsQuery, DataTableLinkOptionsQueryVariables>(DataTableLinkOptionsDocument, variables),
    ...options
  }
    )};

export const DataTableRowsDocument = new TypedDocumentString(`
    query dataTableRows($environmentId: ID!, $tableId: ID!, $expand: [String!]) {
  dataTableRows(environmentId: $environmentId, tableId: $tableId, expand: $expand) {
    id
    values
  }
}
    `);

export const useDataTableRowsQuery = <
      TData = DataTableRowsQuery,
      TError = unknown
    >(
      variables: DataTableRowsQueryVariables,
      options?: Omit<UseQueryOptions<DataTableRowsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<DataTableRowsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<DataTableRowsQuery, TError, TData>(
      {
    queryKey: ['dataTableRows', variables],
    queryFn: fetcher<DataTableRowsQuery, DataTableRowsQueryVariables>(DataTableRowsDocument, variables),
    ...options
  }
    )};

export const DataTableRowsPageDocument = new TypedDocumentString(`
    query dataTableRowsPage($environmentId: ID!, $tableId: ID!, $limit: Int, $offset: Int, $expand: [String!]) {
  dataTableRowsPage(
    environmentId: $environmentId
    tableId: $tableId
    limit: $limit
    offset: $offset
    expand: $expand
  ) {
    items {
      id
      values
    }
    hasMore
    nextOffset
  }
}
    `);

export const useDataTableRowsPageQuery = <
      TData = DataTableRowsPageQuery,
      TError = unknown
    >(
      variables: DataTableRowsPageQueryVariables,
      options?: Omit<UseQueryOptions<DataTableRowsPageQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<DataTableRowsPageQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<DataTableRowsPageQuery, TError, TData>(
      {
    queryKey: ['dataTableRowsPage', variables],
    queryFn: fetcher<DataTableRowsPageQuery, DataTableRowsPageQueryVariables>(DataTableRowsPageDocument, variables),
    ...options
  }
    )};

export const DataTableStorageUsageDocument = new TypedDocumentString(`
    query DataTableStorageUsage {
  dataTableStorageUsage {
    limitBytes
    percentage
    unlimited
    usedBytes
  }
}
    `);

export const useDataTableStorageUsageQuery = <
      TData = DataTableStorageUsageQuery,
      TError = unknown
    >(
      variables?: DataTableStorageUsageQueryVariables,
      options?: Omit<UseQueryOptions<DataTableStorageUsageQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<DataTableStorageUsageQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<DataTableStorageUsageQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['DataTableStorageUsage'] : ['DataTableStorageUsage', variables],
    queryFn: fetcher<DataTableStorageUsageQuery, DataTableStorageUsageQueryVariables>(DataTableStorageUsageDocument, variables),
    ...options
  }
    )};

export const DataTableTagsDocument = new TypedDocumentString(`
    query dataTableTags($environmentId: ID!, $workspaceId: ID!) {
  dataTableTags(environmentId: $environmentId, workspaceId: $workspaceId) {
    id
    name
  }
}
    `);

export const useDataTableTagsQuery = <
      TData = DataTableTagsQuery,
      TError = unknown
    >(
      variables: DataTableTagsQueryVariables,
      options?: Omit<UseQueryOptions<DataTableTagsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<DataTableTagsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<DataTableTagsQuery, TError, TData>(
      {
    queryKey: ['dataTableTags', variables],
    queryFn: fetcher<DataTableTagsQuery, DataTableTagsQueryVariables>(DataTableTagsDocument, variables),
    ...options
  }
    )};

export const DataTableTagsByTableDocument = new TypedDocumentString(`
    query dataTableTagsByTable($environmentId: ID!, $workspaceId: ID!) {
  dataTableTagsByTable(environmentId: $environmentId, workspaceId: $workspaceId) {
    tableId
    tags {
      id
      name
    }
  }
}
    `);

export const useDataTableTagsByTableQuery = <
      TData = DataTableTagsByTableQuery,
      TError = unknown
    >(
      variables: DataTableTagsByTableQueryVariables,
      options?: Omit<UseQueryOptions<DataTableTagsByTableQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<DataTableTagsByTableQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<DataTableTagsByTableQuery, TError, TData>(
      {
    queryKey: ['dataTableTagsByTable', variables],
    queryFn: fetcher<DataTableTagsByTableQuery, DataTableTagsByTableQueryVariables>(DataTableTagsByTableDocument, variables),
    ...options
  }
    )};

export const DataTablesDocument = new TypedDocumentString(`
    query dataTables($environmentId: ID!, $workspaceId: ID!) {
  dataTables(environmentId: $environmentId, workspaceId: $workspaceId) {
    id
    baseName
    lastModifiedDate
    columns {
      id
      name
      type
      link {
        targetDataTableId
        targetDataTableName
        onDelete
        displayColumnName
      }
    }
  }
}
    `);

export const useDataTablesQuery = <
      TData = DataTablesQuery,
      TError = unknown
    >(
      variables: DataTablesQueryVariables,
      options?: Omit<UseQueryOptions<DataTablesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<DataTablesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<DataTablesQuery, TError, TData>(
      {
    queryKey: ['dataTables', variables],
    queryFn: fetcher<DataTablesQuery, DataTablesQueryVariables>(DataTablesDocument, variables),
    ...options
  }
    )};

export const DeleteDataTableRowDocument = new TypedDocumentString(`
    mutation deleteDataTableRow($input: DeleteRowInput!) {
  deleteDataTableRow(input: $input)
}
    `);

export const useDeleteDataTableRowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteDataTableRowMutation, TError, DeleteDataTableRowMutationVariables, TContext>) => {
    
    return useMutation<DeleteDataTableRowMutation, TError, DeleteDataTableRowMutationVariables, TContext>(
      {
    mutationKey: ['deleteDataTableRow'],
    mutationFn: (variables?: DeleteDataTableRowMutationVariables) => fetcher<DeleteDataTableRowMutation, DeleteDataTableRowMutationVariables>(DeleteDataTableRowDocument, variables)(),
    ...options
  }
    )};

export const DropDataTableDocument = new TypedDocumentString(`
    mutation dropDataTable($input: RemoveTableInput!) {
  dropDataTable(input: $input)
}
    `);

export const useDropDataTableMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DropDataTableMutation, TError, DropDataTableMutationVariables, TContext>) => {
    
    return useMutation<DropDataTableMutation, TError, DropDataTableMutationVariables, TContext>(
      {
    mutationKey: ['dropDataTable'],
    mutationFn: (variables?: DropDataTableMutationVariables) => fetcher<DropDataTableMutation, DropDataTableMutationVariables>(DropDataTableDocument, variables)(),
    ...options
  }
    )};

export const DuplicateDataTableDocument = new TypedDocumentString(`
    mutation duplicateDataTable($input: DuplicateDataTableInput!) {
  duplicateDataTable(input: $input)
}
    `);

export const useDuplicateDataTableMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DuplicateDataTableMutation, TError, DuplicateDataTableMutationVariables, TContext>) => {
    
    return useMutation<DuplicateDataTableMutation, TError, DuplicateDataTableMutationVariables, TContext>(
      {
    mutationKey: ['duplicateDataTable'],
    mutationFn: (variables?: DuplicateDataTableMutationVariables) => fetcher<DuplicateDataTableMutation, DuplicateDataTableMutationVariables>(DuplicateDataTableDocument, variables)(),
    ...options
  }
    )};

export const ExportDataTableCsvDocument = new TypedDocumentString(`
    query exportDataTableCsv($environmentId: ID!, $tableId: ID!) {
  exportDataTableCsv(environmentId: $environmentId, tableId: $tableId)
}
    `);

export const useExportDataTableCsvQuery = <
      TData = ExportDataTableCsvQuery,
      TError = unknown
    >(
      variables: ExportDataTableCsvQueryVariables,
      options?: Omit<UseQueryOptions<ExportDataTableCsvQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ExportDataTableCsvQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ExportDataTableCsvQuery, TError, TData>(
      {
    queryKey: ['exportDataTableCsv', variables],
    queryFn: fetcher<ExportDataTableCsvQuery, ExportDataTableCsvQueryVariables>(ExportDataTableCsvDocument, variables),
    ...options
  }
    )};

export const ImportDataTableCsvDocument = new TypedDocumentString(`
    mutation importDataTableCsv($input: ImportCsvInput!) {
  importDataTableCsv(input: $input)
}
    `);

export const useImportDataTableCsvMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<ImportDataTableCsvMutation, TError, ImportDataTableCsvMutationVariables, TContext>) => {
    
    return useMutation<ImportDataTableCsvMutation, TError, ImportDataTableCsvMutationVariables, TContext>(
      {
    mutationKey: ['importDataTableCsv'],
    mutationFn: (variables?: ImportDataTableCsvMutationVariables) => fetcher<ImportDataTableCsvMutation, ImportDataTableCsvMutationVariables>(ImportDataTableCsvDocument, variables)(),
    ...options
  }
    )};

export const InsertDataTableRowDocument = new TypedDocumentString(`
    mutation insertDataTableRow($input: InsertRowInput!) {
  insertDataTableRow(input: $input) {
    id
    values
  }
}
    `);

export const useInsertDataTableRowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<InsertDataTableRowMutation, TError, InsertDataTableRowMutationVariables, TContext>) => {
    
    return useMutation<InsertDataTableRowMutation, TError, InsertDataTableRowMutationVariables, TContext>(
      {
    mutationKey: ['insertDataTableRow'],
    mutationFn: (variables?: InsertDataTableRowMutationVariables) => fetcher<InsertDataTableRowMutation, InsertDataTableRowMutationVariables>(InsertDataTableRowDocument, variables)(),
    ...options
  }
    )};

export const RemoveDataTableColumnDocument = new TypedDocumentString(`
    mutation removeDataTableColumn($input: RemoveColumnInput!) {
  removeDataTableColumn(input: $input)
}
    `);

export const useRemoveDataTableColumnMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RemoveDataTableColumnMutation, TError, RemoveDataTableColumnMutationVariables, TContext>) => {
    
    return useMutation<RemoveDataTableColumnMutation, TError, RemoveDataTableColumnMutationVariables, TContext>(
      {
    mutationKey: ['removeDataTableColumn'],
    mutationFn: (variables?: RemoveDataTableColumnMutationVariables) => fetcher<RemoveDataTableColumnMutation, RemoveDataTableColumnMutationVariables>(RemoveDataTableColumnDocument, variables)(),
    ...options
  }
    )};

export const RenameDataTableDocument = new TypedDocumentString(`
    mutation renameDataTable($input: RenameDataTableInput!) {
  renameDataTable(input: $input)
}
    `);

export const useRenameDataTableMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RenameDataTableMutation, TError, RenameDataTableMutationVariables, TContext>) => {
    
    return useMutation<RenameDataTableMutation, TError, RenameDataTableMutationVariables, TContext>(
      {
    mutationKey: ['renameDataTable'],
    mutationFn: (variables?: RenameDataTableMutationVariables) => fetcher<RenameDataTableMutation, RenameDataTableMutationVariables>(RenameDataTableDocument, variables)(),
    ...options
  }
    )};

export const RenameDataTableColumnDocument = new TypedDocumentString(`
    mutation renameDataTableColumn($input: RenameColumnInput!) {
  renameDataTableColumn(input: $input)
}
    `);

export const useRenameDataTableColumnMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RenameDataTableColumnMutation, TError, RenameDataTableColumnMutationVariables, TContext>) => {
    
    return useMutation<RenameDataTableColumnMutation, TError, RenameDataTableColumnMutationVariables, TContext>(
      {
    mutationKey: ['renameDataTableColumn'],
    mutationFn: (variables?: RenameDataTableColumnMutationVariables) => fetcher<RenameDataTableColumnMutation, RenameDataTableColumnMutationVariables>(RenameDataTableColumnDocument, variables)(),
    ...options
  }
    )};

export const UpdateDataTableRowDocument = new TypedDocumentString(`
    mutation updateDataTableRow($input: UpdateRowInput!) {
  updateDataTableRow(input: $input) {
    id
    values
  }
}
    `);

export const useUpdateDataTableRowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateDataTableRowMutation, TError, UpdateDataTableRowMutationVariables, TContext>) => {
    
    return useMutation<UpdateDataTableRowMutation, TError, UpdateDataTableRowMutationVariables, TContext>(
      {
    mutationKey: ['updateDataTableRow'],
    mutationFn: (variables?: UpdateDataTableRowMutationVariables) => fetcher<UpdateDataTableRowMutation, UpdateDataTableRowMutationVariables>(UpdateDataTableRowDocument, variables)(),
    ...options
  }
    )};

export const UpdateDataTableTagsDocument = new TypedDocumentString(`
    mutation updateDataTableTags($input: UpdateDataTableTagsInput!) {
  updateDataTableTags(input: $input)
}
    `);

export const useUpdateDataTableTagsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateDataTableTagsMutation, TError, UpdateDataTableTagsMutationVariables, TContext>) => {
    
    return useMutation<UpdateDataTableTagsMutation, TError, UpdateDataTableTagsMutationVariables, TContext>(
      {
    mutationKey: ['updateDataTableTags'],
    mutationFn: (variables?: UpdateDataTableTagsMutationVariables) => fetcher<UpdateDataTableTagsMutation, UpdateDataTableTagsMutationVariables>(UpdateDataTableTagsDocument, variables)(),
    ...options
  }
    )};

export const CreateKnowledgeBaseDocument = new TypedDocumentString(`
    mutation createKnowledgeBase($knowledgeBase: KnowledgeBaseInput!, $environmentId: ID!, $workspaceId: ID!) {
  createKnowledgeBase(
    knowledgeBase: $knowledgeBase
    environmentId: $environmentId
    workspaceId: $workspaceId
  ) {
    id
    name
  }
}
    `);

export const useCreateKnowledgeBaseMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateKnowledgeBaseMutation, TError, CreateKnowledgeBaseMutationVariables, TContext>) => {
    
    return useMutation<CreateKnowledgeBaseMutation, TError, CreateKnowledgeBaseMutationVariables, TContext>(
      {
    mutationKey: ['createKnowledgeBase'],
    mutationFn: (variables?: CreateKnowledgeBaseMutationVariables) => fetcher<CreateKnowledgeBaseMutation, CreateKnowledgeBaseMutationVariables>(CreateKnowledgeBaseDocument, variables)(),
    ...options
  }
    )};

export const DeleteKnowledgeBaseDocument = new TypedDocumentString(`
    mutation deleteKnowledgeBase($id: ID!) {
  deleteKnowledgeBase(id: $id)
}
    `);

export const useDeleteKnowledgeBaseMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteKnowledgeBaseMutation, TError, DeleteKnowledgeBaseMutationVariables, TContext>) => {
    
    return useMutation<DeleteKnowledgeBaseMutation, TError, DeleteKnowledgeBaseMutationVariables, TContext>(
      {
    mutationKey: ['deleteKnowledgeBase'],
    mutationFn: (variables?: DeleteKnowledgeBaseMutationVariables) => fetcher<DeleteKnowledgeBaseMutation, DeleteKnowledgeBaseMutationVariables>(DeleteKnowledgeBaseDocument, variables)(),
    ...options
  }
    )};

export const DeleteKnowledgeBaseDocumentDocument = new TypedDocumentString(`
    mutation deleteKnowledgeBaseDocument($id: ID!) {
  deleteKnowledgeBaseDocument(id: $id)
}
    `);

export const useDeleteKnowledgeBaseDocumentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteKnowledgeBaseDocumentMutation, TError, DeleteKnowledgeBaseDocumentMutationVariables, TContext>) => {
    
    return useMutation<DeleteKnowledgeBaseDocumentMutation, TError, DeleteKnowledgeBaseDocumentMutationVariables, TContext>(
      {
    mutationKey: ['deleteKnowledgeBaseDocument'],
    mutationFn: (variables?: DeleteKnowledgeBaseDocumentMutationVariables) => fetcher<DeleteKnowledgeBaseDocumentMutation, DeleteKnowledgeBaseDocumentMutationVariables>(DeleteKnowledgeBaseDocumentDocument, variables)(),
    ...options
  }
    )};

export const DeleteKnowledgeBaseDocumentChunkDocument = new TypedDocumentString(`
    mutation deleteKnowledgeBaseDocumentChunk($id: ID!) {
  deleteKnowledgeBaseDocumentChunk(id: $id)
}
    `);

export const useDeleteKnowledgeBaseDocumentChunkMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteKnowledgeBaseDocumentChunkMutation, TError, DeleteKnowledgeBaseDocumentChunkMutationVariables, TContext>) => {
    
    return useMutation<DeleteKnowledgeBaseDocumentChunkMutation, TError, DeleteKnowledgeBaseDocumentChunkMutationVariables, TContext>(
      {
    mutationKey: ['deleteKnowledgeBaseDocumentChunk'],
    mutationFn: (variables?: DeleteKnowledgeBaseDocumentChunkMutationVariables) => fetcher<DeleteKnowledgeBaseDocumentChunkMutation, DeleteKnowledgeBaseDocumentChunkMutationVariables>(DeleteKnowledgeBaseDocumentChunkDocument, variables)(),
    ...options
  }
    )};

export const KnowledgeBaseDocument = new TypedDocumentString(`
    query knowledgeBase($id: ID!) {
  knowledgeBase(id: $id) {
    id
    name
    description
    maxChunkSize
    minChunkSizeChars
    overlap
    documents {
      id
      name
      document {
        name
        extension
        mimeType
        url
      }
      status
      tags
      createdDate
      chunks {
        id
        knowledgeBaseDocumentId
      }
    }
    createdDate
    lastModifiedDate
  }
}
    `);

export const useKnowledgeBaseQuery = <
      TData = KnowledgeBaseQuery,
      TError = unknown
    >(
      variables: KnowledgeBaseQueryVariables,
      options?: Omit<UseQueryOptions<KnowledgeBaseQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<KnowledgeBaseQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<KnowledgeBaseQuery, TError, TData>(
      {
    queryKey: ['knowledgeBase', variables],
    queryFn: fetcher<KnowledgeBaseQuery, KnowledgeBaseQueryVariables>(KnowledgeBaseDocument, variables),
    ...options
  }
    )};

export const KnowledgeBaseDocumentChunksDocument = new TypedDocumentString(`
    query knowledgeBaseDocumentChunks($id: ID!) {
  knowledgeBaseDocumentChunks(id: $id) {
    id
    knowledgeBaseDocumentId
    content
    metadata
  }
}
    `);

export const useKnowledgeBaseDocumentChunksQuery = <
      TData = KnowledgeBaseDocumentChunksQuery,
      TError = unknown
    >(
      variables: KnowledgeBaseDocumentChunksQueryVariables,
      options?: Omit<UseQueryOptions<KnowledgeBaseDocumentChunksQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<KnowledgeBaseDocumentChunksQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<KnowledgeBaseDocumentChunksQuery, TError, TData>(
      {
    queryKey: ['knowledgeBaseDocumentChunks', variables],
    queryFn: fetcher<KnowledgeBaseDocumentChunksQuery, KnowledgeBaseDocumentChunksQueryVariables>(KnowledgeBaseDocumentChunksDocument, variables),
    ...options
  }
    )};

export const KnowledgeBaseDocumentStatusDocument = new TypedDocumentString(`
    query knowledgeBaseDocumentStatus($id: ID!) {
  knowledgeBaseDocumentStatus(id: $id) {
    documentId
    status
    timestamp
    message
  }
}
    `);

export const useKnowledgeBaseDocumentStatusQuery = <
      TData = KnowledgeBaseDocumentStatusQuery,
      TError = unknown
    >(
      variables: KnowledgeBaseDocumentStatusQueryVariables,
      options?: Omit<UseQueryOptions<KnowledgeBaseDocumentStatusQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<KnowledgeBaseDocumentStatusQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<KnowledgeBaseDocumentStatusQuery, TError, TData>(
      {
    queryKey: ['knowledgeBaseDocumentStatus', variables],
    queryFn: fetcher<KnowledgeBaseDocumentStatusQuery, KnowledgeBaseDocumentStatusQueryVariables>(KnowledgeBaseDocumentStatusDocument, variables),
    ...options
  }
    )};

export const KnowledgeBaseDocumentTagsDocument = new TypedDocumentString(`
    query knowledgeBaseDocumentTags($knowledgeBaseId: ID!) {
  knowledgeBaseDocumentTags(knowledgeBaseId: $knowledgeBaseId)
}
    `);

export const useKnowledgeBaseDocumentTagsQuery = <
      TData = KnowledgeBaseDocumentTagsQuery,
      TError = unknown
    >(
      variables: KnowledgeBaseDocumentTagsQueryVariables,
      options?: Omit<UseQueryOptions<KnowledgeBaseDocumentTagsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<KnowledgeBaseDocumentTagsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<KnowledgeBaseDocumentTagsQuery, TError, TData>(
      {
    queryKey: ['knowledgeBaseDocumentTags', variables],
    queryFn: fetcher<KnowledgeBaseDocumentTagsQuery, KnowledgeBaseDocumentTagsQueryVariables>(KnowledgeBaseDocumentTagsDocument, variables),
    ...options
  }
    )};

export const KnowledgeBaseDocumentTagsByDocumentDocument = new TypedDocumentString(`
    query knowledgeBaseDocumentTagsByDocument($knowledgeBaseId: ID!) {
  knowledgeBaseDocumentTagsByDocument(knowledgeBaseId: $knowledgeBaseId) {
    knowledgeBaseDocumentId
    tags
  }
}
    `);

export const useKnowledgeBaseDocumentTagsByDocumentQuery = <
      TData = KnowledgeBaseDocumentTagsByDocumentQuery,
      TError = unknown
    >(
      variables: KnowledgeBaseDocumentTagsByDocumentQueryVariables,
      options?: Omit<UseQueryOptions<KnowledgeBaseDocumentTagsByDocumentQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<KnowledgeBaseDocumentTagsByDocumentQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<KnowledgeBaseDocumentTagsByDocumentQuery, TError, TData>(
      {
    queryKey: ['knowledgeBaseDocumentTagsByDocument', variables],
    queryFn: fetcher<KnowledgeBaseDocumentTagsByDocumentQuery, KnowledgeBaseDocumentTagsByDocumentQueryVariables>(KnowledgeBaseDocumentTagsByDocumentDocument, variables),
    ...options
  }
    )};

export const KnowledgeBaseEmbeddingActiveDocument = new TypedDocumentString(`
    query knowledgeBaseEmbeddingActive($environment: Int!) {
  knowledgeBaseEmbeddingActive(environment: $environment)
}
    `);

export const useKnowledgeBaseEmbeddingActiveQuery = <
      TData = KnowledgeBaseEmbeddingActiveQuery,
      TError = unknown
    >(
      variables: KnowledgeBaseEmbeddingActiveQueryVariables,
      options?: Omit<UseQueryOptions<KnowledgeBaseEmbeddingActiveQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<KnowledgeBaseEmbeddingActiveQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<KnowledgeBaseEmbeddingActiveQuery, TError, TData>(
      {
    queryKey: ['knowledgeBaseEmbeddingActive', variables],
    queryFn: fetcher<KnowledgeBaseEmbeddingActiveQuery, KnowledgeBaseEmbeddingActiveQueryVariables>(KnowledgeBaseEmbeddingActiveDocument, variables),
    ...options
  }
    )};

export const KnowledgeBaseStorageUsageDocument = new TypedDocumentString(`
    query KnowledgeBaseStorageUsage {
  knowledgeBaseStorageUsage {
    limitBytes
    percentage
    unlimited
    usedBytes
  }
}
    `);

export const useKnowledgeBaseStorageUsageQuery = <
      TData = KnowledgeBaseStorageUsageQuery,
      TError = unknown
    >(
      variables?: KnowledgeBaseStorageUsageQueryVariables,
      options?: Omit<UseQueryOptions<KnowledgeBaseStorageUsageQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<KnowledgeBaseStorageUsageQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<KnowledgeBaseStorageUsageQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['KnowledgeBaseStorageUsage'] : ['KnowledgeBaseStorageUsage', variables],
    queryFn: fetcher<KnowledgeBaseStorageUsageQuery, KnowledgeBaseStorageUsageQueryVariables>(KnowledgeBaseStorageUsageDocument, variables),
    ...options
  }
    )};

export const KnowledgeBaseTagsDocument = new TypedDocumentString(`
    query knowledgeBaseTags($environmentId: ID!, $workspaceId: ID!) {
  knowledgeBaseTags(environmentId: $environmentId, workspaceId: $workspaceId) {
    id
    name
  }
}
    `);

export const useKnowledgeBaseTagsQuery = <
      TData = KnowledgeBaseTagsQuery,
      TError = unknown
    >(
      variables: KnowledgeBaseTagsQueryVariables,
      options?: Omit<UseQueryOptions<KnowledgeBaseTagsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<KnowledgeBaseTagsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<KnowledgeBaseTagsQuery, TError, TData>(
      {
    queryKey: ['knowledgeBaseTags', variables],
    queryFn: fetcher<KnowledgeBaseTagsQuery, KnowledgeBaseTagsQueryVariables>(KnowledgeBaseTagsDocument, variables),
    ...options
  }
    )};

export const KnowledgeBaseTagsByKnowledgeBaseDocument = new TypedDocumentString(`
    query knowledgeBaseTagsByKnowledgeBase($environmentId: ID!, $workspaceId: ID!) {
  knowledgeBaseTagsByKnowledgeBase(
    environmentId: $environmentId
    workspaceId: $workspaceId
  ) {
    knowledgeBaseId
    tags {
      id
      name
    }
  }
}
    `);

export const useKnowledgeBaseTagsByKnowledgeBaseQuery = <
      TData = KnowledgeBaseTagsByKnowledgeBaseQuery,
      TError = unknown
    >(
      variables: KnowledgeBaseTagsByKnowledgeBaseQueryVariables,
      options?: Omit<UseQueryOptions<KnowledgeBaseTagsByKnowledgeBaseQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<KnowledgeBaseTagsByKnowledgeBaseQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<KnowledgeBaseTagsByKnowledgeBaseQuery, TError, TData>(
      {
    queryKey: ['knowledgeBaseTagsByKnowledgeBase', variables],
    queryFn: fetcher<KnowledgeBaseTagsByKnowledgeBaseQuery, KnowledgeBaseTagsByKnowledgeBaseQueryVariables>(KnowledgeBaseTagsByKnowledgeBaseDocument, variables),
    ...options
  }
    )};

export const KnowledgeBasesDocument = new TypedDocumentString(`
    query knowledgeBases($environmentId: ID!, $workspaceId: ID!) {
  knowledgeBases(environmentId: $environmentId, workspaceId: $workspaceId) {
    id
    name
    description
    maxChunkSize
    minChunkSizeChars
    overlap
    createdDate
    lastModifiedDate
  }
}
    `);

export const useKnowledgeBasesQuery = <
      TData = KnowledgeBasesQuery,
      TError = unknown
    >(
      variables: KnowledgeBasesQueryVariables,
      options?: Omit<UseQueryOptions<KnowledgeBasesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<KnowledgeBasesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<KnowledgeBasesQuery, TError, TData>(
      {
    queryKey: ['knowledgeBases', variables],
    queryFn: fetcher<KnowledgeBasesQuery, KnowledgeBasesQueryVariables>(KnowledgeBasesDocument, variables),
    ...options
  }
    )};

export const SearchKnowledgeBaseDocument = new TypedDocumentString(`
    query searchKnowledgeBase($id: ID!, $query: String!, $metadataFilters: String) {
  searchKnowledgeBase(id: $id, query: $query, metadataFilters: $metadataFilters) {
    id
    knowledgeBaseDocumentId
    content
    metadata
    score
  }
}
    `);

export const useSearchKnowledgeBaseQuery = <
      TData = SearchKnowledgeBaseQuery,
      TError = unknown
    >(
      variables: SearchKnowledgeBaseQueryVariables,
      options?: Omit<UseQueryOptions<SearchKnowledgeBaseQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<SearchKnowledgeBaseQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<SearchKnowledgeBaseQuery, TError, TData>(
      {
    queryKey: ['searchKnowledgeBase', variables],
    queryFn: fetcher<SearchKnowledgeBaseQuery, SearchKnowledgeBaseQueryVariables>(SearchKnowledgeBaseDocument, variables),
    ...options
  }
    )};

export const UpdateKnowledgeBaseDocument = new TypedDocumentString(`
    mutation updateKnowledgeBase($id: ID!, $knowledgeBase: KnowledgeBaseInput!) {
  updateKnowledgeBase(id: $id, knowledgeBase: $knowledgeBase) {
    id
    name
    description
    maxChunkSize
    minChunkSizeChars
    overlap
  }
}
    `);

export const useUpdateKnowledgeBaseMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateKnowledgeBaseMutation, TError, UpdateKnowledgeBaseMutationVariables, TContext>) => {
    
    return useMutation<UpdateKnowledgeBaseMutation, TError, UpdateKnowledgeBaseMutationVariables, TContext>(
      {
    mutationKey: ['updateKnowledgeBase'],
    mutationFn: (variables?: UpdateKnowledgeBaseMutationVariables) => fetcher<UpdateKnowledgeBaseMutation, UpdateKnowledgeBaseMutationVariables>(UpdateKnowledgeBaseDocument, variables)(),
    ...options
  }
    )};

export const UpdateKnowledgeBaseDocumentChunkDocument = new TypedDocumentString(`
    mutation updateKnowledgeBaseDocumentChunk($id: ID!, $knowledgeBaseDocumentChunk: KnowledgeBaseDocumentChunkInput!) {
  updateKnowledgeBaseDocumentChunk(
    id: $id
    knowledgeBaseDocumentChunk: $knowledgeBaseDocumentChunk
  ) {
    id
    knowledgeBaseDocumentId
    content
    metadata
  }
}
    `);

export const useUpdateKnowledgeBaseDocumentChunkMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateKnowledgeBaseDocumentChunkMutation, TError, UpdateKnowledgeBaseDocumentChunkMutationVariables, TContext>) => {
    
    return useMutation<UpdateKnowledgeBaseDocumentChunkMutation, TError, UpdateKnowledgeBaseDocumentChunkMutationVariables, TContext>(
      {
    mutationKey: ['updateKnowledgeBaseDocumentChunk'],
    mutationFn: (variables?: UpdateKnowledgeBaseDocumentChunkMutationVariables) => fetcher<UpdateKnowledgeBaseDocumentChunkMutation, UpdateKnowledgeBaseDocumentChunkMutationVariables>(UpdateKnowledgeBaseDocumentChunkDocument, variables)(),
    ...options
  }
    )};

export const UpdateKnowledgeBaseDocumentTagsDocument = new TypedDocumentString(`
    mutation updateKnowledgeBaseDocumentTags($input: UpdateKnowledgeBaseDocumentTagsInput!) {
  updateKnowledgeBaseDocumentTags(input: $input)
}
    `);

export const useUpdateKnowledgeBaseDocumentTagsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateKnowledgeBaseDocumentTagsMutation, TError, UpdateKnowledgeBaseDocumentTagsMutationVariables, TContext>) => {
    
    return useMutation<UpdateKnowledgeBaseDocumentTagsMutation, TError, UpdateKnowledgeBaseDocumentTagsMutationVariables, TContext>(
      {
    mutationKey: ['updateKnowledgeBaseDocumentTags'],
    mutationFn: (variables?: UpdateKnowledgeBaseDocumentTagsMutationVariables) => fetcher<UpdateKnowledgeBaseDocumentTagsMutation, UpdateKnowledgeBaseDocumentTagsMutationVariables>(UpdateKnowledgeBaseDocumentTagsDocument, variables)(),
    ...options
  }
    )};

export const UpdateKnowledgeBaseTagsDocument = new TypedDocumentString(`
    mutation updateKnowledgeBaseTags($input: UpdateKnowledgeBaseTagsInput!) {
  updateKnowledgeBaseTags(input: $input)
}
    `);

export const useUpdateKnowledgeBaseTagsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateKnowledgeBaseTagsMutation, TError, UpdateKnowledgeBaseTagsMutationVariables, TContext>) => {
    
    return useMutation<UpdateKnowledgeBaseTagsMutation, TError, UpdateKnowledgeBaseTagsMutationVariables, TContext>(
      {
    mutationKey: ['updateKnowledgeBaseTags'],
    mutationFn: (variables?: UpdateKnowledgeBaseTagsMutationVariables) => fetcher<UpdateKnowledgeBaseTagsMutation, UpdateKnowledgeBaseTagsMutationVariables>(UpdateKnowledgeBaseTagsDocument, variables)(),
    ...options
  }
    )};

export const AutomationSearchDocument = new TypedDocumentString(`
    query automationSearch($query: String!, $limit: Int, $types: [SearchAssetType!], $workspaceId: ID, $environmentId: ID) {
  automationSearch(
    query: $query
    limit: $limit
    types: $types
    workspaceId: $workspaceId
    environmentId: $environmentId
  ) {
    id
    name
    description
    type
    ... on ProjectSearchResult {
      projectWorkflowId
    }
    ... on WorkflowSearchResult {
      projectId
      projectName
      label
    }
    ... on AiAgentSearchResult {
      projectId
      projectName
    }
    ... on DataSyncSearchResult {
      projectId
      projectName
    }
    ... on KnowledgeBaseDocumentSearchResult {
      knowledgeBaseId
    }
  }
}
    `);

export const useAutomationSearchQuery = <
      TData = AutomationSearchQuery,
      TError = unknown
    >(
      variables: AutomationSearchQueryVariables,
      options?: Omit<UseQueryOptions<AutomationSearchQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationSearchQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationSearchQuery, TError, TData>(
      {
    queryKey: ['automationSearch', variables],
    queryFn: fetcher<AutomationSearchQuery, AutomationSearchQueryVariables>(AutomationSearchDocument, variables),
    ...options
  }
    )};

export const CodeWorkflowSourceDocument = new TypedDocumentString(`
    query codeWorkflowSource($projectId: ID!) {
  codeWorkflowSource(projectId: $projectId)
}
    `);

export const useCodeWorkflowSourceQuery = <
      TData = CodeWorkflowSourceQuery,
      TError = unknown
    >(
      variables: CodeWorkflowSourceQueryVariables,
      options?: Omit<UseQueryOptions<CodeWorkflowSourceQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<CodeWorkflowSourceQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<CodeWorkflowSourceQuery, TError, TData>(
      {
    queryKey: ['codeWorkflowSource', variables],
    queryFn: fetcher<CodeWorkflowSourceQuery, CodeWorkflowSourceQueryVariables>(CodeWorkflowSourceDocument, variables),
    ...options
  }
    )};

export const CreateCodeWorkflowDocument = new TypedDocumentString(`
    mutation createCodeWorkflow($workspaceId: ID!, $name: String!, $language: CodeWorkflowLanguage!, $description: String, $categoryId: ID, $tags: [String!]) {
  createCodeWorkflow(
    workspaceId: $workspaceId
    name: $name
    language: $language
    description: $description
    categoryId: $categoryId
    tags: $tags
  )
}
    `);

export const useCreateCodeWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateCodeWorkflowMutation, TError, CreateCodeWorkflowMutationVariables, TContext>) => {
    
    return useMutation<CreateCodeWorkflowMutation, TError, CreateCodeWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['createCodeWorkflow'],
    mutationFn: (variables?: CreateCodeWorkflowMutationVariables) => fetcher<CreateCodeWorkflowMutation, CreateCodeWorkflowMutationVariables>(CreateCodeWorkflowDocument, variables)(),
    ...options
  }
    )};

export const UpdateCodeWorkflowSourceDocument = new TypedDocumentString(`
    mutation updateCodeWorkflowSource($projectId: ID!, $content: String!) {
  updateCodeWorkflowSource(projectId: $projectId, content: $content)
}
    `);

export const useUpdateCodeWorkflowSourceMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateCodeWorkflowSourceMutation, TError, UpdateCodeWorkflowSourceMutationVariables, TContext>) => {
    
    return useMutation<UpdateCodeWorkflowSourceMutation, TError, UpdateCodeWorkflowSourceMutationVariables, TContext>(
      {
    mutationKey: ['updateCodeWorkflowSource'],
    mutationFn: (variables?: UpdateCodeWorkflowSourceMutationVariables) => fetcher<UpdateCodeWorkflowSourceMutation, UpdateCodeWorkflowSourceMutationVariables>(UpdateCodeWorkflowSourceDocument, variables)(),
    ...options
  }
    )};

export const DeleteEmbeddedAiAutoMemoryDocument = new TypedDocumentString(`
    mutation deleteEmbeddedAiAutoMemory($id: ID!, $principalType: AiAutoMemoryPrincipalType!, $principalId: ID!, $environment: Int!) {
  deleteEmbeddedAiAutoMemory(
    id: $id
    principalType: $principalType
    principalId: $principalId
    environment: $environment
  )
}
    `);

export const useDeleteEmbeddedAiAutoMemoryMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteEmbeddedAiAutoMemoryMutation, TError, DeleteEmbeddedAiAutoMemoryMutationVariables, TContext>) => {
    
    return useMutation<DeleteEmbeddedAiAutoMemoryMutation, TError, DeleteEmbeddedAiAutoMemoryMutationVariables, TContext>(
      {
    mutationKey: ['deleteEmbeddedAiAutoMemory'],
    mutationFn: (variables?: DeleteEmbeddedAiAutoMemoryMutationVariables) => fetcher<DeleteEmbeddedAiAutoMemoryMutation, DeleteEmbeddedAiAutoMemoryMutationVariables>(DeleteEmbeddedAiAutoMemoryDocument, variables)(),
    ...options
  }
    )};

export const EmbeddedAiAutoMemoriesDocument = new TypedDocumentString(`
    query embeddedAiAutoMemories($environment: Int!, $connectedUserId: ID) {
  embeddedAiAutoMemories(
    environment: $environment
    connectedUserId: $connectedUserId
  ) {
    id
    name
    title
    description
    content
    environmentId
    version
    createdAt
    updatedAt
    principalType
    principalId
    connectedUser {
      id
      name
      email
      externalId
    }
    integration {
      id
      name
      componentName
    }
    automation {
      id
      name
    }
  }
}
    `);

export const useEmbeddedAiAutoMemoriesQuery = <
      TData = EmbeddedAiAutoMemoriesQuery,
      TError = unknown
    >(
      variables: EmbeddedAiAutoMemoriesQueryVariables,
      options?: Omit<UseQueryOptions<EmbeddedAiAutoMemoriesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EmbeddedAiAutoMemoriesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EmbeddedAiAutoMemoriesQuery, TError, TData>(
      {
    queryKey: ['embeddedAiAutoMemories', variables],
    queryFn: fetcher<EmbeddedAiAutoMemoriesQuery, EmbeddedAiAutoMemoriesQueryVariables>(EmbeddedAiAutoMemoriesDocument, variables),
    ...options
  }
    )};

export const EmbeddedAiAutoMemoryConnectedUsersDocument = new TypedDocumentString(`
    query embeddedAiAutoMemoryConnectedUsers($environment: Int!) {
  embeddedAiAutoMemoryConnectedUsers(environment: $environment) {
    id
    name
    email
    externalId
    memoryCount
  }
}
    `);

export const useEmbeddedAiAutoMemoryConnectedUsersQuery = <
      TData = EmbeddedAiAutoMemoryConnectedUsersQuery,
      TError = unknown
    >(
      variables: EmbeddedAiAutoMemoryConnectedUsersQueryVariables,
      options?: Omit<UseQueryOptions<EmbeddedAiAutoMemoryConnectedUsersQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EmbeddedAiAutoMemoryConnectedUsersQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EmbeddedAiAutoMemoryConnectedUsersQuery, TError, TData>(
      {
    queryKey: ['embeddedAiAutoMemoryConnectedUsers', variables],
    queryFn: fetcher<EmbeddedAiAutoMemoryConnectedUsersQuery, EmbeddedAiAutoMemoryConnectedUsersQueryVariables>(EmbeddedAiAutoMemoryConnectedUsersDocument, variables),
    ...options
  }
    )};

export const UpdateEmbeddedAiAutoMemoryDocument = new TypedDocumentString(`
    mutation updateEmbeddedAiAutoMemory($input: UpdateEmbeddedAiAutoMemoryInput!) {
  updateEmbeddedAiAutoMemory(input: $input) {
    id
    version
  }
}
    `);

export const useUpdateEmbeddedAiAutoMemoryMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateEmbeddedAiAutoMemoryMutation, TError, UpdateEmbeddedAiAutoMemoryMutationVariables, TContext>) => {
    
    return useMutation<UpdateEmbeddedAiAutoMemoryMutation, TError, UpdateEmbeddedAiAutoMemoryMutationVariables, TContext>(
      {
    mutationKey: ['updateEmbeddedAiAutoMemory'],
    mutationFn: (variables?: UpdateEmbeddedAiAutoMemoryMutationVariables) => fetcher<UpdateEmbeddedAiAutoMemoryMutation, UpdateEmbeddedAiAutoMemoryMutationVariables>(UpdateEmbeddedAiAutoMemoryDocument, variables)(),
    ...options
  }
    )};

export const AddEmbeddedUserDocument = new TypedDocumentString(`
    mutation AddEmbeddedUser($userId: ID!, $role: WorkspaceRole!) {
  addEmbeddedUser(userId: $userId, role: $role) {
    id
    userId
    embeddedRole
    customRoleId
    user {
      email
      firstName
      lastName
    }
  }
}
    `);

export const useAddEmbeddedUserMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<AddEmbeddedUserMutation, TError, AddEmbeddedUserMutationVariables, TContext>) => {
    
    return useMutation<AddEmbeddedUserMutation, TError, AddEmbeddedUserMutationVariables, TContext>(
      {
    mutationKey: ['AddEmbeddedUser'],
    mutationFn: (variables?: AddEmbeddedUserMutationVariables) => fetcher<AddEmbeddedUserMutation, AddEmbeddedUserMutationVariables>(AddEmbeddedUserDocument, variables)(),
    ...options
  }
    )};

export const AddEmbeddedUserByEmailDocument = new TypedDocumentString(`
    mutation AddEmbeddedUserByEmail($email: String!, $role: WorkspaceRole!) {
  addEmbeddedUserByEmail(email: $email, role: $role) {
    id
    userId
    embeddedRole
    customRoleId
    user {
      email
      firstName
      lastName
    }
  }
}
    `);

export const useAddEmbeddedUserByEmailMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<AddEmbeddedUserByEmailMutation, TError, AddEmbeddedUserByEmailMutationVariables, TContext>) => {
    
    return useMutation<AddEmbeddedUserByEmailMutation, TError, AddEmbeddedUserByEmailMutationVariables, TContext>(
      {
    mutationKey: ['AddEmbeddedUserByEmail'],
    mutationFn: (variables?: AddEmbeddedUserByEmailMutationVariables) => fetcher<AddEmbeddedUserByEmailMutation, AddEmbeddedUserByEmailMutationVariables>(AddEmbeddedUserByEmailDocument, variables)(),
    ...options
  }
    )};

export const AutomationProjectCategoriesDocument = new TypedDocumentString(`
    query automationProjectCategories {
  automationProjectCategories {
    id
    name
  }
}
    `);

export const useAutomationProjectCategoriesQuery = <
      TData = AutomationProjectCategoriesQuery,
      TError = unknown
    >(
      variables?: AutomationProjectCategoriesQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectCategoriesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectCategoriesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectCategoriesQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['automationProjectCategories'] : ['automationProjectCategories', variables],
    queryFn: fetcher<AutomationProjectCategoriesQuery, AutomationProjectCategoriesQueryVariables>(AutomationProjectCategoriesDocument, variables),
    ...options
  }
    )};

export const AutomationProjectCodeWorkflowSourceDocument = new TypedDocumentString(`
    query automationProjectCodeWorkflowSource($automationProjectId: ID!) {
  automationProjectCodeWorkflowSource(automationProjectId: $automationProjectId) {
    content
    language
  }
}
    `);

export const useAutomationProjectCodeWorkflowSourceQuery = <
      TData = AutomationProjectCodeWorkflowSourceQuery,
      TError = unknown
    >(
      variables: AutomationProjectCodeWorkflowSourceQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectCodeWorkflowSourceQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectCodeWorkflowSourceQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectCodeWorkflowSourceQuery, TError, TData>(
      {
    queryKey: ['automationProjectCodeWorkflowSource', variables],
    queryFn: fetcher<AutomationProjectCodeWorkflowSourceQuery, AutomationProjectCodeWorkflowSourceQueryVariables>(AutomationProjectCodeWorkflowSourceDocument, variables),
    ...options
  }
    )};

export const CreateAutomationProjectCodeWorkflowDocument = new TypedDocumentString(`
    mutation createAutomationProjectCodeWorkflow($name: String!, $language: CodeWorkflowLanguage!, $description: String, $category: String, $tags: [String!], $permissionExpression: String) {
  createAutomationProjectCodeWorkflow(
    name: $name
    language: $language
    description: $description
    category: $category
    tags: $tags
    permissionExpression: $permissionExpression
  )
}
    `);

export const useCreateAutomationProjectCodeWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateAutomationProjectCodeWorkflowMutation, TError, CreateAutomationProjectCodeWorkflowMutationVariables, TContext>) => {
    
    return useMutation<CreateAutomationProjectCodeWorkflowMutation, TError, CreateAutomationProjectCodeWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['createAutomationProjectCodeWorkflow'],
    mutationFn: (variables?: CreateAutomationProjectCodeWorkflowMutationVariables) => fetcher<CreateAutomationProjectCodeWorkflowMutation, CreateAutomationProjectCodeWorkflowMutationVariables>(CreateAutomationProjectCodeWorkflowDocument, variables)(),
    ...options
  }
    )};

export const UpdateAutomationProjectCodeWorkflowSourceDocument = new TypedDocumentString(`
    mutation updateAutomationProjectCodeWorkflowSource($automationProjectId: ID!, $content: String!) {
  updateAutomationProjectCodeWorkflowSource(
    automationProjectId: $automationProjectId
    content: $content
  )
}
    `);

export const useUpdateAutomationProjectCodeWorkflowSourceMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAutomationProjectCodeWorkflowSourceMutation, TError, UpdateAutomationProjectCodeWorkflowSourceMutationVariables, TContext>) => {
    
    return useMutation<UpdateAutomationProjectCodeWorkflowSourceMutation, TError, UpdateAutomationProjectCodeWorkflowSourceMutationVariables, TContext>(
      {
    mutationKey: ['updateAutomationProjectCodeWorkflowSource'],
    mutationFn: (variables?: UpdateAutomationProjectCodeWorkflowSourceMutationVariables) => fetcher<UpdateAutomationProjectCodeWorkflowSourceMutation, UpdateAutomationProjectCodeWorkflowSourceMutationVariables>(UpdateAutomationProjectCodeWorkflowSourceDocument, variables)(),
    ...options
  }
    )};

export const AutomationProjectConfigurationConnectedUsersDocument = new TypedDocumentString(`
    query automationProjectConfigurationConnectedUsers($id: ID!) {
  automationProjectConfigurationConnectedUsers(id: $id) {
    connectedUserId
    externalId
    name
    email
  }
}
    `);

export const useAutomationProjectConfigurationConnectedUsersQuery = <
      TData = AutomationProjectConfigurationConnectedUsersQuery,
      TError = unknown
    >(
      variables: AutomationProjectConfigurationConnectedUsersQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectConfigurationConnectedUsersQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectConfigurationConnectedUsersQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectConfigurationConnectedUsersQuery, TError, TData>(
      {
    queryKey: ['automationProjectConfigurationConnectedUsers', variables],
    queryFn: fetcher<AutomationProjectConfigurationConnectedUsersQuery, AutomationProjectConfigurationConnectedUsersQueryVariables>(AutomationProjectConfigurationConnectedUsersDocument, variables),
    ...options
  }
    )};

export const AutomationProjectConfigurationDeleteImpactDocument = new TypedDocumentString(`
    query automationProjectConfigurationDeleteImpact($id: ID!) {
  automationProjectConfigurationDeleteImpact(id: $id) {
    connectedUserCount
    referenceWorkflowCount
  }
}
    `);

export const useAutomationProjectConfigurationDeleteImpactQuery = <
      TData = AutomationProjectConfigurationDeleteImpactQuery,
      TError = unknown
    >(
      variables: AutomationProjectConfigurationDeleteImpactQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectConfigurationDeleteImpactQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectConfigurationDeleteImpactQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectConfigurationDeleteImpactQuery, TError, TData>(
      {
    queryKey: ['automationProjectConfigurationDeleteImpact', variables],
    queryFn: fetcher<AutomationProjectConfigurationDeleteImpactQuery, AutomationProjectConfigurationDeleteImpactQueryVariables>(AutomationProjectConfigurationDeleteImpactDocument, variables),
    ...options
  }
    )};

export const AutomationProjectConfigurationMoveImpactDocument = new TypedDocumentString(`
    query automationProjectConfigurationMoveImpact($sourceId: ID!, $targetId: ID!, $connectedUserIds: [ID!]!) {
  automationProjectConfigurationMoveImpact(
    sourceId: $sourceId
    targetId: $targetId
    connectedUserIds: $connectedUserIds
  ) {
    workflows {
      workflowUuid
      label
      newRequiredInputs
      newRequiredConnections
      affectedConnectedUserCount
      awaitsConfiguration
    }
    skipped {
      connectedUserId
      reason
      workflowLabels
    }
  }
}
    `);

export const useAutomationProjectConfigurationMoveImpactQuery = <
      TData = AutomationProjectConfigurationMoveImpactQuery,
      TError = unknown
    >(
      variables: AutomationProjectConfigurationMoveImpactQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectConfigurationMoveImpactQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectConfigurationMoveImpactQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectConfigurationMoveImpactQuery, TError, TData>(
      {
    queryKey: ['automationProjectConfigurationMoveImpact', variables],
    queryFn: fetcher<AutomationProjectConfigurationMoveImpactQuery, AutomationProjectConfigurationMoveImpactQueryVariables>(AutomationProjectConfigurationMoveImpactDocument, variables),
    ...options
  }
    )};

export const AutomationProjectConfigurationUpgradeImpactDocument = new TypedDocumentString(`
    query automationProjectConfigurationUpgradeImpact($targetId: ID!, $connectedUserIds: [ID!]!) {
  automationProjectConfigurationUpgradeImpact(
    targetId: $targetId
    connectedUserIds: $connectedUserIds
  ) {
    workflows {
      workflowUuid
      label
      newRequiredInputs
      newRequiredConnections
      affectedConnectedUserCount
      awaitsConfiguration
    }
    skipped {
      connectedUserId
      reason
      workflowLabels
    }
  }
}
    `);

export const useAutomationProjectConfigurationUpgradeImpactQuery = <
      TData = AutomationProjectConfigurationUpgradeImpactQuery,
      TError = unknown
    >(
      variables: AutomationProjectConfigurationUpgradeImpactQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectConfigurationUpgradeImpactQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectConfigurationUpgradeImpactQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectConfigurationUpgradeImpactQuery, TError, TData>(
      {
    queryKey: ['automationProjectConfigurationUpgradeImpact', variables],
    queryFn: fetcher<AutomationProjectConfigurationUpgradeImpactQuery, AutomationProjectConfigurationUpgradeImpactQueryVariables>(AutomationProjectConfigurationUpgradeImpactDocument, variables),
    ...options
  }
    )};

export const AutomationProjectConfigurationVersionImpactDocument = new TypedDocumentString(`
    query automationProjectConfigurationVersionImpact($id: ID!, $projectVersion: Int!) {
  automationProjectConfigurationVersionImpact(
    id: $id
    projectVersion: $projectVersion
  ) {
    workflows {
      workflowUuid
      label
      newRequiredInputs
      newRequiredConnections
      affectedConnectedUserCount
      awaitsConfiguration
    }
  }
}
    `);

export const useAutomationProjectConfigurationVersionImpactQuery = <
      TData = AutomationProjectConfigurationVersionImpactQuery,
      TError = unknown
    >(
      variables: AutomationProjectConfigurationVersionImpactQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectConfigurationVersionImpactQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectConfigurationVersionImpactQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectConfigurationVersionImpactQuery, TError, TData>(
      {
    queryKey: ['automationProjectConfigurationVersionImpact', variables],
    queryFn: fetcher<AutomationProjectConfigurationVersionImpactQuery, AutomationProjectConfigurationVersionImpactQueryVariables>(AutomationProjectConfigurationVersionImpactDocument, variables),
    ...options
  }
    )};

export const AutomationProjectConfigurationWorkflowInputOptionsDocument = new TypedDocumentString(`
    query automationProjectConfigurationWorkflowInputOptions($id: ID!, $workflowUuid: ID!, $projectVersion: Int, $inputName: String!, $propertyName: String!, $connectionId: ID!, $lookupDependsOnValues: Map, $searchText: String) {
  automationProjectConfigurationWorkflowInputOptions(
    id: $id
    workflowUuid: $workflowUuid
    projectVersion: $projectVersion
    inputName: $inputName
    propertyName: $propertyName
    connectionId: $connectionId
    lookupDependsOnValues: $lookupDependsOnValues
    searchText: $searchText
  ) {
    label
    value
    description
  }
}
    `);

export const useAutomationProjectConfigurationWorkflowInputOptionsQuery = <
      TData = AutomationProjectConfigurationWorkflowInputOptionsQuery,
      TError = unknown
    >(
      variables: AutomationProjectConfigurationWorkflowInputOptionsQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectConfigurationWorkflowInputOptionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectConfigurationWorkflowInputOptionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectConfigurationWorkflowInputOptionsQuery, TError, TData>(
      {
    queryKey: ['automationProjectConfigurationWorkflowInputOptions', variables],
    queryFn: fetcher<AutomationProjectConfigurationWorkflowInputOptionsQuery, AutomationProjectConfigurationWorkflowInputOptionsQueryVariables>(AutomationProjectConfigurationWorkflowInputOptionsDocument, variables),
    ...options
  }
    )};

export const AutomationProjectConfigurationWorkflowProvidableValuesDocument = new TypedDocumentString(`
    query automationProjectConfigurationWorkflowProvidableValues($id: ID!, $workflowUuid: ID!, $projectVersion: Int) {
  automationProjectConfigurationWorkflowProvidableValues(
    id: $id
    workflowUuid: $workflowUuid
    projectVersion: $projectVersion
  ) {
    connectionSlots {
      componentName
      title
      required
      providableConnections {
        id
        name
      }
    }
    inputs {
      name
      label
      type
      required
      internalOnly
      componentName
      componentVersion
      groupName
      optionConnections {
        id
        name
      }
    }
    providedConnections
    providedInputs
  }
}
    `);

export const useAutomationProjectConfigurationWorkflowProvidableValuesQuery = <
      TData = AutomationProjectConfigurationWorkflowProvidableValuesQuery,
      TError = unknown
    >(
      variables: AutomationProjectConfigurationWorkflowProvidableValuesQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectConfigurationWorkflowProvidableValuesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectConfigurationWorkflowProvidableValuesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectConfigurationWorkflowProvidableValuesQuery, TError, TData>(
      {
    queryKey: ['automationProjectConfigurationWorkflowProvidableValues', variables],
    queryFn: fetcher<AutomationProjectConfigurationWorkflowProvidableValuesQuery, AutomationProjectConfigurationWorkflowProvidableValuesQueryVariables>(AutomationProjectConfigurationWorkflowProvidableValuesDocument, variables),
    ...options
  }
    )};

export const AutomationProjectConfigurationsDocument = new TypedDocumentString(`
    query automationProjectConfigurations($projectId: ID!, $environmentId: ID) {
  automationProjectConfigurations(
    projectId: $projectId
    environmentId: $environmentId
  ) {
    id
    projectId
    environmentId
    name
    permissionExpression
    connectedUserCount
    projectVersion
    enabled
    automationHubVisible
    lastModifiedDate
    lastExecutionDate
    workflows {
      workflowUuid
      workflowId
      label
      enabled
      lastExecutionDate
      providedConnections
      providedInputs
      awaitedInputLabels
    }
  }
}
    `);

export const useAutomationProjectConfigurationsQuery = <
      TData = AutomationProjectConfigurationsQuery,
      TError = unknown
    >(
      variables: AutomationProjectConfigurationsQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectConfigurationsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectConfigurationsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectConfigurationsQuery, TError, TData>(
      {
    queryKey: ['automationProjectConfigurations', variables],
    queryFn: fetcher<AutomationProjectConfigurationsQuery, AutomationProjectConfigurationsQueryVariables>(AutomationProjectConfigurationsDocument, variables),
    ...options
  }
    )};

export const AutomationProjectTagsDocument = new TypedDocumentString(`
    query automationProjectTags {
  automationProjectTags {
    id
    name
  }
}
    `);

export const useAutomationProjectTagsQuery = <
      TData = AutomationProjectTagsQuery,
      TError = unknown
    >(
      variables?: AutomationProjectTagsQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectTagsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectTagsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectTagsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['automationProjectTags'] : ['automationProjectTags', variables],
    queryFn: fetcher<AutomationProjectTagsQuery, AutomationProjectTagsQueryVariables>(AutomationProjectTagsDocument, variables),
    ...options
  }
    )};

export const AutomationProjectVersionWorkflowChangeDocument = new TypedDocumentString(`
    query automationProjectVersionWorkflowChange($id: ID!, $projectVersion: Int!, $workflowUuid: String!) {
  automationProjectVersionWorkflowChange(
    id: $id
    projectVersion: $projectVersion
    workflowUuid: $workflowUuid
  ) {
    workflowUuid
    label
    changeType
    baseVersion
    version
    oldDefinition
    newDefinition
    changes {
      kind
      target
      name
      type
      label
      parentPath
      valueChanges {
        path
        oldValue
        newValue
      }
    }
  }
}
    `);

export const useAutomationProjectVersionWorkflowChangeQuery = <
      TData = AutomationProjectVersionWorkflowChangeQuery,
      TError = unknown
    >(
      variables: AutomationProjectVersionWorkflowChangeQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectVersionWorkflowChangeQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectVersionWorkflowChangeQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectVersionWorkflowChangeQuery, TError, TData>(
      {
    queryKey: ['automationProjectVersionWorkflowChange', variables],
    queryFn: fetcher<AutomationProjectVersionWorkflowChangeQuery, AutomationProjectVersionWorkflowChangeQueryVariables>(AutomationProjectVersionWorkflowChangeDocument, variables),
    ...options
  }
    )};

export const AutomationProjectVersionWorkflowChangesDocument = new TypedDocumentString(`
    query automationProjectVersionWorkflowChanges($id: ID!, $projectVersion: Int!) {
  automationProjectVersionWorkflowChanges(
    id: $id
    projectVersion: $projectVersion
  ) {
    baseVersion
    version
    workflows {
      workflowUuid
      label
      changeType
      changeCount
    }
  }
}
    `);

export const useAutomationProjectVersionWorkflowChangesQuery = <
      TData = AutomationProjectVersionWorkflowChangesQuery,
      TError = unknown
    >(
      variables: AutomationProjectVersionWorkflowChangesQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectVersionWorkflowChangesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectVersionWorkflowChangesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectVersionWorkflowChangesQuery, TError, TData>(
      {
    queryKey: ['automationProjectVersionWorkflowChanges', variables],
    queryFn: fetcher<AutomationProjectVersionWorkflowChangesQuery, AutomationProjectVersionWorkflowChangesQueryVariables>(AutomationProjectVersionWorkflowChangesDocument, variables),
    ...options
  }
    )};

export const AutomationProjectVersionWorkflowsDocument = new TypedDocumentString(`
    query automationProjectVersionWorkflows($id: ID!, $projectVersion: Int!) {
  automationProjectVersionWorkflows(id: $id, projectVersion: $projectVersion) {
    workflowUuid
    label
  }
}
    `);

export const useAutomationProjectVersionWorkflowsQuery = <
      TData = AutomationProjectVersionWorkflowsQuery,
      TError = unknown
    >(
      variables: AutomationProjectVersionWorkflowsQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectVersionWorkflowsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectVersionWorkflowsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectVersionWorkflowsQuery, TError, TData>(
      {
    queryKey: ['automationProjectVersionWorkflows', variables],
    queryFn: fetcher<AutomationProjectVersionWorkflowsQuery, AutomationProjectVersionWorkflowsQueryVariables>(AutomationProjectVersionWorkflowsDocument, variables),
    ...options
  }
    )};

export const AutomationProjectVersionsDocument = new TypedDocumentString(`
    query automationProjectVersions($id: ID!) {
  automationProjectVersions(id: $id) {
    version
    status
    publishedDate
    description
  }
}
    `);

export const useAutomationProjectVersionsQuery = <
      TData = AutomationProjectVersionsQuery,
      TError = unknown
    >(
      variables: AutomationProjectVersionsQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectVersionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectVersionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectVersionsQuery, TError, TData>(
      {
    queryKey: ['automationProjectVersions', variables],
    queryFn: fetcher<AutomationProjectVersionsQuery, AutomationProjectVersionsQueryVariables>(AutomationProjectVersionsDocument, variables),
    ...options
  }
    )};

export const AutomationProjectWorkflowInputOptionsDocument = new TypedDocumentString(`
    query automationProjectWorkflowInputOptions($projectId: ID!, $environmentId: ID!, $projectVersion: Int!, $workflowUuid: ID!, $inputName: String!, $propertyName: String!, $connectionId: ID!, $lookupDependsOnValues: Map, $searchText: String) {
  automationProjectWorkflowInputOptions(
    projectId: $projectId
    environmentId: $environmentId
    projectVersion: $projectVersion
    workflowUuid: $workflowUuid
    inputName: $inputName
    propertyName: $propertyName
    connectionId: $connectionId
    lookupDependsOnValues: $lookupDependsOnValues
    searchText: $searchText
  ) {
    label
    value
    description
  }
}
    `);

export const useAutomationProjectWorkflowInputOptionsQuery = <
      TData = AutomationProjectWorkflowInputOptionsQuery,
      TError = unknown
    >(
      variables: AutomationProjectWorkflowInputOptionsQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectWorkflowInputOptionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectWorkflowInputOptionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectWorkflowInputOptionsQuery, TError, TData>(
      {
    queryKey: ['automationProjectWorkflowInputOptions', variables],
    queryFn: fetcher<AutomationProjectWorkflowInputOptionsQuery, AutomationProjectWorkflowInputOptionsQueryVariables>(AutomationProjectWorkflowInputOptionsDocument, variables),
    ...options
  }
    )};

export const AutomationProjectWorkflowProvidableValuesDocument = new TypedDocumentString(`
    query automationProjectWorkflowProvidableValues($projectId: ID!, $environmentId: ID!, $projectVersion: Int!, $workflowUuid: ID!) {
  automationProjectWorkflowProvidableValues(
    projectId: $projectId
    environmentId: $environmentId
    projectVersion: $projectVersion
    workflowUuid: $workflowUuid
  ) {
    connectionSlots {
      componentName
      title
      required
      providableConnections {
        id
        name
      }
    }
    inputs {
      name
      label
      type
      required
      internalOnly
      componentName
      componentVersion
      groupName
      optionConnections {
        id
        name
      }
    }
    providedConnections
    providedInputs
  }
}
    `);

export const useAutomationProjectWorkflowProvidableValuesQuery = <
      TData = AutomationProjectWorkflowProvidableValuesQuery,
      TError = unknown
    >(
      variables: AutomationProjectWorkflowProvidableValuesQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectWorkflowProvidableValuesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectWorkflowProvidableValuesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectWorkflowProvidableValuesQuery, TError, TData>(
      {
    queryKey: ['automationProjectWorkflowProvidableValues', variables],
    queryFn: fetcher<AutomationProjectWorkflowProvidableValuesQuery, AutomationProjectWorkflowProvidableValuesQueryVariables>(AutomationProjectWorkflowProvidableValuesDocument, variables),
    ...options
  }
    )};

export const AutomationProjectsDocument = new TypedDocumentString(`
    query automationProjects($environmentId: ID) {
  automationProjects(environmentId: $environmentId) {
    id
    name
    description
    categoryId
    tagIds
    published
    version
    lastPublishedVersion
    permissionExpression
    codeWorkflowProject
    codeWorkflowLanguage
    codeWorkflowDraftPublishable
    configurationCount
    lastPublishedDate
    unpublishedChanges
    workflowTemplates {
      workflowUuid
      workflowId
      label
      description
      permissionExpression
      multipleCopiesAllowed
      referencesAllowed
      lastModifiedDate
      triggers {
        name
        title
        icon
      }
      components {
        name
        title
        icon
      }
    }
  }
}
    `);

export const useAutomationProjectsQuery = <
      TData = AutomationProjectsQuery,
      TError = unknown
    >(
      variables?: AutomationProjectsQueryVariables,
      options?: Omit<UseQueryOptions<AutomationProjectsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AutomationProjectsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AutomationProjectsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['automationProjects'] : ['automationProjects', variables],
    queryFn: fetcher<AutomationProjectsQuery, AutomationProjectsQueryVariables>(AutomationProjectsDocument, variables),
    ...options
  }
    )};

export const CreateAutomationProjectDocument = new TypedDocumentString(`
    mutation createAutomationProject($name: String!, $description: String, $category: String, $tags: [String!], $permissionExpression: String) {
  createAutomationProject(
    name: $name
    description: $description
    category: $category
    tags: $tags
    permissionExpression: $permissionExpression
  )
}
    `);

export const useCreateAutomationProjectMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateAutomationProjectMutation, TError, CreateAutomationProjectMutationVariables, TContext>) => {
    
    return useMutation<CreateAutomationProjectMutation, TError, CreateAutomationProjectMutationVariables, TContext>(
      {
    mutationKey: ['createAutomationProject'],
    mutationFn: (variables?: CreateAutomationProjectMutationVariables) => fetcher<CreateAutomationProjectMutation, CreateAutomationProjectMutationVariables>(CreateAutomationProjectDocument, variables)(),
    ...options
  }
    )};

export const UpdateAutomationProjectDocument = new TypedDocumentString(`
    mutation updateAutomationProject($id: ID!, $name: String!, $description: String, $category: String, $tags: [String!], $permissionExpression: String) {
  updateAutomationProject(
    id: $id
    name: $name
    description: $description
    category: $category
    tags: $tags
    permissionExpression: $permissionExpression
  )
}
    `);

export const useUpdateAutomationProjectMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAutomationProjectMutation, TError, UpdateAutomationProjectMutationVariables, TContext>) => {
    
    return useMutation<UpdateAutomationProjectMutation, TError, UpdateAutomationProjectMutationVariables, TContext>(
      {
    mutationKey: ['updateAutomationProject'],
    mutationFn: (variables?: UpdateAutomationProjectMutationVariables) => fetcher<UpdateAutomationProjectMutation, UpdateAutomationProjectMutationVariables>(UpdateAutomationProjectDocument, variables)(),
    ...options
  }
    )};

export const DeleteAutomationProjectDocument = new TypedDocumentString(`
    mutation deleteAutomationProject($id: ID!) {
  deleteAutomationProject(id: $id)
}
    `);

export const useDeleteAutomationProjectMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAutomationProjectMutation, TError, DeleteAutomationProjectMutationVariables, TContext>) => {
    
    return useMutation<DeleteAutomationProjectMutation, TError, DeleteAutomationProjectMutationVariables, TContext>(
      {
    mutationKey: ['deleteAutomationProject'],
    mutationFn: (variables?: DeleteAutomationProjectMutationVariables) => fetcher<DeleteAutomationProjectMutation, DeleteAutomationProjectMutationVariables>(DeleteAutomationProjectDocument, variables)(),
    ...options
  }
    )};

export const CreateAutomationProjectWorkflowDocument = new TypedDocumentString(`
    mutation createAutomationProjectWorkflow($projectId: ID!, $definition: String, $permissionExpression: String) {
  createAutomationProjectWorkflow(
    projectId: $projectId
    definition: $definition
    permissionExpression: $permissionExpression
  )
}
    `);

export const useCreateAutomationProjectWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateAutomationProjectWorkflowMutation, TError, CreateAutomationProjectWorkflowMutationVariables, TContext>) => {
    
    return useMutation<CreateAutomationProjectWorkflowMutation, TError, CreateAutomationProjectWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['createAutomationProjectWorkflow'],
    mutationFn: (variables?: CreateAutomationProjectWorkflowMutationVariables) => fetcher<CreateAutomationProjectWorkflowMutation, CreateAutomationProjectWorkflowMutationVariables>(CreateAutomationProjectWorkflowDocument, variables)(),
    ...options
  }
    )};

export const UpdateAutomationProjectWorkflowDocument = new TypedDocumentString(`
    mutation updateAutomationProjectWorkflow($workflowUuid: ID!, $label: String!, $description: String) {
  updateAutomationProjectWorkflow(
    workflowUuid: $workflowUuid
    label: $label
    description: $description
  )
}
    `);

export const useUpdateAutomationProjectWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAutomationProjectWorkflowMutation, TError, UpdateAutomationProjectWorkflowMutationVariables, TContext>) => {
    
    return useMutation<UpdateAutomationProjectWorkflowMutation, TError, UpdateAutomationProjectWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['updateAutomationProjectWorkflow'],
    mutationFn: (variables?: UpdateAutomationProjectWorkflowMutationVariables) => fetcher<UpdateAutomationProjectWorkflowMutation, UpdateAutomationProjectWorkflowMutationVariables>(UpdateAutomationProjectWorkflowDocument, variables)(),
    ...options
  }
    )};

export const UpdateAutomationProjectWorkflowMultipleCopiesAllowedDocument = new TypedDocumentString(`
    mutation updateAutomationProjectWorkflowMultipleCopiesAllowed($workflowUuid: ID!, $multipleCopiesAllowed: Boolean!) {
  updateAutomationProjectWorkflowMultipleCopiesAllowed(
    workflowUuid: $workflowUuid
    multipleCopiesAllowed: $multipleCopiesAllowed
  )
}
    `);

export const useUpdateAutomationProjectWorkflowMultipleCopiesAllowedMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAutomationProjectWorkflowMultipleCopiesAllowedMutation, TError, UpdateAutomationProjectWorkflowMultipleCopiesAllowedMutationVariables, TContext>) => {
    
    return useMutation<UpdateAutomationProjectWorkflowMultipleCopiesAllowedMutation, TError, UpdateAutomationProjectWorkflowMultipleCopiesAllowedMutationVariables, TContext>(
      {
    mutationKey: ['updateAutomationProjectWorkflowMultipleCopiesAllowed'],
    mutationFn: (variables?: UpdateAutomationProjectWorkflowMultipleCopiesAllowedMutationVariables) => fetcher<UpdateAutomationProjectWorkflowMultipleCopiesAllowedMutation, UpdateAutomationProjectWorkflowMultipleCopiesAllowedMutationVariables>(UpdateAutomationProjectWorkflowMultipleCopiesAllowedDocument, variables)(),
    ...options
  }
    )};

export const UpdateAutomationProjectWorkflowReferencesAllowedDocument = new TypedDocumentString(`
    mutation updateAutomationProjectWorkflowReferencesAllowed($workflowUuid: ID!, $referencesAllowed: Boolean!) {
  updateAutomationProjectWorkflowReferencesAllowed(
    workflowUuid: $workflowUuid
    referencesAllowed: $referencesAllowed
  )
}
    `);

export const useUpdateAutomationProjectWorkflowReferencesAllowedMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAutomationProjectWorkflowReferencesAllowedMutation, TError, UpdateAutomationProjectWorkflowReferencesAllowedMutationVariables, TContext>) => {
    
    return useMutation<UpdateAutomationProjectWorkflowReferencesAllowedMutation, TError, UpdateAutomationProjectWorkflowReferencesAllowedMutationVariables, TContext>(
      {
    mutationKey: ['updateAutomationProjectWorkflowReferencesAllowed'],
    mutationFn: (variables?: UpdateAutomationProjectWorkflowReferencesAllowedMutationVariables) => fetcher<UpdateAutomationProjectWorkflowReferencesAllowedMutation, UpdateAutomationProjectWorkflowReferencesAllowedMutationVariables>(UpdateAutomationProjectWorkflowReferencesAllowedDocument, variables)(),
    ...options
  }
    )};

export const UpdateAutomationProjectWorkflowPermissionExpressionDocument = new TypedDocumentString(`
    mutation updateAutomationProjectWorkflowPermissionExpression($workflowUuid: ID!, $permissionExpression: String) {
  updateAutomationProjectWorkflowPermissionExpression(
    workflowUuid: $workflowUuid
    permissionExpression: $permissionExpression
  )
}
    `);

export const useUpdateAutomationProjectWorkflowPermissionExpressionMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAutomationProjectWorkflowPermissionExpressionMutation, TError, UpdateAutomationProjectWorkflowPermissionExpressionMutationVariables, TContext>) => {
    
    return useMutation<UpdateAutomationProjectWorkflowPermissionExpressionMutation, TError, UpdateAutomationProjectWorkflowPermissionExpressionMutationVariables, TContext>(
      {
    mutationKey: ['updateAutomationProjectWorkflowPermissionExpression'],
    mutationFn: (variables?: UpdateAutomationProjectWorkflowPermissionExpressionMutationVariables) => fetcher<UpdateAutomationProjectWorkflowPermissionExpressionMutation, UpdateAutomationProjectWorkflowPermissionExpressionMutationVariables>(UpdateAutomationProjectWorkflowPermissionExpressionDocument, variables)(),
    ...options
  }
    )};

export const DeleteAutomationProjectWorkflowDocument = new TypedDocumentString(`
    mutation deleteAutomationProjectWorkflow($workflowUuid: ID!) {
  deleteAutomationProjectWorkflow(workflowUuid: $workflowUuid)
}
    `);

export const useDeleteAutomationProjectWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAutomationProjectWorkflowMutation, TError, DeleteAutomationProjectWorkflowMutationVariables, TContext>) => {
    
    return useMutation<DeleteAutomationProjectWorkflowMutation, TError, DeleteAutomationProjectWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['deleteAutomationProjectWorkflow'],
    mutationFn: (variables?: DeleteAutomationProjectWorkflowMutationVariables) => fetcher<DeleteAutomationProjectWorkflowMutation, DeleteAutomationProjectWorkflowMutationVariables>(DeleteAutomationProjectWorkflowDocument, variables)(),
    ...options
  }
    )};

export const PublishAutomationProjectDocument = new TypedDocumentString(`
    mutation publishAutomationProject($id: ID!, $description: String) {
  publishAutomationProject(id: $id, description: $description)
}
    `);

export const usePublishAutomationProjectMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<PublishAutomationProjectMutation, TError, PublishAutomationProjectMutationVariables, TContext>) => {
    
    return useMutation<PublishAutomationProjectMutation, TError, PublishAutomationProjectMutationVariables, TContext>(
      {
    mutationKey: ['publishAutomationProject'],
    mutationFn: (variables?: PublishAutomationProjectMutationVariables) => fetcher<PublishAutomationProjectMutation, PublishAutomationProjectMutationVariables>(PublishAutomationProjectDocument, variables)(),
    ...options
  }
    )};

export const ChangeAutomationProjectConfigurationConnectedUserVersionDocument = new TypedDocumentString(`
    mutation changeAutomationProjectConfigurationConnectedUserVersion($sourceId: ID!, $connectedUserId: ID!, $projectVersion: Int!, $targetId: ID, $workflowInputs: [ConfigurationMoveWorkflowInputs!]) {
  changeAutomationProjectConfigurationConnectedUserVersion(
    sourceId: $sourceId
    connectedUserId: $connectedUserId
    projectVersion: $projectVersion
    targetId: $targetId
    workflowInputs: $workflowInputs
  ) {
    movedConnectedUserIds
    needsAttentionConnectedUserIds
    skipped {
      connectedUserId
      reason
      workflowLabels
    }
  }
}
    `);

export const useChangeAutomationProjectConfigurationConnectedUserVersionMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<ChangeAutomationProjectConfigurationConnectedUserVersionMutation, TError, ChangeAutomationProjectConfigurationConnectedUserVersionMutationVariables, TContext>) => {
    
    return useMutation<ChangeAutomationProjectConfigurationConnectedUserVersionMutation, TError, ChangeAutomationProjectConfigurationConnectedUserVersionMutationVariables, TContext>(
      {
    mutationKey: ['changeAutomationProjectConfigurationConnectedUserVersion'],
    mutationFn: (variables?: ChangeAutomationProjectConfigurationConnectedUserVersionMutationVariables) => fetcher<ChangeAutomationProjectConfigurationConnectedUserVersionMutation, ChangeAutomationProjectConfigurationConnectedUserVersionMutationVariables>(ChangeAutomationProjectConfigurationConnectedUserVersionDocument, variables)(),
    ...options
  }
    )};

export const ConnectedUserCatalogWorkflowCopiesDocument = new TypedDocumentString(`
    query connectedUserCatalogWorkflowCopies($automationUuids: [ID!]!, $environmentId: ID!) {
  connectedUserCatalogWorkflowCopies(
    automationUuids: $automationUuids
    environmentId: $environmentId
  ) {
    copiedFromWorkflowUuid
    workflowUuid
    externalUserId
    connectedUserName
    connectedUserEmail
    enabled
  }
}
    `);

export const useConnectedUserCatalogWorkflowCopiesQuery = <
      TData = ConnectedUserCatalogWorkflowCopiesQuery,
      TError = unknown
    >(
      variables: ConnectedUserCatalogWorkflowCopiesQueryVariables,
      options?: Omit<UseQueryOptions<ConnectedUserCatalogWorkflowCopiesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ConnectedUserCatalogWorkflowCopiesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ConnectedUserCatalogWorkflowCopiesQuery, TError, TData>(
      {
    queryKey: ['connectedUserCatalogWorkflowCopies', variables],
    queryFn: fetcher<ConnectedUserCatalogWorkflowCopiesQuery, ConnectedUserCatalogWorkflowCopiesQueryVariables>(ConnectedUserCatalogWorkflowCopiesDocument, variables),
    ...options
  }
    )};

export const ConnectedUserCodeWorkflowReferencesDocument = new TypedDocumentString(`
    query connectedUserCodeWorkflowReferences($automationUuids: [ID!]!, $environmentId: ID!) {
  connectedUserCodeWorkflowReferences(
    automationUuids: $automationUuids
    environmentId: $environmentId
  ) {
    automationUuid
    externalUserId
    environment
    enabled
    dangling
    danglingReason
  }
}
    `);

export const useConnectedUserCodeWorkflowReferencesQuery = <
      TData = ConnectedUserCodeWorkflowReferencesQuery,
      TError = unknown
    >(
      variables: ConnectedUserCodeWorkflowReferencesQueryVariables,
      options?: Omit<UseQueryOptions<ConnectedUserCodeWorkflowReferencesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ConnectedUserCodeWorkflowReferencesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ConnectedUserCodeWorkflowReferencesQuery, TError, TData>(
      {
    queryKey: ['connectedUserCodeWorkflowReferences', variables],
    queryFn: fetcher<ConnectedUserCodeWorkflowReferencesQuery, ConnectedUserCodeWorkflowReferencesQueryVariables>(ConnectedUserCodeWorkflowReferencesDocument, variables),
    ...options
  }
    )};

export const ConnectedUserMcpServersDocument = new TypedDocumentString(`
    query connectedUserMcpServers($connectedUserId: ID!) {
  connectedUserMcpServers(connectedUserId: $connectedUserId) {
    id
    name
    enabled
    environmentId
    lastModifiedDate
    tools {
      id
      componentName
      componentVersion
      integrationInstanceId
      name
      enabled
    }
    workflows {
      id
      integrationInstanceId
      componentName
      integrationVersion
      workflowId
      name
      description
      enabled
      lastExecutionDate
    }
    automations {
      id
      connectedUserProjectWorkflowId
      automationName
      workflowUuid
      name
      description
      enabled
      available
      lastExecutionDate
    }
  }
}
    `);

export const useConnectedUserMcpServersQuery = <
      TData = ConnectedUserMcpServersQuery,
      TError = unknown
    >(
      variables: ConnectedUserMcpServersQueryVariables,
      options?: Omit<UseQueryOptions<ConnectedUserMcpServersQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ConnectedUserMcpServersQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ConnectedUserMcpServersQuery, TError, TData>(
      {
    queryKey: ['connectedUserMcpServers', variables],
    queryFn: fetcher<ConnectedUserMcpServersQuery, ConnectedUserMcpServersQueryVariables>(ConnectedUserMcpServersDocument, variables),
    ...options
  }
    )};

export const ConnectedUserProjectWorkflowReferenceValuesDocument = new TypedDocumentString(`
    query connectedUserProjectWorkflowReferenceValues($id: ID!) {
  connectedUserProjectWorkflowReferenceValues(id: $id) {
    connections {
      componentName
      connectionId
    }
    inputs
  }
}
    `);

export const useConnectedUserProjectWorkflowReferenceValuesQuery = <
      TData = ConnectedUserProjectWorkflowReferenceValuesQuery,
      TError = unknown
    >(
      variables: ConnectedUserProjectWorkflowReferenceValuesQueryVariables,
      options?: Omit<UseQueryOptions<ConnectedUserProjectWorkflowReferenceValuesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ConnectedUserProjectWorkflowReferenceValuesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ConnectedUserProjectWorkflowReferenceValuesQuery, TError, TData>(
      {
    queryKey: ['connectedUserProjectWorkflowReferenceValues', variables],
    queryFn: fetcher<ConnectedUserProjectWorkflowReferenceValuesQuery, ConnectedUserProjectWorkflowReferenceValuesQueryVariables>(ConnectedUserProjectWorkflowReferenceValuesDocument, variables),
    ...options
  }
    )};

export const ConnectedUserProjectsDocument = new TypedDocumentString(`
    query connectedUserProjects($connectedUserId: ID, $environmentId: ID) {
  connectedUserProjects(
    connectedUserId: $connectedUserId
    environmentId: $environmentId
  ) {
    id
    connectedUser {
      id
      environmentId
      externalId
    }
    connectedUserProjectWorkflows {
      id
      attentionReason
      automationUuid
      connectedUserId
      copiedFromWorkflowUuid
      enabled
      lastExecutionDate
      projectId
      provisionedBy
      staticWebhookUrl
      toolOnly
      workflowUuid
      workflowVersion
      workflow {
        id
        label
        triggers {
          name
          type
          parameters
        }
      }
    }
    automationProjectConfigurations {
      projectId
      configurationId
      configurationName
      configurationProjectVersion
      configurationEnabled
      enabled
    }
    environmentId
    lastExecutionDate
    projectId
    projectVersion
  }
}
    `);

export const useConnectedUserProjectsQuery = <
      TData = ConnectedUserProjectsQuery,
      TError = unknown
    >(
      variables?: ConnectedUserProjectsQueryVariables,
      options?: Omit<UseQueryOptions<ConnectedUserProjectsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ConnectedUserProjectsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ConnectedUserProjectsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['connectedUserProjects'] : ['connectedUserProjects', variables],
    queryFn: fetcher<ConnectedUserProjectsQuery, ConnectedUserProjectsQueryVariables>(ConnectedUserProjectsDocument, variables),
    ...options
  }
    )};

export const ConnectedUserTriggerSubscriptionsDocument = new TypedDocumentString(`
    query connectedUserTriggerSubscriptions($connectedUserId: ID!) {
  connectedUserTriggerSubscriptions(connectedUserId: $connectedUserId) {
    componentName
    componentVersion
    createdDate
    errorCode
    errorMessage
    externalId
    id
    lastDeliveryError
    lastDeliveryStatus
    lastEventDate
    name
    staticWebhookUrl
    status
    triggerName
    webhookUrl
  }
}
    `);

export const useConnectedUserTriggerSubscriptionsQuery = <
      TData = ConnectedUserTriggerSubscriptionsQuery,
      TError = unknown
    >(
      variables: ConnectedUserTriggerSubscriptionsQueryVariables,
      options?: Omit<UseQueryOptions<ConnectedUserTriggerSubscriptionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ConnectedUserTriggerSubscriptionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ConnectedUserTriggerSubscriptionsQuery, TError, TData>(
      {
    queryKey: ['connectedUserTriggerSubscriptions', variables],
    queryFn: fetcher<ConnectedUserTriggerSubscriptionsQuery, ConnectedUserTriggerSubscriptionsQueryVariables>(ConnectedUserTriggerSubscriptionsDocument, variables),
    ...options
  }
    )};

export const CreateAutomationProjectConfigurationDocument = new TypedDocumentString(`
    mutation createAutomationProjectConfiguration($projectId: ID!, $environmentId: ID!, $name: String!, $permissionExpression: String, $projectVersion: Int!, $enabled: Boolean!, $automationHubVisible: Boolean!) {
  createAutomationProjectConfiguration(
    projectId: $projectId
    environmentId: $environmentId
    name: $name
    permissionExpression: $permissionExpression
    projectVersion: $projectVersion
    enabled: $enabled
    automationHubVisible: $automationHubVisible
  )
}
    `);

export const useCreateAutomationProjectConfigurationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateAutomationProjectConfigurationMutation, TError, CreateAutomationProjectConfigurationMutationVariables, TContext>) => {
    
    return useMutation<CreateAutomationProjectConfigurationMutation, TError, CreateAutomationProjectConfigurationMutationVariables, TContext>(
      {
    mutationKey: ['createAutomationProjectConfiguration'],
    mutationFn: (variables?: CreateAutomationProjectConfigurationMutationVariables) => fetcher<CreateAutomationProjectConfigurationMutation, CreateAutomationProjectConfigurationMutationVariables>(CreateAutomationProjectConfigurationDocument, variables)(),
    ...options
  }
    )};

export const CreateEmbeddedApiKeyDocument = new TypedDocumentString(`
    mutation CreateEmbeddedApiKey($input: CreateEmbeddedApiKeyInput!) {
  createEmbeddedApiKey(input: $input)
}
    `);

export const useCreateEmbeddedApiKeyMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateEmbeddedApiKeyMutation, TError, CreateEmbeddedApiKeyMutationVariables, TContext>) => {
    
    return useMutation<CreateEmbeddedApiKeyMutation, TError, CreateEmbeddedApiKeyMutationVariables, TContext>(
      {
    mutationKey: ['CreateEmbeddedApiKey'],
    mutationFn: (variables?: CreateEmbeddedApiKeyMutationVariables) => fetcher<CreateEmbeddedApiKeyMutation, CreateEmbeddedApiKeyMutationVariables>(CreateEmbeddedApiKeyDocument, variables)(),
    ...options
  }
    )};

export const CreateEmbeddedMcpComponentDocument = new TypedDocumentString(`
    mutation createEmbeddedMcpComponent($input: EmbeddedMcpComponentWithToolsInput!, $integrationId: ID!) {
  createEmbeddedMcpComponent(input: $input, integrationId: $integrationId) {
    id
    componentName
    componentVersion
    title
    mcpServerId
    connectionId
    createdBy
    createdDate
    integrationId
    lastModifiedBy
    lastModifiedDate
    version
  }
}
    `);

export const useCreateEmbeddedMcpComponentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateEmbeddedMcpComponentMutation, TError, CreateEmbeddedMcpComponentMutationVariables, TContext>) => {
    
    return useMutation<CreateEmbeddedMcpComponentMutation, TError, CreateEmbeddedMcpComponentMutationVariables, TContext>(
      {
    mutationKey: ['createEmbeddedMcpComponent'],
    mutationFn: (variables?: CreateEmbeddedMcpComponentMutationVariables) => fetcher<CreateEmbeddedMcpComponentMutation, CreateEmbeddedMcpComponentMutationVariables>(CreateEmbeddedMcpComponentDocument, variables)(),
    ...options
  }
    )};

export const CreateEmbeddedMcpServerDocument = new TypedDocumentString(`
    mutation createEmbeddedMcpServer($input: CreateEmbeddedMcpServerInput!) {
  createEmbeddedMcpServer(input: $input) {
    enabled
    environmentId
    id
    name
    type
  }
}
    `);

export const useCreateEmbeddedMcpServerMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateEmbeddedMcpServerMutation, TError, CreateEmbeddedMcpServerMutationVariables, TContext>) => {
    
    return useMutation<CreateEmbeddedMcpServerMutation, TError, CreateEmbeddedMcpServerMutationVariables, TContext>(
      {
    mutationKey: ['createEmbeddedMcpServer'],
    mutationFn: (variables?: CreateEmbeddedMcpServerMutationVariables) => fetcher<CreateEmbeddedMcpServerMutation, CreateEmbeddedMcpServerMutationVariables>(CreateEmbeddedMcpServerDocument, variables)(),
    ...options
  }
    )};

export const CreateMcpAutomationProjectConfigurationDocument = new TypedDocumentString(`
    mutation createMcpAutomationProjectConfiguration($input: CreateMcpAutomationProjectConfigurationInput!) {
  createMcpAutomationProjectConfiguration(input: $input) {
    id
    mcpServerId
    automationProjectConfigurationId
    automationProjectConfigurationName
    automationProjectConfigurationEnabled
    projectId
    projectVersion
    workflows {
      id
      workflowUuid
      label
      parameters
      enabled
      available
    }
  }
}
    `);

export const useCreateMcpAutomationProjectConfigurationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateMcpAutomationProjectConfigurationMutation, TError, CreateMcpAutomationProjectConfigurationMutationVariables, TContext>) => {
    
    return useMutation<CreateMcpAutomationProjectConfigurationMutation, TError, CreateMcpAutomationProjectConfigurationMutationVariables, TContext>(
      {
    mutationKey: ['createMcpAutomationProjectConfiguration'],
    mutationFn: (variables?: CreateMcpAutomationProjectConfigurationMutationVariables) => fetcher<CreateMcpAutomationProjectConfigurationMutation, CreateMcpAutomationProjectConfigurationMutationVariables>(CreateMcpAutomationProjectConfigurationDocument, variables)(),
    ...options
  }
    )};

export const CreateMcpIntegrationInstanceConfigurationDocument = new TypedDocumentString(`
    mutation createMcpIntegrationInstanceConfiguration($input: CreateMcpIntegrationInstanceConfigurationInput!) {
  createMcpIntegrationInstanceConfiguration(input: $input) {
    id
    integrationInstanceConfigurationId
    mcpServerId
  }
}
    `);

export const useCreateMcpIntegrationInstanceConfigurationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateMcpIntegrationInstanceConfigurationMutation, TError, CreateMcpIntegrationInstanceConfigurationMutationVariables, TContext>) => {
    
    return useMutation<CreateMcpIntegrationInstanceConfigurationMutation, TError, CreateMcpIntegrationInstanceConfigurationMutationVariables, TContext>(
      {
    mutationKey: ['createMcpIntegrationInstanceConfiguration'],
    mutationFn: (variables?: CreateMcpIntegrationInstanceConfigurationMutationVariables) => fetcher<CreateMcpIntegrationInstanceConfigurationMutation, CreateMcpIntegrationInstanceConfigurationMutationVariables>(CreateMcpIntegrationInstanceConfigurationDocument, variables)(),
    ...options
  }
    )};

export const DeleteAutomationProjectConfigurationDocument = new TypedDocumentString(`
    mutation deleteAutomationProjectConfiguration($id: ID!) {
  deleteAutomationProjectConfiguration(id: $id)
}
    `);

export const useDeleteAutomationProjectConfigurationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteAutomationProjectConfigurationMutation, TError, DeleteAutomationProjectConfigurationMutationVariables, TContext>) => {
    
    return useMutation<DeleteAutomationProjectConfigurationMutation, TError, DeleteAutomationProjectConfigurationMutationVariables, TContext>(
      {
    mutationKey: ['deleteAutomationProjectConfiguration'],
    mutationFn: (variables?: DeleteAutomationProjectConfigurationMutationVariables) => fetcher<DeleteAutomationProjectConfigurationMutation, DeleteAutomationProjectConfigurationMutationVariables>(DeleteAutomationProjectConfigurationDocument, variables)(),
    ...options
  }
    )};

export const DeleteConnectedUserMcpServerDocument = new TypedDocumentString(`
    mutation deleteConnectedUserMcpServer($connectedUserId: ID!, $mcpServerId: ID!) {
  deleteConnectedUserMcpServer(
    connectedUserId: $connectedUserId
    mcpServerId: $mcpServerId
  )
}
    `);

export const useDeleteConnectedUserMcpServerMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteConnectedUserMcpServerMutation, TError, DeleteConnectedUserMcpServerMutationVariables, TContext>) => {
    
    return useMutation<DeleteConnectedUserMcpServerMutation, TError, DeleteConnectedUserMcpServerMutationVariables, TContext>(
      {
    mutationKey: ['deleteConnectedUserMcpServer'],
    mutationFn: (variables?: DeleteConnectedUserMcpServerMutationVariables) => fetcher<DeleteConnectedUserMcpServerMutation, DeleteConnectedUserMcpServerMutationVariables>(DeleteConnectedUserMcpServerDocument, variables)(),
    ...options
  }
    )};

export const DeleteConnectedUserProjectWorkflowDocument = new TypedDocumentString(`
    mutation deleteConnectedUserProjectWorkflow($id: ID!) {
  deleteConnectedUserProjectWorkflow(id: $id)
}
    `);

export const useDeleteConnectedUserProjectWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteConnectedUserProjectWorkflowMutation, TError, DeleteConnectedUserProjectWorkflowMutationVariables, TContext>) => {
    
    return useMutation<DeleteConnectedUserProjectWorkflowMutation, TError, DeleteConnectedUserProjectWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['deleteConnectedUserProjectWorkflow'],
    mutationFn: (variables?: DeleteConnectedUserProjectWorkflowMutationVariables) => fetcher<DeleteConnectedUserProjectWorkflowMutation, DeleteConnectedUserProjectWorkflowMutationVariables>(DeleteConnectedUserProjectWorkflowDocument, variables)(),
    ...options
  }
    )};

export const DeleteEmbeddedApiKeyDocument = new TypedDocumentString(`
    mutation DeleteEmbeddedApiKey($id: ID!) {
  deleteEmbeddedApiKey(id: $id)
}
    `);

export const useDeleteEmbeddedApiKeyMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteEmbeddedApiKeyMutation, TError, DeleteEmbeddedApiKeyMutationVariables, TContext>) => {
    
    return useMutation<DeleteEmbeddedApiKeyMutation, TError, DeleteEmbeddedApiKeyMutationVariables, TContext>(
      {
    mutationKey: ['DeleteEmbeddedApiKey'],
    mutationFn: (variables?: DeleteEmbeddedApiKeyMutationVariables) => fetcher<DeleteEmbeddedApiKeyMutation, DeleteEmbeddedApiKeyMutationVariables>(DeleteEmbeddedApiKeyDocument, variables)(),
    ...options
  }
    )};

export const DeleteEmbeddedMcpComponentDocument = new TypedDocumentString(`
    mutation deleteEmbeddedMcpComponent($id: ID!) {
  deleteEmbeddedMcpComponent(id: $id)
}
    `);

export const useDeleteEmbeddedMcpComponentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteEmbeddedMcpComponentMutation, TError, DeleteEmbeddedMcpComponentMutationVariables, TContext>) => {
    
    return useMutation<DeleteEmbeddedMcpComponentMutation, TError, DeleteEmbeddedMcpComponentMutationVariables, TContext>(
      {
    mutationKey: ['deleteEmbeddedMcpComponent'],
    mutationFn: (variables?: DeleteEmbeddedMcpComponentMutationVariables) => fetcher<DeleteEmbeddedMcpComponentMutation, DeleteEmbeddedMcpComponentMutationVariables>(DeleteEmbeddedMcpComponentDocument, variables)(),
    ...options
  }
    )};

export const DeleteEmbeddedMcpServerDocument = new TypedDocumentString(`
    mutation deleteEmbeddedMcpServer($mcpServerId: ID!) {
  deleteEmbeddedMcpServer(mcpServerId: $mcpServerId)
}
    `);

export const useDeleteEmbeddedMcpServerMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteEmbeddedMcpServerMutation, TError, DeleteEmbeddedMcpServerMutationVariables, TContext>) => {
    
    return useMutation<DeleteEmbeddedMcpServerMutation, TError, DeleteEmbeddedMcpServerMutationVariables, TContext>(
      {
    mutationKey: ['deleteEmbeddedMcpServer'],
    mutationFn: (variables?: DeleteEmbeddedMcpServerMutationVariables) => fetcher<DeleteEmbeddedMcpServerMutation, DeleteEmbeddedMcpServerMutationVariables>(DeleteEmbeddedMcpServerDocument, variables)(),
    ...options
  }
    )};

export const DeleteEmbeddedMcpToolDocument = new TypedDocumentString(`
    mutation deleteEmbeddedMcpTool($id: ID!) {
  deleteEmbeddedMcpTool(id: $id)
}
    `);

export const useDeleteEmbeddedMcpToolMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteEmbeddedMcpToolMutation, TError, DeleteEmbeddedMcpToolMutationVariables, TContext>) => {
    
    return useMutation<DeleteEmbeddedMcpToolMutation, TError, DeleteEmbeddedMcpToolMutationVariables, TContext>(
      {
    mutationKey: ['deleteEmbeddedMcpTool'],
    mutationFn: (variables?: DeleteEmbeddedMcpToolMutationVariables) => fetcher<DeleteEmbeddedMcpToolMutation, DeleteEmbeddedMcpToolMutationVariables>(DeleteEmbeddedMcpToolDocument, variables)(),
    ...options
  }
    )};

export const DeleteMcpAutomationProjectConfigurationDocument = new TypedDocumentString(`
    mutation deleteMcpAutomationProjectConfiguration($id: ID!) {
  deleteMcpAutomationProjectConfiguration(id: $id)
}
    `);

export const useDeleteMcpAutomationProjectConfigurationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteMcpAutomationProjectConfigurationMutation, TError, DeleteMcpAutomationProjectConfigurationMutationVariables, TContext>) => {
    
    return useMutation<DeleteMcpAutomationProjectConfigurationMutation, TError, DeleteMcpAutomationProjectConfigurationMutationVariables, TContext>(
      {
    mutationKey: ['deleteMcpAutomationProjectConfiguration'],
    mutationFn: (variables?: DeleteMcpAutomationProjectConfigurationMutationVariables) => fetcher<DeleteMcpAutomationProjectConfigurationMutation, DeleteMcpAutomationProjectConfigurationMutationVariables>(DeleteMcpAutomationProjectConfigurationDocument, variables)(),
    ...options
  }
    )};

export const DeleteMcpAutomationProjectConfigurationWorkflowDocument = new TypedDocumentString(`
    mutation deleteMcpAutomationProjectConfigurationWorkflow($id: ID!) {
  deleteMcpAutomationProjectConfigurationWorkflow(id: $id)
}
    `);

export const useDeleteMcpAutomationProjectConfigurationWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteMcpAutomationProjectConfigurationWorkflowMutation, TError, DeleteMcpAutomationProjectConfigurationWorkflowMutationVariables, TContext>) => {
    
    return useMutation<DeleteMcpAutomationProjectConfigurationWorkflowMutation, TError, DeleteMcpAutomationProjectConfigurationWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['deleteMcpAutomationProjectConfigurationWorkflow'],
    mutationFn: (variables?: DeleteMcpAutomationProjectConfigurationWorkflowMutationVariables) => fetcher<DeleteMcpAutomationProjectConfigurationWorkflowMutation, DeleteMcpAutomationProjectConfigurationWorkflowMutationVariables>(DeleteMcpAutomationProjectConfigurationWorkflowDocument, variables)(),
    ...options
  }
    )};

export const DeleteMcpIntegrationInstanceConfigurationDocument = new TypedDocumentString(`
    mutation deleteMcpIntegrationInstanceConfiguration($id: ID!) {
  deleteMcpIntegrationInstanceConfiguration(id: $id)
}
    `);

export const useDeleteMcpIntegrationInstanceConfigurationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteMcpIntegrationInstanceConfigurationMutation, TError, DeleteMcpIntegrationInstanceConfigurationMutationVariables, TContext>) => {
    
    return useMutation<DeleteMcpIntegrationInstanceConfigurationMutation, TError, DeleteMcpIntegrationInstanceConfigurationMutationVariables, TContext>(
      {
    mutationKey: ['deleteMcpIntegrationInstanceConfiguration'],
    mutationFn: (variables?: DeleteMcpIntegrationInstanceConfigurationMutationVariables) => fetcher<DeleteMcpIntegrationInstanceConfigurationMutation, DeleteMcpIntegrationInstanceConfigurationMutationVariables>(DeleteMcpIntegrationInstanceConfigurationDocument, variables)(),
    ...options
  }
    )};

export const DeleteMcpIntegrationInstanceConfigurationWorkflowDocument = new TypedDocumentString(`
    mutation deleteMcpIntegrationInstanceConfigurationWorkflow($id: ID!) {
  deleteMcpIntegrationInstanceConfigurationWorkflow(id: $id)
}
    `);

export const useDeleteMcpIntegrationInstanceConfigurationWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteMcpIntegrationInstanceConfigurationWorkflowMutation, TError, DeleteMcpIntegrationInstanceConfigurationWorkflowMutationVariables, TContext>) => {
    
    return useMutation<DeleteMcpIntegrationInstanceConfigurationWorkflowMutation, TError, DeleteMcpIntegrationInstanceConfigurationWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['deleteMcpIntegrationInstanceConfigurationWorkflow'],
    mutationFn: (variables?: DeleteMcpIntegrationInstanceConfigurationWorkflowMutationVariables) => fetcher<DeleteMcpIntegrationInstanceConfigurationWorkflowMutation, DeleteMcpIntegrationInstanceConfigurationWorkflowMutationVariables>(DeleteMcpIntegrationInstanceConfigurationWorkflowDocument, variables)(),
    ...options
  }
    )};

export const DeleteTriggerSubscriptionDocument = new TypedDocumentString(`
    mutation deleteTriggerSubscription($id: ID!) {
  deleteTriggerSubscription(id: $id)
}
    `);

export const useDeleteTriggerSubscriptionMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteTriggerSubscriptionMutation, TError, DeleteTriggerSubscriptionMutationVariables, TContext>) => {
    
    return useMutation<DeleteTriggerSubscriptionMutation, TError, DeleteTriggerSubscriptionMutationVariables, TContext>(
      {
    mutationKey: ['deleteTriggerSubscription'],
    mutationFn: (variables?: DeleteTriggerSubscriptionMutationVariables) => fetcher<DeleteTriggerSubscriptionMutation, DeleteTriggerSubscriptionMutationVariables>(DeleteTriggerSubscriptionDocument, variables)(),
    ...options
  }
    )};

export const DuplicateAutomationProjectDocument = new TypedDocumentString(`
    mutation duplicateAutomationProject($id: ID!) {
  duplicateAutomationProject(id: $id)
}
    `);

export const useDuplicateAutomationProjectMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DuplicateAutomationProjectMutation, TError, DuplicateAutomationProjectMutationVariables, TContext>) => {
    
    return useMutation<DuplicateAutomationProjectMutation, TError, DuplicateAutomationProjectMutationVariables, TContext>(
      {
    mutationKey: ['duplicateAutomationProject'],
    mutationFn: (variables?: DuplicateAutomationProjectMutationVariables) => fetcher<DuplicateAutomationProjectMutation, DuplicateAutomationProjectMutationVariables>(DuplicateAutomationProjectDocument, variables)(),
    ...options
  }
    )};

export const DuplicateAutomationProjectWorkflowDocument = new TypedDocumentString(`
    mutation duplicateAutomationProjectWorkflow($workflowUuid: ID!) {
  duplicateAutomationProjectWorkflow(workflowUuid: $workflowUuid)
}
    `);

export const useDuplicateAutomationProjectWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DuplicateAutomationProjectWorkflowMutation, TError, DuplicateAutomationProjectWorkflowMutationVariables, TContext>) => {
    
    return useMutation<DuplicateAutomationProjectWorkflowMutation, TError, DuplicateAutomationProjectWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['duplicateAutomationProjectWorkflow'],
    mutationFn: (variables?: DuplicateAutomationProjectWorkflowMutationVariables) => fetcher<DuplicateAutomationProjectWorkflowMutation, DuplicateAutomationProjectWorkflowMutationVariables>(DuplicateAutomationProjectWorkflowDocument, variables)(),
    ...options
  }
    )};

export const EmbeddedApiKeysDocument = new TypedDocumentString(`
    query EmbeddedApiKeys($environmentId: ID!) {
  embeddedApiKeys(environmentId: $environmentId) {
    id
    name
    secretKey
    lastUsedDate
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
  }
}
    `);

export const useEmbeddedApiKeysQuery = <
      TData = EmbeddedApiKeysQuery,
      TError = unknown
    >(
      variables: EmbeddedApiKeysQueryVariables,
      options?: Omit<UseQueryOptions<EmbeddedApiKeysQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EmbeddedApiKeysQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EmbeddedApiKeysQuery, TError, TData>(
      {
    queryKey: ['EmbeddedApiKeys', variables],
    queryFn: fetcher<EmbeddedApiKeysQuery, EmbeddedApiKeysQueryVariables>(EmbeddedApiKeysDocument, variables),
    ...options
  }
    )};

export const EmbeddedGettingStartedDocument = new TypedDocumentString(`
    query embeddedGettingStarted {
  embeddedGettingStarted {
    apiBaseUrl
    apiKeyCreated
    completed
    componentName
    componentVersion
    firstCallMade
    integrationConfigurationCreated
    integrationConfigurationEnabled
    integrationCreated
    integrationHasWorkflows
    integrationId
    integrationInstanceConfigurationId
    integrationPublished
    lastFailedCall {
      createdDate
      errorMessage
      status
    }
    testUserAdded
    testUserConnected
    testUserExternalId
    testUserId
  }
}
    `);

export const useEmbeddedGettingStartedQuery = <
      TData = EmbeddedGettingStartedQuery,
      TError = unknown
    >(
      variables?: EmbeddedGettingStartedQueryVariables,
      options?: Omit<UseQueryOptions<EmbeddedGettingStartedQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EmbeddedGettingStartedQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EmbeddedGettingStartedQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['embeddedGettingStarted'] : ['embeddedGettingStarted', variables],
    queryFn: fetcher<EmbeddedGettingStartedQuery, EmbeddedGettingStartedQueryVariables>(EmbeddedGettingStartedDocument, variables),
    ...options
  }
    )};

export const EmbeddedGettingStartedCompletedDocument = new TypedDocumentString(`
    query embeddedGettingStartedCompleted {
  embeddedGettingStartedCompleted
}
    `);

export const useEmbeddedGettingStartedCompletedQuery = <
      TData = EmbeddedGettingStartedCompletedQuery,
      TError = unknown
    >(
      variables?: EmbeddedGettingStartedCompletedQueryVariables,
      options?: Omit<UseQueryOptions<EmbeddedGettingStartedCompletedQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EmbeddedGettingStartedCompletedQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EmbeddedGettingStartedCompletedQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['embeddedGettingStartedCompleted'] : ['embeddedGettingStartedCompleted', variables],
    queryFn: fetcher<EmbeddedGettingStartedCompletedQuery, EmbeddedGettingStartedCompletedQueryVariables>(EmbeddedGettingStartedCompletedDocument, variables),
    ...options
  }
    )};

export const EmbeddedMcpComponentsByServerIdDocument = new TypedDocumentString(`
    query embeddedMcpComponentsByServerId($mcpServerId: ID!) {
  embeddedMcpComponentsByServerId(mcpServerId: $mcpServerId) {
    id
    componentName
    componentVersion
    title
    connectionId
    integrationId
    lastModifiedDate
    mcpServerId
    mcpTools {
      id
      enabled
      mcpComponentId
      name
      parameters
      title
      version
    }
    version
  }
}
    `);

export const useEmbeddedMcpComponentsByServerIdQuery = <
      TData = EmbeddedMcpComponentsByServerIdQuery,
      TError = unknown
    >(
      variables: EmbeddedMcpComponentsByServerIdQueryVariables,
      options?: Omit<UseQueryOptions<EmbeddedMcpComponentsByServerIdQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EmbeddedMcpComponentsByServerIdQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EmbeddedMcpComponentsByServerIdQuery, TError, TData>(
      {
    queryKey: ['embeddedMcpComponentsByServerId', variables],
    queryFn: fetcher<EmbeddedMcpComponentsByServerIdQuery, EmbeddedMcpComponentsByServerIdQueryVariables>(EmbeddedMcpComponentsByServerIdDocument, variables),
    ...options
  }
    )};

export const EmbeddedMcpServerTagsDocument = new TypedDocumentString(`
    query embeddedMcpServerTags {
  embeddedMcpServerTags {
    id
    name
  }
}
    `);

export const useEmbeddedMcpServerTagsQuery = <
      TData = EmbeddedMcpServerTagsQuery,
      TError = unknown
    >(
      variables?: EmbeddedMcpServerTagsQueryVariables,
      options?: Omit<UseQueryOptions<EmbeddedMcpServerTagsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EmbeddedMcpServerTagsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EmbeddedMcpServerTagsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['embeddedMcpServerTags'] : ['embeddedMcpServerTags', variables],
    queryFn: fetcher<EmbeddedMcpServerTagsQuery, EmbeddedMcpServerTagsQueryVariables>(EmbeddedMcpServerTagsDocument, variables),
    ...options
  }
    )};

export const EmbeddedMcpServersDocument = new TypedDocumentString(`
    query embeddedMcpServers {
  embeddedMcpServers {
    id
    enabled
    environmentId
    lastModifiedDate
    mcpComponents {
      componentName
      componentVersion
      connectionId
      id
      lastModifiedDate
      mcpServerId
      title
      mcpTools {
        id
        mcpComponentId
        name
        title
        parameters
      }
    }
    name
    tags {
      id
      name
    }
    type
    url
  }
}
    `);

export const useEmbeddedMcpServersQuery = <
      TData = EmbeddedMcpServersQuery,
      TError = unknown
    >(
      variables?: EmbeddedMcpServersQueryVariables,
      options?: Omit<UseQueryOptions<EmbeddedMcpServersQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EmbeddedMcpServersQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EmbeddedMcpServersQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['embeddedMcpServers'] : ['embeddedMcpServers', variables],
    queryFn: fetcher<EmbeddedMcpServersQuery, EmbeddedMcpServersQueryVariables>(EmbeddedMcpServersDocument, variables),
    ...options
  }
    )};

export const EmbeddedMcpToolsByComponentIdDocument = new TypedDocumentString(`
    query embeddedMcpToolsByComponentId($mcpComponentId: ID!) {
  embeddedMcpToolsByComponentId(mcpComponentId: $mcpComponentId) {
    id
    enabled
    name
    title
    mcpComponentId
    parameters
    version
  }
}
    `);

export const useEmbeddedMcpToolsByComponentIdQuery = <
      TData = EmbeddedMcpToolsByComponentIdQuery,
      TError = unknown
    >(
      variables: EmbeddedMcpToolsByComponentIdQueryVariables,
      options?: Omit<UseQueryOptions<EmbeddedMcpToolsByComponentIdQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EmbeddedMcpToolsByComponentIdQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EmbeddedMcpToolsByComponentIdQuery, TError, TData>(
      {
    queryKey: ['embeddedMcpToolsByComponentId', variables],
    queryFn: fetcher<EmbeddedMcpToolsByComponentIdQuery, EmbeddedMcpToolsByComponentIdQueryVariables>(EmbeddedMcpToolsByComponentIdDocument, variables),
    ...options
  }
    )};

export const EmbeddedUsersDocument = new TypedDocumentString(`
    query EmbeddedUsers {
  embeddedUsers {
    id
    userId
    embeddedRole
    customRoleId
    inherited
    user {
      email
      firstName
      lastName
    }
    createdDate
    environment
  }
}
    `);

export const useEmbeddedUsersQuery = <
      TData = EmbeddedUsersQuery,
      TError = unknown
    >(
      variables?: EmbeddedUsersQueryVariables,
      options?: Omit<UseQueryOptions<EmbeddedUsersQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EmbeddedUsersQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EmbeddedUsersQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['EmbeddedUsers'] : ['EmbeddedUsers', variables],
    queryFn: fetcher<EmbeddedUsersQuery, EmbeddedUsersQueryVariables>(EmbeddedUsersDocument, variables),
    ...options
  }
    )};

export const EnableAutomationProjectConfigurationDocument = new TypedDocumentString(`
    mutation enableAutomationProjectConfiguration($id: ID!, $enable: Boolean!) {
  enableAutomationProjectConfiguration(id: $id, enable: $enable)
}
    `);

export const useEnableAutomationProjectConfigurationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<EnableAutomationProjectConfigurationMutation, TError, EnableAutomationProjectConfigurationMutationVariables, TContext>) => {
    
    return useMutation<EnableAutomationProjectConfigurationMutation, TError, EnableAutomationProjectConfigurationMutationVariables, TContext>(
      {
    mutationKey: ['enableAutomationProjectConfiguration'],
    mutationFn: (variables?: EnableAutomationProjectConfigurationMutationVariables) => fetcher<EnableAutomationProjectConfigurationMutation, EnableAutomationProjectConfigurationMutationVariables>(EnableAutomationProjectConfigurationDocument, variables)(),
    ...options
  }
    )};

export const EnableAutomationProjectConfigurationWorkflowDocument = new TypedDocumentString(`
    mutation enableAutomationProjectConfigurationWorkflow($id: ID!, $workflowUuid: ID!, $enable: Boolean!) {
  enableAutomationProjectConfigurationWorkflow(
    id: $id
    workflowUuid: $workflowUuid
    enable: $enable
  )
}
    `);

export const useEnableAutomationProjectConfigurationWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<EnableAutomationProjectConfigurationWorkflowMutation, TError, EnableAutomationProjectConfigurationWorkflowMutationVariables, TContext>) => {
    
    return useMutation<EnableAutomationProjectConfigurationWorkflowMutation, TError, EnableAutomationProjectConfigurationWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['enableAutomationProjectConfigurationWorkflow'],
    mutationFn: (variables?: EnableAutomationProjectConfigurationWorkflowMutationVariables) => fetcher<EnableAutomationProjectConfigurationWorkflowMutation, EnableAutomationProjectConfigurationWorkflowMutationVariables>(EnableAutomationProjectConfigurationWorkflowDocument, variables)(),
    ...options
  }
    )};

export const EnableConnectedUserAutomationProjectConfigurationDocument = new TypedDocumentString(`
    mutation enableConnectedUserAutomationProjectConfiguration($connectedUserId: ID!, $projectId: ID!, $enable: Boolean!) {
  enableConnectedUserAutomationProjectConfiguration(
    connectedUserId: $connectedUserId
    projectId: $projectId
    enable: $enable
  )
}
    `);

export const useEnableConnectedUserAutomationProjectConfigurationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<EnableConnectedUserAutomationProjectConfigurationMutation, TError, EnableConnectedUserAutomationProjectConfigurationMutationVariables, TContext>) => {
    
    return useMutation<EnableConnectedUserAutomationProjectConfigurationMutation, TError, EnableConnectedUserAutomationProjectConfigurationMutationVariables, TContext>(
      {
    mutationKey: ['enableConnectedUserAutomationProjectConfiguration'],
    mutationFn: (variables?: EnableConnectedUserAutomationProjectConfigurationMutationVariables) => fetcher<EnableConnectedUserAutomationProjectConfigurationMutation, EnableConnectedUserAutomationProjectConfigurationMutationVariables>(EnableConnectedUserAutomationProjectConfigurationDocument, variables)(),
    ...options
  }
    )};

export const EnableConnectedUserMcpAutomationDocument = new TypedDocumentString(`
    mutation enableConnectedUserMcpAutomation($connectedUserId: ID!, $id: ID!, $enable: Boolean!) {
  enableConnectedUserMcpAutomation(
    connectedUserId: $connectedUserId
    id: $id
    enable: $enable
  ) {
    id
    enabled
  }
}
    `);

export const useEnableConnectedUserMcpAutomationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<EnableConnectedUserMcpAutomationMutation, TError, EnableConnectedUserMcpAutomationMutationVariables, TContext>) => {
    
    return useMutation<EnableConnectedUserMcpAutomationMutation, TError, EnableConnectedUserMcpAutomationMutationVariables, TContext>(
      {
    mutationKey: ['enableConnectedUserMcpAutomation'],
    mutationFn: (variables?: EnableConnectedUserMcpAutomationMutationVariables) => fetcher<EnableConnectedUserMcpAutomationMutation, EnableConnectedUserMcpAutomationMutationVariables>(EnableConnectedUserMcpAutomationDocument, variables)(),
    ...options
  }
    )};

export const EnableConnectedUserMcpServerDocument = new TypedDocumentString(`
    mutation enableConnectedUserMcpServer($connectedUserId: ID!, $mcpServerId: ID!, $enable: Boolean!) {
  enableConnectedUserMcpServer(
    connectedUserId: $connectedUserId
    mcpServerId: $mcpServerId
    enable: $enable
  )
}
    `);

export const useEnableConnectedUserMcpServerMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<EnableConnectedUserMcpServerMutation, TError, EnableConnectedUserMcpServerMutationVariables, TContext>) => {
    
    return useMutation<EnableConnectedUserMcpServerMutation, TError, EnableConnectedUserMcpServerMutationVariables, TContext>(
      {
    mutationKey: ['enableConnectedUserMcpServer'],
    mutationFn: (variables?: EnableConnectedUserMcpServerMutationVariables) => fetcher<EnableConnectedUserMcpServerMutation, EnableConnectedUserMcpServerMutationVariables>(EnableConnectedUserMcpServerDocument, variables)(),
    ...options
  }
    )};

export const EnableConnectedUserMcpToolDocument = new TypedDocumentString(`
    mutation enableConnectedUserMcpTool($id: ID!, $enable: Boolean!) {
  enableConnectedUserMcpTool(id: $id, enable: $enable)
}
    `);

export const useEnableConnectedUserMcpToolMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<EnableConnectedUserMcpToolMutation, TError, EnableConnectedUserMcpToolMutationVariables, TContext>) => {
    
    return useMutation<EnableConnectedUserMcpToolMutation, TError, EnableConnectedUserMcpToolMutationVariables, TContext>(
      {
    mutationKey: ['enableConnectedUserMcpTool'],
    mutationFn: (variables?: EnableConnectedUserMcpToolMutationVariables) => fetcher<EnableConnectedUserMcpToolMutation, EnableConnectedUserMcpToolMutationVariables>(EnableConnectedUserMcpToolDocument, variables)(),
    ...options
  }
    )};

export const EnableConnectedUserMcpWorkflowDocument = new TypedDocumentString(`
    mutation enableConnectedUserMcpWorkflow($id: ID!, $enable: Boolean!) {
  enableConnectedUserMcpWorkflow(id: $id, enable: $enable)
}
    `);

export const useEnableConnectedUserMcpWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<EnableConnectedUserMcpWorkflowMutation, TError, EnableConnectedUserMcpWorkflowMutationVariables, TContext>) => {
    
    return useMutation<EnableConnectedUserMcpWorkflowMutation, TError, EnableConnectedUserMcpWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['enableConnectedUserMcpWorkflow'],
    mutationFn: (variables?: EnableConnectedUserMcpWorkflowMutationVariables) => fetcher<EnableConnectedUserMcpWorkflowMutation, EnableConnectedUserMcpWorkflowMutationVariables>(EnableConnectedUserMcpWorkflowDocument, variables)(),
    ...options
  }
    )};

export const EnableConnectedUserProjectWorkflowDocument = new TypedDocumentString(`
    mutation enableConnectedUserProjectWorkflow($id: ID!, $enable: Boolean!) {
  enableConnectedUserProjectWorkflow(id: $id, enable: $enable)
}
    `);

export const useEnableConnectedUserProjectWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<EnableConnectedUserProjectWorkflowMutation, TError, EnableConnectedUserProjectWorkflowMutationVariables, TContext>) => {
    
    return useMutation<EnableConnectedUserProjectWorkflowMutation, TError, EnableConnectedUserProjectWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['enableConnectedUserProjectWorkflow'],
    mutationFn: (variables?: EnableConnectedUserProjectWorkflowMutationVariables) => fetcher<EnableConnectedUserProjectWorkflowMutation, EnableConnectedUserProjectWorkflowMutationVariables>(EnableConnectedUserProjectWorkflowDocument, variables)(),
    ...options
  }
    )};

export const EnableTriggerSubscriptionDocument = new TypedDocumentString(`
    mutation enableTriggerSubscription($id: ID!, $enable: Boolean!) {
  enableTriggerSubscription(id: $id, enable: $enable)
}
    `);

export const useEnableTriggerSubscriptionMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<EnableTriggerSubscriptionMutation, TError, EnableTriggerSubscriptionMutationVariables, TContext>) => {
    
    return useMutation<EnableTriggerSubscriptionMutation, TError, EnableTriggerSubscriptionMutationVariables, TContext>(
      {
    mutationKey: ['enableTriggerSubscription'],
    mutationFn: (variables?: EnableTriggerSubscriptionMutationVariables) => fetcher<EnableTriggerSubscriptionMutation, EnableTriggerSubscriptionMutationVariables>(EnableTriggerSubscriptionDocument, variables)(),
    ...options
  }
    )};

export const IntegrationConnectionWorkflowsDocument = new TypedDocumentString(`
    query IntegrationConnectionWorkflows($connectionId: ID!) {
  integrationConnectionWorkflows(connectionId: $connectionId) {
    id
    parentId
    parentName
    parentType
    parentVersion
    usage
    workflowId
    workflowName
    workflowUuid
  }
}
    `);

export const useIntegrationConnectionWorkflowsQuery = <
      TData = IntegrationConnectionWorkflowsQuery,
      TError = unknown
    >(
      variables: IntegrationConnectionWorkflowsQueryVariables,
      options?: Omit<UseQueryOptions<IntegrationConnectionWorkflowsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<IntegrationConnectionWorkflowsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<IntegrationConnectionWorkflowsQuery, TError, TData>(
      {
    queryKey: ['IntegrationConnectionWorkflows', variables],
    queryFn: fetcher<IntegrationConnectionWorkflowsQuery, IntegrationConnectionWorkflowsQueryVariables>(IntegrationConnectionWorkflowsDocument, variables),
    ...options
  }
    )};

export const IntegrationVersionWorkflowChangeDocument = new TypedDocumentString(`
    query integrationVersionWorkflowChange($integrationId: ID!, $integrationVersion: Int!, $workflowUuid: String!) {
  integrationVersionWorkflowChange(
    integrationId: $integrationId
    integrationVersion: $integrationVersion
    workflowUuid: $workflowUuid
  ) {
    workflowUuid
    label
    changeType
    baseVersion
    version
    oldDefinition
    newDefinition
    changes {
      kind
      target
      name
      type
      label
      parentPath
      valueChanges {
        path
        oldValue
        newValue
      }
    }
  }
}
    `);

export const useIntegrationVersionWorkflowChangeQuery = <
      TData = IntegrationVersionWorkflowChangeQuery,
      TError = unknown
    >(
      variables: IntegrationVersionWorkflowChangeQueryVariables,
      options?: Omit<UseQueryOptions<IntegrationVersionWorkflowChangeQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<IntegrationVersionWorkflowChangeQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<IntegrationVersionWorkflowChangeQuery, TError, TData>(
      {
    queryKey: ['integrationVersionWorkflowChange', variables],
    queryFn: fetcher<IntegrationVersionWorkflowChangeQuery, IntegrationVersionWorkflowChangeQueryVariables>(IntegrationVersionWorkflowChangeDocument, variables),
    ...options
  }
    )};

export const IntegrationVersionWorkflowChangesDocument = new TypedDocumentString(`
    query integrationVersionWorkflowChanges($integrationId: ID!, $integrationVersion: Int!) {
  integrationVersionWorkflowChanges(
    integrationId: $integrationId
    integrationVersion: $integrationVersion
  ) {
    baseVersion
    version
    workflows {
      workflowUuid
      label
      changeType
      changeCount
    }
  }
}
    `);

export const useIntegrationVersionWorkflowChangesQuery = <
      TData = IntegrationVersionWorkflowChangesQuery,
      TError = unknown
    >(
      variables: IntegrationVersionWorkflowChangesQueryVariables,
      options?: Omit<UseQueryOptions<IntegrationVersionWorkflowChangesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<IntegrationVersionWorkflowChangesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<IntegrationVersionWorkflowChangesQuery, TError, TData>(
      {
    queryKey: ['integrationVersionWorkflowChanges', variables],
    queryFn: fetcher<IntegrationVersionWorkflowChangesQuery, IntegrationVersionWorkflowChangesQueryVariables>(IntegrationVersionWorkflowChangesDocument, variables),
    ...options
  }
    )};

export const IntegrationWorkflowsDocument = new TypedDocumentString(`
    query integrationWorkflows {
  integrationWorkflows {
    id
    label
    description
    integrationWorkflowId
    workflowUuid
    workflowTaskComponentNames
    workflowTriggerComponentNames
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
  }
}
    `);

export const useIntegrationWorkflowsQuery = <
      TData = IntegrationWorkflowsQuery,
      TError = unknown
    >(
      variables?: IntegrationWorkflowsQueryVariables,
      options?: Omit<UseQueryOptions<IntegrationWorkflowsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<IntegrationWorkflowsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<IntegrationWorkflowsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['integrationWorkflows'] : ['integrationWorkflows', variables],
    queryFn: fetcher<IntegrationWorkflowsQuery, IntegrationWorkflowsQueryVariables>(IntegrationWorkflowsDocument, variables),
    ...options
  }
    )};

export const IntegrationWorkflowsByIntegrationIdDocument = new TypedDocumentString(`
    query integrationWorkflowsByIntegrationId($integrationId: ID!) {
  integrationWorkflowsByIntegrationId(integrationId: $integrationId) {
    id
    label
    description
    integrationWorkflowId
    workflowUuid
    permissionExpression
    workflowTaskComponentNames
    workflowTriggerComponentNames
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
  }
}
    `);

export const useIntegrationWorkflowsByIntegrationIdQuery = <
      TData = IntegrationWorkflowsByIntegrationIdQuery,
      TError = unknown
    >(
      variables: IntegrationWorkflowsByIntegrationIdQueryVariables,
      options?: Omit<UseQueryOptions<IntegrationWorkflowsByIntegrationIdQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<IntegrationWorkflowsByIntegrationIdQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<IntegrationWorkflowsByIntegrationIdQuery, TError, TData>(
      {
    queryKey: ['integrationWorkflowsByIntegrationId', variables],
    queryFn: fetcher<IntegrationWorkflowsByIntegrationIdQuery, IntegrationWorkflowsByIntegrationIdQueryVariables>(IntegrationWorkflowsByIntegrationIdDocument, variables),
    ...options
  }
    )};

export const McpAutomationProjectConfigurationToolWorkflowUuidsDocument = new TypedDocumentString(`
    query mcpAutomationProjectConfigurationToolWorkflowUuids($automationProjectConfigurationId: ID!) {
  mcpAutomationProjectConfigurationToolWorkflowUuids(
    automationProjectConfigurationId: $automationProjectConfigurationId
  )
}
    `);

export const useMcpAutomationProjectConfigurationToolWorkflowUuidsQuery = <
      TData = McpAutomationProjectConfigurationToolWorkflowUuidsQuery,
      TError = unknown
    >(
      variables: McpAutomationProjectConfigurationToolWorkflowUuidsQueryVariables,
      options?: Omit<UseQueryOptions<McpAutomationProjectConfigurationToolWorkflowUuidsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<McpAutomationProjectConfigurationToolWorkflowUuidsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<McpAutomationProjectConfigurationToolWorkflowUuidsQuery, TError, TData>(
      {
    queryKey: ['mcpAutomationProjectConfigurationToolWorkflowUuids', variables],
    queryFn: fetcher<McpAutomationProjectConfigurationToolWorkflowUuidsQuery, McpAutomationProjectConfigurationToolWorkflowUuidsQueryVariables>(McpAutomationProjectConfigurationToolWorkflowUuidsDocument, variables),
    ...options
  }
    )};

export const McpAutomationProjectConfigurationWorkflowPropertiesDocument = new TypedDocumentString(`
    query mcpAutomationProjectConfigurationWorkflowProperties($mcpAutomationProjectConfigurationWorkflowId: ID!) {
  mcpAutomationProjectConfigurationWorkflowProperties(
    mcpAutomationProjectConfigurationWorkflowId: $mcpAutomationProjectConfigurationWorkflowId
  ) {
    advancedOption
    description
    displayCondition
    expressionEnabled
    hidden
    name
    required
    type
    ... on StringProperty {
      controlType
      defaultValue
      label
      maxLength
      minLength
      placeholder
      regex
    }
    ... on IntegerProperty {
      controlType
      integerDefaultValue: defaultValue
      label
      placeholder
    }
    ... on NumberProperty {
      controlType
      label
      numberDefaultValue: defaultValue
      placeholder
    }
    ... on BooleanProperty {
      booleanDefaultValue: defaultValue
      controlType
      label
      placeholder
    }
    ... on ArrayProperty {
      arrayDefaultValue: defaultValue
      controlType
      label
      placeholder
    }
    ... on ObjectProperty {
      controlType
      label
      objectDefaultValue: defaultValue
      placeholder
    }
  }
}
    `);

export const useMcpAutomationProjectConfigurationWorkflowPropertiesQuery = <
      TData = McpAutomationProjectConfigurationWorkflowPropertiesQuery,
      TError = unknown
    >(
      variables: McpAutomationProjectConfigurationWorkflowPropertiesQueryVariables,
      options?: Omit<UseQueryOptions<McpAutomationProjectConfigurationWorkflowPropertiesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<McpAutomationProjectConfigurationWorkflowPropertiesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<McpAutomationProjectConfigurationWorkflowPropertiesQuery, TError, TData>(
      {
    queryKey: ['mcpAutomationProjectConfigurationWorkflowProperties', variables],
    queryFn: fetcher<McpAutomationProjectConfigurationWorkflowPropertiesQuery, McpAutomationProjectConfigurationWorkflowPropertiesQueryVariables>(McpAutomationProjectConfigurationWorkflowPropertiesDocument, variables),
    ...options
  }
    )};

export const McpAutomationProjectConfigurationsByServerIdDocument = new TypedDocumentString(`
    query mcpAutomationProjectConfigurationsByServerId($mcpServerId: ID!) {
  mcpAutomationProjectConfigurationsByServerId(mcpServerId: $mcpServerId) {
    id
    mcpServerId
    automationProjectConfigurationId
    automationProjectConfigurationName
    automationProjectConfigurationEnabled
    projectId
    projectName
    projectVersion
    workflows {
      id
      workflowUuid
      workflowId
      label
      parameters
      enabled
      available
    }
  }
}
    `);

export const useMcpAutomationProjectConfigurationsByServerIdQuery = <
      TData = McpAutomationProjectConfigurationsByServerIdQuery,
      TError = unknown
    >(
      variables: McpAutomationProjectConfigurationsByServerIdQueryVariables,
      options?: Omit<UseQueryOptions<McpAutomationProjectConfigurationsByServerIdQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<McpAutomationProjectConfigurationsByServerIdQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<McpAutomationProjectConfigurationsByServerIdQuery, TError, TData>(
      {
    queryKey: ['mcpAutomationProjectConfigurationsByServerId', variables],
    queryFn: fetcher<McpAutomationProjectConfigurationsByServerIdQuery, McpAutomationProjectConfigurationsByServerIdQueryVariables>(McpAutomationProjectConfigurationsByServerIdDocument, variables),
    ...options
  }
    )};

export const McpComponentDefinitionsDocument = new TypedDocumentString(`
    query mcpComponentDefinitions {
  mcpComponentDefinitions {
    clusterElementsCount
    description
    icon
    name
    title
    version
  }
}
    `);

export const useMcpComponentDefinitionsQuery = <
      TData = McpComponentDefinitionsQuery,
      TError = unknown
    >(
      variables?: McpComponentDefinitionsQueryVariables,
      options?: Omit<UseQueryOptions<McpComponentDefinitionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<McpComponentDefinitionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<McpComponentDefinitionsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['mcpComponentDefinitions'] : ['mcpComponentDefinitions', variables],
    queryFn: fetcher<McpComponentDefinitionsQuery, McpComponentDefinitionsQueryVariables>(McpComponentDefinitionsDocument, variables),
    ...options
  }
    )};

export const McpComponentIntegrationsDocument = new TypedDocumentString(`
    query mcpComponentIntegrations {
  mcpComponentIntegrations {
    componentName
    id
    name
  }
}
    `);

export const useMcpComponentIntegrationsQuery = <
      TData = McpComponentIntegrationsQuery,
      TError = unknown
    >(
      variables?: McpComponentIntegrationsQueryVariables,
      options?: Omit<UseQueryOptions<McpComponentIntegrationsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<McpComponentIntegrationsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<McpComponentIntegrationsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['mcpComponentIntegrations'] : ['mcpComponentIntegrations', variables],
    queryFn: fetcher<McpComponentIntegrationsQuery, McpComponentIntegrationsQueryVariables>(McpComponentIntegrationsDocument, variables),
    ...options
  }
    )};

export const McpIntegrationInstanceConfigurationWorkflowPropertiesDocument = new TypedDocumentString(`
    query mcpIntegrationInstanceConfigurationWorkflowProperties($mcpIntegrationInstanceConfigurationWorkflowId: ID!) {
  mcpIntegrationInstanceConfigurationWorkflowProperties(
    mcpIntegrationInstanceConfigurationWorkflowId: $mcpIntegrationInstanceConfigurationWorkflowId
  ) {
    advancedOption
    description
    displayCondition
    expressionEnabled
    hidden
    name
    required
    type
    ... on StringProperty {
      controlType
      defaultValue
      label
      maxLength
      minLength
      placeholder
      regex
    }
    ... on IntegerProperty {
      controlType
      integerDefaultValue: defaultValue
      label
      placeholder
    }
    ... on NumberProperty {
      controlType
      label
      numberDefaultValue: defaultValue
      placeholder
    }
    ... on BooleanProperty {
      booleanDefaultValue: defaultValue
      controlType
      label
      placeholder
    }
    ... on ArrayProperty {
      arrayDefaultValue: defaultValue
      controlType
      items {
        advancedOption
        description
        displayCondition
        expressionEnabled
        hidden
        name
        required
        type
        ... on StringProperty {
          controlType
          defaultValue
          label
          placeholder
        }
        ... on IntegerProperty {
          controlType
          integerDefaultValue: defaultValue
          label
          placeholder
        }
        ... on NumberProperty {
          controlType
          label
          numberDefaultValue: defaultValue
          placeholder
        }
        ... on BooleanProperty {
          booleanDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ArrayProperty {
          arrayDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ObjectProperty {
          controlType
          label
          objectDefaultValue: defaultValue
          placeholder
        }
      }
      label
      placeholder
    }
    ... on ObjectProperty {
      controlType
      label
      objectDefaultValue: defaultValue
      placeholder
      properties {
        advancedOption
        description
        displayCondition
        expressionEnabled
        hidden
        name
        required
        type
        ... on StringProperty {
          controlType
          defaultValue
          label
          placeholder
        }
        ... on IntegerProperty {
          controlType
          integerDefaultValue: defaultValue
          label
          placeholder
        }
        ... on NumberProperty {
          controlType
          label
          numberDefaultValue: defaultValue
          placeholder
        }
        ... on BooleanProperty {
          booleanDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ArrayProperty {
          arrayDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ObjectProperty {
          controlType
          label
          objectDefaultValue: defaultValue
          placeholder
        }
      }
    }
  }
}
    `);

export const useMcpIntegrationInstanceConfigurationWorkflowPropertiesQuery = <
      TData = McpIntegrationInstanceConfigurationWorkflowPropertiesQuery,
      TError = unknown
    >(
      variables: McpIntegrationInstanceConfigurationWorkflowPropertiesQueryVariables,
      options?: Omit<UseQueryOptions<McpIntegrationInstanceConfigurationWorkflowPropertiesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<McpIntegrationInstanceConfigurationWorkflowPropertiesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<McpIntegrationInstanceConfigurationWorkflowPropertiesQuery, TError, TData>(
      {
    queryKey: ['mcpIntegrationInstanceConfigurationWorkflowProperties', variables],
    queryFn: fetcher<McpIntegrationInstanceConfigurationWorkflowPropertiesQuery, McpIntegrationInstanceConfigurationWorkflowPropertiesQueryVariables>(McpIntegrationInstanceConfigurationWorkflowPropertiesDocument, variables),
    ...options
  }
    )};

export const McpIntegrationInstanceConfigurationsDocument = new TypedDocumentString(`
    query mcpIntegrationInstanceConfigurations {
  mcpIntegrationInstanceConfigurations {
    id
    integrationInstanceConfigurationId
    mcpServerId
    integration {
      id
      name
    }
    mcpIntegrationInstanceConfigurationWorkflows {
      integrationInstanceConfigurationWorkflow {
        workflowId
      }
    }
  }
}
    `);

export const useMcpIntegrationInstanceConfigurationsQuery = <
      TData = McpIntegrationInstanceConfigurationsQuery,
      TError = unknown
    >(
      variables?: McpIntegrationInstanceConfigurationsQueryVariables,
      options?: Omit<UseQueryOptions<McpIntegrationInstanceConfigurationsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<McpIntegrationInstanceConfigurationsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<McpIntegrationInstanceConfigurationsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['mcpIntegrationInstanceConfigurations'] : ['mcpIntegrationInstanceConfigurations', variables],
    queryFn: fetcher<McpIntegrationInstanceConfigurationsQuery, McpIntegrationInstanceConfigurationsQueryVariables>(McpIntegrationInstanceConfigurationsDocument, variables),
    ...options
  }
    )};

export const McpIntegrationInstanceConfigurationsByServerIdDocument = new TypedDocumentString(`
    query mcpIntegrationInstanceConfigurationsByServerId($mcpServerId: ID) {
  mcpIntegrationInstanceConfigurationsByServerId(mcpServerId: $mcpServerId) {
    id
    integration {
      componentName
      id
      name
    }
    integrationInstanceConfigurationId
    integrationInstanceConfigurationName
    integrationVersion
    lastModifiedDate
    mcpIntegrationInstanceConfigurationWorkflows {
      id
      enabled
      integrationInstanceConfigurationWorkflowId
      integrationInstanceConfigurationWorkflow {
        id
        connections {
          connectionId
          workflowConnectionKey
          workflowNodeName
        }
        enabled
        inputs
        integrationInstanceConfigurationId
        version
        workflowId
      }
      mcpIntegrationInstanceConfigurationId
      parameters
      workflow {
        id
        label
      }
    }
    mcpServerId
  }
}
    `);

export const useMcpIntegrationInstanceConfigurationsByServerIdQuery = <
      TData = McpIntegrationInstanceConfigurationsByServerIdQuery,
      TError = unknown
    >(
      variables?: McpIntegrationInstanceConfigurationsByServerIdQueryVariables,
      options?: Omit<UseQueryOptions<McpIntegrationInstanceConfigurationsByServerIdQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<McpIntegrationInstanceConfigurationsByServerIdQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<McpIntegrationInstanceConfigurationsByServerIdQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['mcpIntegrationInstanceConfigurationsByServerId'] : ['mcpIntegrationInstanceConfigurationsByServerId', variables],
    queryFn: fetcher<McpIntegrationInstanceConfigurationsByServerIdQuery, McpIntegrationInstanceConfigurationsByServerIdQueryVariables>(McpIntegrationInstanceConfigurationsByServerIdDocument, variables),
    ...options
  }
    )};

export const MoveAutomationProjectConfigurationConnectedUsersDocument = new TypedDocumentString(`
    mutation moveAutomationProjectConfigurationConnectedUsers($sourceId: ID!, $targetId: ID!, $connectedUserIds: [ID!]!, $workflowInputs: [ConfigurationMoveWorkflowInputs!]) {
  moveAutomationProjectConfigurationConnectedUsers(
    sourceId: $sourceId
    targetId: $targetId
    connectedUserIds: $connectedUserIds
    workflowInputs: $workflowInputs
  ) {
    movedConnectedUserIds
    needsAttentionConnectedUserIds
    skipped {
      connectedUserId
      reason
      workflowLabels
    }
  }
}
    `);

export const useMoveAutomationProjectConfigurationConnectedUsersMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<MoveAutomationProjectConfigurationConnectedUsersMutation, TError, MoveAutomationProjectConfigurationConnectedUsersMutationVariables, TContext>) => {
    
    return useMutation<MoveAutomationProjectConfigurationConnectedUsersMutation, TError, MoveAutomationProjectConfigurationConnectedUsersMutationVariables, TContext>(
      {
    mutationKey: ['moveAutomationProjectConfigurationConnectedUsers'],
    mutationFn: (variables?: MoveAutomationProjectConfigurationConnectedUsersMutationVariables) => fetcher<MoveAutomationProjectConfigurationConnectedUsersMutation, MoveAutomationProjectConfigurationConnectedUsersMutationVariables>(MoveAutomationProjectConfigurationConnectedUsersDocument, variables)(),
    ...options
  }
    )};

export const MyEmbeddedScopesDocument = new TypedDocumentString(`
    query MyEmbeddedScopes($environment: EnvironmentEnum) {
  myEmbeddedScopes(environment: $environment)
}
    `);

export const useMyEmbeddedScopesQuery = <
      TData = MyEmbeddedScopesQuery,
      TError = unknown
    >(
      variables?: MyEmbeddedScopesQueryVariables,
      options?: Omit<UseQueryOptions<MyEmbeddedScopesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<MyEmbeddedScopesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<MyEmbeddedScopesQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['MyEmbeddedScopes'] : ['MyEmbeddedScopes', variables],
    queryFn: fetcher<MyEmbeddedScopesQuery, MyEmbeddedScopesQueryVariables>(MyEmbeddedScopesDocument, variables),
    ...options
  }
    )};

export const ProvisionConnectedUserMcpServerDocument = new TypedDocumentString(`
    mutation provisionConnectedUserMcpServer($connectedUserId: ID!, $mcpServerId: ID!) {
  provisionConnectedUserMcpServer(
    connectedUserId: $connectedUserId
    mcpServerId: $mcpServerId
  )
}
    `);

export const useProvisionConnectedUserMcpServerMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<ProvisionConnectedUserMcpServerMutation, TError, ProvisionConnectedUserMcpServerMutationVariables, TContext>) => {
    
    return useMutation<ProvisionConnectedUserMcpServerMutation, TError, ProvisionConnectedUserMcpServerMutationVariables, TContext>(
      {
    mutationKey: ['provisionConnectedUserMcpServer'],
    mutationFn: (variables?: ProvisionConnectedUserMcpServerMutationVariables) => fetcher<ProvisionConnectedUserMcpServerMutation, ProvisionConnectedUserMcpServerMutationVariables>(ProvisionConnectedUserMcpServerDocument, variables)(),
    ...options
  }
    )};

export const ProvisionConnectedUserProjectWorkflowsDocument = new TypedDocumentString(`
    mutation provisionConnectedUserProjectWorkflows($connectedUserId: ID!, $configurationId: ID!, $workflows: [ProvisionConnectedUserProjectWorkflowInput!]!) {
  provisionConnectedUserProjectWorkflows(
    connectedUserId: $connectedUserId
    configurationId: $configurationId
    workflows: $workflows
  )
}
    `);

export const useProvisionConnectedUserProjectWorkflowsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<ProvisionConnectedUserProjectWorkflowsMutation, TError, ProvisionConnectedUserProjectWorkflowsMutationVariables, TContext>) => {
    
    return useMutation<ProvisionConnectedUserProjectWorkflowsMutation, TError, ProvisionConnectedUserProjectWorkflowsMutationVariables, TContext>(
      {
    mutationKey: ['provisionConnectedUserProjectWorkflows'],
    mutationFn: (variables?: ProvisionConnectedUserProjectWorkflowsMutationVariables) => fetcher<ProvisionConnectedUserProjectWorkflowsMutation, ProvisionConnectedUserProjectWorkflowsMutationVariables>(ProvisionConnectedUserProjectWorkflowsDocument, variables)(),
    ...options
  }
    )};

export const ProvisionableConnectedUserMcpServersDocument = new TypedDocumentString(`
    query provisionableConnectedUserMcpServers($connectedUserId: ID!) {
  provisionableConnectedUserMcpServers(connectedUserId: $connectedUserId) {
    id
    name
    provisioned
    coveredComponentNames
    missingComponentNames
    coveredAutomationNames
    missingAutomationNames
  }
}
    `);

export const useProvisionableConnectedUserMcpServersQuery = <
      TData = ProvisionableConnectedUserMcpServersQuery,
      TError = unknown
    >(
      variables: ProvisionableConnectedUserMcpServersQueryVariables,
      options?: Omit<UseQueryOptions<ProvisionableConnectedUserMcpServersQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ProvisionableConnectedUserMcpServersQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ProvisionableConnectedUserMcpServersQuery, TError, TData>(
      {
    queryKey: ['provisionableConnectedUserMcpServers', variables],
    queryFn: fetcher<ProvisionableConnectedUserMcpServersQuery, ProvisionableConnectedUserMcpServersQueryVariables>(ProvisionableConnectedUserMcpServersDocument, variables),
    ...options
  }
    )};

export const ProvisionableConnectedUserProjectsDocument = new TypedDocumentString(`
    query provisionableConnectedUserProjects($connectedUserId: ID!) {
  provisionableConnectedUserProjects(connectedUserId: $connectedUserId) {
    projectId
    name
    projectVersion
    assignedConfigurationId
    workflows {
      workflowUuid
      label
      inputs {
        name
        label
        type
        required
      }
      provisioned
      dangling
    }
    configurations {
      id
      name
      projectVersion
      selfServe
      workflows {
        workflowUuid
        label
        inputs {
          name
          label
          type
          required
        }
        provisioned
        dangling
        components {
          name
          title
          icon
        }
      }
    }
  }
}
    `);

export const useProvisionableConnectedUserProjectsQuery = <
      TData = ProvisionableConnectedUserProjectsQuery,
      TError = unknown
    >(
      variables: ProvisionableConnectedUserProjectsQueryVariables,
      options?: Omit<UseQueryOptions<ProvisionableConnectedUserProjectsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ProvisionableConnectedUserProjectsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ProvisionableConnectedUserProjectsQuery, TError, TData>(
      {
    queryKey: ['provisionableConnectedUserProjects', variables],
    queryFn: fetcher<ProvisionableConnectedUserProjectsQuery, ProvisionableConnectedUserProjectsQueryVariables>(ProvisionableConnectedUserProjectsDocument, variables),
    ...options
  }
    )};

export const RemoveEmbeddedUserDocument = new TypedDocumentString(`
    mutation RemoveEmbeddedUser($userId: ID!) {
  removeEmbeddedUser(userId: $userId)
}
    `);

export const useRemoveEmbeddedUserMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RemoveEmbeddedUserMutation, TError, RemoveEmbeddedUserMutationVariables, TContext>) => {
    
    return useMutation<RemoveEmbeddedUserMutation, TError, RemoveEmbeddedUserMutationVariables, TContext>(
      {
    mutationKey: ['RemoveEmbeddedUser'],
    mutationFn: (variables?: RemoveEmbeddedUserMutationVariables) => fetcher<RemoveEmbeddedUserMutation, RemoveEmbeddedUserMutationVariables>(RemoveEmbeddedUserDocument, variables)(),
    ...options
  }
    )};

export const RemoveEmbeddedUserEnvironmentRoleDocument = new TypedDocumentString(`
    mutation RemoveEmbeddedUserEnvironmentRole($userId: ID!, $environment: EnvironmentEnum!) {
  removeEmbeddedUserEnvironmentRole(userId: $userId, environment: $environment)
}
    `);

export const useRemoveEmbeddedUserEnvironmentRoleMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RemoveEmbeddedUserEnvironmentRoleMutation, TError, RemoveEmbeddedUserEnvironmentRoleMutationVariables, TContext>) => {
    
    return useMutation<RemoveEmbeddedUserEnvironmentRoleMutation, TError, RemoveEmbeddedUserEnvironmentRoleMutationVariables, TContext>(
      {
    mutationKey: ['RemoveEmbeddedUserEnvironmentRole'],
    mutationFn: (variables?: RemoveEmbeddedUserEnvironmentRoleMutationVariables) => fetcher<RemoveEmbeddedUserEnvironmentRoleMutation, RemoveEmbeddedUserEnvironmentRoleMutationVariables>(RemoveEmbeddedUserEnvironmentRoleDocument, variables)(),
    ...options
  }
    )};

export const RestoreAutomationProjectVersionDocument = new TypedDocumentString(`
    mutation restoreAutomationProjectVersion($id: ID!, $projectVersion: Int!) {
  restoreAutomationProjectVersion(id: $id, projectVersion: $projectVersion)
}
    `);

export const useRestoreAutomationProjectVersionMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RestoreAutomationProjectVersionMutation, TError, RestoreAutomationProjectVersionMutationVariables, TContext>) => {
    
    return useMutation<RestoreAutomationProjectVersionMutation, TError, RestoreAutomationProjectVersionMutationVariables, TContext>(
      {
    mutationKey: ['restoreAutomationProjectVersion'],
    mutationFn: (variables?: RestoreAutomationProjectVersionMutationVariables) => fetcher<RestoreAutomationProjectVersionMutation, RestoreAutomationProjectVersionMutationVariables>(RestoreAutomationProjectVersionDocument, variables)(),
    ...options
  }
    )};

export const RotateTriggerSubscriptionWebhookSecretDocument = new TypedDocumentString(`
    mutation rotateTriggerSubscriptionWebhookSecret($environmentId: ID!) {
  rotateTriggerSubscriptionWebhookSecret(environmentId: $environmentId) {
    signingSecret
    webhookUrl
  }
}
    `);

export const useRotateTriggerSubscriptionWebhookSecretMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RotateTriggerSubscriptionWebhookSecretMutation, TError, RotateTriggerSubscriptionWebhookSecretMutationVariables, TContext>) => {
    
    return useMutation<RotateTriggerSubscriptionWebhookSecretMutation, TError, RotateTriggerSubscriptionWebhookSecretMutationVariables, TContext>(
      {
    mutationKey: ['rotateTriggerSubscriptionWebhookSecret'],
    mutationFn: (variables?: RotateTriggerSubscriptionWebhookSecretMutationVariables) => fetcher<RotateTriggerSubscriptionWebhookSecretMutation, RotateTriggerSubscriptionWebhookSecretMutationVariables>(RotateTriggerSubscriptionWebhookSecretDocument, variables)(),
    ...options
  }
    )};

export const SendTriggerSubscriptionTestEventDocument = new TypedDocumentString(`
    mutation sendTriggerSubscriptionTestEvent($environmentId: ID!) {
  sendTriggerSubscriptionTestEvent(environmentId: $environmentId) {
    error
    statusCode
    success
  }
}
    `);

export const useSendTriggerSubscriptionTestEventMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<SendTriggerSubscriptionTestEventMutation, TError, SendTriggerSubscriptionTestEventMutationVariables, TContext>) => {
    
    return useMutation<SendTriggerSubscriptionTestEventMutation, TError, SendTriggerSubscriptionTestEventMutationVariables, TContext>(
      {
    mutationKey: ['sendTriggerSubscriptionTestEvent'],
    mutationFn: (variables?: SendTriggerSubscriptionTestEventMutationVariables) => fetcher<SendTriggerSubscriptionTestEventMutation, SendTriggerSubscriptionTestEventMutationVariables>(SendTriggerSubscriptionTestEventDocument, variables)(),
    ...options
  }
    )};

export const SetEmbeddedUserEnvironmentRoleDocument = new TypedDocumentString(`
    mutation SetEmbeddedUserEnvironmentRole($userId: ID!, $environment: EnvironmentEnum!, $role: WorkspaceRole!) {
  setEmbeddedUserEnvironmentRole(
    userId: $userId
    environment: $environment
    role: $role
  ) {
    id
    userId
    embeddedRole
    customRoleId
    environment
  }
}
    `);

export const useSetEmbeddedUserEnvironmentRoleMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<SetEmbeddedUserEnvironmentRoleMutation, TError, SetEmbeddedUserEnvironmentRoleMutationVariables, TContext>) => {
    
    return useMutation<SetEmbeddedUserEnvironmentRoleMutation, TError, SetEmbeddedUserEnvironmentRoleMutationVariables, TContext>(
      {
    mutationKey: ['SetEmbeddedUserEnvironmentRole'],
    mutationFn: (variables?: SetEmbeddedUserEnvironmentRoleMutationVariables) => fetcher<SetEmbeddedUserEnvironmentRoleMutation, SetEmbeddedUserEnvironmentRoleMutationVariables>(SetEmbeddedUserEnvironmentRoleDocument, variables)(),
    ...options
  }
    )};

export const ToolEligibleAutomationProjectConfigurationWorkflowPropertiesDocument = new TypedDocumentString(`
    query toolEligibleAutomationProjectConfigurationWorkflowProperties($automationProjectConfigurationId: ID!, $workflowUuid: String!) {
  toolEligibleAutomationProjectConfigurationWorkflowProperties(
    automationProjectConfigurationId: $automationProjectConfigurationId
    workflowUuid: $workflowUuid
  ) {
    advancedOption
    description
    displayCondition
    expressionEnabled
    hidden
    name
    required
    type
    ... on StringProperty {
      controlType
      defaultValue
      label
      maxLength
      minLength
      placeholder
      regex
    }
    ... on IntegerProperty {
      controlType
      integerDefaultValue: defaultValue
      label
      placeholder
    }
    ... on NumberProperty {
      controlType
      label
      numberDefaultValue: defaultValue
      placeholder
    }
    ... on BooleanProperty {
      booleanDefaultValue: defaultValue
      controlType
      label
      placeholder
    }
    ... on ArrayProperty {
      arrayDefaultValue: defaultValue
      controlType
      items {
        advancedOption
        description
        displayCondition
        expressionEnabled
        hidden
        name
        required
        type
        ... on StringProperty {
          controlType
          defaultValue
          label
          placeholder
        }
        ... on IntegerProperty {
          controlType
          integerDefaultValue: defaultValue
          label
          placeholder
        }
        ... on NumberProperty {
          controlType
          label
          numberDefaultValue: defaultValue
          placeholder
        }
        ... on BooleanProperty {
          booleanDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ArrayProperty {
          arrayDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ObjectProperty {
          controlType
          label
          objectDefaultValue: defaultValue
          placeholder
        }
      }
      label
      placeholder
    }
    ... on ObjectProperty {
      controlType
      label
      objectDefaultValue: defaultValue
      placeholder
      properties {
        advancedOption
        description
        displayCondition
        expressionEnabled
        hidden
        name
        required
        type
        ... on StringProperty {
          controlType
          defaultValue
          label
          placeholder
        }
        ... on IntegerProperty {
          controlType
          integerDefaultValue: defaultValue
          label
          placeholder
        }
        ... on NumberProperty {
          controlType
          label
          numberDefaultValue: defaultValue
          placeholder
        }
        ... on BooleanProperty {
          booleanDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ArrayProperty {
          arrayDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ObjectProperty {
          controlType
          label
          objectDefaultValue: defaultValue
          placeholder
        }
      }
    }
  }
}
    `);

export const useToolEligibleAutomationProjectConfigurationWorkflowPropertiesQuery = <
      TData = ToolEligibleAutomationProjectConfigurationWorkflowPropertiesQuery,
      TError = unknown
    >(
      variables: ToolEligibleAutomationProjectConfigurationWorkflowPropertiesQueryVariables,
      options?: Omit<UseQueryOptions<ToolEligibleAutomationProjectConfigurationWorkflowPropertiesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ToolEligibleAutomationProjectConfigurationWorkflowPropertiesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ToolEligibleAutomationProjectConfigurationWorkflowPropertiesQuery, TError, TData>(
      {
    queryKey: ['toolEligibleAutomationProjectConfigurationWorkflowProperties', variables],
    queryFn: fetcher<ToolEligibleAutomationProjectConfigurationWorkflowPropertiesQuery, ToolEligibleAutomationProjectConfigurationWorkflowPropertiesQueryVariables>(ToolEligibleAutomationProjectConfigurationWorkflowPropertiesDocument, variables),
    ...options
  }
    )};

export const ToolEligibleIntegrationInstanceConfigurationWorkflowPropertiesDocument = new TypedDocumentString(`
    query toolEligibleIntegrationInstanceConfigurationWorkflowProperties($integrationInstanceConfigurationId: ID!, $workflowId: String!) {
  toolEligibleIntegrationInstanceConfigurationWorkflowProperties(
    integrationInstanceConfigurationId: $integrationInstanceConfigurationId
    workflowId: $workflowId
  ) {
    advancedOption
    description
    displayCondition
    expressionEnabled
    hidden
    name
    required
    type
    ... on StringProperty {
      controlType
      defaultValue
      label
      maxLength
      minLength
      placeholder
      regex
    }
    ... on IntegerProperty {
      controlType
      integerDefaultValue: defaultValue
      label
      placeholder
    }
    ... on NumberProperty {
      controlType
      label
      numberDefaultValue: defaultValue
      placeholder
    }
    ... on BooleanProperty {
      booleanDefaultValue: defaultValue
      controlType
      label
      placeholder
    }
    ... on ArrayProperty {
      arrayDefaultValue: defaultValue
      controlType
      items {
        advancedOption
        description
        displayCondition
        expressionEnabled
        hidden
        name
        required
        type
        ... on StringProperty {
          controlType
          defaultValue
          label
          placeholder
        }
        ... on IntegerProperty {
          controlType
          integerDefaultValue: defaultValue
          label
          placeholder
        }
        ... on NumberProperty {
          controlType
          label
          numberDefaultValue: defaultValue
          placeholder
        }
        ... on BooleanProperty {
          booleanDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ArrayProperty {
          arrayDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ObjectProperty {
          controlType
          label
          objectDefaultValue: defaultValue
          placeholder
        }
      }
      label
      placeholder
    }
    ... on ObjectProperty {
      controlType
      label
      objectDefaultValue: defaultValue
      placeholder
      properties {
        advancedOption
        description
        displayCondition
        expressionEnabled
        hidden
        name
        required
        type
        ... on StringProperty {
          controlType
          defaultValue
          label
          placeholder
        }
        ... on IntegerProperty {
          controlType
          integerDefaultValue: defaultValue
          label
          placeholder
        }
        ... on NumberProperty {
          controlType
          label
          numberDefaultValue: defaultValue
          placeholder
        }
        ... on BooleanProperty {
          booleanDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ArrayProperty {
          arrayDefaultValue: defaultValue
          controlType
          label
          placeholder
        }
        ... on ObjectProperty {
          controlType
          label
          objectDefaultValue: defaultValue
          placeholder
        }
      }
    }
  }
}
    `);

export const useToolEligibleIntegrationInstanceConfigurationWorkflowPropertiesQuery = <
      TData = ToolEligibleIntegrationInstanceConfigurationWorkflowPropertiesQuery,
      TError = unknown
    >(
      variables: ToolEligibleIntegrationInstanceConfigurationWorkflowPropertiesQueryVariables,
      options?: Omit<UseQueryOptions<ToolEligibleIntegrationInstanceConfigurationWorkflowPropertiesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ToolEligibleIntegrationInstanceConfigurationWorkflowPropertiesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ToolEligibleIntegrationInstanceConfigurationWorkflowPropertiesQuery, TError, TData>(
      {
    queryKey: ['toolEligibleIntegrationInstanceConfigurationWorkflowProperties', variables],
    queryFn: fetcher<ToolEligibleIntegrationInstanceConfigurationWorkflowPropertiesQuery, ToolEligibleIntegrationInstanceConfigurationWorkflowPropertiesQueryVariables>(ToolEligibleIntegrationInstanceConfigurationWorkflowPropertiesDocument, variables),
    ...options
  }
    )};

export const ToolEligibleIntegrationInstanceConfigurationWorkflowsDocument = new TypedDocumentString(`
    query toolEligibleIntegrationInstanceConfigurationWorkflows($integrationInstanceConfigurationId: ID!) {
  toolEligibleIntegrationInstanceConfigurationWorkflows(
    integrationInstanceConfigurationId: $integrationInstanceConfigurationId
  ) {
    id
    integrationWorkflowId
    label
  }
}
    `);

export const useToolEligibleIntegrationInstanceConfigurationWorkflowsQuery = <
      TData = ToolEligibleIntegrationInstanceConfigurationWorkflowsQuery,
      TError = unknown
    >(
      variables: ToolEligibleIntegrationInstanceConfigurationWorkflowsQueryVariables,
      options?: Omit<UseQueryOptions<ToolEligibleIntegrationInstanceConfigurationWorkflowsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ToolEligibleIntegrationInstanceConfigurationWorkflowsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ToolEligibleIntegrationInstanceConfigurationWorkflowsQuery, TError, TData>(
      {
    queryKey: ['toolEligibleIntegrationInstanceConfigurationWorkflows', variables],
    queryFn: fetcher<ToolEligibleIntegrationInstanceConfigurationWorkflowsQuery, ToolEligibleIntegrationInstanceConfigurationWorkflowsQueryVariables>(ToolEligibleIntegrationInstanceConfigurationWorkflowsDocument, variables),
    ...options
  }
    )};

export const ToolEligibleIntegrationVersionWorkflowsDocument = new TypedDocumentString(`
    query toolEligibleIntegrationVersionWorkflows($integrationId: ID!, $integrationVersion: Int!) {
  toolEligibleIntegrationVersionWorkflows(
    integrationId: $integrationId
    integrationVersion: $integrationVersion
  ) {
    id
    integrationWorkflowId
    label
  }
}
    `);

export const useToolEligibleIntegrationVersionWorkflowsQuery = <
      TData = ToolEligibleIntegrationVersionWorkflowsQuery,
      TError = unknown
    >(
      variables: ToolEligibleIntegrationVersionWorkflowsQueryVariables,
      options?: Omit<UseQueryOptions<ToolEligibleIntegrationVersionWorkflowsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ToolEligibleIntegrationVersionWorkflowsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ToolEligibleIntegrationVersionWorkflowsQuery, TError, TData>(
      {
    queryKey: ['toolEligibleIntegrationVersionWorkflows', variables],
    queryFn: fetcher<ToolEligibleIntegrationVersionWorkflowsQuery, ToolEligibleIntegrationVersionWorkflowsQueryVariables>(ToolEligibleIntegrationVersionWorkflowsDocument, variables),
    ...options
  }
    )};

export const TriggerSubscriptionComponentNamesDocument = new TypedDocumentString(`
    query triggerSubscriptionComponentNames($environmentId: ID!) {
  triggerSubscriptionComponentNames(environmentId: $environmentId)
}
    `);

export const useTriggerSubscriptionComponentNamesQuery = <
      TData = TriggerSubscriptionComponentNamesQuery,
      TError = unknown
    >(
      variables: TriggerSubscriptionComponentNamesQueryVariables,
      options?: Omit<UseQueryOptions<TriggerSubscriptionComponentNamesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<TriggerSubscriptionComponentNamesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<TriggerSubscriptionComponentNamesQuery, TError, TData>(
      {
    queryKey: ['triggerSubscriptionComponentNames', variables],
    queryFn: fetcher<TriggerSubscriptionComponentNamesQuery, TriggerSubscriptionComponentNamesQueryVariables>(TriggerSubscriptionComponentNamesDocument, variables),
    ...options
  }
    )};

export const TriggerSubscriptionWebhookSettingsDocument = new TypedDocumentString(`
    query triggerSubscriptionWebhookSettings($environmentId: ID!) {
  triggerSubscriptionWebhookSettings(environmentId: $environmentId) {
    signingSecret
    webhookUrl
  }
}
    `);

export const useTriggerSubscriptionWebhookSettingsQuery = <
      TData = TriggerSubscriptionWebhookSettingsQuery,
      TError = unknown
    >(
      variables: TriggerSubscriptionWebhookSettingsQueryVariables,
      options?: Omit<UseQueryOptions<TriggerSubscriptionWebhookSettingsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<TriggerSubscriptionWebhookSettingsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<TriggerSubscriptionWebhookSettingsQuery, TError, TData>(
      {
    queryKey: ['triggerSubscriptionWebhookSettings', variables],
    queryFn: fetcher<TriggerSubscriptionWebhookSettingsQuery, TriggerSubscriptionWebhookSettingsQueryVariables>(TriggerSubscriptionWebhookSettingsDocument, variables),
    ...options
  }
    )};

export const TriggerSubscriptionsDocument = new TypedDocumentString(`
    query triggerSubscriptions($environmentId: ID!, $connectedUserId: ID, $componentName: String, $status: TriggerSubscriptionStatus, $pageNumber: Int) {
  triggerSubscriptions(
    environmentId: $environmentId
    connectedUserId: $connectedUserId
    componentName: $componentName
    status: $status
    pageNumber: $pageNumber
  ) {
    content {
      connectedUser {
        email
        externalId
        id
        name
      }
      triggerSubscription {
        componentName
        componentVersion
        createdDate
        errorCode
        errorMessage
        externalId
        id
        lastDeliveryError
        lastDeliveryStatus
        lastEventDate
        name
        staticWebhookUrl
        status
        triggerName
        webhookUrl
      }
    }
    number
    size
    totalElements
    totalPages
  }
}
    `);

export const useTriggerSubscriptionsQuery = <
      TData = TriggerSubscriptionsQuery,
      TError = unknown
    >(
      variables: TriggerSubscriptionsQueryVariables,
      options?: Omit<UseQueryOptions<TriggerSubscriptionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<TriggerSubscriptionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<TriggerSubscriptionsQuery, TError, TData>(
      {
    queryKey: ['triggerSubscriptions', variables],
    queryFn: fetcher<TriggerSubscriptionsQuery, TriggerSubscriptionsQueryVariables>(TriggerSubscriptionsDocument, variables),
    ...options
  }
    )};

export const UpdateAutomationProjectConfigurationDocument = new TypedDocumentString(`
    mutation updateAutomationProjectConfiguration($id: ID!, $name: String!, $permissionExpression: String, $projectVersion: Int!, $enabled: Boolean!, $automationHubVisible: Boolean!) {
  updateAutomationProjectConfiguration(
    id: $id
    name: $name
    permissionExpression: $permissionExpression
    projectVersion: $projectVersion
    enabled: $enabled
    automationHubVisible: $automationHubVisible
  )
}
    `);

export const useUpdateAutomationProjectConfigurationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAutomationProjectConfigurationMutation, TError, UpdateAutomationProjectConfigurationMutationVariables, TContext>) => {
    
    return useMutation<UpdateAutomationProjectConfigurationMutation, TError, UpdateAutomationProjectConfigurationMutationVariables, TContext>(
      {
    mutationKey: ['updateAutomationProjectConfiguration'],
    mutationFn: (variables?: UpdateAutomationProjectConfigurationMutationVariables) => fetcher<UpdateAutomationProjectConfigurationMutation, UpdateAutomationProjectConfigurationMutationVariables>(UpdateAutomationProjectConfigurationDocument, variables)(),
    ...options
  }
    )};

export const UpdateAutomationProjectConfigurationWorkflowDocument = new TypedDocumentString(`
    mutation updateAutomationProjectConfigurationWorkflow($id: ID!, $workflowUuid: ID!, $providedConnections: Map, $providedInputs: Map) {
  updateAutomationProjectConfigurationWorkflow(
    id: $id
    workflowUuid: $workflowUuid
    providedConnections: $providedConnections
    providedInputs: $providedInputs
  )
}
    `);

export const useUpdateAutomationProjectConfigurationWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateAutomationProjectConfigurationWorkflowMutation, TError, UpdateAutomationProjectConfigurationWorkflowMutationVariables, TContext>) => {
    
    return useMutation<UpdateAutomationProjectConfigurationWorkflowMutation, TError, UpdateAutomationProjectConfigurationWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['updateAutomationProjectConfigurationWorkflow'],
    mutationFn: (variables?: UpdateAutomationProjectConfigurationWorkflowMutationVariables) => fetcher<UpdateAutomationProjectConfigurationWorkflowMutation, UpdateAutomationProjectConfigurationWorkflowMutationVariables>(UpdateAutomationProjectConfigurationWorkflowDocument, variables)(),
    ...options
  }
    )};

export const UpdateEmbeddedApiKeyDocument = new TypedDocumentString(`
    mutation UpdateEmbeddedApiKey($input: UpdateEmbeddedApiKeyInput!) {
  updateEmbeddedApiKey(input: $input) {
    id
    name
  }
}
    `);

export const useUpdateEmbeddedApiKeyMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateEmbeddedApiKeyMutation, TError, UpdateEmbeddedApiKeyMutationVariables, TContext>) => {
    
    return useMutation<UpdateEmbeddedApiKeyMutation, TError, UpdateEmbeddedApiKeyMutationVariables, TContext>(
      {
    mutationKey: ['UpdateEmbeddedApiKey'],
    mutationFn: (variables?: UpdateEmbeddedApiKeyMutationVariables) => fetcher<UpdateEmbeddedApiKeyMutation, UpdateEmbeddedApiKeyMutationVariables>(UpdateEmbeddedApiKeyDocument, variables)(),
    ...options
  }
    )};

export const UpdateEmbeddedMcpComponentDocument = new TypedDocumentString(`
    mutation updateEmbeddedMcpComponent($id: ID!, $input: EmbeddedMcpComponentWithToolsInput!, $integrationId: ID) {
  updateEmbeddedMcpComponent(
    id: $id
    input: $input
    integrationId: $integrationId
  ) {
    id
    componentName
    componentVersion
    title
    mcpServerId
    connectionId
    createdBy
    createdDate
    integrationId
    lastModifiedBy
    lastModifiedDate
    version
  }
}
    `);

export const useUpdateEmbeddedMcpComponentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateEmbeddedMcpComponentMutation, TError, UpdateEmbeddedMcpComponentMutationVariables, TContext>) => {
    
    return useMutation<UpdateEmbeddedMcpComponentMutation, TError, UpdateEmbeddedMcpComponentMutationVariables, TContext>(
      {
    mutationKey: ['updateEmbeddedMcpComponent'],
    mutationFn: (variables?: UpdateEmbeddedMcpComponentMutationVariables) => fetcher<UpdateEmbeddedMcpComponentMutation, UpdateEmbeddedMcpComponentMutationVariables>(UpdateEmbeddedMcpComponentDocument, variables)(),
    ...options
  }
    )};

export const UpdateEmbeddedMcpServerDocument = new TypedDocumentString(`
    mutation updateEmbeddedMcpServer($id: ID!, $input: EmbeddedMcpServerUpdateInput!) {
  updateEmbeddedMcpServer(id: $id, input: $input) {
    id
    name
    enabled
  }
}
    `);

export const useUpdateEmbeddedMcpServerMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateEmbeddedMcpServerMutation, TError, UpdateEmbeddedMcpServerMutationVariables, TContext>) => {
    
    return useMutation<UpdateEmbeddedMcpServerMutation, TError, UpdateEmbeddedMcpServerMutationVariables, TContext>(
      {
    mutationKey: ['updateEmbeddedMcpServer'],
    mutationFn: (variables?: UpdateEmbeddedMcpServerMutationVariables) => fetcher<UpdateEmbeddedMcpServerMutation, UpdateEmbeddedMcpServerMutationVariables>(UpdateEmbeddedMcpServerDocument, variables)(),
    ...options
  }
    )};

export const UpdateEmbeddedMcpServerTagsDocument = new TypedDocumentString(`
    mutation updateEmbeddedMcpServerTags($id: ID!, $tags: [TagInput!]!) {
  updateEmbeddedMcpServerTags(id: $id, tags: $tags) {
    id
  }
}
    `);

export const useUpdateEmbeddedMcpServerTagsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateEmbeddedMcpServerTagsMutation, TError, UpdateEmbeddedMcpServerTagsMutationVariables, TContext>) => {
    
    return useMutation<UpdateEmbeddedMcpServerTagsMutation, TError, UpdateEmbeddedMcpServerTagsMutationVariables, TContext>(
      {
    mutationKey: ['updateEmbeddedMcpServerTags'],
    mutationFn: (variables?: UpdateEmbeddedMcpServerTagsMutationVariables) => fetcher<UpdateEmbeddedMcpServerTagsMutation, UpdateEmbeddedMcpServerTagsMutationVariables>(UpdateEmbeddedMcpServerTagsDocument, variables)(),
    ...options
  }
    )};

export const UpdateEmbeddedMcpServerUrlDocument = new TypedDocumentString(`
    mutation updateEmbeddedMcpServerUrl($id: ID!) {
  updateEmbeddedMcpServerUrl(id: $id) {
    id
    url
  }
}
    `);

export const useUpdateEmbeddedMcpServerUrlMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateEmbeddedMcpServerUrlMutation, TError, UpdateEmbeddedMcpServerUrlMutationVariables, TContext>) => {
    
    return useMutation<UpdateEmbeddedMcpServerUrlMutation, TError, UpdateEmbeddedMcpServerUrlMutationVariables, TContext>(
      {
    mutationKey: ['updateEmbeddedMcpServerUrl'],
    mutationFn: (variables?: UpdateEmbeddedMcpServerUrlMutationVariables) => fetcher<UpdateEmbeddedMcpServerUrlMutation, UpdateEmbeddedMcpServerUrlMutationVariables>(UpdateEmbeddedMcpServerUrlDocument, variables)(),
    ...options
  }
    )};

export const UpdateEmbeddedMcpToolDocument = new TypedDocumentString(`
    mutation updateEmbeddedMcpTool($id: ID!, $input: McpToolInput!) {
  updateEmbeddedMcpTool(id: $id, input: $input) {
    id
    name
    mcpComponentId
    parameters
    version
  }
}
    `);

export const useUpdateEmbeddedMcpToolMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateEmbeddedMcpToolMutation, TError, UpdateEmbeddedMcpToolMutationVariables, TContext>) => {
    
    return useMutation<UpdateEmbeddedMcpToolMutation, TError, UpdateEmbeddedMcpToolMutationVariables, TContext>(
      {
    mutationKey: ['updateEmbeddedMcpTool'],
    mutationFn: (variables?: UpdateEmbeddedMcpToolMutationVariables) => fetcher<UpdateEmbeddedMcpToolMutation, UpdateEmbeddedMcpToolMutationVariables>(UpdateEmbeddedMcpToolDocument, variables)(),
    ...options
  }
    )};

export const UpdateEmbeddedMcpToolEnabledDocument = new TypedDocumentString(`
    mutation updateEmbeddedMcpToolEnabled($id: ID!, $enabled: Boolean!) {
  updateEmbeddedMcpToolEnabled(id: $id, enabled: $enabled) {
    id
    enabled
  }
}
    `);

export const useUpdateEmbeddedMcpToolEnabledMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateEmbeddedMcpToolEnabledMutation, TError, UpdateEmbeddedMcpToolEnabledMutationVariables, TContext>) => {
    
    return useMutation<UpdateEmbeddedMcpToolEnabledMutation, TError, UpdateEmbeddedMcpToolEnabledMutationVariables, TContext>(
      {
    mutationKey: ['updateEmbeddedMcpToolEnabled'],
    mutationFn: (variables?: UpdateEmbeddedMcpToolEnabledMutationVariables) => fetcher<UpdateEmbeddedMcpToolEnabledMutation, UpdateEmbeddedMcpToolEnabledMutationVariables>(UpdateEmbeddedMcpToolEnabledDocument, variables)(),
    ...options
  }
    )};

export const UpdateEmbeddedUserRoleDocument = new TypedDocumentString(`
    mutation UpdateEmbeddedUserRole($userId: ID!, $role: WorkspaceRole!) {
  updateEmbeddedUserRole(userId: $userId, role: $role) {
    id
    embeddedRole
  }
}
    `);

export const useUpdateEmbeddedUserRoleMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateEmbeddedUserRoleMutation, TError, UpdateEmbeddedUserRoleMutationVariables, TContext>) => {
    
    return useMutation<UpdateEmbeddedUserRoleMutation, TError, UpdateEmbeddedUserRoleMutationVariables, TContext>(
      {
    mutationKey: ['UpdateEmbeddedUserRole'],
    mutationFn: (variables?: UpdateEmbeddedUserRoleMutationVariables) => fetcher<UpdateEmbeddedUserRoleMutation, UpdateEmbeddedUserRoleMutationVariables>(UpdateEmbeddedUserRoleDocument, variables)(),
    ...options
  }
    )};

export const UpdateIntegrationWorkflowPermissionExpressionDocument = new TypedDocumentString(`
    mutation updateIntegrationWorkflowPermissionExpression($integrationWorkflowId: ID!, $permissionExpression: String) {
  updateIntegrationWorkflowPermissionExpression(
    integrationWorkflowId: $integrationWorkflowId
    permissionExpression: $permissionExpression
  ) {
    id
    permissionExpression
  }
}
    `);

export const useUpdateIntegrationWorkflowPermissionExpressionMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateIntegrationWorkflowPermissionExpressionMutation, TError, UpdateIntegrationWorkflowPermissionExpressionMutationVariables, TContext>) => {
    
    return useMutation<UpdateIntegrationWorkflowPermissionExpressionMutation, TError, UpdateIntegrationWorkflowPermissionExpressionMutationVariables, TContext>(
      {
    mutationKey: ['updateIntegrationWorkflowPermissionExpression'],
    mutationFn: (variables?: UpdateIntegrationWorkflowPermissionExpressionMutationVariables) => fetcher<UpdateIntegrationWorkflowPermissionExpressionMutation, UpdateIntegrationWorkflowPermissionExpressionMutationVariables>(UpdateIntegrationWorkflowPermissionExpressionDocument, variables)(),
    ...options
  }
    )};

export const UpdateMcpAutomationProjectConfigurationDocument = new TypedDocumentString(`
    mutation updateMcpAutomationProjectConfiguration($id: ID!, $input: UpdateMcpAutomationProjectConfigurationInput!) {
  updateMcpAutomationProjectConfiguration(id: $id, input: $input) {
    id
    mcpServerId
    automationProjectConfigurationId
    automationProjectConfigurationName
    automationProjectConfigurationEnabled
    projectId
    projectVersion
    workflows {
      id
      workflowUuid
      label
      parameters
      enabled
      available
    }
  }
}
    `);

export const useUpdateMcpAutomationProjectConfigurationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateMcpAutomationProjectConfigurationMutation, TError, UpdateMcpAutomationProjectConfigurationMutationVariables, TContext>) => {
    
    return useMutation<UpdateMcpAutomationProjectConfigurationMutation, TError, UpdateMcpAutomationProjectConfigurationMutationVariables, TContext>(
      {
    mutationKey: ['updateMcpAutomationProjectConfiguration'],
    mutationFn: (variables?: UpdateMcpAutomationProjectConfigurationMutationVariables) => fetcher<UpdateMcpAutomationProjectConfigurationMutation, UpdateMcpAutomationProjectConfigurationMutationVariables>(UpdateMcpAutomationProjectConfigurationDocument, variables)(),
    ...options
  }
    )};

export const UpdateMcpAutomationProjectConfigurationWorkflowEnabledDocument = new TypedDocumentString(`
    mutation updateMcpAutomationProjectConfigurationWorkflowEnabled($id: ID!, $enabled: Boolean!) {
  updateMcpAutomationProjectConfigurationWorkflowEnabled(
    id: $id
    enabled: $enabled
  ) {
    id
    enabled
    available
  }
}
    `);

export const useUpdateMcpAutomationProjectConfigurationWorkflowEnabledMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateMcpAutomationProjectConfigurationWorkflowEnabledMutation, TError, UpdateMcpAutomationProjectConfigurationWorkflowEnabledMutationVariables, TContext>) => {
    
    return useMutation<UpdateMcpAutomationProjectConfigurationWorkflowEnabledMutation, TError, UpdateMcpAutomationProjectConfigurationWorkflowEnabledMutationVariables, TContext>(
      {
    mutationKey: ['updateMcpAutomationProjectConfigurationWorkflowEnabled'],
    mutationFn: (variables?: UpdateMcpAutomationProjectConfigurationWorkflowEnabledMutationVariables) => fetcher<UpdateMcpAutomationProjectConfigurationWorkflowEnabledMutation, UpdateMcpAutomationProjectConfigurationWorkflowEnabledMutationVariables>(UpdateMcpAutomationProjectConfigurationWorkflowEnabledDocument, variables)(),
    ...options
  }
    )};

export const UpdateMcpAutomationProjectConfigurationWorkflowParametersDocument = new TypedDocumentString(`
    mutation updateMcpAutomationProjectConfigurationWorkflowParameters($id: ID!, $parameters: Map!) {
  updateMcpAutomationProjectConfigurationWorkflowParameters(
    id: $id
    parameters: $parameters
  ) {
    id
    parameters
  }
}
    `);

export const useUpdateMcpAutomationProjectConfigurationWorkflowParametersMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateMcpAutomationProjectConfigurationWorkflowParametersMutation, TError, UpdateMcpAutomationProjectConfigurationWorkflowParametersMutationVariables, TContext>) => {
    
    return useMutation<UpdateMcpAutomationProjectConfigurationWorkflowParametersMutation, TError, UpdateMcpAutomationProjectConfigurationWorkflowParametersMutationVariables, TContext>(
      {
    mutationKey: ['updateMcpAutomationProjectConfigurationWorkflowParameters'],
    mutationFn: (variables?: UpdateMcpAutomationProjectConfigurationWorkflowParametersMutationVariables) => fetcher<UpdateMcpAutomationProjectConfigurationWorkflowParametersMutation, UpdateMcpAutomationProjectConfigurationWorkflowParametersMutationVariables>(UpdateMcpAutomationProjectConfigurationWorkflowParametersDocument, variables)(),
    ...options
  }
    )};

export const UpdateMcpIntegrationInstanceConfigurationDocument = new TypedDocumentString(`
    mutation updateMcpIntegrationInstanceConfiguration($id: ID!, $input: UpdateMcpIntegrationInstanceConfigurationInput!) {
  updateMcpIntegrationInstanceConfiguration(id: $id, input: $input) {
    id
    integrationInstanceConfigurationId
    mcpServerId
  }
}
    `);

export const useUpdateMcpIntegrationInstanceConfigurationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateMcpIntegrationInstanceConfigurationMutation, TError, UpdateMcpIntegrationInstanceConfigurationMutationVariables, TContext>) => {
    
    return useMutation<UpdateMcpIntegrationInstanceConfigurationMutation, TError, UpdateMcpIntegrationInstanceConfigurationMutationVariables, TContext>(
      {
    mutationKey: ['updateMcpIntegrationInstanceConfiguration'],
    mutationFn: (variables?: UpdateMcpIntegrationInstanceConfigurationMutationVariables) => fetcher<UpdateMcpIntegrationInstanceConfigurationMutation, UpdateMcpIntegrationInstanceConfigurationMutationVariables>(UpdateMcpIntegrationInstanceConfigurationDocument, variables)(),
    ...options
  }
    )};

export const UpdateMcpIntegrationInstanceConfigurationWorkflowDocument = new TypedDocumentString(`
    mutation updateMcpIntegrationInstanceConfigurationWorkflow($id: ID!, $input: McpIntegrationInstanceConfigurationWorkflowUpdateInput!) {
  updateMcpIntegrationInstanceConfigurationWorkflow(id: $id, input: $input) {
    id
    enabled
    mcpIntegrationInstanceConfigurationId
    integrationInstanceConfigurationWorkflowId
    parameters
  }
}
    `);

export const useUpdateMcpIntegrationInstanceConfigurationWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateMcpIntegrationInstanceConfigurationWorkflowMutation, TError, UpdateMcpIntegrationInstanceConfigurationWorkflowMutationVariables, TContext>) => {
    
    return useMutation<UpdateMcpIntegrationInstanceConfigurationWorkflowMutation, TError, UpdateMcpIntegrationInstanceConfigurationWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['updateMcpIntegrationInstanceConfigurationWorkflow'],
    mutationFn: (variables?: UpdateMcpIntegrationInstanceConfigurationWorkflowMutationVariables) => fetcher<UpdateMcpIntegrationInstanceConfigurationWorkflowMutation, UpdateMcpIntegrationInstanceConfigurationWorkflowMutationVariables>(UpdateMcpIntegrationInstanceConfigurationWorkflowDocument, variables)(),
    ...options
  }
    )};

export const UpdateTriggerSubscriptionWebhookUrlDocument = new TypedDocumentString(`
    mutation updateTriggerSubscriptionWebhookUrl($environmentId: ID!, $webhookUrl: String!) {
  updateTriggerSubscriptionWebhookUrl(
    environmentId: $environmentId
    webhookUrl: $webhookUrl
  ) {
    signingSecret
    webhookUrl
  }
}
    `);

export const useUpdateTriggerSubscriptionWebhookUrlMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateTriggerSubscriptionWebhookUrlMutation, TError, UpdateTriggerSubscriptionWebhookUrlMutationVariables, TContext>) => {
    
    return useMutation<UpdateTriggerSubscriptionWebhookUrlMutation, TError, UpdateTriggerSubscriptionWebhookUrlMutationVariables, TContext>(
      {
    mutationKey: ['updateTriggerSubscriptionWebhookUrl'],
    mutationFn: (variables?: UpdateTriggerSubscriptionWebhookUrlMutationVariables) => fetcher<UpdateTriggerSubscriptionWebhookUrlMutation, UpdateTriggerSubscriptionWebhookUrlMutationVariables>(UpdateTriggerSubscriptionWebhookUrlDocument, variables)(),
    ...options
  }
    )};

export const UpgradeAutomationProjectConfigurationConnectedUsersDocument = new TypedDocumentString(`
    mutation upgradeAutomationProjectConfigurationConnectedUsers($targetId: ID!, $connectedUserIds: [ID!]!, $workflowInputs: [ConfigurationMoveWorkflowInputs!]) {
  upgradeAutomationProjectConfigurationConnectedUsers(
    targetId: $targetId
    connectedUserIds: $connectedUserIds
    workflowInputs: $workflowInputs
  ) {
    movedConnectedUserIds
    needsAttentionConnectedUserIds
    skipped {
      connectedUserId
      reason
      workflowLabels
    }
  }
}
    `);

export const useUpgradeAutomationProjectConfigurationConnectedUsersMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpgradeAutomationProjectConfigurationConnectedUsersMutation, TError, UpgradeAutomationProjectConfigurationConnectedUsersMutationVariables, TContext>) => {
    
    return useMutation<UpgradeAutomationProjectConfigurationConnectedUsersMutation, TError, UpgradeAutomationProjectConfigurationConnectedUsersMutationVariables, TContext>(
      {
    mutationKey: ['upgradeAutomationProjectConfigurationConnectedUsers'],
    mutationFn: (variables?: UpgradeAutomationProjectConfigurationConnectedUsersMutationVariables) => fetcher<UpgradeAutomationProjectConfigurationConnectedUsersMutation, UpgradeAutomationProjectConfigurationConnectedUsersMutationVariables>(UpgradeAutomationProjectConfigurationConnectedUsersDocument, variables)(),
    ...options
  }
    )};

export const EmbeddedSearchDocument = new TypedDocumentString(`
    query embeddedSearch($query: String!, $limit: Int, $types: [EmbeddedSearchAssetType!], $environmentId: ID) {
  embeddedSearch(
    query: $query
    limit: $limit
    types: $types
    environmentId: $environmentId
  ) {
    id
    name
    description
    type
    ... on AutomationProjectConfigurationSearchResult {
      projectId
      projectName
    }
    ... on AutomationWorkflowSearchResult {
      codeWorkflow
      projectId
      projectName
      workflowUuid
    }
    ... on IntegrationInstanceConfigurationSearchResult {
      integrationId
    }
    ... on IntegrationWorkflowSearchResult {
      codeWorkflow
      integrationId
      integrationName
    }
  }
}
    `);

export const useEmbeddedSearchQuery = <
      TData = EmbeddedSearchQuery,
      TError = unknown
    >(
      variables: EmbeddedSearchQueryVariables,
      options?: Omit<UseQueryOptions<EmbeddedSearchQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EmbeddedSearchQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EmbeddedSearchQuery, TError, TData>(
      {
    queryKey: ['embeddedSearch', variables],
    queryFn: fetcher<EmbeddedSearchQuery, EmbeddedSearchQueryVariables>(EmbeddedSearchDocument, variables),
    ...options
  }
    )};

export const ExternalInvocationLogsDocument = new TypedDocumentString(`
    query ExternalInvocationLogs($type: PlatformType!, $environmentId: ID, $source: String, $status: String, $mcpServerId: Long, $a2aServerId: Long, $connectedUserId: Long, $integrationInstanceId: Long, $appId: Long, $fromDate: Long, $toDate: Long, $page: Int) {
  externalInvocationLogs(
    type: $type
    environmentId: $environmentId
    source: $source
    status: $status
    mcpServerId: $mcpServerId
    a2aServerId: $a2aServerId
    connectedUserId: $connectedUserId
    integrationInstanceId: $integrationInstanceId
    appId: $appId
    fromDate: $fromDate
    toDate: $toDate
    page: $page
  ) {
    content {
      id
      source
      kind
      invocationName
      componentName
      componentVersion
      operationName
      connectionId
      environment
      externalUserId
      connectedUserId
      integrationInstanceId
      mcpServerId
      a2aServerId
      jobId
      appId
      workflowName
      status
      errorType
      errorMessage
      durationMs
      createdDate
    }
    number
    size
    totalElements
    totalPages
  }
}
    `);

export const useExternalInvocationLogsQuery = <
      TData = ExternalInvocationLogsQuery,
      TError = unknown
    >(
      variables: ExternalInvocationLogsQueryVariables,
      options?: Omit<UseQueryOptions<ExternalInvocationLogsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ExternalInvocationLogsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ExternalInvocationLogsQuery, TError, TData>(
      {
    queryKey: ['ExternalInvocationLogs', variables],
    queryFn: fetcher<ExternalInvocationLogsQuery, ExternalInvocationLogsQueryVariables>(ExternalInvocationLogsDocument, variables),
    ...options
  }
    )};

export const WorkspaceExternalInvocationLogsDocument = new TypedDocumentString(`
    query WorkspaceExternalInvocationLogs($type: PlatformType!, $workspaceId: ID!, $environmentId: ID!, $source: String, $status: String, $mcpServerId: Long, $a2aServerId: Long, $connectedUserId: Long, $integrationInstanceId: Long, $appId: Long, $appInstanceId: Long, $fromDate: Long, $toDate: Long, $page: Int) {
  workspaceExternalInvocationLogs(
    type: $type
    workspaceId: $workspaceId
    environmentId: $environmentId
    source: $source
    status: $status
    mcpServerId: $mcpServerId
    a2aServerId: $a2aServerId
    connectedUserId: $connectedUserId
    integrationInstanceId: $integrationInstanceId
    appId: $appId
    appInstanceId: $appInstanceId
    fromDate: $fromDate
    toDate: $toDate
    page: $page
  ) {
    content {
      id
      source
      kind
      invocationName
      componentName
      componentVersion
      operationName
      connectionId
      environment
      externalUserId
      connectedUserId
      integrationInstanceId
      mcpServerId
      a2aServerId
      jobId
      appId
      appInstanceId
      userId
      userName
      workflowName
      status
      errorType
      errorMessage
      durationMs
      createdDate
    }
    number
    size
    totalElements
    totalPages
  }
}
    `);

export const useWorkspaceExternalInvocationLogsQuery = <
      TData = WorkspaceExternalInvocationLogsQuery,
      TError = unknown
    >(
      variables: WorkspaceExternalInvocationLogsQueryVariables,
      options?: Omit<UseQueryOptions<WorkspaceExternalInvocationLogsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<WorkspaceExternalInvocationLogsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<WorkspaceExternalInvocationLogsQuery, TError, TData>(
      {
    queryKey: ['WorkspaceExternalInvocationLogs', variables],
    queryFn: fetcher<WorkspaceExternalInvocationLogsQuery, WorkspaceExternalInvocationLogsQueryVariables>(WorkspaceExternalInvocationLogsDocument, variables),
    ...options
  }
    )};

export const CreateIntegrationCodeWorkflowDocument = new TypedDocumentString(`
    mutation createIntegrationCodeWorkflow($componentName: String!, $language: CodeWorkflowLanguage!, $name: String, $description: String, $categoryId: ID, $tags: [String!], $permissionExpression: String) {
  createIntegrationCodeWorkflow(
    componentName: $componentName
    language: $language
    name: $name
    description: $description
    categoryId: $categoryId
    tags: $tags
    permissionExpression: $permissionExpression
  )
}
    `);

export const useCreateIntegrationCodeWorkflowMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateIntegrationCodeWorkflowMutation, TError, CreateIntegrationCodeWorkflowMutationVariables, TContext>) => {
    
    return useMutation<CreateIntegrationCodeWorkflowMutation, TError, CreateIntegrationCodeWorkflowMutationVariables, TContext>(
      {
    mutationKey: ['createIntegrationCodeWorkflow'],
    mutationFn: (variables?: CreateIntegrationCodeWorkflowMutationVariables) => fetcher<CreateIntegrationCodeWorkflowMutation, CreateIntegrationCodeWorkflowMutationVariables>(CreateIntegrationCodeWorkflowDocument, variables)(),
    ...options
  }
    )};

export const IntegrationCodeWorkflowSourceDocument = new TypedDocumentString(`
    query integrationCodeWorkflowSource($integrationId: ID!) {
  integrationCodeWorkflowSource(integrationId: $integrationId)
}
    `);

export const useIntegrationCodeWorkflowSourceQuery = <
      TData = IntegrationCodeWorkflowSourceQuery,
      TError = unknown
    >(
      variables: IntegrationCodeWorkflowSourceQueryVariables,
      options?: Omit<UseQueryOptions<IntegrationCodeWorkflowSourceQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<IntegrationCodeWorkflowSourceQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<IntegrationCodeWorkflowSourceQuery, TError, TData>(
      {
    queryKey: ['integrationCodeWorkflowSource', variables],
    queryFn: fetcher<IntegrationCodeWorkflowSourceQuery, IntegrationCodeWorkflowSourceQueryVariables>(IntegrationCodeWorkflowSourceDocument, variables),
    ...options
  }
    )};

export const UpdateIntegrationCodeWorkflowSourceDocument = new TypedDocumentString(`
    mutation updateIntegrationCodeWorkflowSource($integrationId: ID!, $content: String!) {
  updateIntegrationCodeWorkflowSource(
    integrationId: $integrationId
    content: $content
  )
}
    `);

export const useUpdateIntegrationCodeWorkflowSourceMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateIntegrationCodeWorkflowSourceMutation, TError, UpdateIntegrationCodeWorkflowSourceMutationVariables, TContext>) => {
    
    return useMutation<UpdateIntegrationCodeWorkflowSourceMutation, TError, UpdateIntegrationCodeWorkflowSourceMutationVariables, TContext>(
      {
    mutationKey: ['updateIntegrationCodeWorkflowSource'],
    mutationFn: (variables?: UpdateIntegrationCodeWorkflowSourceMutationVariables) => fetcher<UpdateIntegrationCodeWorkflowSourceMutation, UpdateIntegrationCodeWorkflowSourceMutationVariables>(UpdateIntegrationCodeWorkflowSourceDocument, variables)(),
    ...options
  }
    )};

export const AiDefaultModelDocument = new TypedDocumentString(`
    query aiDefaultModel($environment: ID!) {
  aiDefaultModel(environment: $environment) {
    provider
    model
  }
}
    `);

export const useAiDefaultModelQuery = <
      TData = AiDefaultModelQuery,
      TError = unknown
    >(
      variables: AiDefaultModelQueryVariables,
      options?: Omit<UseQueryOptions<AiDefaultModelQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiDefaultModelQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiDefaultModelQuery, TError, TData>(
      {
    queryKey: ['aiDefaultModel', variables],
    queryFn: fetcher<AiDefaultModelQuery, AiDefaultModelQueryVariables>(AiDefaultModelDocument, variables),
    ...options
  }
    )};

export const AiProviderCatalogDocument = new TypedDocumentString(`
    query aiProviderCatalog($environment: ID!) {
  aiProviderCatalog(environment: $environment) {
    key
    componentName
    name
    icon
    enabled
    supportsModelById
    models {
      name
      label
      supportsReasoningEffort
      supportsReasoningEffortOff
    }
    reasoningEffortLevels
  }
}
    `);

export const useAiProviderCatalogQuery = <
      TData = AiProviderCatalogQuery,
      TError = unknown
    >(
      variables: AiProviderCatalogQueryVariables,
      options?: Omit<UseQueryOptions<AiProviderCatalogQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AiProviderCatalogQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AiProviderCatalogQuery, TError, TData>(
      {
    queryKey: ['aiProviderCatalog', variables],
    queryFn: fetcher<AiProviderCatalogQuery, AiProviderCatalogQueryVariables>(AiProviderCatalogDocument, variables),
    ...options
  }
    )};

export const ApiConnectorDocument = new TypedDocumentString(`
    query apiConnector($id: ID!) {
  apiConnector(id: $id) {
    id
    name
    title
    description
    icon
    connectorVersion
    enabled
    specification
    definition
    endpoints {
      id
      name
      description
      path
      httpMethod
    }
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    version
  }
}
    `);

export const useApiConnectorQuery = <
      TData = ApiConnectorQuery,
      TError = unknown
    >(
      variables: ApiConnectorQueryVariables,
      options?: Omit<UseQueryOptions<ApiConnectorQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ApiConnectorQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ApiConnectorQuery, TError, TData>(
      {
    queryKey: ['apiConnector', variables],
    queryFn: fetcher<ApiConnectorQuery, ApiConnectorQueryVariables>(ApiConnectorDocument, variables),
    ...options
  }
    )};

export const ApiConnectorsDocument = new TypedDocumentString(`
    query apiConnectors {
  apiConnectors {
    id
    name
    title
    description
    icon
    connectorVersion
    enabled
    specification
    definition
    endpoints {
      id
      name
      description
      path
      httpMethod
    }
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    version
  }
}
    `);

export const useApiConnectorsQuery = <
      TData = ApiConnectorsQuery,
      TError = unknown
    >(
      variables?: ApiConnectorsQueryVariables,
      options?: Omit<UseQueryOptions<ApiConnectorsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ApiConnectorsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ApiConnectorsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['apiConnectors'] : ['apiConnectors', variables],
    queryFn: fetcher<ApiConnectorsQuery, ApiConnectorsQueryVariables>(ApiConnectorsDocument, variables),
    ...options
  }
    )};

export const CancelGenerationJobDocument = new TypedDocumentString(`
    mutation cancelGenerationJob($jobId: String!) {
  cancelGenerationJob(jobId: $jobId)
}
    `);

export const useCancelGenerationJobMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CancelGenerationJobMutation, TError, CancelGenerationJobMutationVariables, TContext>) => {
    
    return useMutation<CancelGenerationJobMutation, TError, CancelGenerationJobMutationVariables, TContext>(
      {
    mutationKey: ['cancelGenerationJob'],
    mutationFn: (variables?: CancelGenerationJobMutationVariables) => fetcher<CancelGenerationJobMutation, CancelGenerationJobMutationVariables>(CancelGenerationJobDocument, variables)(),
    ...options
  }
    )};

export const DeleteApiConnectorDocument = new TypedDocumentString(`
    mutation deleteApiConnector($id: ID!) {
  deleteApiConnector(id: $id)
}
    `);

export const useDeleteApiConnectorMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteApiConnectorMutation, TError, DeleteApiConnectorMutationVariables, TContext>) => {
    
    return useMutation<DeleteApiConnectorMutation, TError, DeleteApiConnectorMutationVariables, TContext>(
      {
    mutationKey: ['deleteApiConnector'],
    mutationFn: (variables?: DeleteApiConnectorMutationVariables) => fetcher<DeleteApiConnectorMutation, DeleteApiConnectorMutationVariables>(DeleteApiConnectorDocument, variables)(),
    ...options
  }
    )};

export const EnableApiConnectorDocument = new TypedDocumentString(`
    mutation enableApiConnector($id: ID!, $enable: Boolean!) {
  enableApiConnector(id: $id, enable: $enable)
}
    `);

export const useEnableApiConnectorMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<EnableApiConnectorMutation, TError, EnableApiConnectorMutationVariables, TContext>) => {
    
    return useMutation<EnableApiConnectorMutation, TError, EnableApiConnectorMutationVariables, TContext>(
      {
    mutationKey: ['enableApiConnector'],
    mutationFn: (variables?: EnableApiConnectorMutationVariables) => fetcher<EnableApiConnectorMutation, EnableApiConnectorMutationVariables>(EnableApiConnectorDocument, variables)(),
    ...options
  }
    )};

export const GenerateSpecificationDocument = new TypedDocumentString(`
    mutation generateSpecification($input: GenerateSpecificationInput!) {
  generateSpecification(input: $input) {
    specification
  }
}
    `);

export const useGenerateSpecificationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<GenerateSpecificationMutation, TError, GenerateSpecificationMutationVariables, TContext>) => {
    
    return useMutation<GenerateSpecificationMutation, TError, GenerateSpecificationMutationVariables, TContext>(
      {
    mutationKey: ['generateSpecification'],
    mutationFn: (variables?: GenerateSpecificationMutationVariables) => fetcher<GenerateSpecificationMutation, GenerateSpecificationMutationVariables>(GenerateSpecificationDocument, variables)(),
    ...options
  }
    )};

export const GenerationJobStatusDocument = new TypedDocumentString(`
    query generationJobStatus($jobId: String!) {
  generationJobStatus(jobId: $jobId) {
    jobId
    status
    specification
    errorMessage
  }
}
    `);

export const useGenerationJobStatusQuery = <
      TData = GenerationJobStatusQuery,
      TError = unknown
    >(
      variables: GenerationJobStatusQueryVariables,
      options?: Omit<UseQueryOptions<GenerationJobStatusQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<GenerationJobStatusQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<GenerationJobStatusQuery, TError, TData>(
      {
    queryKey: ['generationJobStatus', variables],
    queryFn: fetcher<GenerationJobStatusQuery, GenerationJobStatusQueryVariables>(GenerationJobStatusDocument, variables),
    ...options
  }
    )};

export const ImportOpenApiSpecificationDocument = new TypedDocumentString(`
    mutation importOpenApiSpecification($input: ImportOpenApiSpecificationInput!) {
  importOpenApiSpecification(input: $input) {
    id
    name
    title
    description
    icon
    connectorVersion
    enabled
    specification
    definition
    endpoints {
      id
      name
      description
      path
      httpMethod
    }
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    version
  }
}
    `);

export const useImportOpenApiSpecificationMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<ImportOpenApiSpecificationMutation, TError, ImportOpenApiSpecificationMutationVariables, TContext>) => {
    
    return useMutation<ImportOpenApiSpecificationMutation, TError, ImportOpenApiSpecificationMutationVariables, TContext>(
      {
    mutationKey: ['importOpenApiSpecification'],
    mutationFn: (variables?: ImportOpenApiSpecificationMutationVariables) => fetcher<ImportOpenApiSpecificationMutation, ImportOpenApiSpecificationMutationVariables>(ImportOpenApiSpecificationDocument, variables)(),
    ...options
  }
    )};

export const StartGenerateFromDocumentationPreviewDocument = new TypedDocumentString(`
    mutation startGenerateFromDocumentationPreview($input: GenerateFromDocumentationInput!) {
  startGenerateFromDocumentationPreview(input: $input) {
    jobId
    status
    specification
    errorMessage
  }
}
    `);

export const useStartGenerateFromDocumentationPreviewMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<StartGenerateFromDocumentationPreviewMutation, TError, StartGenerateFromDocumentationPreviewMutationVariables, TContext>) => {
    
    return useMutation<StartGenerateFromDocumentationPreviewMutation, TError, StartGenerateFromDocumentationPreviewMutationVariables, TContext>(
      {
    mutationKey: ['startGenerateFromDocumentationPreview'],
    mutationFn: (variables?: StartGenerateFromDocumentationPreviewMutationVariables) => fetcher<StartGenerateFromDocumentationPreviewMutation, StartGenerateFromDocumentationPreviewMutationVariables>(StartGenerateFromDocumentationPreviewDocument, variables)(),
    ...options
  }
    )};

export const UpdateApiConnectorDocument = new TypedDocumentString(`
    mutation updateApiConnector($id: ID!, $input: UpdateApiConnectorInput!) {
  updateApiConnector(id: $id, input: $input) {
    id
    name
    title
    description
    icon
    connectorVersion
    enabled
    specification
    definition
    endpoints {
      id
      name
      description
      path
      httpMethod
    }
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    version
  }
}
    `);

export const useUpdateApiConnectorMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateApiConnectorMutation, TError, UpdateApiConnectorMutationVariables, TContext>) => {
    
    return useMutation<UpdateApiConnectorMutation, TError, UpdateApiConnectorMutationVariables, TContext>(
      {
    mutationKey: ['updateApiConnector'],
    mutationFn: (variables?: UpdateApiConnectorMutationVariables) => fetcher<UpdateApiConnectorMutation, UpdateApiConnectorMutationVariables>(UpdateApiConnectorDocument, variables)(),
    ...options
  }
    )};

export const EditorJobFileLogsDocument = new TypedDocumentString(`
    query editorJobFileLogs($jobId: ID!, $filter: LogFilterInput, $page: Int, $size: Int) {
  editorJobFileLogs(jobId: $jobId, filter: $filter, page: $page, size: $size) {
    content {
      timestamp
      level
      componentName
      componentOperationName
      taskExecutionId
      triggerExecutionId
      clusterElementCallId
      clusterElementWorkflowNodeName
      message
      exceptionType
      exceptionMessage
      stackTrace
    }
    totalElements
    totalPages
    pageNumber
    pageSize
    hasNext
    hasPrevious
  }
}
    `);

export const useEditorJobFileLogsQuery = <
      TData = EditorJobFileLogsQuery,
      TError = unknown
    >(
      variables: EditorJobFileLogsQueryVariables,
      options?: Omit<UseQueryOptions<EditorJobFileLogsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EditorJobFileLogsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EditorJobFileLogsQuery, TError, TData>(
      {
    queryKey: ['editorJobFileLogs', variables],
    queryFn: fetcher<EditorJobFileLogsQuery, EditorJobFileLogsQueryVariables>(EditorJobFileLogsDocument, variables),
    ...options
  }
    )};

export const EditorJobFileLogsExistDocument = new TypedDocumentString(`
    query editorJobFileLogsExist($jobId: ID!) {
  editorJobFileLogsExist(jobId: $jobId)
}
    `);

export const useEditorJobFileLogsExistQuery = <
      TData = EditorJobFileLogsExistQuery,
      TError = unknown
    >(
      variables: EditorJobFileLogsExistQueryVariables,
      options?: Omit<UseQueryOptions<EditorJobFileLogsExistQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EditorJobFileLogsExistQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EditorJobFileLogsExistQuery, TError, TData>(
      {
    queryKey: ['editorJobFileLogsExist', variables],
    queryFn: fetcher<EditorJobFileLogsExistQuery, EditorJobFileLogsExistQueryVariables>(EditorJobFileLogsExistDocument, variables),
    ...options
  }
    )};

export const EditorTaskExecutionFileLogsDocument = new TypedDocumentString(`
    query editorTaskExecutionFileLogs($jobId: ID!, $taskExecutionId: ID!) {
  editorTaskExecutionFileLogs(jobId: $jobId, taskExecutionId: $taskExecutionId) {
    timestamp
    level
    componentName
    componentOperationName
    taskExecutionId
    triggerExecutionId
    message
    exceptionType
    exceptionMessage
    stackTrace
  }
}
    `);

export const useEditorTaskExecutionFileLogsQuery = <
      TData = EditorTaskExecutionFileLogsQuery,
      TError = unknown
    >(
      variables: EditorTaskExecutionFileLogsQueryVariables,
      options?: Omit<UseQueryOptions<EditorTaskExecutionFileLogsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EditorTaskExecutionFileLogsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EditorTaskExecutionFileLogsQuery, TError, TData>(
      {
    queryKey: ['editorTaskExecutionFileLogs', variables],
    queryFn: fetcher<EditorTaskExecutionFileLogsQuery, EditorTaskExecutionFileLogsQueryVariables>(EditorTaskExecutionFileLogsDocument, variables),
    ...options
  }
    )};

export const JobFileLogsDocument = new TypedDocumentString(`
    query jobFileLogs($jobId: ID!, $filter: LogFilterInput, $page: Int, $size: Int) {
  jobFileLogs(jobId: $jobId, filter: $filter, page: $page, size: $size) {
    content {
      timestamp
      level
      componentName
      componentOperationName
      taskExecutionId
      triggerExecutionId
      clusterElementCallId
      clusterElementWorkflowNodeName
      message
      exceptionType
      exceptionMessage
      stackTrace
    }
    totalElements
    totalPages
    pageNumber
    pageSize
    hasNext
    hasPrevious
  }
}
    `);

export const useJobFileLogsQuery = <
      TData = JobFileLogsQuery,
      TError = unknown
    >(
      variables: JobFileLogsQueryVariables,
      options?: Omit<UseQueryOptions<JobFileLogsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<JobFileLogsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<JobFileLogsQuery, TError, TData>(
      {
    queryKey: ['jobFileLogs', variables],
    queryFn: fetcher<JobFileLogsQuery, JobFileLogsQueryVariables>(JobFileLogsDocument, variables),
    ...options
  }
    )};

export const JobFileLogsExistDocument = new TypedDocumentString(`
    query jobFileLogsExist($jobId: ID!) {
  jobFileLogsExist(jobId: $jobId)
}
    `);

export const useJobFileLogsExistQuery = <
      TData = JobFileLogsExistQuery,
      TError = unknown
    >(
      variables: JobFileLogsExistQueryVariables,
      options?: Omit<UseQueryOptions<JobFileLogsExistQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<JobFileLogsExistQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<JobFileLogsExistQuery, TError, TData>(
      {
    queryKey: ['jobFileLogsExist', variables],
    queryFn: fetcher<JobFileLogsExistQuery, JobFileLogsExistQueryVariables>(JobFileLogsExistDocument, variables),
    ...options
  }
    )};

export const TaskExecutionFileLogsDocument = new TypedDocumentString(`
    query taskExecutionFileLogs($jobId: ID!, $taskExecutionId: ID!) {
  taskExecutionFileLogs(jobId: $jobId, taskExecutionId: $taskExecutionId) {
    timestamp
    level
    componentName
    componentOperationName
    taskExecutionId
    triggerExecutionId
    message
    exceptionType
    exceptionMessage
    stackTrace
  }
}
    `);

export const useTaskExecutionFileLogsQuery = <
      TData = TaskExecutionFileLogsQuery,
      TError = unknown
    >(
      variables: TaskExecutionFileLogsQueryVariables,
      options?: Omit<UseQueryOptions<TaskExecutionFileLogsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<TaskExecutionFileLogsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<TaskExecutionFileLogsQuery, TError, TData>(
      {
    queryKey: ['taskExecutionFileLogs', variables],
    queryFn: fetcher<TaskExecutionFileLogsQuery, TaskExecutionFileLogsQueryVariables>(TaskExecutionFileLogsDocument, variables),
    ...options
  }
    )};

export const TriggerExecutionFileLogsDocument = new TypedDocumentString(`
    query triggerExecutionFileLogs($triggerExecutionId: ID!, $filter: LogFilterInput, $page: Int, $size: Int) {
  triggerExecutionFileLogs(
    triggerExecutionId: $triggerExecutionId
    filter: $filter
    page: $page
    size: $size
  ) {
    content {
      timestamp
      level
      componentName
      componentOperationName
      taskExecutionId
      triggerExecutionId
      message
      exceptionType
      exceptionMessage
      stackTrace
    }
    totalElements
    totalPages
    pageNumber
    pageSize
    hasNext
    hasPrevious
  }
}
    `);

export const useTriggerExecutionFileLogsQuery = <
      TData = TriggerExecutionFileLogsQuery,
      TError = unknown
    >(
      variables: TriggerExecutionFileLogsQueryVariables,
      options?: Omit<UseQueryOptions<TriggerExecutionFileLogsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<TriggerExecutionFileLogsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<TriggerExecutionFileLogsQuery, TError, TData>(
      {
    queryKey: ['triggerExecutionFileLogs', variables],
    queryFn: fetcher<TriggerExecutionFileLogsQuery, TriggerExecutionFileLogsQueryVariables>(TriggerExecutionFileLogsDocument, variables),
    ...options
  }
    )};

export const TriggerExecutionFileLogsExistDocument = new TypedDocumentString(`
    query triggerExecutionFileLogsExist($triggerExecutionId: ID!) {
  triggerExecutionFileLogsExist(triggerExecutionId: $triggerExecutionId)
}
    `);

export const useTriggerExecutionFileLogsExistQuery = <
      TData = TriggerExecutionFileLogsExistQuery,
      TError = unknown
    >(
      variables: TriggerExecutionFileLogsExistQueryVariables,
      options?: Omit<UseQueryOptions<TriggerExecutionFileLogsExistQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<TriggerExecutionFileLogsExistQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<TriggerExecutionFileLogsExistQuery, TError, TData>(
      {
    queryKey: ['triggerExecutionFileLogsExist', variables],
    queryFn: fetcher<TriggerExecutionFileLogsExistQuery, TriggerExecutionFileLogsExistQueryVariables>(TriggerExecutionFileLogsExistDocument, variables),
    ...options
  }
    )};

export const ComponentOperationPoliciesDocument = new TypedDocumentString(`
    query ComponentOperationPolicies($componentName: String!) {
  componentOperationPolicies(componentName: $componentName) {
    componentName
    operationType
    operationName
  }
}
    `);

export const useComponentOperationPoliciesQuery = <
      TData = ComponentOperationPoliciesQuery,
      TError = unknown
    >(
      variables: ComponentOperationPoliciesQueryVariables,
      options?: Omit<UseQueryOptions<ComponentOperationPoliciesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ComponentOperationPoliciesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ComponentOperationPoliciesQuery, TError, TData>(
      {
    queryKey: ['ComponentOperationPolicies', variables],
    queryFn: fetcher<ComponentOperationPoliciesQuery, ComponentOperationPoliciesQueryVariables>(ComponentOperationPoliciesDocument, variables),
    ...options
  }
    )};

export const ComponentPoliciesDocument = new TypedDocumentString(`
    query ComponentPolicies($search: String, $pageNumber: Int!, $pageSize: Int!) {
  componentPolicies(search: $search, pageNumber: $pageNumber, pageSize: $pageSize) {
    content {
      name
      title
      description
      icon
      version
      enabled
    }
    number
    totalElements
    totalPages
  }
}
    `);

export const useComponentPoliciesQuery = <
      TData = ComponentPoliciesQuery,
      TError = unknown
    >(
      variables: ComponentPoliciesQueryVariables,
      options?: Omit<UseQueryOptions<ComponentPoliciesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ComponentPoliciesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ComponentPoliciesQuery, TError, TData>(
      {
    queryKey: ['ComponentPolicies', variables],
    queryFn: fetcher<ComponentPoliciesQuery, ComponentPoliciesQueryVariables>(ComponentPoliciesDocument, variables),
    ...options
  }
    )};

export const UpdateComponentOperationPolicyDocument = new TypedDocumentString(`
    mutation UpdateComponentOperationPolicy($componentName: String!, $operationType: ComponentPolicyOperationType!, $operationName: String!, $enabled: Boolean!) {
  updateComponentOperationPolicy(
    componentName: $componentName
    operationType: $operationType
    operationName: $operationName
    enabled: $enabled
  )
}
    `);

export const useUpdateComponentOperationPolicyMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateComponentOperationPolicyMutation, TError, UpdateComponentOperationPolicyMutationVariables, TContext>) => {
    
    return useMutation<UpdateComponentOperationPolicyMutation, TError, UpdateComponentOperationPolicyMutationVariables, TContext>(
      {
    mutationKey: ['UpdateComponentOperationPolicy'],
    mutationFn: (variables?: UpdateComponentOperationPolicyMutationVariables) => fetcher<UpdateComponentOperationPolicyMutation, UpdateComponentOperationPolicyMutationVariables>(UpdateComponentOperationPolicyDocument, variables)(),
    ...options
  }
    )};

export const UpdateComponentPolicyDocument = new TypedDocumentString(`
    mutation UpdateComponentPolicy($name: String!, $enabled: Boolean!) {
  updateComponentPolicy(name: $name, enabled: $enabled) {
    name
    title
    icon
    version
    enabled
  }
}
    `);

export const useUpdateComponentPolicyMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateComponentPolicyMutation, TError, UpdateComponentPolicyMutationVariables, TContext>) => {
    
    return useMutation<UpdateComponentPolicyMutation, TError, UpdateComponentPolicyMutationVariables, TContext>(
      {
    mutationKey: ['UpdateComponentPolicy'],
    mutationFn: (variables?: UpdateComponentPolicyMutationVariables) => fetcher<UpdateComponentPolicyMutation, UpdateComponentPolicyMutationVariables>(UpdateComponentPolicyDocument, variables)(),
    ...options
  }
    )};

export const ComponentRuleSettingsDocument = new TypedDocumentString(`
    query ComponentRuleSettings($workspaceId: ID) {
  componentRuleSettings(workspaceId: $workspaceId) {
    observeMode
    approvalExpiresInHours
    inherited
  }
}
    `);

export const useComponentRuleSettingsQuery = <
      TData = ComponentRuleSettingsQuery,
      TError = unknown
    >(
      variables?: ComponentRuleSettingsQueryVariables,
      options?: Omit<UseQueryOptions<ComponentRuleSettingsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ComponentRuleSettingsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ComponentRuleSettingsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['ComponentRuleSettings'] : ['ComponentRuleSettings', variables],
    queryFn: fetcher<ComponentRuleSettingsQuery, ComponentRuleSettingsQueryVariables>(ComponentRuleSettingsDocument, variables),
    ...options
  }
    )};

export const ComponentRulesDocument = new TypedDocumentString(`
    query ComponentRules($componentName: String, $workspaceId: ID) {
  componentRules(componentName: $componentName, workspaceId: $workspaceId) {
    id
    componentName
    componentTitle
    componentIcon
    toolName
    toolRiskLevel
    phase
    ruleAction
    condition
    description
    enabled
    strict
    approvalChannels {
      clusterElementName
      componentName
      componentVersion
      connectionId
      parameters
    }
    workspaceId
  }
}
    `);

export const useComponentRulesQuery = <
      TData = ComponentRulesQuery,
      TError = unknown
    >(
      variables?: ComponentRulesQueryVariables,
      options?: Omit<UseQueryOptions<ComponentRulesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ComponentRulesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ComponentRulesQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['ComponentRules'] : ['ComponentRules', variables],
    queryFn: fetcher<ComponentRulesQuery, ComponentRulesQueryVariables>(ComponentRulesDocument, variables),
    ...options
  }
    )};

export const DeleteComponentRuleDocument = new TypedDocumentString(`
    mutation DeleteComponentRule($id: ID!) {
  deleteComponentRule(id: $id)
}
    `);

export const useDeleteComponentRuleMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteComponentRuleMutation, TError, DeleteComponentRuleMutationVariables, TContext>) => {
    
    return useMutation<DeleteComponentRuleMutation, TError, DeleteComponentRuleMutationVariables, TContext>(
      {
    mutationKey: ['DeleteComponentRule'],
    mutationFn: (variables?: DeleteComponentRuleMutationVariables) => fetcher<DeleteComponentRuleMutation, DeleteComponentRuleMutationVariables>(DeleteComponentRuleDocument, variables)(),
    ...options
  }
    )};

export const ResetComponentRuleSettingsDocument = new TypedDocumentString(`
    mutation ResetComponentRuleSettings($workspaceId: ID!) {
  resetComponentRuleSettings(workspaceId: $workspaceId) {
    observeMode
    approvalExpiresInHours
    inherited
  }
}
    `);

export const useResetComponentRuleSettingsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<ResetComponentRuleSettingsMutation, TError, ResetComponentRuleSettingsMutationVariables, TContext>) => {
    
    return useMutation<ResetComponentRuleSettingsMutation, TError, ResetComponentRuleSettingsMutationVariables, TContext>(
      {
    mutationKey: ['ResetComponentRuleSettings'],
    mutationFn: (variables?: ResetComponentRuleSettingsMutationVariables) => fetcher<ResetComponentRuleSettingsMutation, ResetComponentRuleSettingsMutationVariables>(ResetComponentRuleSettingsDocument, variables)(),
    ...options
  }
    )};

export const SaveComponentRuleDocument = new TypedDocumentString(`
    mutation SaveComponentRule($id: ID, $componentName: String!, $toolName: String, $phase: ComponentRulePhase!, $ruleAction: ComponentRuleActionType!, $condition: String!, $description: String, $enabled: Boolean!, $strict: Boolean!, $approvalChannels: [ComponentRuleApprovalChannelInput!], $workspaceId: ID) {
  saveComponentRule(
    id: $id
    componentName: $componentName
    toolName: $toolName
    phase: $phase
    ruleAction: $ruleAction
    condition: $condition
    description: $description
    enabled: $enabled
    strict: $strict
    approvalChannels: $approvalChannels
    workspaceId: $workspaceId
  ) {
    id
    componentName
    componentTitle
    componentIcon
    toolName
    toolRiskLevel
    phase
    ruleAction
    condition
    description
    enabled
    strict
    approvalChannels {
      clusterElementName
      componentName
      componentVersion
      connectionId
      parameters
    }
    workspaceId
  }
}
    `);

export const useSaveComponentRuleMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<SaveComponentRuleMutation, TError, SaveComponentRuleMutationVariables, TContext>) => {
    
    return useMutation<SaveComponentRuleMutation, TError, SaveComponentRuleMutationVariables, TContext>(
      {
    mutationKey: ['SaveComponentRule'],
    mutationFn: (variables?: SaveComponentRuleMutationVariables) => fetcher<SaveComponentRuleMutation, SaveComponentRuleMutationVariables>(SaveComponentRuleDocument, variables)(),
    ...options
  }
    )};

export const UpdateComponentRuleSettingsDocument = new TypedDocumentString(`
    mutation UpdateComponentRuleSettings($observeMode: Boolean!, $approvalExpiresInHours: Int!, $workspaceId: ID) {
  updateComponentRuleSettings(
    observeMode: $observeMode
    approvalExpiresInHours: $approvalExpiresInHours
    workspaceId: $workspaceId
  ) {
    observeMode
    approvalExpiresInHours
    inherited
  }
}
    `);

export const useUpdateComponentRuleSettingsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateComponentRuleSettingsMutation, TError, UpdateComponentRuleSettingsMutationVariables, TContext>) => {
    
    return useMutation<UpdateComponentRuleSettingsMutation, TError, UpdateComponentRuleSettingsMutationVariables, TContext>(
      {
    mutationKey: ['UpdateComponentRuleSettings'],
    mutationFn: (variables?: UpdateComponentRuleSettingsMutationVariables) => fetcher<UpdateComponentRuleSettingsMutation, UpdateComponentRuleSettingsMutationVariables>(UpdateComponentRuleSettingsDocument, variables)(),
    ...options
  }
    )};

export const AdminApiKeysDocument = new TypedDocumentString(`
    query adminApiKeys {
  adminApiKeys {
    id
    name
    secretKey
    lastUsedDate
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
  }
}
    `);

export const useAdminApiKeysQuery = <
      TData = AdminApiKeysQuery,
      TError = unknown
    >(
      variables?: AdminApiKeysQueryVariables,
      options?: Omit<UseQueryOptions<AdminApiKeysQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AdminApiKeysQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AdminApiKeysQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['adminApiKeys'] : ['adminApiKeys', variables],
    queryFn: fetcher<AdminApiKeysQuery, AdminApiKeysQueryVariables>(AdminApiKeysDocument, variables),
    ...options
  }
    )};

export const ApiKeysDocument = new TypedDocumentString(`
    query apiKeys($environmentId: ID!, $type: PlatformType!) {
  apiKeys(environmentId: $environmentId, type: $type) {
    id
    name
    secretKey
    lastUsedDate
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
  }
}
    `);

export const useApiKeysQuery = <
      TData = ApiKeysQuery,
      TError = unknown
    >(
      variables: ApiKeysQueryVariables,
      options?: Omit<UseQueryOptions<ApiKeysQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ApiKeysQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ApiKeysQuery, TError, TData>(
      {
    queryKey: ['apiKeys', variables],
    queryFn: fetcher<ApiKeysQuery, ApiKeysQueryVariables>(ApiKeysDocument, variables),
    ...options
  }
    )};

export const ClusterElementComponentConnectionsDocument = new TypedDocumentString(`
    query clusterElementComponentConnections($workflowId: String!, $workflowNodeName: String!, $clusterElementType: String!, $clusterElementWorkflowNodeName: String!) {
  clusterElementComponentConnections(
    workflowId: $workflowId
    workflowNodeName: $workflowNodeName
    clusterElementType: $clusterElementType
    clusterElementWorkflowNodeName: $clusterElementWorkflowNodeName
  ) {
    componentName
    componentVersion
    key
    required
    workflowNodeName
  }
}
    `);

export const useClusterElementComponentConnectionsQuery = <
      TData = ClusterElementComponentConnectionsQuery,
      TError = unknown
    >(
      variables: ClusterElementComponentConnectionsQueryVariables,
      options?: Omit<UseQueryOptions<ClusterElementComponentConnectionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ClusterElementComponentConnectionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ClusterElementComponentConnectionsQuery, TError, TData>(
      {
    queryKey: ['clusterElementComponentConnections', variables],
    queryFn: fetcher<ClusterElementComponentConnectionsQuery, ClusterElementComponentConnectionsQueryVariables>(ClusterElementComponentConnectionsDocument, variables),
    ...options
  }
    )};

export const ClusterElementDefinitionDocument = new TypedDocumentString(`
    query clusterElementDefinition($componentName: String!, $componentVersion: Int!, $clusterElementName: String!) {
  clusterElementDefinition(
    componentName: $componentName
    componentVersion: $componentVersion
    clusterElementName: $clusterElementName
  ) {
    componentName
    componentVersion
    description
    name
    title
    properties {
      advancedOption
      description
      displayCondition
      expressionEnabled
      hidden
      name
      required
      type
      ... on StringProperty {
        controlType
        defaultValue
        label
        placeholder
        options {
          description
          label
          value
        }
        optionsDataSource {
          optionsLookupDependsOn
        }
      }
      ... on IntegerProperty {
        controlType
        integerDefaultValue: defaultValue
        label
        placeholder
        options {
          description
          label
          value
        }
        optionsDataSource {
          optionsLookupDependsOn
        }
      }
      ... on NumberProperty {
        controlType
        label
        numberDefaultValue: defaultValue
        placeholder
        options {
          description
          label
          value
        }
        optionsDataSource {
          optionsLookupDependsOn
        }
      }
      ... on BooleanProperty {
        booleanDefaultValue: defaultValue
        controlType
        label
        placeholder
      }
      ... on ArrayProperty {
        arrayDefaultValue: defaultValue
        controlType
        label
        placeholder
        optionsDataSource {
          optionsLookupDependsOn
        }
        items {
          advancedOption
          description
          displayCondition
          expressionEnabled
          hidden
          name
          required
          type
          ... on StringProperty {
            controlType
            defaultValue
            label
            placeholder
            options {
              description
              label
              value
            }
            optionsDataSource {
              optionsLookupDependsOn
            }
          }
          ... on IntegerProperty {
            controlType
            integerDefaultValue: defaultValue
            label
            placeholder
            options {
              description
              label
              value
            }
            optionsDataSource {
              optionsLookupDependsOn
            }
          }
          ... on NumberProperty {
            controlType
            label
            numberDefaultValue: defaultValue
            placeholder
            options {
              description
              label
              value
            }
            optionsDataSource {
              optionsLookupDependsOn
            }
          }
          ... on BooleanProperty {
            booleanDefaultValue: defaultValue
            controlType
            label
            placeholder
          }
          ... on ArrayProperty {
            arrayDefaultValue: defaultValue
            controlType
            label
            placeholder
          }
          ... on ObjectProperty {
            controlType
            label
            objectDefaultValue: defaultValue
            placeholder
            properties {
              advancedOption
              description
              displayCondition
              expressionEnabled
              hidden
              name
              required
              type
              ... on StringProperty {
                controlType
                defaultValue
                label
                placeholder
                options {
                  description
                  label
                  value
                }
                optionsDataSource {
                  optionsLookupDependsOn
                }
              }
              ... on IntegerProperty {
                controlType
                integerDefaultValue: defaultValue
                label
                placeholder
                options {
                  description
                  label
                  value
                }
                optionsDataSource {
                  optionsLookupDependsOn
                }
              }
              ... on NumberProperty {
                controlType
                label
                numberDefaultValue: defaultValue
                placeholder
                options {
                  description
                  label
                  value
                }
                optionsDataSource {
                  optionsLookupDependsOn
                }
              }
              ... on BooleanProperty {
                booleanDefaultValue: defaultValue
                controlType
                label
                placeholder
              }
              ... on ArrayProperty {
                arrayDefaultValue: defaultValue
                controlType
                label
                placeholder
              }
              ... on DateProperty {
                controlType
                dateDefaultValue: defaultValue
                label
                placeholder
              }
              ... on DateTimeProperty {
                controlType
                dateTimeDefaultValue: defaultValue
                label
                placeholder
              }
              ... on TimeProperty {
                controlType
                label
                placeholder
                timeDefaultValue: defaultValue
              }
              ... on NullProperty {
                controlType
                label
                placeholder
              }
              ... on DynamicPropertiesProperty {
                propertiesDataSource {
                  propertiesLookupDependsOn
                }
              }
            }
          }
          ... on DateProperty {
            controlType
            dateDefaultValue: defaultValue
            label
            placeholder
          }
          ... on DateTimeProperty {
            controlType
            dateTimeDefaultValue: defaultValue
            label
            placeholder
          }
          ... on TimeProperty {
            controlType
            label
            placeholder
            timeDefaultValue: defaultValue
          }
          ... on NullProperty {
            controlType
            label
            placeholder
          }
          ... on DynamicPropertiesProperty {
            propertiesDataSource {
              propertiesLookupDependsOn
            }
          }
        }
      }
      ... on ObjectProperty {
        controlType
        label
        objectDefaultValue: defaultValue
        placeholder
        optionsDataSource {
          optionsLookupDependsOn
        }
        properties {
          advancedOption
          description
          displayCondition
          expressionEnabled
          hidden
          name
          required
          type
          ... on StringProperty {
            controlType
            defaultValue
            label
            placeholder
            options {
              description
              label
              value
            }
            optionsDataSource {
              optionsLookupDependsOn
            }
          }
          ... on IntegerProperty {
            controlType
            integerDefaultValue: defaultValue
            label
            placeholder
            options {
              description
              label
              value
            }
            optionsDataSource {
              optionsLookupDependsOn
            }
          }
          ... on NumberProperty {
            controlType
            label
            numberDefaultValue: defaultValue
            placeholder
            options {
              description
              label
              value
            }
            optionsDataSource {
              optionsLookupDependsOn
            }
          }
          ... on BooleanProperty {
            booleanDefaultValue: defaultValue
            controlType
            label
            placeholder
          }
          ... on ArrayProperty {
            arrayDefaultValue: defaultValue
            controlType
            label
            placeholder
          }
          ... on ObjectProperty {
            controlType
            label
            objectDefaultValue: defaultValue
            placeholder
          }
          ... on DateProperty {
            controlType
            dateDefaultValue: defaultValue
            label
            placeholder
          }
          ... on DateTimeProperty {
            controlType
            dateTimeDefaultValue: defaultValue
            label
            placeholder
          }
          ... on TimeProperty {
            controlType
            label
            placeholder
            timeDefaultValue: defaultValue
          }
          ... on NullProperty {
            controlType
            label
            placeholder
          }
          ... on DynamicPropertiesProperty {
            propertiesDataSource {
              propertiesLookupDependsOn
            }
          }
        }
      }
      ... on DateProperty {
        controlType
        dateDefaultValue: defaultValue
        label
        placeholder
      }
      ... on DateTimeProperty {
        controlType
        dateTimeDefaultValue: defaultValue
        label
        placeholder
      }
      ... on TimeProperty {
        controlType
        label
        placeholder
        timeDefaultValue: defaultValue
      }
      ... on NullProperty {
        controlType
        label
        placeholder
      }
      ... on DynamicPropertiesProperty {
        propertiesDataSource {
          propertiesLookupDependsOn
        }
      }
    }
  }
}
    `);

export const useClusterElementDefinitionQuery = <
      TData = ClusterElementDefinitionQuery,
      TError = unknown
    >(
      variables: ClusterElementDefinitionQueryVariables,
      options?: Omit<UseQueryOptions<ClusterElementDefinitionQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ClusterElementDefinitionQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ClusterElementDefinitionQuery, TError, TData>(
      {
    queryKey: ['clusterElementDefinition', variables],
    queryFn: fetcher<ClusterElementDefinitionQuery, ClusterElementDefinitionQueryVariables>(ClusterElementDefinitionDocument, variables),
    ...options
  }
    )};

export const ClusterElementMissingRequiredPropertiesDocument = new TypedDocumentString(`
    query ClusterElementMissingRequiredProperties($workflowId: String!, $workflowNodeName: String!, $clusterElementType: String!, $clusterElementWorkflowNodeName: String!) {
  clusterElementMissingRequiredProperties(
    workflowId: $workflowId
    workflowNodeName: $workflowNodeName
    clusterElementType: $clusterElementType
    clusterElementWorkflowNodeName: $clusterElementWorkflowNodeName
  )
}
    `);

export const useClusterElementMissingRequiredPropertiesQuery = <
      TData = ClusterElementMissingRequiredPropertiesQuery,
      TError = unknown
    >(
      variables: ClusterElementMissingRequiredPropertiesQueryVariables,
      options?: Omit<UseQueryOptions<ClusterElementMissingRequiredPropertiesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ClusterElementMissingRequiredPropertiesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ClusterElementMissingRequiredPropertiesQuery, TError, TData>(
      {
    queryKey: ['ClusterElementMissingRequiredProperties', variables],
    queryFn: fetcher<ClusterElementMissingRequiredPropertiesQuery, ClusterElementMissingRequiredPropertiesQueryVariables>(ClusterElementMissingRequiredPropertiesDocument, variables),
    ...options
  }
    )};

export const ClusterElementDynamicPropertiesDocument = new TypedDocumentString(`
    query clusterElementDynamicProperties($componentName: String!, $componentVersion: Int!, $clusterElementName: String!, $propertyName: String!, $connectionId: Long, $inputParameters: Map, $lookupDependsOnPaths: [String!], $mcpComponentId: ID, $mcpServerId: ID) {
  clusterElementDynamicProperties(
    componentName: $componentName
    componentVersion: $componentVersion
    clusterElementName: $clusterElementName
    propertyName: $propertyName
    connectionId: $connectionId
    inputParameters: $inputParameters
    lookupDependsOnPaths: $lookupDependsOnPaths
    mcpComponentId: $mcpComponentId
    mcpServerId: $mcpServerId
  ) {
    advancedOption
    description
    displayCondition
    expressionEnabled
    hidden
    name
    required
    type
    ... on StringProperty {
      controlType
      label
      placeholder
      options {
        description
        label
        value
      }
      optionsDataSource {
        optionsLookupDependsOn
      }
    }
    ... on IntegerProperty {
      controlType
      label
      placeholder
      options {
        description
        label
        value
      }
      optionsDataSource {
        optionsLookupDependsOn
      }
    }
    ... on NumberProperty {
      controlType
      label
      placeholder
      options {
        description
        label
        value
      }
      optionsDataSource {
        optionsLookupDependsOn
      }
    }
    ... on BooleanProperty {
      controlType
      label
      placeholder
    }
    ... on ArrayProperty {
      controlType
      label
      placeholder
      optionsDataSource {
        optionsLookupDependsOn
      }
      items {
        advancedOption
        description
        displayCondition
        expressionEnabled
        hidden
        name
        required
        type
        ... on StringProperty {
          controlType
          label
          placeholder
          options {
            description
            label
            value
          }
          optionsDataSource {
            optionsLookupDependsOn
          }
        }
        ... on IntegerProperty {
          controlType
          label
          placeholder
          options {
            description
            label
            value
          }
          optionsDataSource {
            optionsLookupDependsOn
          }
        }
        ... on NumberProperty {
          controlType
          label
          placeholder
          options {
            description
            label
            value
          }
          optionsDataSource {
            optionsLookupDependsOn
          }
        }
        ... on BooleanProperty {
          controlType
          label
          placeholder
        }
        ... on ArrayProperty {
          controlType
          label
          placeholder
        }
        ... on ObjectProperty {
          controlType
          label
          placeholder
        }
        ... on DateProperty {
          controlType
          label
          placeholder
        }
        ... on DateTimeProperty {
          controlType
          label
          placeholder
        }
        ... on TimeProperty {
          controlType
          label
          placeholder
        }
        ... on NullProperty {
          controlType
          label
          placeholder
        }
        ... on DynamicPropertiesProperty {
          propertiesDataSource {
            propertiesLookupDependsOn
          }
        }
      }
    }
    ... on ObjectProperty {
      controlType
      label
      placeholder
      optionsDataSource {
        optionsLookupDependsOn
      }
      properties {
        advancedOption
        description
        displayCondition
        expressionEnabled
        hidden
        name
        required
        type
        ... on StringProperty {
          controlType
          label
          placeholder
          options {
            description
            label
            value
          }
          optionsDataSource {
            optionsLookupDependsOn
          }
        }
        ... on IntegerProperty {
          controlType
          label
          placeholder
          options {
            description
            label
            value
          }
          optionsDataSource {
            optionsLookupDependsOn
          }
        }
        ... on NumberProperty {
          controlType
          label
          placeholder
          options {
            description
            label
            value
          }
          optionsDataSource {
            optionsLookupDependsOn
          }
        }
        ... on BooleanProperty {
          controlType
          label
          placeholder
        }
        ... on ArrayProperty {
          controlType
          label
          placeholder
        }
        ... on ObjectProperty {
          controlType
          label
          placeholder
        }
        ... on DateProperty {
          controlType
          label
          placeholder
        }
        ... on DateTimeProperty {
          controlType
          label
          placeholder
        }
        ... on TimeProperty {
          controlType
          label
          placeholder
        }
        ... on NullProperty {
          controlType
          label
          placeholder
        }
        ... on DynamicPropertiesProperty {
          propertiesDataSource {
            propertiesLookupDependsOn
          }
        }
      }
    }
    ... on DateProperty {
      controlType
      label
      placeholder
    }
    ... on DateTimeProperty {
      controlType
      label
      placeholder
    }
    ... on TimeProperty {
      controlType
      label
      placeholder
    }
    ... on NullProperty {
      controlType
      label
      placeholder
    }
    ... on DynamicPropertiesProperty {
      propertiesDataSource {
        propertiesLookupDependsOn
      }
    }
  }
}
    `);

export const useClusterElementDynamicPropertiesQuery = <
      TData = ClusterElementDynamicPropertiesQuery,
      TError = unknown
    >(
      variables: ClusterElementDynamicPropertiesQueryVariables,
      options?: Omit<UseQueryOptions<ClusterElementDynamicPropertiesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ClusterElementDynamicPropertiesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ClusterElementDynamicPropertiesQuery, TError, TData>(
      {
    queryKey: ['clusterElementDynamicProperties', variables],
    queryFn: fetcher<ClusterElementDynamicPropertiesQuery, ClusterElementDynamicPropertiesQueryVariables>(ClusterElementDynamicPropertiesDocument, variables),
    ...options
  }
    )};

export const ClusterElementOptionsDocument = new TypedDocumentString(`
    query clusterElementOptions($componentName: String!, $componentVersion: Int!, $clusterElementName: String!, $propertyName: String!, $connectionId: Long, $inputParameters: Map, $lookupDependsOnPaths: [String!], $mcpComponentId: ID, $mcpServerId: ID) {
  clusterElementOptions(
    componentName: $componentName
    componentVersion: $componentVersion
    clusterElementName: $clusterElementName
    propertyName: $propertyName
    connectionId: $connectionId
    inputParameters: $inputParameters
    lookupDependsOnPaths: $lookupDependsOnPaths
    mcpComponentId: $mcpComponentId
    mcpServerId: $mcpServerId
  ) {
    description
    label
    value
  }
}
    `);

export const useClusterElementOptionsQuery = <
      TData = ClusterElementOptionsQuery,
      TError = unknown
    >(
      variables: ClusterElementOptionsQueryVariables,
      options?: Omit<UseQueryOptions<ClusterElementOptionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ClusterElementOptionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ClusterElementOptionsQuery, TError, TData>(
      {
    queryKey: ['clusterElementOptions', variables],
    queryFn: fetcher<ClusterElementOptionsQuery, ClusterElementOptionsQueryVariables>(ClusterElementOptionsDocument, variables),
    ...options
  }
    )};

export const ClusterElementScriptInputDocument = new TypedDocumentString(`
    query clusterElementScriptInput($workflowId: String!, $workflowNodeName: String!, $clusterElementType: String!, $clusterElementWorkflowNodeName: String!, $environmentId: Long!) {
  clusterElementScriptInput(
    workflowId: $workflowId
    workflowNodeName: $workflowNodeName
    clusterElementType: $clusterElementType
    clusterElementWorkflowNodeName: $clusterElementWorkflowNodeName
    environmentId: $environmentId
  )
}
    `);

export const useClusterElementScriptInputQuery = <
      TData = ClusterElementScriptInputQuery,
      TError = unknown
    >(
      variables: ClusterElementScriptInputQueryVariables,
      options?: Omit<UseQueryOptions<ClusterElementScriptInputQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ClusterElementScriptInputQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ClusterElementScriptInputQuery, TError, TData>(
      {
    queryKey: ['clusterElementScriptInput', variables],
    queryFn: fetcher<ClusterElementScriptInputQuery, ClusterElementScriptInputQueryVariables>(ClusterElementScriptInputDocument, variables),
    ...options
  }
    )};

export const ComponentDefinitionSearchDocument = new TypedDocumentString(`
    query ComponentDefinitionSearch($platformType: PlatformType!, $query: String!) {
  componentDefinitionSearch(platformType: $platformType, query: $query) {
    name
    title
    icon
    description
    version
    actionsCount
    triggersCount
    clusterElementsCount
    clusterRoot
    deprecated
    componentCategories {
      name
      label
    }
    actions {
      deprecated
      name
      title
      description
    }
    triggers {
      name
      title
      description
    }
    clusterElements {
      type {
        name
        label
      }
    }
  }
}
    `);

export const useComponentDefinitionSearchQuery = <
      TData = ComponentDefinitionSearchQuery,
      TError = unknown
    >(
      variables: ComponentDefinitionSearchQueryVariables,
      options?: Omit<UseQueryOptions<ComponentDefinitionSearchQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ComponentDefinitionSearchQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ComponentDefinitionSearchQuery, TError, TData>(
      {
    queryKey: ['ComponentDefinitionSearch', variables],
    queryFn: fetcher<ComponentDefinitionSearchQuery, ComponentDefinitionSearchQueryVariables>(ComponentDefinitionSearchDocument, variables),
    ...options
  }
    )};

export const ComponentPropertyDisplayConditionsDocument = new TypedDocumentString(`
    query componentPropertyDisplayConditions($componentName: String!, $componentVersion: Int!, $operationName: String!, $operationType: ComponentOperationType!, $parameters: Map) {
  componentPropertyDisplayConditions(
    componentName: $componentName
    componentVersion: $componentVersion
    operationName: $operationName
    operationType: $operationType
    parameters: $parameters
  )
}
    `);

export const useComponentPropertyDisplayConditionsQuery = <
      TData = ComponentPropertyDisplayConditionsQuery,
      TError = unknown
    >(
      variables: ComponentPropertyDisplayConditionsQueryVariables,
      options?: Omit<UseQueryOptions<ComponentPropertyDisplayConditionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ComponentPropertyDisplayConditionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ComponentPropertyDisplayConditionsQuery, TError, TData>(
      {
    queryKey: ['componentPropertyDisplayConditions', variables],
    queryFn: fetcher<ComponentPropertyDisplayConditionsQuery, ComponentPropertyDisplayConditionsQueryVariables>(ComponentPropertyDisplayConditionsDocument, variables),
    ...options
  }
    )};

export const CreateApiKeyDocument = new TypedDocumentString(`
    mutation createApiKey($name: String!, $environmentId: ID, $type: PlatformType) {
  createApiKey(name: $name, environmentId: $environmentId, type: $type)
}
    `);

export const useCreateApiKeyMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateApiKeyMutation, TError, CreateApiKeyMutationVariables, TContext>) => {
    
    return useMutation<CreateApiKeyMutation, TError, CreateApiKeyMutationVariables, TContext>(
      {
    mutationKey: ['createApiKey'],
    mutationFn: (variables?: CreateApiKeyMutationVariables) => fetcher<CreateApiKeyMutation, CreateApiKeyMutationVariables>(CreateApiKeyDocument, variables)(),
    ...options
  }
    )};

export const CreateMcpComponentDocument = new TypedDocumentString(`
    mutation createMcpComponent($input: McpComponentInput!) {
  createMcpComponent(input: $input) {
    id
    componentName
    componentVersion
    title
    mcpServerId
    connectionId
  }
}
    `);

export const useCreateMcpComponentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateMcpComponentMutation, TError, CreateMcpComponentMutationVariables, TContext>) => {
    
    return useMutation<CreateMcpComponentMutation, TError, CreateMcpComponentMutationVariables, TContext>(
      {
    mutationKey: ['createMcpComponent'],
    mutationFn: (variables?: CreateMcpComponentMutationVariables) => fetcher<CreateMcpComponentMutation, CreateMcpComponentMutationVariables>(CreateMcpComponentDocument, variables)(),
    ...options
  }
    )};

export const CreateMcpComponentWithToolsDocument = new TypedDocumentString(`
    mutation createMcpComponentWithTools($input: McpComponentWithToolsInput!) {
  createMcpComponentWithTools(input: $input) {
    id
    componentName
    componentVersion
    title
    mcpServerId
    connectionId
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    version
  }
}
    `);

export const useCreateMcpComponentWithToolsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateMcpComponentWithToolsMutation, TError, CreateMcpComponentWithToolsMutationVariables, TContext>) => {
    
    return useMutation<CreateMcpComponentWithToolsMutation, TError, CreateMcpComponentWithToolsMutationVariables, TContext>(
      {
    mutationKey: ['createMcpComponentWithTools'],
    mutationFn: (variables?: CreateMcpComponentWithToolsMutationVariables) => fetcher<CreateMcpComponentWithToolsMutation, CreateMcpComponentWithToolsMutationVariables>(CreateMcpComponentWithToolsDocument, variables)(),
    ...options
  }
    )};

export const CreateMcpToolDocument = new TypedDocumentString(`
    mutation createMcpTool($input: McpToolInput!) {
  createMcpTool(input: $input) {
    id
    name
    mcpComponentId
    parameters
  }
}
    `);

export const useCreateMcpToolMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateMcpToolMutation, TError, CreateMcpToolMutationVariables, TContext>) => {
    
    return useMutation<CreateMcpToolMutation, TError, CreateMcpToolMutationVariables, TContext>(
      {
    mutationKey: ['createMcpTool'],
    mutationFn: (variables?: CreateMcpToolMutationVariables) => fetcher<CreateMcpToolMutation, CreateMcpToolMutationVariables>(CreateMcpToolDocument, variables)(),
    ...options
  }
    )};

export const DeleteApiKeyDocument = new TypedDocumentString(`
    mutation deleteApiKey($id: ID!) {
  deleteApiKey(id: $id)
}
    `);

export const useDeleteApiKeyMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteApiKeyMutation, TError, DeleteApiKeyMutationVariables, TContext>) => {
    
    return useMutation<DeleteApiKeyMutation, TError, DeleteApiKeyMutationVariables, TContext>(
      {
    mutationKey: ['deleteApiKey'],
    mutationFn: (variables?: DeleteApiKeyMutationVariables) => fetcher<DeleteApiKeyMutation, DeleteApiKeyMutationVariables>(DeleteApiKeyDocument, variables)(),
    ...options
  }
    )};

export const DeleteMcpComponentDocument = new TypedDocumentString(`
    mutation deleteMcpComponent($id: ID!) {
  deleteMcpComponent(id: $id)
}
    `);

export const useDeleteMcpComponentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteMcpComponentMutation, TError, DeleteMcpComponentMutationVariables, TContext>) => {
    
    return useMutation<DeleteMcpComponentMutation, TError, DeleteMcpComponentMutationVariables, TContext>(
      {
    mutationKey: ['deleteMcpComponent'],
    mutationFn: (variables?: DeleteMcpComponentMutationVariables) => fetcher<DeleteMcpComponentMutation, DeleteMcpComponentMutationVariables>(DeleteMcpComponentDocument, variables)(),
    ...options
  }
    )};

export const DeleteMcpToolDocument = new TypedDocumentString(`
    mutation deleteMcpTool($id: ID!) {
  deleteMcpTool(id: $id)
}
    `);

export const useDeleteMcpToolMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteMcpToolMutation, TError, DeleteMcpToolMutationVariables, TContext>) => {
    
    return useMutation<DeleteMcpToolMutation, TError, DeleteMcpToolMutationVariables, TContext>(
      {
    mutationKey: ['deleteMcpTool'],
    mutationFn: (variables?: DeleteMcpToolMutationVariables) => fetcher<DeleteMcpToolMutation, DeleteMcpToolMutationVariables>(DeleteMcpToolDocument, variables)(),
    ...options
  }
    )};

export const EnvironmentsDocument = new TypedDocumentString(`
    query environments {
  environments {
    id
    name
  }
}
    `);

export const useEnvironmentsQuery = <
      TData = EnvironmentsQuery,
      TError = unknown
    >(
      variables?: EnvironmentsQueryVariables,
      options?: Omit<UseQueryOptions<EnvironmentsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EnvironmentsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EnvironmentsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['environments'] : ['environments', variables],
    queryFn: fetcher<EnvironmentsQuery, EnvironmentsQueryVariables>(EnvironmentsDocument, variables),
    ...options
  }
    )};

export const EvaluatorFunctionDefinitionsDocument = new TypedDocumentString(`
    query evaluatorFunctionDefinitions {
  evaluatorFunctionDefinitions {
    name
    title
    description
    summary
    category
    returnType
    example
    parameters {
      name
      description
      type
      required
    }
  }
}
    `);

export const useEvaluatorFunctionDefinitionsQuery = <
      TData = EvaluatorFunctionDefinitionsQuery,
      TError = unknown
    >(
      variables?: EvaluatorFunctionDefinitionsQueryVariables,
      options?: Omit<UseQueryOptions<EvaluatorFunctionDefinitionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<EvaluatorFunctionDefinitionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<EvaluatorFunctionDefinitionsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['evaluatorFunctionDefinitions'] : ['evaluatorFunctionDefinitions', variables],
    queryFn: fetcher<EvaluatorFunctionDefinitionsQuery, EvaluatorFunctionDefinitionsQueryVariables>(EvaluatorFunctionDefinitionsDocument, variables),
    ...options
  }
    )};

export const ManagementMcpServerCanonicalUrlDocument = new TypedDocumentString(`
    query managementMcpServerCanonicalUrl {
  managementMcpServerCanonicalUrl
}
    `);

export const useManagementMcpServerCanonicalUrlQuery = <
      TData = ManagementMcpServerCanonicalUrlQuery,
      TError = unknown
    >(
      variables?: ManagementMcpServerCanonicalUrlQueryVariables,
      options?: Omit<UseQueryOptions<ManagementMcpServerCanonicalUrlQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ManagementMcpServerCanonicalUrlQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ManagementMcpServerCanonicalUrlQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['managementMcpServerCanonicalUrl'] : ['managementMcpServerCanonicalUrl', variables],
    queryFn: fetcher<ManagementMcpServerCanonicalUrlQuery, ManagementMcpServerCanonicalUrlQueryVariables>(ManagementMcpServerCanonicalUrlDocument, variables),
    ...options
  }
    )};

export const ManagementMcpServerUrlDocument = new TypedDocumentString(`
    query managementMcpServerUrl {
  managementMcpServerUrl
}
    `);

export const useManagementMcpServerUrlQuery = <
      TData = ManagementMcpServerUrlQuery,
      TError = unknown
    >(
      variables?: ManagementMcpServerUrlQueryVariables,
      options?: Omit<UseQueryOptions<ManagementMcpServerUrlQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ManagementMcpServerUrlQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ManagementMcpServerUrlQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['managementMcpServerUrl'] : ['managementMcpServerUrl', variables],
    queryFn: fetcher<ManagementMcpServerUrlQuery, ManagementMcpServerUrlQueryVariables>(ManagementMcpServerUrlDocument, variables),
    ...options
  }
    )};

export const ManagementMcpToolSectionsDocument = new TypedDocumentString(`
    query managementMcpToolSections {
  managementMcpToolSections {
    alwaysOn
    areas {
      alwaysOn
      description
      enabled
      id
      title
      tools {
        adminOnly
        area
        description
        enabled
        name
        section
        title
      }
    }
    description
    enabled
    id
    title
    tools {
      adminOnly
      area
      description
      enabled
      name
      section
      title
    }
  }
}
    `);

export const useManagementMcpToolSectionsQuery = <
      TData = ManagementMcpToolSectionsQuery,
      TError = unknown
    >(
      variables?: ManagementMcpToolSectionsQueryVariables,
      options?: Omit<UseQueryOptions<ManagementMcpToolSectionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ManagementMcpToolSectionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ManagementMcpToolSectionsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['managementMcpToolSections'] : ['managementMcpToolSections', variables],
    queryFn: fetcher<ManagementMcpToolSectionsQuery, ManagementMcpToolSectionsQueryVariables>(ManagementMcpToolSectionsDocument, variables),
    ...options
  }
    )};

export const McpComponentsByServerIdDocument = new TypedDocumentString(`
    query mcpComponentsByServerId($mcpServerId: ID!) {
  mcpComponentsByServerId(mcpServerId: $mcpServerId) {
    id
    componentName
    componentVersion
    title
    connectionId
    lastModifiedDate
    mcpServerCatalogEntry {
      component
      slug
      title
    }
    mcpServerId
    mcpTools {
      id
      enabled
      mcpComponentId
      name
      parameters
      title
      version
    }
    requiredAuthorities
    version
  }
}
    `);

export const useMcpComponentsByServerIdQuery = <
      TData = McpComponentsByServerIdQuery,
      TError = unknown
    >(
      variables: McpComponentsByServerIdQueryVariables,
      options?: Omit<UseQueryOptions<McpComponentsByServerIdQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<McpComponentsByServerIdQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<McpComponentsByServerIdQuery, TError, TData>(
      {
    queryKey: ['mcpComponentsByServerId', variables],
    queryFn: fetcher<McpComponentsByServerIdQuery, McpComponentsByServerIdQueryVariables>(McpComponentsByServerIdDocument, variables),
    ...options
  }
    )};

export const McpServerMcpClientToolsDocument = new TypedDocumentString(`
    query mcpServerMcpClientTools($mcpServerId: ID!, $connectionId: ID!) {
  mcpServerMcpClientTools(mcpServerId: $mcpServerId, connectionId: $connectionId) {
    name
    title
    description
    readOnly
  }
}
    `);

export const useMcpServerMcpClientToolsQuery = <
      TData = McpServerMcpClientToolsQuery,
      TError = unknown
    >(
      variables: McpServerMcpClientToolsQueryVariables,
      options?: Omit<UseQueryOptions<McpServerMcpClientToolsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<McpServerMcpClientToolsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<McpServerMcpClientToolsQuery, TError, TData>(
      {
    queryKey: ['mcpServerMcpClientTools', variables],
    queryFn: fetcher<McpServerMcpClientToolsQuery, McpServerMcpClientToolsQueryVariables>(McpServerMcpClientToolsDocument, variables),
    ...options
  }
    )};

export const McpToolsByComponentIdDocument = new TypedDocumentString(`
    query mcpToolsByComponentId($mcpComponentId: ID!) {
  mcpToolsByComponentId(mcpComponentId: $mcpComponentId) {
    id
    enabled
    name
    title
    mcpComponentId
    parameters
    version
  }
}
    `);

export const useMcpToolsByComponentIdQuery = <
      TData = McpToolsByComponentIdQuery,
      TError = unknown
    >(
      variables: McpToolsByComponentIdQueryVariables,
      options?: Omit<UseQueryOptions<McpToolsByComponentIdQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<McpToolsByComponentIdQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<McpToolsByComponentIdQuery, TError, TData>(
      {
    queryKey: ['mcpToolsByComponentId', variables],
    queryFn: fetcher<McpToolsByComponentIdQuery, McpToolsByComponentIdQueryVariables>(McpToolsByComponentIdDocument, variables),
    ...options
  }
    )};

export const SaveClusterElementTestConfigurationConnectionDocument = new TypedDocumentString(`
    mutation saveClusterElementTestConfigurationConnection($workflowId: String!, $workflowNodeName: String!, $clusterElementType: String!, $clusterElementWorkflowNodeName: String!, $workflowConnectionKey: String!, $connectionId: Long!, $environmentId: Long!) {
  saveClusterElementTestConfigurationConnection(
    workflowId: $workflowId
    workflowNodeName: $workflowNodeName
    clusterElementType: $clusterElementType
    clusterElementWorkflowNodeName: $clusterElementWorkflowNodeName
    workflowConnectionKey: $workflowConnectionKey
    connectionId: $connectionId
    environmentId: $environmentId
  )
}
    `);

export const useSaveClusterElementTestConfigurationConnectionMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<SaveClusterElementTestConfigurationConnectionMutation, TError, SaveClusterElementTestConfigurationConnectionMutationVariables, TContext>) => {
    
    return useMutation<SaveClusterElementTestConfigurationConnectionMutation, TError, SaveClusterElementTestConfigurationConnectionMutationVariables, TContext>(
      {
    mutationKey: ['saveClusterElementTestConfigurationConnection'],
    mutationFn: (variables?: SaveClusterElementTestConfigurationConnectionMutationVariables) => fetcher<SaveClusterElementTestConfigurationConnectionMutation, SaveClusterElementTestConfigurationConnectionMutationVariables>(SaveClusterElementTestConfigurationConnectionDocument, variables)(),
    ...options
  }
    )};

export const SaveClusterElementTestOutputDocument = new TypedDocumentString(`
    mutation saveClusterElementTestOutput($workflowId: String!, $workflowNodeName: String!, $clusterElementType: String!, $clusterElementWorkflowNodeName: String!, $environmentId: Long!, $inputParameters: Map) {
  saveClusterElementTestOutput(
    workflowId: $workflowId
    workflowNodeName: $workflowNodeName
    clusterElementType: $clusterElementType
    clusterElementWorkflowNodeName: $clusterElementWorkflowNodeName
    environmentId: $environmentId
    inputParameters: $inputParameters
  ) {
    id
    workflowId
    workflowNodeName
  }
}
    `);

export const useSaveClusterElementTestOutputMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<SaveClusterElementTestOutputMutation, TError, SaveClusterElementTestOutputMutationVariables, TContext>) => {
    
    return useMutation<SaveClusterElementTestOutputMutation, TError, SaveClusterElementTestOutputMutationVariables, TContext>(
      {
    mutationKey: ['saveClusterElementTestOutput'],
    mutationFn: (variables?: SaveClusterElementTestOutputMutationVariables) => fetcher<SaveClusterElementTestOutputMutation, SaveClusterElementTestOutputMutationVariables>(SaveClusterElementTestOutputDocument, variables)(),
    ...options
  }
    )};

export const SaveWorkflowTestConfigurationConnectionDocument = new TypedDocumentString(`
    mutation saveWorkflowTestConfigurationConnection($workflowId: String!, $workflowNodeName: String!, $workflowConnectionKey: String!, $connectionId: Long!, $environmentId: Long!) {
  saveWorkflowTestConfigurationConnection(
    workflowId: $workflowId
    workflowNodeName: $workflowNodeName
    workflowConnectionKey: $workflowConnectionKey
    connectionId: $connectionId
    environmentId: $environmentId
  )
}
    `);

export const useSaveWorkflowTestConfigurationConnectionMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<SaveWorkflowTestConfigurationConnectionMutation, TError, SaveWorkflowTestConfigurationConnectionMutationVariables, TContext>) => {
    
    return useMutation<SaveWorkflowTestConfigurationConnectionMutation, TError, SaveWorkflowTestConfigurationConnectionMutationVariables, TContext>(
      {
    mutationKey: ['saveWorkflowTestConfigurationConnection'],
    mutationFn: (variables?: SaveWorkflowTestConfigurationConnectionMutationVariables) => fetcher<SaveWorkflowTestConfigurationConnectionMutation, SaveWorkflowTestConfigurationConnectionMutationVariables>(SaveWorkflowTestConfigurationConnectionDocument, variables)(),
    ...options
  }
    )};

export const StopScriptTestDocument = new TypedDocumentString(`
    mutation stopScriptTest($executionId: String!) {
  stopScriptTest(executionId: $executionId)
}
    `);

export const useStopScriptTestMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<StopScriptTestMutation, TError, StopScriptTestMutationVariables, TContext>) => {
    
    return useMutation<StopScriptTestMutation, TError, StopScriptTestMutationVariables, TContext>(
      {
    mutationKey: ['stopScriptTest'],
    mutationFn: (variables?: StopScriptTestMutationVariables) => fetcher<StopScriptTestMutation, StopScriptTestMutationVariables>(StopScriptTestDocument, variables)(),
    ...options
  }
    )};

export const TestClusterElementScriptDocument = new TypedDocumentString(`
    mutation testClusterElementScript($workflowId: String!, $workflowNodeName: String!, $clusterElementType: String!, $clusterElementWorkflowNodeName: String!, $environmentId: Long!, $executionId: String, $inputParameters: Map) {
  testClusterElementScript(
    workflowId: $workflowId
    workflowNodeName: $workflowNodeName
    clusterElementType: $clusterElementType
    clusterElementWorkflowNodeName: $clusterElementWorkflowNodeName
    environmentId: $environmentId
    executionId: $executionId
    inputParameters: $inputParameters
  ) {
    error {
      message
      stackTrace
    }
    output
  }
}
    `);

export const useTestClusterElementScriptMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<TestClusterElementScriptMutation, TError, TestClusterElementScriptMutationVariables, TContext>) => {
    
    return useMutation<TestClusterElementScriptMutation, TError, TestClusterElementScriptMutationVariables, TContext>(
      {
    mutationKey: ['testClusterElementScript'],
    mutationFn: (variables?: TestClusterElementScriptMutationVariables) => fetcher<TestClusterElementScriptMutation, TestClusterElementScriptMutationVariables>(TestClusterElementScriptDocument, variables)(),
    ...options
  }
    )};

export const TestWorkflowNodeScriptDocument = new TypedDocumentString(`
    mutation testWorkflowNodeScript($workflowId: String!, $workflowNodeName: String!, $environmentId: Long!, $executionId: String, $inputParameters: Map) {
  testWorkflowNodeScript(
    workflowId: $workflowId
    workflowNodeName: $workflowNodeName
    environmentId: $environmentId
    executionId: $executionId
    inputParameters: $inputParameters
  ) {
    error {
      message
      stackTrace
    }
    output
  }
}
    `);

export const useTestWorkflowNodeScriptMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<TestWorkflowNodeScriptMutation, TError, TestWorkflowNodeScriptMutationVariables, TContext>) => {
    
    return useMutation<TestWorkflowNodeScriptMutation, TError, TestWorkflowNodeScriptMutationVariables, TContext>(
      {
    mutationKey: ['testWorkflowNodeScript'],
    mutationFn: (variables?: TestWorkflowNodeScriptMutationVariables) => fetcher<TestWorkflowNodeScriptMutation, TestWorkflowNodeScriptMutationVariables>(TestWorkflowNodeScriptDocument, variables)(),
    ...options
  }
    )};

export const UpdateApiKeyDocument = new TypedDocumentString(`
    mutation updateApiKey($id: ID!, $name: String!) {
  updateApiKey(id: $id, name: $name)
}
    `);

export const useUpdateApiKeyMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateApiKeyMutation, TError, UpdateApiKeyMutationVariables, TContext>) => {
    
    return useMutation<UpdateApiKeyMutation, TError, UpdateApiKeyMutationVariables, TContext>(
      {
    mutationKey: ['updateApiKey'],
    mutationFn: (variables?: UpdateApiKeyMutationVariables) => fetcher<UpdateApiKeyMutation, UpdateApiKeyMutationVariables>(UpdateApiKeyDocument, variables)(),
    ...options
  }
    )};

export const UpdateManagementMcpServerUrlDocument = new TypedDocumentString(`
    mutation updateManagementMcpServerUrl {
  updateManagementMcpServerUrl
}
    `);

export const useUpdateManagementMcpServerUrlMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateManagementMcpServerUrlMutation, TError, UpdateManagementMcpServerUrlMutationVariables, TContext>) => {
    
    return useMutation<UpdateManagementMcpServerUrlMutation, TError, UpdateManagementMcpServerUrlMutationVariables, TContext>(
      {
    mutationKey: ['updateManagementMcpServerUrl'],
    mutationFn: (variables?: UpdateManagementMcpServerUrlMutationVariables) => fetcher<UpdateManagementMcpServerUrlMutation, UpdateManagementMcpServerUrlMutationVariables>(UpdateManagementMcpServerUrlDocument, variables)(),
    ...options
  }
    )};

export const UpdateManagementMcpToolAreaEnabledDocument = new TypedDocumentString(`
    mutation updateManagementMcpToolAreaEnabled($area: ManagementMcpToolAreaId!, $enabled: Boolean!) {
  updateManagementMcpToolAreaEnabled(area: $area, enabled: $enabled)
}
    `);

export const useUpdateManagementMcpToolAreaEnabledMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateManagementMcpToolAreaEnabledMutation, TError, UpdateManagementMcpToolAreaEnabledMutationVariables, TContext>) => {
    
    return useMutation<UpdateManagementMcpToolAreaEnabledMutation, TError, UpdateManagementMcpToolAreaEnabledMutationVariables, TContext>(
      {
    mutationKey: ['updateManagementMcpToolAreaEnabled'],
    mutationFn: (variables?: UpdateManagementMcpToolAreaEnabledMutationVariables) => fetcher<UpdateManagementMcpToolAreaEnabledMutation, UpdateManagementMcpToolAreaEnabledMutationVariables>(UpdateManagementMcpToolAreaEnabledDocument, variables)(),
    ...options
  }
    )};

export const UpdateManagementMcpToolEnabledDocument = new TypedDocumentString(`
    mutation updateManagementMcpToolEnabled($enabled: Boolean!, $toolName: String!) {
  updateManagementMcpToolEnabled(enabled: $enabled, toolName: $toolName)
}
    `);

export const useUpdateManagementMcpToolEnabledMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateManagementMcpToolEnabledMutation, TError, UpdateManagementMcpToolEnabledMutationVariables, TContext>) => {
    
    return useMutation<UpdateManagementMcpToolEnabledMutation, TError, UpdateManagementMcpToolEnabledMutationVariables, TContext>(
      {
    mutationKey: ['updateManagementMcpToolEnabled'],
    mutationFn: (variables?: UpdateManagementMcpToolEnabledMutationVariables) => fetcher<UpdateManagementMcpToolEnabledMutation, UpdateManagementMcpToolEnabledMutationVariables>(UpdateManagementMcpToolEnabledDocument, variables)(),
    ...options
  }
    )};

export const UpdateManagementMcpToolSectionEnabledDocument = new TypedDocumentString(`
    mutation updateManagementMcpToolSectionEnabled($section: ManagementMcpToolSectionId!, $enabled: Boolean!) {
  updateManagementMcpToolSectionEnabled(section: $section, enabled: $enabled)
}
    `);

export const useUpdateManagementMcpToolSectionEnabledMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateManagementMcpToolSectionEnabledMutation, TError, UpdateManagementMcpToolSectionEnabledMutationVariables, TContext>) => {
    
    return useMutation<UpdateManagementMcpToolSectionEnabledMutation, TError, UpdateManagementMcpToolSectionEnabledMutationVariables, TContext>(
      {
    mutationKey: ['updateManagementMcpToolSectionEnabled'],
    mutationFn: (variables?: UpdateManagementMcpToolSectionEnabledMutationVariables) => fetcher<UpdateManagementMcpToolSectionEnabledMutation, UpdateManagementMcpToolSectionEnabledMutationVariables>(UpdateManagementMcpToolSectionEnabledDocument, variables)(),
    ...options
  }
    )};

export const UpdateMcpComponentWithToolsDocument = new TypedDocumentString(`
    mutation updateMcpComponentWithTools($id: ID!, $input: McpComponentWithToolsInput!) {
  updateMcpComponentWithTools(id: $id, input: $input) {
    id
    componentName
    componentVersion
    title
    mcpServerId
    connectionId
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    version
  }
}
    `);

export const useUpdateMcpComponentWithToolsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateMcpComponentWithToolsMutation, TError, UpdateMcpComponentWithToolsMutationVariables, TContext>) => {
    
    return useMutation<UpdateMcpComponentWithToolsMutation, TError, UpdateMcpComponentWithToolsMutationVariables, TContext>(
      {
    mutationKey: ['updateMcpComponentWithTools'],
    mutationFn: (variables?: UpdateMcpComponentWithToolsMutationVariables) => fetcher<UpdateMcpComponentWithToolsMutation, UpdateMcpComponentWithToolsMutationVariables>(UpdateMcpComponentWithToolsDocument, variables)(),
    ...options
  }
    )};

export const UpdateMcpServerUrlDocument = new TypedDocumentString(`
    mutation updateMcpServerUrl($id: ID!) {
  updateMcpServerUrl(id: $id)
}
    `);

export const useUpdateMcpServerUrlMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateMcpServerUrlMutation, TError, UpdateMcpServerUrlMutationVariables, TContext>) => {
    
    return useMutation<UpdateMcpServerUrlMutation, TError, UpdateMcpServerUrlMutationVariables, TContext>(
      {
    mutationKey: ['updateMcpServerUrl'],
    mutationFn: (variables?: UpdateMcpServerUrlMutationVariables) => fetcher<UpdateMcpServerUrlMutation, UpdateMcpServerUrlMutationVariables>(UpdateMcpServerUrlDocument, variables)(),
    ...options
  }
    )};

export const UpdateMcpToolDocument = new TypedDocumentString(`
    mutation updateMcpTool($id: ID!, $input: McpToolInput!) {
  updateMcpTool(id: $id, input: $input) {
    id
    name
    mcpComponentId
    parameters
    version
  }
}
    `);

export const useUpdateMcpToolMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateMcpToolMutation, TError, UpdateMcpToolMutationVariables, TContext>) => {
    
    return useMutation<UpdateMcpToolMutation, TError, UpdateMcpToolMutationVariables, TContext>(
      {
    mutationKey: ['updateMcpTool'],
    mutationFn: (variables?: UpdateMcpToolMutationVariables) => fetcher<UpdateMcpToolMutation, UpdateMcpToolMutationVariables>(UpdateMcpToolDocument, variables)(),
    ...options
  }
    )};

export const ValidateWorkflowDocument = new TypedDocumentString(`
    query ValidateWorkflow($workflowDefinition: String!, $workflowId: String, $environmentId: Long) {
  validateWorkflow(
    workflow: $workflowDefinition
    workflowId: $workflowId
    environmentId: $environmentId
  ) {
    errors
    warnings
    nodeIssues {
      nodeName
      propertyPath
      kind
      severity
      message
    }
  }
}
    `);

export const useValidateWorkflowQuery = <
      TData = ValidateWorkflowQuery,
      TError = unknown
    >(
      variables: ValidateWorkflowQueryVariables,
      options?: Omit<UseQueryOptions<ValidateWorkflowQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ValidateWorkflowQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ValidateWorkflowQuery, TError, TData>(
      {
    queryKey: ['ValidateWorkflow', variables],
    queryFn: fetcher<ValidateWorkflowQuery, ValidateWorkflowQueryVariables>(ValidateWorkflowDocument, variables),
    ...options
  }
    )};

export const ValidateWorkflowByIdDocument = new TypedDocumentString(`
    query ValidateWorkflowById($workflowId: String!) {
  validateWorkflowById(workflowId: $workflowId) {
    errors
    warnings
  }
}
    `);

export const useValidateWorkflowByIdQuery = <
      TData = ValidateWorkflowByIdQuery,
      TError = unknown
    >(
      variables: ValidateWorkflowByIdQueryVariables,
      options?: Omit<UseQueryOptions<ValidateWorkflowByIdQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<ValidateWorkflowByIdQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<ValidateWorkflowByIdQuery, TError, TData>(
      {
    queryKey: ['ValidateWorkflowById', variables],
    queryFn: fetcher<ValidateWorkflowByIdQuery, ValidateWorkflowByIdQueryVariables>(ValidateWorkflowByIdDocument, variables),
    ...options
  }
    )};

export const WorkflowNodeComponentConnectionsDocument = new TypedDocumentString(`
    query workflowNodeComponentConnections($workflowId: String!, $workflowNodeName: String!) {
  workflowNodeComponentConnections(
    workflowId: $workflowId
    workflowNodeName: $workflowNodeName
  ) {
    componentName
    componentVersion
    key
    required
    workflowNodeName
  }
}
    `);

export const useWorkflowNodeComponentConnectionsQuery = <
      TData = WorkflowNodeComponentConnectionsQuery,
      TError = unknown
    >(
      variables: WorkflowNodeComponentConnectionsQueryVariables,
      options?: Omit<UseQueryOptions<WorkflowNodeComponentConnectionsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<WorkflowNodeComponentConnectionsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<WorkflowNodeComponentConnectionsQuery, TError, TData>(
      {
    queryKey: ['workflowNodeComponentConnections', variables],
    queryFn: fetcher<WorkflowNodeComponentConnectionsQuery, WorkflowNodeComponentConnectionsQueryVariables>(WorkflowNodeComponentConnectionsDocument, variables),
    ...options
  }
    )};

export const WorkflowNodeMcpClientToolsDocument = new TypedDocumentString(`
    query workflowNodeMcpClientTools($workflowId: String!, $workflowNodeName: String!, $clusterElementWorkflowNodeName: String!, $environmentId: ID!) {
  workflowNodeMcpClientTools(
    workflowId: $workflowId
    workflowNodeName: $workflowNodeName
    clusterElementWorkflowNodeName: $clusterElementWorkflowNodeName
    environmentId: $environmentId
  ) {
    name
    title
    description
    readOnly
  }
}
    `);

export const useWorkflowNodeMcpClientToolsQuery = <
      TData = WorkflowNodeMcpClientToolsQuery,
      TError = unknown
    >(
      variables: WorkflowNodeMcpClientToolsQueryVariables,
      options?: Omit<UseQueryOptions<WorkflowNodeMcpClientToolsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<WorkflowNodeMcpClientToolsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<WorkflowNodeMcpClientToolsQuery, TError, TData>(
      {
    queryKey: ['workflowNodeMcpClientTools', variables],
    queryFn: fetcher<WorkflowNodeMcpClientToolsQuery, WorkflowNodeMcpClientToolsQueryVariables>(WorkflowNodeMcpClientToolsDocument, variables),
    ...options
  }
    )};

export const WorkflowNodeMissingRequiredPropertiesDocument = new TypedDocumentString(`
    query WorkflowNodeMissingRequiredProperties($workflowId: String!, $workflowNodeName: String!) {
  workflowNodeMissingRequiredProperties(
    workflowId: $workflowId
    workflowNodeName: $workflowNodeName
  )
}
    `);

export const useWorkflowNodeMissingRequiredPropertiesQuery = <
      TData = WorkflowNodeMissingRequiredPropertiesQuery,
      TError = unknown
    >(
      variables: WorkflowNodeMissingRequiredPropertiesQueryVariables,
      options?: Omit<UseQueryOptions<WorkflowNodeMissingRequiredPropertiesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<WorkflowNodeMissingRequiredPropertiesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<WorkflowNodeMissingRequiredPropertiesQuery, TError, TData>(
      {
    queryKey: ['WorkflowNodeMissingRequiredProperties', variables],
    queryFn: fetcher<WorkflowNodeMissingRequiredPropertiesQuery, WorkflowNodeMissingRequiredPropertiesQueryVariables>(WorkflowNodeMissingRequiredPropertiesDocument, variables),
    ...options
  }
    )};

export const WorkflowNodeScriptInputDocument = new TypedDocumentString(`
    query workflowNodeScriptInput($workflowId: String!, $workflowNodeName: String!, $environmentId: Long!) {
  workflowNodeScriptInput(
    workflowId: $workflowId
    workflowNodeName: $workflowNodeName
    environmentId: $environmentId
  )
}
    `);

export const useWorkflowNodeScriptInputQuery = <
      TData = WorkflowNodeScriptInputQuery,
      TError = unknown
    >(
      variables: WorkflowNodeScriptInputQueryVariables,
      options?: Omit<UseQueryOptions<WorkflowNodeScriptInputQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<WorkflowNodeScriptInputQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<WorkflowNodeScriptInputQuery, TError, TData>(
      {
    queryKey: ['workflowNodeScriptInput', variables],
    queryFn: fetcher<WorkflowNodeScriptInputQuery, WorkflowNodeScriptInputQueryVariables>(WorkflowNodeScriptInputDocument, variables),
    ...options
  }
    )};

export const ExplainPropertyValueDocument = new TypedDocumentString(`
    mutation explainPropertyValue($input: ExplainPropertyValueInput!) {
  explainPropertyValue(input: $input) {
    explanation
    error
  }
}
    `);

export const useExplainPropertyValueMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<ExplainPropertyValueMutation, TError, ExplainPropertyValueMutationVariables, TContext>) => {
    
    return useMutation<ExplainPropertyValueMutation, TError, ExplainPropertyValueMutationVariables, TContext>(
      {
    mutationKey: ['explainPropertyValue'],
    mutationFn: (variables?: ExplainPropertyValueMutationVariables) => fetcher<ExplainPropertyValueMutation, ExplainPropertyValueMutationVariables>(ExplainPropertyValueDocument, variables)(),
    ...options
  }
    )};

export const GeneratePropertyValueDocument = new TypedDocumentString(`
    mutation generatePropertyValue($input: GeneratePropertyValueInput!) {
  generatePropertyValue(input: $input) {
    value
    valid
    message
  }
}
    `);

export const useGeneratePropertyValueMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<GeneratePropertyValueMutation, TError, GeneratePropertyValueMutationVariables, TContext>) => {
    
    return useMutation<GeneratePropertyValueMutation, TError, GeneratePropertyValueMutationVariables, TContext>(
      {
    mutationKey: ['generatePropertyValue'],
    mutationFn: (variables?: GeneratePropertyValueMutationVariables) => fetcher<GeneratePropertyValueMutation, GeneratePropertyValueMutationVariables>(GeneratePropertyValueDocument, variables)(),
    ...options
  }
    )};

export const GenerateWorkflowDescriptionDocument = new TypedDocumentString(`
    mutation generateWorkflowDescription($input: GenerateWorkflowDescriptionInput!) {
  generateWorkflowDescription(input: $input) {
    value
  }
}
    `);

export const useGenerateWorkflowDescriptionMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<GenerateWorkflowDescriptionMutation, TError, GenerateWorkflowDescriptionMutationVariables, TContext>) => {
    
    return useMutation<GenerateWorkflowDescriptionMutation, TError, GenerateWorkflowDescriptionMutationVariables, TContext>(
      {
    mutationKey: ['generateWorkflowDescription'],
    mutationFn: (variables?: GenerateWorkflowDescriptionMutationVariables) => fetcher<GenerateWorkflowDescriptionMutation, GenerateWorkflowDescriptionMutationVariables>(GenerateWorkflowDescriptionDocument, variables)(),
    ...options
  }
    )};

export const CreateCustomComponentDocument = new TypedDocumentString(`
    mutation createCustomComponent($name: String!, $language: CustomComponentLanguage!) {
  createCustomComponent(name: $name, language: $language) {
    id
    name
    language
  }
}
    `);

export const useCreateCustomComponentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateCustomComponentMutation, TError, CreateCustomComponentMutationVariables, TContext>) => {
    
    return useMutation<CreateCustomComponentMutation, TError, CreateCustomComponentMutationVariables, TContext>(
      {
    mutationKey: ['createCustomComponent'],
    mutationFn: (variables?: CreateCustomComponentMutationVariables) => fetcher<CreateCustomComponentMutation, CreateCustomComponentMutationVariables>(CreateCustomComponentDocument, variables)(),
    ...options
  }
    )};

export const CustomComponentDocument = new TypedDocumentString(`
    query customComponent($id: ID!) {
  customComponent(id: $id) {
    id
    name
    title
    description
    icon
    componentVersion
    enabled
    language
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    status
    publishedDate
    version
  }
}
    `);

export const useCustomComponentQuery = <
      TData = CustomComponentQuery,
      TError = unknown
    >(
      variables: CustomComponentQueryVariables,
      options?: Omit<UseQueryOptions<CustomComponentQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<CustomComponentQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<CustomComponentQuery, TError, TData>(
      {
    queryKey: ['customComponent', variables],
    queryFn: fetcher<CustomComponentQuery, CustomComponentQueryVariables>(CustomComponentDocument, variables),
    ...options
  }
    )};

export const CustomComponentDefinitionDocument = new TypedDocumentString(`
    query customComponentDefinition($id: ID!) {
  customComponentDefinition(id: $id) {
    actions {
      name
      title
      description
    }
    triggers {
      name
      title
      description
    }
  }
}
    `);

export const useCustomComponentDefinitionQuery = <
      TData = CustomComponentDefinitionQuery,
      TError = unknown
    >(
      variables: CustomComponentDefinitionQueryVariables,
      options?: Omit<UseQueryOptions<CustomComponentDefinitionQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<CustomComponentDefinitionQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<CustomComponentDefinitionQuery, TError, TData>(
      {
    queryKey: ['customComponentDefinition', variables],
    queryFn: fetcher<CustomComponentDefinitionQuery, CustomComponentDefinitionQueryVariables>(CustomComponentDefinitionDocument, variables),
    ...options
  }
    )};

export const CustomComponentSourceDocument = new TypedDocumentString(`
    query customComponentSource($id: ID!) {
  customComponentSource(id: $id)
}
    `);

export const useCustomComponentSourceQuery = <
      TData = CustomComponentSourceQuery,
      TError = unknown
    >(
      variables: CustomComponentSourceQueryVariables,
      options?: Omit<UseQueryOptions<CustomComponentSourceQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<CustomComponentSourceQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<CustomComponentSourceQuery, TError, TData>(
      {
    queryKey: ['customComponentSource', variables],
    queryFn: fetcher<CustomComponentSourceQuery, CustomComponentSourceQueryVariables>(CustomComponentSourceDocument, variables),
    ...options
  }
    )};

export const CustomComponentsDocument = new TypedDocumentString(`
    query customComponents {
  customComponents {
    id
    name
    title
    description
    icon
    componentVersion
    enabled
    language
    createdBy
    createdDate
    lastModifiedBy
    lastModifiedDate
    status
    publishedDate
    version
  }
}
    `);

export const useCustomComponentsQuery = <
      TData = CustomComponentsQuery,
      TError = unknown
    >(
      variables?: CustomComponentsQueryVariables,
      options?: Omit<UseQueryOptions<CustomComponentsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<CustomComponentsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<CustomComponentsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['customComponents'] : ['customComponents', variables],
    queryFn: fetcher<CustomComponentsQuery, CustomComponentsQueryVariables>(CustomComponentsDocument, variables),
    ...options
  }
    )};

export const DeleteCustomComponentDocument = new TypedDocumentString(`
    mutation deleteCustomComponent($id: ID!) {
  deleteCustomComponent(id: $id)
}
    `);

export const useDeleteCustomComponentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteCustomComponentMutation, TError, DeleteCustomComponentMutationVariables, TContext>) => {
    
    return useMutation<DeleteCustomComponentMutation, TError, DeleteCustomComponentMutationVariables, TContext>(
      {
    mutationKey: ['deleteCustomComponent'],
    mutationFn: (variables?: DeleteCustomComponentMutationVariables) => fetcher<DeleteCustomComponentMutation, DeleteCustomComponentMutationVariables>(DeleteCustomComponentDocument, variables)(),
    ...options
  }
    )};

export const EnableCustomComponentDocument = new TypedDocumentString(`
    mutation enableCustomComponent($id: ID!, $enable: Boolean!) {
  enableCustomComponent(id: $id, enable: $enable)
}
    `);

export const useEnableCustomComponentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<EnableCustomComponentMutation, TError, EnableCustomComponentMutationVariables, TContext>) => {
    
    return useMutation<EnableCustomComponentMutation, TError, EnableCustomComponentMutationVariables, TContext>(
      {
    mutationKey: ['enableCustomComponent'],
    mutationFn: (variables?: EnableCustomComponentMutationVariables) => fetcher<EnableCustomComponentMutation, EnableCustomComponentMutationVariables>(EnableCustomComponentDocument, variables)(),
    ...options
  }
    )};

export const PublishCustomComponentDocument = new TypedDocumentString(`
    mutation publishCustomComponent($id: ID!) {
  publishCustomComponent(id: $id) {
    id
    publishedDate
    status
  }
}
    `);

export const usePublishCustomComponentMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<PublishCustomComponentMutation, TError, PublishCustomComponentMutationVariables, TContext>) => {
    
    return useMutation<PublishCustomComponentMutation, TError, PublishCustomComponentMutationVariables, TContext>(
      {
    mutationKey: ['publishCustomComponent'],
    mutationFn: (variables?: PublishCustomComponentMutationVariables) => fetcher<PublishCustomComponentMutation, PublishCustomComponentMutationVariables>(PublishCustomComponentDocument, variables)(),
    ...options
  }
    )};

export const UpdateCustomComponentSourceDocument = new TypedDocumentString(`
    mutation updateCustomComponentSource($id: ID!, $content: String!) {
  updateCustomComponentSource(id: $id, content: $content) {
    id
    componentVersion
    status
  }
}
    `);

export const useUpdateCustomComponentSourceMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateCustomComponentSourceMutation, TError, UpdateCustomComponentSourceMutationVariables, TContext>) => {
    
    return useMutation<UpdateCustomComponentSourceMutation, TError, UpdateCustomComponentSourceMutationVariables, TContext>(
      {
    mutationKey: ['updateCustomComponentSource'],
    mutationFn: (variables?: UpdateCustomComponentSourceMutationVariables) => fetcher<UpdateCustomComponentSourceMutation, UpdateCustomComponentSourceMutationVariables>(UpdateCustomComponentSourceDocument, variables)(),
    ...options
  }
    )};

export const McpServerCatalogDocument = new TypedDocumentString(`
    query mcpServerCatalog {
  mcpServerCatalog {
    slug
    title
    description
    url
    urlParameters
    transportType
    authentication {
      type
      dynamicClientRegistration
      clientIdMetadataDocument
      authorizationUrl
      tokenUrl
      pkce
      scopes
      headers {
        name
        description
        secret
        prefix
      }
    }
    websiteUrl
    component
  }
}
    `);

export const useMcpServerCatalogQuery = <
      TData = McpServerCatalogQuery,
      TError = unknown
    >(
      variables?: McpServerCatalogQueryVariables,
      options?: Omit<UseQueryOptions<McpServerCatalogQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<McpServerCatalogQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<McpServerCatalogQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['mcpServerCatalog'] : ['mcpServerCatalog', variables],
    queryFn: fetcher<McpServerCatalogQuery, McpServerCatalogQueryVariables>(McpServerCatalogDocument, variables),
    ...options
  }
    )};

export const DeleteRegisteredClientDocument = new TypedDocumentString(`
    mutation deleteRegisteredClient($id: ID!) {
  deleteRegisteredClient(id: $id)
}
    `);

export const useDeleteRegisteredClientMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteRegisteredClientMutation, TError, DeleteRegisteredClientMutationVariables, TContext>) => {
    
    return useMutation<DeleteRegisteredClientMutation, TError, DeleteRegisteredClientMutationVariables, TContext>(
      {
    mutationKey: ['deleteRegisteredClient'],
    mutationFn: (variables?: DeleteRegisteredClientMutationVariables) => fetcher<DeleteRegisteredClientMutation, DeleteRegisteredClientMutationVariables>(DeleteRegisteredClientDocument, variables)(),
    ...options
  }
    )};

export const Oauth2ConsentClientDocument = new TypedDocumentString(`
    query oauth2ConsentClient($clientId: String!) {
  oauth2ConsentClient(clientId: $clientId) {
    clientId
    clientName
    redirectHosts
  }
}
    `);

export const useOauth2ConsentClientQuery = <
      TData = Oauth2ConsentClientQuery,
      TError = unknown
    >(
      variables: Oauth2ConsentClientQueryVariables,
      options?: Omit<UseQueryOptions<Oauth2ConsentClientQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<Oauth2ConsentClientQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<Oauth2ConsentClientQuery, TError, TData>(
      {
    queryKey: ['oauth2ConsentClient', variables],
    queryFn: fetcher<Oauth2ConsentClientQuery, Oauth2ConsentClientQueryVariables>(Oauth2ConsentClientDocument, variables),
    ...options
  }
    )};

export const RegisteredClientGrantsDocument = new TypedDocumentString(`
    query registeredClientGrants($registeredClientId: ID!) {
  registeredClientGrants(registeredClientId: $registeredClientId) {
    authorizedAt
    expiresAt
    lastIssuedAt
    mcpServers
    principalName
    scopes
  }
}
    `);

export const useRegisteredClientGrantsQuery = <
      TData = RegisteredClientGrantsQuery,
      TError = unknown
    >(
      variables: RegisteredClientGrantsQueryVariables,
      options?: Omit<UseQueryOptions<RegisteredClientGrantsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<RegisteredClientGrantsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<RegisteredClientGrantsQuery, TError, TData>(
      {
    queryKey: ['registeredClientGrants', variables],
    queryFn: fetcher<RegisteredClientGrantsQuery, RegisteredClientGrantsQueryVariables>(RegisteredClientGrantsDocument, variables),
    ...options
  }
    )};

export const RegisteredClientsDocument = new TypedDocumentString(`
    query registeredClients {
  registeredClients {
    authorizationGrantTypes
    clientId
    clientIdIssuedAt
    clientName
    deletable
    grantCount
    grantedScopes
    id
    redirectUris
    scopes
  }
}
    `);

export const useRegisteredClientsQuery = <
      TData = RegisteredClientsQuery,
      TError = unknown
    >(
      variables?: RegisteredClientsQueryVariables,
      options?: Omit<UseQueryOptions<RegisteredClientsQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<RegisteredClientsQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<RegisteredClientsQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['registeredClients'] : ['registeredClients', variables],
    queryFn: fetcher<RegisteredClientsQuery, RegisteredClientsQueryVariables>(RegisteredClientsDocument, variables),
    ...options
  }
    )};

export const RevokeRegisteredClientGrantDocument = new TypedDocumentString(`
    mutation revokeRegisteredClientGrant($registeredClientId: ID!, $principalName: String!) {
  revokeRegisteredClientGrant(
    registeredClientId: $registeredClientId
    principalName: $principalName
  )
}
    `);

export const useRevokeRegisteredClientGrantMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RevokeRegisteredClientGrantMutation, TError, RevokeRegisteredClientGrantMutationVariables, TContext>) => {
    
    return useMutation<RevokeRegisteredClientGrantMutation, TError, RevokeRegisteredClientGrantMutationVariables, TContext>(
      {
    mutationKey: ['revokeRegisteredClientGrant'],
    mutationFn: (variables?: RevokeRegisteredClientGrantMutationVariables) => fetcher<RevokeRegisteredClientGrantMutation, RevokeRegisteredClientGrantMutationVariables>(RevokeRegisteredClientGrantDocument, variables)(),
    ...options
  }
    )};

export const RevokeRegisteredClientGrantsDocument = new TypedDocumentString(`
    mutation revokeRegisteredClientGrants($registeredClientId: ID!) {
  revokeRegisteredClientGrants(registeredClientId: $registeredClientId)
}
    `);

export const useRevokeRegisteredClientGrantsMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RevokeRegisteredClientGrantsMutation, TError, RevokeRegisteredClientGrantsMutationVariables, TContext>) => {
    
    return useMutation<RevokeRegisteredClientGrantsMutation, TError, RevokeRegisteredClientGrantsMutationVariables, TContext>(
      {
    mutationKey: ['revokeRegisteredClientGrants'],
    mutationFn: (variables?: RevokeRegisteredClientGrantsMutationVariables) => fetcher<RevokeRegisteredClientGrantsMutation, RevokeRegisteredClientGrantsMutationVariables>(RevokeRegisteredClientGrantsDocument, variables)(),
    ...options
  }
    )};

export const AuthoritiesDocument = new TypedDocumentString(`
    query authorities {
  authorities
}
    `);

export const useAuthoritiesQuery = <
      TData = AuthoritiesQuery,
      TError = unknown
    >(
      variables?: AuthoritiesQueryVariables,
      options?: Omit<UseQueryOptions<AuthoritiesQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<AuthoritiesQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<AuthoritiesQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['authorities'] : ['authorities', variables],
    queryFn: fetcher<AuthoritiesQuery, AuthoritiesQueryVariables>(AuthoritiesDocument, variables),
    ...options
  }
    )};

export const CreateIdentityProviderDocument = new TypedDocumentString(`
    mutation createIdentityProvider($input: IdentityProviderInput!) {
  createIdentityProvider(input: $input) {
    autoProvision
    clientId
    createdBy
    createdDate
    defaultAuthority
    domains
    enabled
    enforced
    id
    issuerUri
    lastModifiedBy
    lastModifiedDate
    metadataUri
    mfaMethod
    mfaRequired
    name
    nameIdFormat
    scopes
    signingCertificate
    type
  }
}
    `);

export const useCreateIdentityProviderMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<CreateIdentityProviderMutation, TError, CreateIdentityProviderMutationVariables, TContext>) => {
    
    return useMutation<CreateIdentityProviderMutation, TError, CreateIdentityProviderMutationVariables, TContext>(
      {
    mutationKey: ['createIdentityProvider'],
    mutationFn: (variables?: CreateIdentityProviderMutationVariables) => fetcher<CreateIdentityProviderMutation, CreateIdentityProviderMutationVariables>(CreateIdentityProviderDocument, variables)(),
    ...options
  }
    )};

export const DeleteIdentityProviderDocument = new TypedDocumentString(`
    mutation deleteIdentityProvider($id: ID!) {
  deleteIdentityProvider(id: $id)
}
    `);

export const useDeleteIdentityProviderMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteIdentityProviderMutation, TError, DeleteIdentityProviderMutationVariables, TContext>) => {
    
    return useMutation<DeleteIdentityProviderMutation, TError, DeleteIdentityProviderMutationVariables, TContext>(
      {
    mutationKey: ['deleteIdentityProvider'],
    mutationFn: (variables?: DeleteIdentityProviderMutationVariables) => fetcher<DeleteIdentityProviderMutation, DeleteIdentityProviderMutationVariables>(DeleteIdentityProviderDocument, variables)(),
    ...options
  }
    )};

export const DeleteUserDocument = new TypedDocumentString(`
    mutation deleteUser($login: String!) {
  deleteUser(login: $login)
}
    `);

export const useDeleteUserMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteUserMutation, TError, DeleteUserMutationVariables, TContext>) => {
    
    return useMutation<DeleteUserMutation, TError, DeleteUserMutationVariables, TContext>(
      {
    mutationKey: ['deleteUser'],
    mutationFn: (variables?: DeleteUserMutationVariables) => fetcher<DeleteUserMutation, DeleteUserMutationVariables>(DeleteUserDocument, variables)(),
    ...options
  }
    )};

export const GenerateIdentityProviderScimKeyDocument = new TypedDocumentString(`
    mutation generateIdentityProviderScimKey($id: ID!) {
  generateIdentityProviderScimKey(id: $id)
}
    `);

export const useGenerateIdentityProviderScimKeyMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<GenerateIdentityProviderScimKeyMutation, TError, GenerateIdentityProviderScimKeyMutationVariables, TContext>) => {
    
    return useMutation<GenerateIdentityProviderScimKeyMutation, TError, GenerateIdentityProviderScimKeyMutationVariables, TContext>(
      {
    mutationKey: ['generateIdentityProviderScimKey'],
    mutationFn: (variables?: GenerateIdentityProviderScimKeyMutationVariables) => fetcher<GenerateIdentityProviderScimKeyMutation, GenerateIdentityProviderScimKeyMutationVariables>(GenerateIdentityProviderScimKeyDocument, variables)(),
    ...options
  }
    )};

export const IdentityProviderDocument = new TypedDocumentString(`
    query identityProvider($id: ID!) {
  identityProvider(id: $id) {
    autoProvision
    clientId
    createdBy
    createdDate
    defaultAuthority
    domains
    enabled
    enforced
    id
    issuerUri
    lastModifiedBy
    lastModifiedDate
    metadataUri
    mfaMethod
    mfaRequired
    name
    nameIdFormat
    registrationId
    scimKeyConfigured
    scopes
    signingCertificate
    type
  }
}
    `);

export const useIdentityProviderQuery = <
      TData = IdentityProviderQuery,
      TError = unknown
    >(
      variables: IdentityProviderQueryVariables,
      options?: Omit<UseQueryOptions<IdentityProviderQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<IdentityProviderQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<IdentityProviderQuery, TError, TData>(
      {
    queryKey: ['identityProvider', variables],
    queryFn: fetcher<IdentityProviderQuery, IdentityProviderQueryVariables>(IdentityProviderDocument, variables),
    ...options
  }
    )};

export const IdentityProvidersDocument = new TypedDocumentString(`
    query identityProviders {
  identityProviders {
    autoProvision
    clientId
    createdBy
    createdDate
    defaultAuthority
    domains
    enabled
    enforced
    id
    issuerUri
    lastModifiedBy
    lastModifiedDate
    metadataUri
    mfaMethod
    mfaRequired
    name
    nameIdFormat
    registrationId
    scimKeyConfigured
    scopes
    signingCertificate
    type
  }
}
    `);

export const useIdentityProvidersQuery = <
      TData = IdentityProvidersQuery,
      TError = unknown
    >(
      variables?: IdentityProvidersQueryVariables,
      options?: Omit<UseQueryOptions<IdentityProvidersQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<IdentityProvidersQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<IdentityProvidersQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['identityProviders'] : ['identityProviders', variables],
    queryFn: fetcher<IdentityProvidersQuery, IdentityProvidersQueryVariables>(IdentityProvidersDocument, variables),
    ...options
  }
    )};

export const InviteUserDocument = new TypedDocumentString(`
    mutation inviteUser($email: String!, $role: String!, $workspaces: [WorkspaceAssignmentInput!]) {
  inviteUser(email: $email, role: $role, workspaces: $workspaces)
}
    `);

export const useInviteUserMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<InviteUserMutation, TError, InviteUserMutationVariables, TContext>) => {
    
    return useMutation<InviteUserMutation, TError, InviteUserMutationVariables, TContext>(
      {
    mutationKey: ['inviteUser'],
    mutationFn: (variables?: InviteUserMutationVariables) => fetcher<InviteUserMutation, InviteUserMutationVariables>(InviteUserDocument, variables)(),
    ...options
  }
    )};

export const RevokeIdentityProviderScimKeyDocument = new TypedDocumentString(`
    mutation revokeIdentityProviderScimKey($id: ID!) {
  revokeIdentityProviderScimKey(id: $id)
}
    `);

export const useRevokeIdentityProviderScimKeyMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<RevokeIdentityProviderScimKeyMutation, TError, RevokeIdentityProviderScimKeyMutationVariables, TContext>) => {
    
    return useMutation<RevokeIdentityProviderScimKeyMutation, TError, RevokeIdentityProviderScimKeyMutationVariables, TContext>(
      {
    mutationKey: ['revokeIdentityProviderScimKey'],
    mutationFn: (variables?: RevokeIdentityProviderScimKeyMutationVariables) => fetcher<RevokeIdentityProviderScimKeyMutation, RevokeIdentityProviderScimKeyMutationVariables>(RevokeIdentityProviderScimKeyDocument, variables)(),
    ...options
  }
    )};

export const UpdateIdentityProviderDocument = new TypedDocumentString(`
    mutation updateIdentityProvider($id: ID!, $input: IdentityProviderInput!) {
  updateIdentityProvider(id: $id, input: $input) {
    autoProvision
    clientId
    createdBy
    createdDate
    defaultAuthority
    domains
    enabled
    enforced
    id
    issuerUri
    lastModifiedBy
    lastModifiedDate
    metadataUri
    mfaMethod
    mfaRequired
    name
    nameIdFormat
    scopes
    signingCertificate
    type
  }
}
    `);

export const useUpdateIdentityProviderMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateIdentityProviderMutation, TError, UpdateIdentityProviderMutationVariables, TContext>) => {
    
    return useMutation<UpdateIdentityProviderMutation, TError, UpdateIdentityProviderMutationVariables, TContext>(
      {
    mutationKey: ['updateIdentityProvider'],
    mutationFn: (variables?: UpdateIdentityProviderMutationVariables) => fetcher<UpdateIdentityProviderMutation, UpdateIdentityProviderMutationVariables>(UpdateIdentityProviderDocument, variables)(),
    ...options
  }
    )};

export const UpdateUserDocument = new TypedDocumentString(`
    mutation updateUser($login: String!, $role: String!) {
  updateUser(login: $login, role: $role) {
    id
    login
    email
    firstName
    lastName
    activated
    authorities
  }
}
    `);

export const useUpdateUserMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateUserMutation, TError, UpdateUserMutationVariables, TContext>) => {
    
    return useMutation<UpdateUserMutation, TError, UpdateUserMutationVariables, TContext>(
      {
    mutationKey: ['updateUser'],
    mutationFn: (variables?: UpdateUserMutationVariables) => fetcher<UpdateUserMutation, UpdateUserMutationVariables>(UpdateUserDocument, variables)(),
    ...options
  }
    )};

export const UsersDocument = new TypedDocumentString(`
    query users($pageNumber: Int, $pageSize: Int) {
  users(pageNumber: $pageNumber, pageSize: $pageSize) {
    content {
      id
      login
      email
      externalId
      firstName
      lastName
      activated
      authorities
    }
    number
    size
    totalElements
    totalPages
  }
}
    `);

export const useUsersQuery = <
      TData = UsersQuery,
      TError = unknown
    >(
      variables?: UsersQueryVariables,
      options?: Omit<UseQueryOptions<UsersQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<UsersQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<UsersQuery, TError, TData>(
      {
    queryKey: variables === undefined ? ['users'] : ['users', variables],
    queryFn: fetcher<UsersQuery, UsersQueryVariables>(UsersDocument, variables),
    ...options
  }
    )};

export const DeleteWebSearchProviderDocument = new TypedDocumentString(`
    mutation deleteWebSearchProvider($environment: ID!, $name: String!) {
  deleteWebSearchProvider(environment: $environment, name: $name)
}
    `);

export const useDeleteWebSearchProviderMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<DeleteWebSearchProviderMutation, TError, DeleteWebSearchProviderMutationVariables, TContext>) => {
    
    return useMutation<DeleteWebSearchProviderMutation, TError, DeleteWebSearchProviderMutationVariables, TContext>(
      {
    mutationKey: ['deleteWebSearchProvider'],
    mutationFn: (variables?: DeleteWebSearchProviderMutationVariables) => fetcher<DeleteWebSearchProviderMutation, DeleteWebSearchProviderMutationVariables>(DeleteWebSearchProviderDocument, variables)(),
    ...options
  }
    )};

export const EnableWebSearchProviderDocument = new TypedDocumentString(`
    mutation enableWebSearchProvider($enabled: Boolean!, $environment: ID!, $name: String!) {
  enableWebSearchProvider(
    enabled: $enabled
    environment: $environment
    name: $name
  )
}
    `);

export const useEnableWebSearchProviderMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<EnableWebSearchProviderMutation, TError, EnableWebSearchProviderMutationVariables, TContext>) => {
    
    return useMutation<EnableWebSearchProviderMutation, TError, EnableWebSearchProviderMutationVariables, TContext>(
      {
    mutationKey: ['enableWebSearchProvider'],
    mutationFn: (variables?: EnableWebSearchProviderMutationVariables) => fetcher<EnableWebSearchProviderMutation, EnableWebSearchProviderMutationVariables>(EnableWebSearchProviderDocument, variables)(),
    ...options
  }
    )};

export const TestWebSearchProviderDocument = new TypedDocumentString(`
    mutation testWebSearchProvider($apiKey: String, $baseUrl: String, $environment: ID!, $name: String!) {
  testWebSearchProvider(
    apiKey: $apiKey
    baseUrl: $baseUrl
    environment: $environment
    name: $name
  ) {
    errorMessage
    success
  }
}
    `);

export const useTestWebSearchProviderMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<TestWebSearchProviderMutation, TError, TestWebSearchProviderMutationVariables, TContext>) => {
    
    return useMutation<TestWebSearchProviderMutation, TError, TestWebSearchProviderMutationVariables, TContext>(
      {
    mutationKey: ['testWebSearchProvider'],
    mutationFn: (variables?: TestWebSearchProviderMutationVariables) => fetcher<TestWebSearchProviderMutation, TestWebSearchProviderMutationVariables>(TestWebSearchProviderDocument, variables)(),
    ...options
  }
    )};

export const UpdateWebSearchProviderDocument = new TypedDocumentString(`
    mutation updateWebSearchProvider($apiKey: String, $baseUrl: String, $environment: ID!, $name: String!) {
  updateWebSearchProvider(
    apiKey: $apiKey
    baseUrl: $baseUrl
    environment: $environment
    name: $name
  )
}
    `);

export const useUpdateWebSearchProviderMutation = <
      TError = unknown,
      TContext = unknown
    >(options?: UseMutationOptions<UpdateWebSearchProviderMutation, TError, UpdateWebSearchProviderMutationVariables, TContext>) => {
    
    return useMutation<UpdateWebSearchProviderMutation, TError, UpdateWebSearchProviderMutationVariables, TContext>(
      {
    mutationKey: ['updateWebSearchProvider'],
    mutationFn: (variables?: UpdateWebSearchProviderMutationVariables) => fetcher<UpdateWebSearchProviderMutation, UpdateWebSearchProviderMutationVariables>(UpdateWebSearchProviderDocument, variables)(),
    ...options
  }
    )};

export const WebSearchProvidersDocument = new TypedDocumentString(`
    query webSearchProviders($environment: ID!) {
  webSearchProviders(environment: $environment) {
    apiKeyFromProperties
    baseUrl
    defaultBaseUrl
    description
    enabled
    icon
    label
    maskedApiKey
    name
  }
}
    `);

export const useWebSearchProvidersQuery = <
      TData = WebSearchProvidersQuery,
      TError = unknown
    >(
      variables: WebSearchProvidersQueryVariables,
      options?: Omit<UseQueryOptions<WebSearchProvidersQuery, TError, TData>, 'queryKey'> & { queryKey?: UseQueryOptions<WebSearchProvidersQuery, TError, TData>['queryKey'] }
    ) => {
    
    return useQuery<WebSearchProvidersQuery, TError, TData>(
      {
    queryKey: ['webSearchProviders', variables],
    queryFn: fetcher<WebSearchProvidersQuery, WebSearchProvidersQueryVariables>(WebSearchProvidersDocument, variables),
    ...options
  }
    )};
