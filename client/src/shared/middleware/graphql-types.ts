export type Maybe<T> = T | null;
export type InputMaybe<T> = Maybe<T>;
/** All built-in and custom scalars, mapped to their actual values */
export type Scalars = {
  ID: { input: string; output: string; }
  String: { input: string; output: string; }
  Boolean: { input: boolean; output: boolean; }
  Int: { input: number; output: number; }
  Float: { input: number; output: number; }
  Any: { input: any; output: any; }
  Long: { input: any; output: any; }
  Map: { input: any; output: any; }
};

export type A2aProject = {
  __typename?: 'A2aProject';
  a2aServerId: Scalars['ID']['output'];
  id: Scalars['ID']['output'];
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  projectDeploymentId?: Maybe<Scalars['ID']['output']>;
  projectId?: Maybe<Scalars['ID']['output']>;
  projectVersion?: Maybe<Scalars['Int']['output']>;
  workflowIds: Array<Scalars['String']['output']>;
};

export type A2aProjectWorkflow = {
  __typename?: 'A2aProjectWorkflow';
  enabled: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  projectDeploymentWorkflowEnabled: Scalars['Boolean']['output'];
  skillDescription?: Maybe<Scalars['String']['output']>;
  skillName?: Maybe<Scalars['String']['output']>;
  workflowId?: Maybe<Scalars['String']['output']>;
  workflowLabel?: Maybe<Scalars['String']['output']>;
};

export type A2aProjectWorkflowParametersInput = {
  skillDescription?: InputMaybe<Scalars['String']['input']>;
  skillName?: InputMaybe<Scalars['String']['input']>;
};

export type A2aServer = {
  __typename?: 'A2aServer';
  authenticationRequired: Scalars['Boolean']['output'];
  description?: Maybe<Scalars['String']['output']>;
  enabled: Scalars['Boolean']['output'];
  environmentId: Scalars['ID']['output'];
  id: Scalars['ID']['output'];
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  name: Scalars['String']['output'];
  secretKey?: Maybe<Scalars['String']['output']>;
  tags?: Maybe<Array<Maybe<Tag>>>;
  workspaceId?: Maybe<Scalars['ID']['output']>;
};

export type A2aServerSearchResult = SearchResult & {
  __typename?: 'A2aServerSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  type: SearchAssetType;
};

export type ActionDefinition = {
  __typename?: 'ActionDefinition';
  componentName: Scalars['String']['output'];
  componentVersion: Scalars['Int']['output'];
  deprecated?: Maybe<Scalars['Boolean']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  help?: Maybe<Help>;
  name: Scalars['String']['output'];
  outputDefined: Scalars['Boolean']['output'];
  outputFunctionDefined: Scalars['Boolean']['output'];
  outputSchemaDefined?: Maybe<Scalars['Boolean']['output']>;
  properties: Array<Property>;
  resumePerformFunctionDefined?: Maybe<Scalars['Boolean']['output']>;
  title?: Maybe<Scalars['String']['output']>;
  workflowNodeDescriptionDefined?: Maybe<Scalars['Boolean']['output']>;
};

export type AddAiAgentChannelInput = {
  agentId: Scalars['ID']['input'];
  channelType: Scalars['String']['input'];
  connectionId?: InputMaybe<Scalars['ID']['input']>;
  parameters?: InputMaybe<Scalars['Map']['input']>;
};

export type AddAiAgentElementInput = {
  agentId: Scalars['ID']['input'];
  connectionId?: InputMaybe<Scalars['ID']['input']>;
  kind: Scalars['String']['input'];
  parameters?: InputMaybe<Scalars['Map']['input']>;
  referenceId?: InputMaybe<Scalars['ID']['input']>;
};

export type AddColumnInput = {
  column: ColumnInput;
  environmentId: Scalars['ID']['input'];
  tableId: Scalars['ID']['input'];
};

export type AdminUser = {
  __typename?: 'AdminUser';
  activated?: Maybe<Scalars['Boolean']['output']>;
  authorities?: Maybe<Array<Maybe<Scalars['String']['output']>>>;
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  email?: Maybe<Scalars['String']['output']>;
  externalId?: Maybe<Scalars['String']['output']>;
  firstName?: Maybe<Scalars['String']['output']>;
  id?: Maybe<Scalars['ID']['output']>;
  imageUrl?: Maybe<Scalars['String']['output']>;
  langKey?: Maybe<Scalars['String']['output']>;
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  lastName?: Maybe<Scalars['String']['output']>;
  login?: Maybe<Scalars['String']['output']>;
  uuid?: Maybe<Scalars['String']['output']>;
};

export type AdminUserPage = {
  __typename?: 'AdminUserPage';
  content: Array<Maybe<AdminUser>>;
  number: Scalars['Int']['output'];
  size: Scalars['Int']['output'];
  totalElements: Scalars['Int']['output'];
  totalPages: Scalars['Int']['output'];
};

/** A workflow affected by connection reassignment. */
export type AffectedWorkflow = {
  __typename?: 'AffectedWorkflow';
  connectionIds: Array<Scalars['ID']['output']>;
  workflowId: Scalars['String']['output'];
  workflowName: Scalars['String']['output'];
};

export type AiAgent = {
  __typename?: 'AiAgent';
  channels: Array<AiAgentChannel>;
  createdDate?: Maybe<Scalars['String']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  draftWorkflowId: Scalars['String']['output'];
  elements: Array<AiAgentElement>;
  hasRespondents: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  instructions?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  lastPublishedVersion: Scalars['Int']['output'];
  name: Scalars['String']['output'];
  projectId: Scalars['ID']['output'];
  projectWorkflowUuid: Scalars['String']['output'];
  publishedDate?: Maybe<Scalars['String']['output']>;
  respondents: Array<AiAgentRespondent>;
  respondentsProblem?: Maybe<AiAgentRespondentsProblem>;
  settings?: Maybe<Scalars['Map']['output']>;
  title: Scalars['String']['output'];
  unpublishedChanges: Scalars['Boolean']['output'];
  uuid: Scalars['String']['output'];
  workspaceId?: Maybe<Scalars['ID']['output']>;
};

export type AiAgentChannel = {
  __typename?: 'AiAgentChannel';
  channelType: Scalars['String']['output'];
  connectionId?: Maybe<Scalars['ID']['output']>;
  id: Scalars['ID']['output'];
  parameters?: Maybe<Scalars['Map']['output']>;
  position: Scalars['Int']['output'];
};

export type AiAgentChannelDefinition = {
  __typename?: 'AiAgentChannelDefinition';
  approvalCapable: Scalars['Boolean']['output'];
  channelType: Scalars['String']['output'];
  componentName: Scalars['String']['output'];
  componentVersion: Scalars['Int']['output'];
  connectionRequired: Scalars['Boolean']['output'];
  description?: Maybe<Scalars['String']['output']>;
  icon?: Maybe<Scalars['String']['output']>;
  pinned: Scalars['Boolean']['output'];
  propertiesConfigurable: Scalars['Boolean']['output'];
  replyActionName?: Maybe<Scalars['String']['output']>;
  schedule: Scalars['Boolean']['output'];
  title: Scalars['String']['output'];
  triggerName: Scalars['String']['output'];
};

export type AiAgentDeployment = {
  __typename?: 'AiAgentDeployment';
  agentId: Scalars['ID']['output'];
  agentTitle: Scalars['String']['output'];
  enabled: Scalars['Boolean']['output'];
  environmentId: Scalars['Int']['output'];
  id: Scalars['ID']['output'];
  lastExecutionDate?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  projectId: Scalars['ID']['output'];
  projectVersion: Scalars['Int']['output'];
  workflows: Array<AiAgentDeploymentWorkflow>;
};

export type AiAgentDeploymentTrigger = {
  __typename?: 'AiAgentDeploymentTrigger';
  name: Scalars['String']['output'];
  parameters?: Maybe<Scalars['Map']['output']>;
  staticWebhookUrl?: Maybe<Scalars['String']['output']>;
  type: Scalars['String']['output'];
};

export type AiAgentDeploymentWorkflow = {
  __typename?: 'AiAgentDeploymentWorkflow';
  enabled: Scalars['Boolean']['output'];
  triggers: Array<AiAgentDeploymentTrigger>;
  workflowId: Scalars['String']['output'];
};

export type AiAgentElement = {
  __typename?: 'AiAgentElement';
  connectionId?: Maybe<Scalars['ID']['output']>;
  id: Scalars['ID']['output'];
  kind: Scalars['String']['output'];
  parameters?: Maybe<Scalars['Map']['output']>;
  position: Scalars['Int']['output'];
  referenceId?: Maybe<Scalars['ID']['output']>;
};

export type AiAgentEvalResult = {
  __typename?: 'AiAgentEvalResult';
  conclusion?: Maybe<AiAgentEvalResultConclusion>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  errorMessage?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  inputTokens?: Maybe<Scalars['Int']['output']>;
  outputTokens?: Maybe<Scalars['Int']['output']>;
  runIndex?: Maybe<Scalars['Int']['output']>;
  scenario: AiAgentEvalScenario;
  score?: Maybe<Scalars['Float']['output']>;
  status: AiAgentEvalResultStatus;
  transcriptFile?: Maybe<Scalars['String']['output']>;
  verdicts: Array<AiAgentJudgeVerdict>;
};

export enum AiAgentEvalResultConclusion {
  Fail = 'FAIL',
  Inconclusive = 'INCONCLUSIVE',
  NotApplicable = 'NOT_APPLICABLE',
  Pass = 'PASS'
}

export enum AiAgentEvalResultStatus {
  Completed = 'COMPLETED',
  Failed = 'FAILED',
  Pending = 'PENDING',
  Running = 'RUNNING'
}

export type AiAgentEvalRun = {
  __typename?: 'AiAgentEvalRun';
  agentVersion?: Maybe<Scalars['String']['output']>;
  averageScore?: Maybe<Scalars['Float']['output']>;
  completedDate?: Maybe<Scalars['Long']['output']>;
  completedScenarios: Scalars['Int']['output'];
  createdDate?: Maybe<Scalars['Long']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  results: Array<AiAgentEvalResult>;
  startedDate?: Maybe<Scalars['Long']['output']>;
  status: AiAgentEvalRunStatus;
  totalInputTokens?: Maybe<Scalars['Int']['output']>;
  totalOutputTokens?: Maybe<Scalars['Int']['output']>;
  totalScenarios: Scalars['Int']['output'];
};

export enum AiAgentEvalRunStatus {
  Completed = 'COMPLETED',
  Failed = 'FAILED',
  Pending = 'PENDING',
  Running = 'RUNNING'
}

export type AiAgentEvalScenario = {
  __typename?: 'AiAgentEvalScenario';
  createdDate?: Maybe<Scalars['Long']['output']>;
  expectedOutput?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  judges: Array<AiAgentScenarioJudge>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  maxTurns?: Maybe<Scalars['Int']['output']>;
  name: Scalars['String']['output'];
  numberOfRuns?: Maybe<Scalars['Int']['output']>;
  personaPrompt?: Maybe<Scalars['String']['output']>;
  toolSimulations: Array<AiAgentScenarioToolSimulation>;
  type: AiAgentScenarioType;
  userMessage?: Maybe<Scalars['String']['output']>;
};

export type AiAgentEvalTest = {
  __typename?: 'AiAgentEvalTest';
  createdDate?: Maybe<Scalars['Long']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  name: Scalars['String']['output'];
  scenarios: Array<AiAgentEvalScenario>;
};

export type AiAgentJudge = {
  __typename?: 'AiAgentJudge';
  configuration: Scalars['Map']['output'];
  createdDate?: Maybe<Scalars['Long']['output']>;
  id: Scalars['ID']['output'];
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  name: Scalars['String']['output'];
  type: AiAgentJudgeType;
};

export enum AiAgentJudgeScope {
  Agent = 'AGENT',
  Scenario = 'SCENARIO'
}

export enum AiAgentJudgeType {
  ContainsText = 'CONTAINS_TEXT',
  JsonSchema = 'JSON_SCHEMA',
  LlmRule = 'LLM_RULE',
  RegexMatch = 'REGEX_MATCH',
  ResponseLength = 'RESPONSE_LENGTH',
  Similarity = 'SIMILARITY',
  StringEquals = 'STRING_EQUALS',
  ToolUsage = 'TOOL_USAGE'
}

export type AiAgentJudgeVerdict = {
  __typename?: 'AiAgentJudgeVerdict';
  explanation: Scalars['String']['output'];
  id: Scalars['ID']['output'];
  judgeName: Scalars['String']['output'];
  judgeScope: AiAgentJudgeScope;
  judgeType: AiAgentJudgeType;
  /** @deprecated Use status */
  passed: Scalars['Boolean']['output'];
  reasonCode?: Maybe<Scalars['String']['output']>;
  score?: Maybe<Scalars['Float']['output']>;
  status: AiAgentJudgeVerdictStatus;
};

export enum AiAgentJudgeVerdictStatus {
  Abstain = 'ABSTAIN',
  Error = 'ERROR',
  Fail = 'FAIL',
  NotApplicable = 'NOT_APPLICABLE',
  Pass = 'PASS'
}

export type AiAgentRespondent = {
  __typename?: 'AiAgentRespondent';
  activeAccount?: Maybe<Scalars['Boolean']['output']>;
  id: Scalars['String']['output'];
  name?: Maybe<Scalars['String']['output']>;
  place: AiAgentRespondentPlace;
};

export type AiAgentRespondentInput = {
  id: Scalars['String']['input'];
  name?: InputMaybe<Scalars['String']['input']>;
  place: AiAgentRespondentPlace;
};

export enum AiAgentRespondentPlace {
  Bytechef = 'BYTECHEF',
  Discord = 'DISCORD',
  MicrosoftTeamsBot = 'MICROSOFT_TEAMS_BOT',
  Slack = 'SLACK',
  Telegram = 'TELEGRAM',
  Whatsapp = 'WHATSAPP'
}

export enum AiAgentRespondentsProblem {
  NobodyCanAnswer = 'NOBODY_CAN_ANSWER',
  Unreadable = 'UNREADABLE'
}

export type AiAgentScenarioJudge = {
  __typename?: 'AiAgentScenarioJudge';
  configuration: Scalars['Map']['output'];
  createdDate?: Maybe<Scalars['Long']['output']>;
  id: Scalars['ID']['output'];
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  name: Scalars['String']['output'];
  type: AiAgentJudgeType;
};

export type AiAgentScenarioToolSimulation = {
  __typename?: 'AiAgentScenarioToolSimulation';
  createdDate?: Maybe<Scalars['Long']['output']>;
  id: Scalars['ID']['output'];
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  responsePrompt: Scalars['String']['output'];
  simulationModel?: Maybe<Scalars['String']['output']>;
  toolName: Scalars['String']['output'];
};

export enum AiAgentScenarioType {
  MultiTurn = 'MULTI_TURN',
  SingleTurn = 'SINGLE_TURN'
}

export type AiAgentSearchResult = SearchResult & {
  __typename?: 'AiAgentSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  projectId: Scalars['ID']['output'];
  projectName: Scalars['String']['output'];
  type: SearchAssetType;
};

export type AiAgentVersion = {
  __typename?: 'AiAgentVersion';
  description?: Maybe<Scalars['String']['output']>;
  publishedDate?: Maybe<Scalars['String']['output']>;
  status: Scalars['String']['output'];
  version: Scalars['Int']['output'];
};

export type AiAutoMemory = {
  __typename?: 'AiAutoMemory';
  content: Scalars['String']['output'];
  createdAt?: Maybe<Scalars['Long']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  /** The Environment ordinal the memory belongs to — the value sent back as the operations' environment argument. */
  environmentId: Scalars['Long']['output'];
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  principalId: Scalars['Long']['output'];
  principalType: AiAutoMemoryPrincipalType;
  title: Scalars['String']['output'];
  updatedAt?: Maybe<Scalars['Long']['output']>;
  /** Changes on every write. Send it back as UpdateAiAutoMemoryInput.expectedVersion. */
  version: Scalars['Long']['output'];
  /** The UUID of the workflow whose agent created the memory. Null for AI Hub memories and when it is unknown. */
  workflowUuid?: Maybe<Scalars['String']['output']>;
  workspaceId: Scalars['Long']['output'];
};

export type AiAutoMemoryPrincipal = {
  __typename?: 'AiAutoMemoryPrincipal';
  /**
   * Display name: "My memories" for the caller's own memories, the name (if set) and login of another user, or the deployment's
   * name. "User <id>" or "Deployment <id>" when the owner was deleted while its memories remain.
   */
  label: Scalars['String']['output'];
  memoryCount: Scalars['Int']['output'];
  principalId: Scalars['Long']['output'];
  principalType: AiAutoMemoryPrincipalType;
};

/** The owner an operation addresses. */
export type AiAutoMemoryPrincipalInput = {
  principalId: Scalars['Long']['input'];
  principalType: AiAutoMemoryPrincipalType;
};

/**
 * The owner kind of a memory. User-owned, deployment-owned and integration-instance-owned memory share one table,
 * so the id alone does not identify an owner — it must be read together with this discriminator.
 */
export enum AiAutoMemoryPrincipalType {
  IntegrationInstance = 'INTEGRATION_INSTANCE',
  ProjectDeployment = 'PROJECT_DEPLOYMENT',
  User = 'USER'
}

export type AiDefaultModel = {
  __typename?: 'AiDefaultModel';
  model: Scalars['String']['output'];
  provider: Scalars['String']['output'];
};

/**
 * AI Hub chat metadata. {@code threadId} is client-generated and keys the chat's session memory;
 * the (workspace, user, environment, threadId) tuple uniquely identifies the chat thread.
 */
export type AiHubChat = {
  __typename?: 'AiHubChat';
  id: Scalars['ID']['output'];
  /** Whether the current caller is this chat's owner. */
  isOwner: Scalars['Boolean']['output'];
  /**
   * Discriminator for the chat flavour. STANDARD (default) talks to the LLM agent; WORKFLOW_CHAT
   * binds the chat to a specific workflow execution. Both kinds run through AiHubRuntimeProvider and the
   * AG-UI endpoint; the server routes WORKFLOW_CHAT turns to WebhookBridgeAgent, which runs the workflow
   * server-side.
   */
  kind: AiHubChatKind;
  lastPreview?: Maybe<Scalars['String']['output']>;
  status: AiHubChatStatus;
  threadId: Scalars['String']['output'];
  title?: Maybe<Scalars['String']['output']>;
  /** Composite WorkflowExecutionId string the chat is bound to. Non-null when {@code kind = WORKFLOW_CHAT}. */
  workflowExecutionId?: Maybe<Scalars['String']['output']>;
};

/**
 * Audit/undo log row for a AI Hub mutation. Mirrors {@link AiHubChatArtifact}: id is the primary
 * key, chatId pins the row to a chat, type names what the artifact is and action what the chat did with it.
 */
export type AiHubChatArtifact = {
  __typename?: 'AiHubChatArtifact';
  action: Scalars['String']['output'];
  artifactId: Scalars['String']['output'];
  artifactName: Scalars['String']['output'];
  chatId: Scalars['ID']['output'];
  createdAt?: Maybe<Scalars['Long']['output']>;
  id: Scalars['ID']['output'];
  metadataJson?: Maybe<Scalars['String']['output']>;
  type: Scalars['String']['output'];
};

export enum AiHubChatKind {
  Standard = 'STANDARD',
  WorkflowChat = 'WORKFLOW_CHAT'
}

/**
 * Single chat message in a chat. {@code role} is one of {@code user}/{@code assistant}/{@code system};
 * {@code timestamp} is the message's epoch-milli arrival time.
 */
export type AiHubChatMessage = {
  __typename?: 'AiHubChatMessage';
  content: Scalars['String']['output'];
  /**
   * The id of the session event behind this row. A user row sent through the AI Hub keeps the AG-UI message id it
   * was sent with, so the client addresses both loaded and live rows by the same id.
   */
  id: Scalars['String']['output'];
  /**
   * Nullable JSON array of the resources that were in the chat context when this user row was sent, each
   * {id, kind, name}. The client shows them as chips with the message.
   */
  referencedResourcesJson?: Maybe<Scalars['String']['output']>;
  role: Scalars['String']['output'];
  timestamp: Scalars['Long']['output'];
  /**
   * Nullable JSON array of the tool activity that followed this row before the next visible row. Entries are
   * {kind: "call", id, name, arguments} and {kind: "result", id, name, response}. The client rebuilds tool-call
   * cards from it on reload.
   */
  toolEventsJson?: Maybe<Scalars['String']['output']>;
};

export type AiHubChatPatchInput = {
  id: Scalars['ID']['input'];
  lastPreview?: InputMaybe<Scalars['String']['input']>;
  status?: InputMaybe<AiHubChatStatus>;
  title?: InputMaybe<Scalars['String']['input']>;
  workspaceId: Scalars['ID']['input'];
};

export enum AiHubChatStatus {
  Active = 'ACTIVE',
  Archived = 'ARCHIVED',
  Deleted = 'DELETED'
}

export type AiHubDisabledTool = {
  __typename?: 'AiHubDisabledTool';
  componentName: Scalars['String']['output'];
  id: Scalars['ID']['output'];
  /** The thread the tool is switched off in, or null when it is switched off in all of the user's chats. */
  threadId?: Maybe<Scalars['String']['output']>;
  toolName?: Maybe<Scalars['String']['output']>;
};

export type AiHubToolApproval = {
  __typename?: 'AiHubToolApproval';
  arguments: Scalars['String']['output'];
  chatId: Scalars['ID']['output'];
  comment?: Maybe<Scalars['String']['output']>;
  componentName?: Maybe<Scalars['String']['output']>;
  decidedByUserId?: Maybe<Scalars['Long']['output']>;
  executionError?: Maybe<Scalars['String']['output']>;
  expiresAt: Scalars['Long']['output'];
  id: Scalars['ID']['output'];
  status: AiHubToolApprovalStatus;
  toolName: Scalars['String']['output'];
};

export type AiHubToolApprovalResolution = {
  __typename?: 'AiHubToolApprovalResolution';
  approval: AiHubToolApproval;
  runId?: Maybe<Scalars['String']['output']>;
};

export type AiHubToolApprovalRule = {
  __typename?: 'AiHubToolApprovalRule';
  id: Scalars['ID']['output'];
  mode: AiHubToolApprovalRuleMode;
  toolName: Scalars['String']['output'];
  workspaceId: Scalars['Long']['output'];
};

export enum AiHubToolApprovalRuleMode {
  Exempt = 'EXEMPT',
  Require = 'REQUIRE'
}

export enum AiHubToolApprovalStatus {
  Approved = 'APPROVED',
  Expired = 'EXPIRED',
  Failed = 'FAILED',
  Pending = 'PENDING',
  Rejected = 'REJECTED',
  Superseded = 'SUPERSEDED'
}

/**
 * What a look at the open requests of a workflow chat found, as the chat is after it. A request is named by the resume id
 * its card holds; one that was stored without a run is in no list.
 */
export type AiHubWorkflowChatRequestUpdate = {
  __typename?: 'AiHubWorkflowChatRequestUpdate';
  /** Requests that hold a decision or were closed. */
  closedResumeIds: Array<Scalars['String']['output']>;
  /** Requests that still wait for an answer. */
  openResumeIds: Array<Scalars['String']['output']>;
  /** Requests that were answered elsewhere and whose run goes on. */
  workingResumeIds: Array<Scalars['String']['output']>;
};

export type AiProviderCatalogItem = {
  __typename?: 'AiProviderCatalogItem';
  componentName: Scalars['String']['output'];
  enabled: Scalars['Boolean']['output'];
  icon?: Maybe<Scalars['String']['output']>;
  key: Scalars['String']['output'];
  models: Array<AiProviderModel>;
  name: Scalars['String']['output'];
  reasoningEffortLevels: Array<ReasoningEffort>;
  supportsModelById: Scalars['Boolean']['output'];
};

export type AiProviderModel = {
  __typename?: 'AiProviderModel';
  label: Scalars['String']['output'];
  name: Scalars['String']['output'];
  supportsReasoningEffort: Scalars['Boolean']['output'];
  supportsReasoningEffortOff: Scalars['Boolean']['output'];
};

export type AiSkill = {
  __typename?: 'AiSkill';
  createdBy?: Maybe<Scalars['String']['output']>;
  /** Epoch milliseconds (UTC) */
  createdDate?: Maybe<Scalars['Long']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  /** Epoch milliseconds (UTC) */
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  name: Scalars['String']['output'];
  tags: Array<Tag>;
};

export type AiSkillTagInput = {
  id?: InputMaybe<Scalars['ID']['input']>;
  name: Scalars['String']['input'];
};

export type ApiCollectionSearchResult = SearchResult & {
  __typename?: 'ApiCollectionSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  type: SearchAssetType;
};

export type ApiConnector = {
  __typename?: 'ApiConnector';
  connectorVersion: Scalars['Int']['output'];
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  definition?: Maybe<Scalars['String']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  enabled?: Maybe<Scalars['Boolean']['output']>;
  endpoints?: Maybe<Array<ApiConnectorEndpoint>>;
  icon?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  name: Scalars['String']['output'];
  specification?: Maybe<Scalars['String']['output']>;
  title?: Maybe<Scalars['String']['output']>;
  version?: Maybe<Scalars['Int']['output']>;
};

export type ApiConnectorEndpoint = {
  __typename?: 'ApiConnectorEndpoint';
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  httpMethod?: Maybe<HttpMethod>;
  id: Scalars['ID']['output'];
  lastExecutionDate?: Maybe<Scalars['Long']['output']>;
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  name: Scalars['String']['output'];
  path?: Maybe<Scalars['String']['output']>;
  version?: Maybe<Scalars['Int']['output']>;
};

export type ApiEndpointSearchResult = SearchResult & {
  __typename?: 'ApiEndpointSearchResult';
  collectionId: Scalars['ID']['output'];
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  path?: Maybe<Scalars['String']['output']>;
  type: SearchAssetType;
};

export type ApiKey = {
  __typename?: 'ApiKey';
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  id?: Maybe<Scalars['ID']['output']>;
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  lastUsedDate?: Maybe<Scalars['Long']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  secretKey?: Maybe<Scalars['String']['output']>;
};

export type App = {
  __typename?: 'App';
  categoryId?: Maybe<Scalars['ID']['output']>;
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['String']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  hasIcon: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  instances: Array<AppInstance>;
  kind: AppKind;
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  ownerUserId: Scalars['ID']['output'];
  portalDiscoverable: Scalars['Boolean']['output'];
  projectId: Scalars['ID']['output'];
  status: AppStatus;
  tagIds: Array<Scalars['ID']['output']>;
  uuid: Scalars['String']['output'];
  version: Scalars['Int']['output'];
  workspaceId: Scalars['ID']['output'];
};

export type AppAgent = {
  __typename?: 'AppAgent';
  abilities: AppAgentAbilities;
  key: Scalars['String']['output'];
  projectDeploymentId?: Maybe<Scalars['ID']['output']>;
  projectName?: Maybe<Scalars['String']['output']>;
  projectUuid: Scalars['ID']['output'];
  usedAsWorkflow: Scalars['Boolean']['output'];
  workflowUuid: Scalars['String']['output'];
};

export type AppAgentAbilities = {
  __typename?: 'AppAgentAbilities';
  chatMemory: Scalars['Boolean']['output'];
  label?: Maybe<Scalars['String']['output']>;
  mayAskByItself: Scalars['Boolean']['output'];
  notesAndSkillChangesOff: Scalars['Boolean']['output'];
  rulesRead: Scalars['Boolean']['output'];
  source?: Maybe<AppAgentSource>;
  state: AppAgentState;
  tools: Array<AppAgentTool>;
};

export enum AppAgentApproval {
  Asks = 'ASKS',
  MayAsk = 'MAY_ASK',
  None = 'NONE'
}

export enum AppAgentBlock {
  Always = 'ALWAYS',
  May = 'MAY',
  Never = 'NEVER'
}

export type AppAgentNeed = {
  __typename?: 'AppAgentNeed';
  key: Scalars['String']['output'];
  label?: Maybe<Scalars['String']['output']>;
  projectUuid: Scalars['String']['output'];
  workflowUuid: Scalars['String']['output'];
};

export type AppAgentNeedInput = {
  key: Scalars['String']['input'];
  projectUuid: Scalars['String']['input'];
  workflowUuid: Scalars['String']['input'];
};

export enum AppAgentSource {
  Deployed = 'DEPLOYED',
  Draft = 'DRAFT',
  Published = 'PUBLISHED'
}

export enum AppAgentState {
  Available = 'AVAILABLE',
  Hidden = 'HIDDEN',
  Unavailable = 'UNAVAILABLE',
  Unreadable = 'UNREADABLE'
}

export type AppAgentTool = {
  __typename?: 'AppAgentTool';
  approval: AppAgentApproval;
  block: AppAgentBlock;
  componentName?: Maybe<Scalars['String']['output']>;
  depth: Scalars['Int']['output'];
  kind: AppAgentToolKind;
  label: Scalars['String']['output'];
  name?: Maybe<Scalars['String']['output']>;
  state: AppAgentState;
  viaAgent?: Maybe<Scalars['String']['output']>;
};

export enum AppAgentToolKind {
  Agent = 'AGENT',
  KnowledgeBase = 'KNOWLEDGE_BASE',
  McpServer = 'MCP_SERVER',
  Skill = 'SKILL',
  Tool = 'TOOL'
}

export type AppApiCollectionBinding = {
  __typename?: 'AppApiCollectionBinding';
  apiCollectionId: Scalars['ID']['output'];
  appInstanceId: Scalars['ID']['output'];
  available: Scalars['Boolean']['output'];
  collectionVersion: Scalars['Int']['output'];
  contextPath?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  projectDeploymentId?: Maybe<Scalars['ID']['output']>;
  projectId?: Maybe<Scalars['ID']['output']>;
  projectName?: Maybe<Scalars['String']['output']>;
  projectVersion?: Maybe<Scalars['Int']['output']>;
};

export type AppApiCollectionNeed = {
  __typename?: 'AppApiCollectionNeed';
  endpoints: Array<Scalars['String']['output']>;
  key: Scalars['String']['output'];
  name: Scalars['String']['output'];
};

export type AppApiCollectionNeedInput = {
  endpoints: Array<Scalars['String']['input']>;
  key: Scalars['String']['input'];
  name: Scalars['String']['input'];
};

export type AppBindableAgent = {
  __typename?: 'AppBindableAgent';
  label: Scalars['String']['output'];
  projectDeploymentId: Scalars['ID']['output'];
  projectDeploymentName?: Maybe<Scalars['String']['output']>;
  projectId: Scalars['ID']['output'];
  projectName: Scalars['String']['output'];
  projectUuid: Scalars['ID']['output'];
  workflowUuid: Scalars['String']['output'];
};

export type AppBindableApiCollection = {
  __typename?: 'AppBindableApiCollection';
  apiCollectionId: Scalars['ID']['output'];
  available: Scalars['Boolean']['output'];
  collectionVersion: Scalars['Int']['output'];
  contextPath?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  projectId: Scalars['ID']['output'];
  projectName?: Maybe<Scalars['String']['output']>;
};

export type AppBindableConnection = {
  __typename?: 'AppBindableConnection';
  componentName: Scalars['String']['output'];
  componentVersion: Scalars['Int']['output'];
  connectionVersion: Scalars['Int']['output'];
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
};

export type AppBindableWorkflow = {
  __typename?: 'AppBindableWorkflow';
  description?: Maybe<Scalars['String']['output']>;
  projectDeploymentId: Scalars['ID']['output'];
  projectDeploymentName: Scalars['String']['output'];
  projectName: Scalars['String']['output'];
  workflowName: Scalars['String']['output'];
  workflowUuid: Scalars['String']['output'];
};

export type AppBinding = {
  __typename?: 'AppBinding';
  actionNames: Array<Scalars['String']['output']>;
  appInstanceId: Scalars['ID']['output'];
  bindingKey: Scalars['String']['output'];
  componentName: Scalars['String']['output'];
  componentVersion?: Maybe<Scalars['Int']['output']>;
  connectionId: Scalars['ID']['output'];
  connectionName: Scalars['String']['output'];
  connectionVersion: Scalars['Int']['output'];
  id: Scalars['ID']['output'];
  proxyAllowedMethods: Array<Scalars['String']['output']>;
  proxyEnabled: Scalars['Boolean']['output'];
  toolNames: Array<Scalars['String']['output']>;
};

export type AppCategoryInput = {
  id?: InputMaybe<Scalars['ID']['input']>;
  name?: InputMaybe<Scalars['String']['input']>;
};

export type AppCommit = {
  __typename?: 'AppCommit';
  gitCommitSha: Scalars['String']['output'];
  gitRef?: Maybe<Scalars['String']['output']>;
  needsAccepted: Scalars['Boolean']['output'];
};

export type AppComponentOperations = {
  __typename?: 'AppComponentOperations';
  actionNames: Array<Scalars['String']['output']>;
  toolNames: Array<Scalars['String']['output']>;
};

export type AppConfirmedNeed = {
  __typename?: 'AppConfirmedNeed';
  coveredByOtherRow: Scalars['Boolean']['output'];
  fillingId?: Maybe<Scalars['ID']['output']>;
  key: Scalars['String']['output'];
  kind: AppNeedKind;
  liveNeeds: Array<Scalars['Map']['output']>;
  movedLinkColumns: Array<Scalars['String']['output']>;
  need: Scalars['Map']['output'];
  needHash: Scalars['String']['output'];
  usedByLiveVersion: Scalars['Boolean']['output'];
};

export type AppConfirmedNeeds = {
  __typename?: 'AppConfirmedNeeds';
  appInstanceId: Scalars['ID']['output'];
  needs: Array<AppConfirmedNeed>;
};

export type AppConnectionNeed = {
  __typename?: 'AppConnectionNeed';
  actionNames: Array<Scalars['String']['output']>;
  componentName: Scalars['String']['output'];
  connectionVersion: Scalars['Int']['output'];
  key: Scalars['String']['output'];
  proxyAllowedMethods: Array<Scalars['String']['output']>;
  proxyEnabled: Scalars['Boolean']['output'];
  toolNames: Array<Scalars['String']['output']>;
};

export type AppConnectionNeedInput = {
  actionNames: Array<Scalars['String']['input']>;
  componentName: Scalars['String']['input'];
  connectionVersion: Scalars['Int']['input'];
  key: Scalars['String']['input'];
  proxyAllowedMethods: Array<Scalars['String']['input']>;
  proxyEnabled: Scalars['Boolean']['input'];
  toolNames: Array<Scalars['String']['input']>;
};

export type AppDataTableBinding = {
  __typename?: 'AppDataTableBinding';
  dataTableId: Scalars['ID']['output'];
  key: Scalars['String']['output'];
  operations: Array<AppDataTableOperation>;
  ownerColumn?: Maybe<Scalars['String']['output']>;
  serverSetValues: Array<AppServerSetValue>;
  writableColumns: Array<Scalars['String']['output']>;
};

export type AppDataTableNeed = {
  __typename?: 'AppDataTableNeed';
  columns: Array<AppDataTableNeedColumn>;
  key: Scalars['String']['output'];
  links: Array<AppDataTableNeedLink>;
  operations: Array<AppDataTableOperation>;
  ownerColumn?: Maybe<Scalars['String']['output']>;
  serverSetValues: Array<AppServerSetValue>;
  tableName: Scalars['String']['output'];
  writableColumns: Array<Scalars['String']['output']>;
};

export type AppDataTableNeedColumn = {
  __typename?: 'AppDataTableNeedColumn';
  name: Scalars['String']['output'];
  type: ColumnType;
};

export type AppDataTableNeedColumnInput = {
  name: Scalars['String']['input'];
  type: ColumnType;
};

export type AppDataTableNeedInput = {
  columns: Array<AppDataTableNeedColumnInput>;
  key: Scalars['String']['input'];
  links?: InputMaybe<Array<AppDataTableNeedLinkInput>>;
  operations: Array<AppDataTableOperation>;
  ownerColumn?: InputMaybe<Scalars['String']['input']>;
  serverSetValues: Array<AppServerSetValueInput>;
  tableName: Scalars['String']['input'];
  writableColumns: Array<Scalars['String']['input']>;
};

export type AppDataTableNeedLink = {
  __typename?: 'AppDataTableNeedLink';
  column: Scalars['String']['output'];
  columns: Array<AppDataTableNeedColumn>;
  labelColumn: Scalars['String']['output'];
  tableName: Scalars['String']['output'];
};

export type AppDataTableNeedLinkInput = {
  column: Scalars['String']['input'];
  columns: Array<AppDataTableNeedColumnInput>;
  labelColumn: Scalars['String']['input'];
  tableName: Scalars['String']['input'];
};

export enum AppDataTableOperation {
  Create = 'CREATE',
  Delete = 'DELETE',
  Read = 'READ',
  Update = 'UPDATE'
}

export type AppDeployment = {
  __typename?: 'AppDeployment';
  appInstanceId: Scalars['ID']['output'];
  appVersion: AppVersion;
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['String']['output']>;
  current: Scalars['Boolean']['output'];
  errorMessage?: Maybe<Scalars['String']['output']>;
  finishedDate?: Maybe<Scalars['String']['output']>;
  gitCommitSha?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  provider: AppDeploymentProviderType;
  providerDeploymentId?: Maybe<Scalars['String']['output']>;
  status: AppDeploymentStatus;
  url?: Maybe<Scalars['String']['output']>;
};

export enum AppDeploymentProviderType {
  Bytechef = 'BYTECHEF',
  DeployHook = 'DEPLOY_HOOK',
  External = 'EXTERNAL',
  Vercel = 'VERCEL'
}

export enum AppDeploymentStatus {
  Building = 'BUILDING',
  Canceled = 'CANCELED',
  Failed = 'FAILED',
  Queued = 'QUEUED',
  Ready = 'READY'
}

export type AppDraft = {
  __typename?: 'AppDraft';
  accepted: Scalars['Boolean']['output'];
  acceptedDate?: Maybe<Scalars['String']['output']>;
  acceptedGitCommitSha?: Maybe<Scalars['String']['output']>;
  acceptedGitRef?: Maybe<Scalars['String']['output']>;
  acceptedNeeds?: Maybe<AppNeeds>;
  acceptedNeedsSha256: Scalars['String']['output'];
  acceptedSourceSha256?: Maybe<Scalars['String']['output']>;
  appId: Scalars['ID']['output'];
  gitCommitSha?: Maybe<Scalars['String']['output']>;
  gitRef?: Maybe<Scalars['String']['output']>;
  kind: AppKind;
  needs: AppNeeds;
  needsAccepted: Scalars['Boolean']['output'];
  needsSha256: Scalars['String']['output'];
  needsWithSchemasSha256: Scalars['String']['output'];
  proposal?: Maybe<AppNeedsProposal>;
  sourceAccepted: Scalars['Boolean']['output'];
  sourceSha256?: Maybe<Scalars['String']['output']>;
};

export enum AppHostingTarget {
  Bytechef = 'BYTECHEF',
  SelfHosted = 'SELF_HOSTED',
  Vercel = 'VERCEL'
}

export type AppInput = {
  category?: InputMaybe<AppCategoryInput>;
  description?: InputMaybe<Scalars['String']['input']>;
  kind: AppKind;
  name: Scalars['String']['input'];
  portalDiscoverable?: InputMaybe<Scalars['Boolean']['input']>;
};

export type AppInstance = {
  __typename?: 'AppInstance';
  app: AppSummary;
  configuration: Scalars['Map']['output'];
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['String']['output']>;
  currentAppDeploymentId?: Maybe<Scalars['ID']['output']>;
  currentDeployment?: Maybe<AppDeployment>;
  deploymentConnectionId?: Maybe<Scalars['ID']['output']>;
  deploymentProviderAvailable: Scalars['Boolean']['output'];
  deploymentSettings: Scalars['Map']['output'];
  deployments: Array<AppDeployment>;
  enabled: Scalars['Boolean']['output'];
  environmentId: Scalars['ID']['output'];
  hostingTarget: AppHostingTarget;
  id: Scalars['ID']['output'];
  inVersion: Scalars['Boolean']['output'];
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  movedLinks: Array<AppMovedLink>;
  name: Scalars['String']['output'];
  ownerUserId: Scalars['ID']['output'];
  projectDeploymentId?: Maybe<Scalars['ID']['output']>;
  projectVersion?: Maybe<Scalars['Int']['output']>;
  secretKeyHint?: Maybe<Scalars['String']['output']>;
  secretKeyLastUsedDate?: Maybe<Scalars['String']['output']>;
  url?: Maybe<Scalars['String']['output']>;
  userAuthMode: AppUserAuthMode;
  uuid: Scalars['String']['output'];
  version: Scalars['Int']['output'];
  visibility: Scalars['String']['output'];
  workspaceId: Scalars['ID']['output'];
};


export type AppInstanceDeploymentsArgs = {
  limit?: InputMaybe<Scalars['Int']['input']>;
};

export type AppInstanceDeploymentSettingsInput = {
  deploymentConnectionId?: InputMaybe<Scalars['ID']['input']>;
  deploymentSettings?: InputMaybe<Scalars['Map']['input']>;
};

export type AppInstanceSecretKey = {
  __typename?: 'AppInstanceSecretKey';
  appInstance: AppInstance;
  secretKey?: Maybe<Scalars['String']['output']>;
};

export type AppInstanceUpdateInput = {
  hostingTarget?: InputMaybe<AppHostingTarget>;
  url?: InputMaybe<Scalars['String']['input']>;
};

export enum AppKind {
  Bytechef = 'BYTECHEF',
  Standalone = 'STANDALONE'
}

export type AppMissingNeed = {
  __typename?: 'AppMissingNeed';
  key: Scalars['String']['output'];
  kind: AppNeedKind;
  label: Scalars['String']['output'];
  linkColumn?: Maybe<Scalars['String']['output']>;
  need: Scalars['Map']['output'];
  needHash: Scalars['String']['output'];
};

export type AppMovedLink = {
  __typename?: 'AppMovedLink';
  key: Scalars['String']['output'];
  linkColumn: Scalars['String']['output'];
};

export type AppNeedChoiceInput = {
  id: Scalars['ID']['input'];
  key: Scalars['String']['input'];
};

export type AppNeedChoicesInput = {
  agents?: InputMaybe<Array<AppNeedChoiceInput>>;
  apiCollections?: InputMaybe<Array<AppNeedChoiceInput>>;
  connections?: InputMaybe<Array<AppNeedChoiceInput>>;
  projectDeployments?: InputMaybe<Array<AppNeedChoiceInput>>;
  tables?: InputMaybe<Array<AppNeedChoiceInput>>;
};

export enum AppNeedKind {
  Agent = 'AGENT',
  ApiCollection = 'API_COLLECTION',
  Connection = 'CONNECTION',
  Table = 'TABLE',
  Workflow = 'WORKFLOW'
}

export type AppNeededAgent = {
  __typename?: 'AppNeededAgent';
  key: Scalars['String']['output'];
  label?: Maybe<Scalars['String']['output']>;
  projectUuid: Scalars['ID']['output'];
  workflowUuid: Scalars['String']['output'];
};

export type AppNeededTable = {
  __typename?: 'AppNeededTable';
  callerIdColumns: Array<Scalars['String']['output']>;
  key: Scalars['String']['output'];
  operations: Array<AppDataTableOperation>;
  ownerColumn?: Maybe<Scalars['String']['output']>;
};

export type AppNeededWorkflow = {
  __typename?: 'AppNeededWorkflow';
  projectUuid: Scalars['ID']['output'];
  workflowUuid: Scalars['String']['output'];
};

export type AppNeeds = {
  __typename?: 'AppNeeds';
  agents: Array<AppAgentNeed>;
  apiCollections: Array<AppApiCollectionNeed>;
  connections: Array<AppConnectionNeed>;
  tables: Array<AppDataTableNeed>;
  workflows: Array<AppWorkflowNeed>;
};

export type AppNeedsInput = {
  agents: Array<AppAgentNeedInput>;
  apiCollections: Array<AppApiCollectionNeedInput>;
  connections: Array<AppConnectionNeedInput>;
  tables: Array<AppDataTableNeedInput>;
  workflows: Array<AppWorkflowNeedInput>;
};

export type AppNeedsProposal = {
  __typename?: 'AppNeedsProposal';
  proposedBy: Scalars['String']['output'];
  proposedDate: Scalars['String']['output'];
};

export type AppPreview = {
  __typename?: 'AppPreview';
  appInstance: AppInstance;
  choices: AppConfirmedNeeds;
  missingNeeds: Array<Scalars['String']['output']>;
  workflowProjectDeploymentId?: Maybe<Scalars['ID']['output']>;
};

export type AppPublishReview = {
  __typename?: 'AppPublishReview';
  appId: Scalars['ID']['output'];
  contentKey?: Maybe<Scalars['String']['output']>;
  details?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  needsAcceptedAfterSource: Scalars['Boolean']['output'];
  needsSha256?: Maybe<Scalars['String']['output']>;
  sourceSha256?: Maybe<Scalars['String']['output']>;
  state: AppPublishReviewState;
};

export enum AppPublishReviewState {
  AgentMissing = 'AGENT_MISSING',
  Changed = 'CHANGED',
  LeftOut = 'LEFT_OUT',
  Published = 'PUBLISHED',
  SourceUnread = 'SOURCE_UNREAD',
  WorkflowMissing = 'WORKFLOW_MISSING'
}

export type AppServerSetValue = {
  __typename?: 'AppServerSetValue';
  column: Scalars['String']['output'];
  type: AppServerSetValueType;
  value?: Maybe<Scalars['Any']['output']>;
};

export type AppServerSetValueInput = {
  column: Scalars['String']['input'];
  type: AppServerSetValueType;
  value?: InputMaybe<Scalars['Any']['input']>;
};

export enum AppServerSetValueType {
  CallerId = 'CALLER_ID',
  Constant = 'CONSTANT',
  Now = 'NOW'
}

export enum AppStatus {
  Active = 'ACTIVE',
  Archived = 'ARCHIVED',
  Draft = 'DRAFT',
  Suspended = 'SUSPENDED'
}

export type AppSummary = {
  __typename?: 'AppSummary';
  categoryId?: Maybe<Scalars['ID']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  hasIcon: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  status: AppStatus;
};

export type AppUpdateInput = {
  category?: InputMaybe<AppCategoryInput>;
  description?: InputMaybe<Scalars['String']['input']>;
  name?: InputMaybe<Scalars['String']['input']>;
  portalDiscoverable?: InputMaybe<Scalars['Boolean']['input']>;
};

export enum AppUserAuthMode {
  None = 'NONE',
  Optional = 'OPTIONAL',
  Required = 'REQUIRED'
}

export type AppVersion = {
  __typename?: 'AppVersion';
  appId: Scalars['ID']['output'];
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['String']['output']>;
  gitCommitSha?: Maybe<Scalars['String']['output']>;
  gitRef?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  neededAgents: Array<AppNeededAgent>;
  neededTables: Array<AppNeededTable>;
  neededWorkflows: Array<AppNeededWorkflow>;
  projectVersion: Scalars['Int']['output'];
};

export type AppWorkflowBinding = {
  __typename?: 'AppWorkflowBinding';
  appInstanceId: Scalars['ID']['output'];
  available: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  projectDeploymentId?: Maybe<Scalars['ID']['output']>;
  projectDeploymentName?: Maybe<Scalars['String']['output']>;
  workflowKey: Scalars['String']['output'];
  workflowName?: Maybe<Scalars['String']['output']>;
  workflowUuid: Scalars['String']['output'];
};

export type AppWorkflowNeed = {
  __typename?: 'AppWorkflowNeed';
  inputSchema?: Maybe<Scalars['Map']['output']>;
  key: Scalars['String']['output'];
  outputSchema?: Maybe<Scalars['Map']['output']>;
  projectUuid: Scalars['String']['output'];
  workflowUuid: Scalars['String']['output'];
};

export type AppWorkflowNeedInput = {
  inputSchema?: InputMaybe<Scalars['Map']['input']>;
  key: Scalars['String']['input'];
  outputSchema?: InputMaybe<Scalars['Map']['input']>;
  projectUuid: Scalars['String']['input'];
  workflowUuid: Scalars['String']['input'];
};

export type AppWorkspaceAgent = {
  __typename?: 'AppWorkspaceAgent';
  label: Scalars['String']['output'];
  projectId: Scalars['ID']['output'];
  projectName: Scalars['String']['output'];
  projectUuid: Scalars['ID']['output'];
  workflowUuid: Scalars['String']['output'];
};

export type ApprovalTask = {
  __typename?: 'ApprovalTask';
  assigneeId?: Maybe<Scalars['ID']['output']>;
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['String']['output']>;
  /** How the current user decides the pending approval. Resolved per task: do not request it in a list. */
  decisionRoute: ApprovalTaskDecisionRoute;
  description?: Maybe<Scalars['String']['output']>;
  dueDate?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  jobResumeId?: Maybe<Scalars['String']['output']>;
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  priority: ApprovalTaskPriority;
  status: ApprovalTaskStatus;
  version: Scalars['Int']['output'];
};

export enum ApprovalTaskDecisionRoute {
  /** Through the hosted form: no component rule raised the approval, or the run is not running and no longer holds it. */
  Form = 'FORM',
  /** Not now: the run is running, or it waits on another approval first. */
  NotPaused = 'NOT_PAUSED',
  /**
   * With decideApprovalTask. A component rule raised the approval, so it needs an identified reviewer. An approval
   * through the hosted form is refused and leaves the request open.
   */
  Rule = 'RULE',
  /** Like RULE, but the current user started the run, so they can only reject it. */
  RuleSelfStarted = 'RULE_SELF_STARTED'
}

export type ApprovalTaskInput = {
  assigneeId?: InputMaybe<Scalars['ID']['input']>;
  description?: InputMaybe<Scalars['String']['input']>;
  dueDate?: InputMaybe<Scalars['String']['input']>;
  environmentId?: InputMaybe<Scalars['Int']['input']>;
  id?: InputMaybe<Scalars['ID']['input']>;
  name: Scalars['String']['input'];
  priority?: InputMaybe<ApprovalTaskPriority>;
  status?: InputMaybe<ApprovalTaskStatus>;
  version?: InputMaybe<Scalars['Int']['input']>;
};

export enum ApprovalTaskPriority {
  High = 'HIGH',
  Low = 'LOW',
  Medium = 'MEDIUM'
}

export enum ApprovalTaskStatus {
  Completed = 'COMPLETED',
  Expired = 'EXPIRED',
  InProgress = 'IN_PROGRESS',
  Open = 'OPEN'
}

export type ArrayProperty = Property & {
  __typename?: 'ArrayProperty';
  advancedOption?: Maybe<Scalars['Boolean']['output']>;
  controlType: ControlType;
  defaultValue?: Maybe<Array<Maybe<Scalars['Map']['output']>>>;
  description?: Maybe<Scalars['String']['output']>;
  displayCondition?: Maybe<Scalars['String']['output']>;
  exampleValue?: Maybe<Array<Maybe<Scalars['Map']['output']>>>;
  expressionEnabled?: Maybe<Scalars['Boolean']['output']>;
  hidden?: Maybe<Scalars['Boolean']['output']>;
  items?: Maybe<Array<Property>>;
  label?: Maybe<Scalars['String']['output']>;
  maxItems?: Maybe<Scalars['Long']['output']>;
  minItems?: Maybe<Scalars['Long']['output']>;
  multipleValues?: Maybe<Scalars['Boolean']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  options?: Maybe<Array<Option>>;
  optionsDataSource?: Maybe<OptionsDataSource>;
  placeholder?: Maybe<Scalars['String']['output']>;
  required?: Maybe<Scalars['Boolean']['output']>;
  type: PropertyType;
};

export type AssetFile = {
  __typename?: 'AssetFile';
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  downloadUrl: Scalars['String']['output'];
  environmentId: Scalars['Long']['output'];
  id: Scalars['ID']['output'];
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  mimeType: Scalars['String']['output'];
  name: Scalars['String']['output'];
  publicLinkUrl?: Maybe<Scalars['String']['output']>;
  sizeBytes: Scalars['Long']['output'];
  source: AssetFileSource;
  tags: Array<Tag>;
};

export type AssetFileSearchResult = SearchResult & {
  __typename?: 'AssetFileSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  type: SearchAssetType;
};

export enum AssetFileSource {
  AiGenerated = 'AI_GENERATED',
  UserUpload = 'USER_UPLOAD'
}

export type AssetFileVersion = {
  __typename?: 'AssetFileVersion';
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  id: Scalars['ID']['output'];
  mimeType: Scalars['String']['output'];
  sizeBytes: Scalars['Long']['output'];
  versionNumber: Scalars['Int']['output'];
};

export type AuditEventDataEntryType = {
  __typename?: 'AuditEventDataEntryType';
  key: Scalars['String']['output'];
  value: Scalars['String']['output'];
};

export enum AuditEventOutcome {
  Allowed = 'ALLOWED',
  Denied = 'DENIED',
  Error = 'ERROR',
  RolledBack = 'ROLLED_BACK',
  Success = 'SUCCESS'
}

export type AuditEventPageType = {
  __typename?: 'AuditEventPageType';
  content: Array<AuditEventType>;
  number: Scalars['Int']['output'];
  size: Scalars['Int']['output'];
  totalElements: Scalars['Long']['output'];
  totalPages: Scalars['Int']['output'];
};

export type AuditEventType = {
  __typename?: 'AuditEventType';
  data: Array<AuditEventDataEntryType>;
  eventDate: Scalars['Long']['output'];
  eventType: Scalars['String']['output'];
  id: Scalars['ID']['output'];
  outcome?: Maybe<AuditEventOutcome>;
  platform?: Maybe<PlatformType>;
  principal: Scalars['String']['output'];
};

export type Authorization = {
  __typename?: 'Authorization';
  description?: Maybe<Scalars['String']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  properties?: Maybe<Array<Property>>;
  title?: Maybe<Scalars['String']['output']>;
  type?: Maybe<AuthorizationType>;
};

export enum AuthorizationType {
  ApiKey = 'API_KEY',
  BasicAuth = 'BASIC_AUTH',
  BearerToken = 'BEARER_TOKEN',
  Custom = 'CUSTOM',
  DigestAuth = 'DIGEST_AUTH',
  Oauth2AuthorizationCode = 'OAUTH2_AUTHORIZATION_CODE',
  Oauth2AuthorizationCodePkce = 'OAUTH2_AUTHORIZATION_CODE_PKCE',
  Oauth2ClientCredentials = 'OAUTH2_CLIENT_CREDENTIALS',
  Oauth2ImplicitCode = 'OAUTH2_IMPLICIT_CODE',
  Oauth2ResourceOwnerPassword = 'OAUTH2_RESOURCE_OWNER_PASSWORD'
}

export type AutomationGettingStarted = {
  __typename?: 'AutomationGettingStarted';
  aiHubAvailable: Scalars['Boolean']['output'];
  aiHubUsed: Scalars['Boolean']['output'];
  completed: Scalars['Boolean']['output'];
  deployed: Scalars['Boolean']['output'];
  firstRun?: Maybe<AutomationGettingStartedRun>;
  httpClientAdded: Scalars['Boolean']['output'];
  lastFailedRun?: Maybe<AutomationGettingStartedRun>;
  live: Scalars['Boolean']['output'];
  loggerAdded: Scalars['Boolean']['output'];
  mcpAvailable: Scalars['Boolean']['output'];
  mcpUsed: Scalars['Boolean']['output'];
  projectCreated: Scalars['Boolean']['output'];
  published: Scalars['Boolean']['output'];
  workflowCompleted: Scalars['Boolean']['output'];
  workflowCreated: Scalars['Boolean']['output'];
};

export type AutomationGettingStartedRun = {
  __typename?: 'AutomationGettingStartedRun';
  date: Scalars['String']['output'];
  errorMessage?: Maybe<Scalars['String']['output']>;
  jobId: Scalars['ID']['output'];
  projectDeploymentEnabled?: Maybe<Scalars['Boolean']['output']>;
  projectDeploymentId: Scalars['ID']['output'];
  status: Scalars['String']['output'];
};

export type AutomationProject = {
  __typename?: 'AutomationProject';
  categoryId?: Maybe<Scalars['ID']['output']>;
  codeWorkflowDraftPublishable?: Maybe<Scalars['Boolean']['output']>;
  codeWorkflowLanguage?: Maybe<CodeWorkflowLanguage>;
  codeWorkflowProject: Scalars['Boolean']['output'];
  configurationCount: Scalars['Int']['output'];
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  lastPublishedDate?: Maybe<Scalars['String']['output']>;
  lastPublishedVersion?: Maybe<Scalars['Int']['output']>;
  name: Scalars['String']['output'];
  permissionExpression?: Maybe<Scalars['String']['output']>;
  published: Scalars['Boolean']['output'];
  tagIds: Array<Scalars['ID']['output']>;
  unpublishedChanges: Scalars['Boolean']['output'];
  version: Scalars['Int']['output'];
  workflowTemplates: Array<AutomationProjectWorkflowTemplate>;
};

export type AutomationProjectCategory = {
  __typename?: 'AutomationProjectCategory';
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
};

export type AutomationProjectCodeWorkflowSource = {
  __typename?: 'AutomationProjectCodeWorkflowSource';
  content: Scalars['String']['output'];
  language: CodeWorkflowLanguage;
};

export type AutomationProjectComponent = {
  __typename?: 'AutomationProjectComponent';
  icon?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  title?: Maybe<Scalars['String']['output']>;
};

export type AutomationProjectConfiguration = {
  __typename?: 'AutomationProjectConfiguration';
  automationHubVisible: Scalars['Boolean']['output'];
  connectedUserCount: Scalars['Int']['output'];
  enabled: Scalars['Boolean']['output'];
  environmentId: Scalars['ID']['output'];
  id: Scalars['ID']['output'];
  lastExecutionDate?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  permissionExpression?: Maybe<Scalars['String']['output']>;
  projectId: Scalars['ID']['output'];
  projectVersion: Scalars['Int']['output'];
  workflows: Array<AutomationProjectConfigurationWorkflow>;
};

export type AutomationProjectConfigurationConnectedUser = {
  __typename?: 'AutomationProjectConfigurationConnectedUser';
  connectedUserId: Scalars['ID']['output'];
  email?: Maybe<Scalars['String']['output']>;
  externalId: Scalars['String']['output'];
  name?: Maybe<Scalars['String']['output']>;
};

export type AutomationProjectConfigurationConnectionSlot = {
  __typename?: 'AutomationProjectConfigurationConnectionSlot';
  componentName: Scalars['String']['output'];
  providableConnections: Array<AutomationProjectConfigurationProvidableConnection>;
  required: Scalars['Boolean']['output'];
  title: Scalars['String']['output'];
};

export type AutomationProjectConfigurationDeleteImpact = {
  __typename?: 'AutomationProjectConfigurationDeleteImpact';
  connectedUserCount: Scalars['Int']['output'];
  referenceWorkflowCount: Scalars['Int']['output'];
};

export type AutomationProjectConfigurationInput = {
  __typename?: 'AutomationProjectConfigurationInput';
  componentName?: Maybe<Scalars['String']['output']>;
  componentVersion?: Maybe<Scalars['Int']['output']>;
  groupName?: Maybe<Scalars['String']['output']>;
  internalOnly: Scalars['Boolean']['output'];
  label?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  optionConnections: Array<AutomationProjectConfigurationProvidableConnection>;
  required: Scalars['Boolean']['output'];
  type?: Maybe<Scalars['String']['output']>;
};

export type AutomationProjectConfigurationInputOption = {
  __typename?: 'AutomationProjectConfigurationInputOption';
  description?: Maybe<Scalars['String']['output']>;
  label?: Maybe<Scalars['String']['output']>;
  value: Scalars['String']['output'];
};

export type AutomationProjectConfigurationMoveImpact = {
  __typename?: 'AutomationProjectConfigurationMoveImpact';
  skipped: Array<ConfigurationMoveSkipped>;
  workflows: Array<AutomationProjectConfigurationVersionImpactWorkflow>;
};

export type AutomationProjectConfigurationProvidableConnection = {
  __typename?: 'AutomationProjectConfigurationProvidableConnection';
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
};

export type AutomationProjectConfigurationSearchResult = EmbeddedSearchResult & {
  __typename?: 'AutomationProjectConfigurationSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  projectId: Scalars['ID']['output'];
  projectName: Scalars['String']['output'];
  type: EmbeddedSearchAssetType;
};

export type AutomationProjectConfigurationVersionImpact = {
  __typename?: 'AutomationProjectConfigurationVersionImpact';
  workflows: Array<AutomationProjectConfigurationVersionImpactWorkflow>;
};

export type AutomationProjectConfigurationVersionImpactWorkflow = {
  __typename?: 'AutomationProjectConfigurationVersionImpactWorkflow';
  affectedConnectedUserCount: Scalars['Int']['output'];
  awaitsConfiguration: Scalars['Boolean']['output'];
  label: Scalars['String']['output'];
  newRequiredConnections: Array<Scalars['String']['output']>;
  newRequiredInputs: Array<Scalars['String']['output']>;
  workflowUuid: Scalars['ID']['output'];
};

export type AutomationProjectConfigurationWorkflow = {
  __typename?: 'AutomationProjectConfigurationWorkflow';
  awaitedInputLabels: Array<Scalars['String']['output']>;
  enabled: Scalars['Boolean']['output'];
  label?: Maybe<Scalars['String']['output']>;
  lastExecutionDate?: Maybe<Scalars['String']['output']>;
  providedConnections?: Maybe<Scalars['Map']['output']>;
  providedInputs?: Maybe<Scalars['Map']['output']>;
  workflowId: Scalars['ID']['output'];
  workflowUuid: Scalars['ID']['output'];
};

export type AutomationProjectConfigurationWorkflowProvidableValues = {
  __typename?: 'AutomationProjectConfigurationWorkflowProvidableValues';
  connectionSlots: Array<AutomationProjectConfigurationConnectionSlot>;
  inputs: Array<AutomationProjectConfigurationInput>;
  providedConnections?: Maybe<Scalars['Map']['output']>;
  providedInputs?: Maybe<Scalars['Map']['output']>;
};

export type AutomationProjectSearchResult = EmbeddedSearchResult & {
  __typename?: 'AutomationProjectSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  type: EmbeddedSearchAssetType;
};

export type AutomationProjectTag = {
  __typename?: 'AutomationProjectTag';
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
};

export type AutomationProjectVersion = {
  __typename?: 'AutomationProjectVersion';
  description?: Maybe<Scalars['String']['output']>;
  publishedDate?: Maybe<Scalars['String']['output']>;
  status: Scalars['String']['output'];
  version: Scalars['Int']['output'];
};

export type AutomationProjectVersionWorkflow = {
  __typename?: 'AutomationProjectVersionWorkflow';
  label?: Maybe<Scalars['String']['output']>;
  workflowUuid: Scalars['ID']['output'];
};

export type AutomationProjectWorkflowTemplate = {
  __typename?: 'AutomationProjectWorkflowTemplate';
  components: Array<AutomationProjectComponent>;
  description?: Maybe<Scalars['String']['output']>;
  label?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  multipleCopiesAllowed: Scalars['Boolean']['output'];
  permissionExpression?: Maybe<Scalars['String']['output']>;
  referencesAllowed: Scalars['Boolean']['output'];
  triggers: Array<AutomationProjectComponent>;
  workflowId: Scalars['ID']['output'];
  workflowUuid: Scalars['ID']['output'];
};

export type AutomationWorkflowSearchResult = EmbeddedSearchResult & {
  __typename?: 'AutomationWorkflowSearchResult';
  codeWorkflow: Scalars['Boolean']['output'];
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  projectId: Scalars['ID']['output'];
  projectName: Scalars['String']['output'];
  type: EmbeddedSearchAssetType;
  workflowUuid: Scalars['String']['output'];
};

export type BooleanProperty = Property & {
  __typename?: 'BooleanProperty';
  advancedOption?: Maybe<Scalars['Boolean']['output']>;
  controlType: ControlType;
  defaultValue?: Maybe<Scalars['Boolean']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  displayCondition?: Maybe<Scalars['String']['output']>;
  exampleValue?: Maybe<Scalars['Boolean']['output']>;
  expressionEnabled?: Maybe<Scalars['Boolean']['output']>;
  hidden?: Maybe<Scalars['Boolean']['output']>;
  label?: Maybe<Scalars['String']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  placeholder?: Maybe<Scalars['String']['output']>;
  required?: Maybe<Scalars['Boolean']['output']>;
  type: PropertyType;
};

/**
 * A fixed role tier and everything it grants. The tiers nest (VIEWER ⊆ EDITOR ⊆ ADMIN), so `scopes` is
 * the full set a role holds, inherited scopes included, not the delta over the tier below.
 */
export type BuiltInRole = {
  __typename?: 'BuiltInRole';
  /** The role: VIEWER, EDITOR or ADMIN */
  name: Scalars['String']['output'];
  /** Every scope name the role grants, in the catalogue's order */
  scopes: Array<Scalars['String']['output']>;
};

export type BulkReassignFailure = {
  __typename?: 'BulkReassignFailure';
  connectionId: Scalars['ID']['output'];
  /** Stable classifier the client can key on for localized rendering — either a ConnectionErrorType key or UNEXPECTED. */
  errorCode: Scalars['String']['output'];
  /** Human-readable fallback. Sanitized server-side so SQL/JDBC detail never reaches the admin UI. */
  message: Scalars['String']['output'];
};

/** Outcome of a bulk connection reassignment / mark-pending operation. */
export type BulkReassignResult = {
  __typename?: 'BulkReassignResult';
  failed: Scalars['Int']['output'];
  failures: Array<BulkReassignFailure>;
  /** Rows in a terminal state (e.g. REVOKED) that could not legally transition — counted separately from failed so a silent no-op does not look like an error. */
  skipped: Scalars['Int']['output'];
  /** Rows considered by the operation (pre-filter size of the candidate set). */
  total: Scalars['Int']['output'];
  /** Rows whose state was successfully advanced in this call. */
  updated: Scalars['Int']['output'];
};

export type ByteChefAppBuilderState = {
  __typename?: 'ByteChefAppBuilderState';
  acceptedSourceSha256?: Maybe<Scalars['String']['output']>;
  appId: Scalars['ID']['output'];
  draftAccepted: Scalars['Boolean']['output'];
  missingNeeds: Array<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  neededAgents: Array<ByteChefAppNeededAgent>;
  needsAccepted: Scalars['Boolean']['output'];
  pendingWorkflowKeys: Array<Scalars['String']['output']>;
  plan: Scalars['Map']['output'];
  planDeploymentOpen: Scalars['Boolean']['output'];
  planPublishOpen: Scalars['Boolean']['output'];
  planSha256: Scalars['String']['output'];
  previewInstanceId: Scalars['ID']['output'];
  projectId: Scalars['ID']['output'];
  sourceUndoable: Scalars['Boolean']['output'];
  sourceUnread: Scalars['Boolean']['output'];
  tables: Array<ByteChefAppNeededTable>;
  workflows: Array<ByteChefAppNeededWorkflow>;
  workflowsDeployed?: Maybe<Scalars['Boolean']['output']>;
};

export type ByteChefAppNeededAgent = {
  __typename?: 'ByteChefAppNeededAgent';
  abilities: AppAgentAbilities;
  key: Scalars['String']['output'];
};

export type ByteChefAppNeededTable = {
  __typename?: 'ByteChefAppNeededTable';
  columns: Array<AppDataTableNeedColumn>;
  key: Scalars['String']['output'];
  links: Array<AppDataTableNeedLink>;
  operations: Array<AppDataTableOperation>;
  ownerColumn?: Maybe<Scalars['String']['output']>;
  serverSetColumns: Array<Scalars['String']['output']>;
  tableName: Scalars['String']['output'];
  writableColumns: Array<Scalars['String']['output']>;
};

export type ByteChefAppNeededWorkflow = {
  __typename?: 'ByteChefAppNeededWorkflow';
  inputSchema?: Maybe<Scalars['String']['output']>;
  key: Scalars['String']['output'];
  name?: Maybe<Scalars['String']['output']>;
  outputSchema?: Maybe<Scalars['String']['output']>;
};

export type ByteChefAppPlanAgent = {
  __typename?: 'ByteChefAppPlanAgent';
  abilities: AppAgentAbilities;
  key: Scalars['String']['output'];
  projectName?: Maybe<Scalars['String']['output']>;
};

export type ByteChefAppPlanAgentName = {
  __typename?: 'ByteChefAppPlanAgentName';
  key: Scalars['String']['output'];
  label: Scalars['String']['output'];
  projectName: Scalars['String']['output'];
};

export type ByteChefAppPlanLink = {
  __typename?: 'ByteChefAppPlanLink';
  blocksDeletes: Scalars['Boolean']['output'];
  column: Scalars['String']['output'];
  columns: Array<Scalars['String']['output']>;
  key: Scalars['String']['output'];
  labelColumn: Scalars['String']['output'];
  tableName: Scalars['String']['output'];
  writable: Scalars['Boolean']['output'];
};

export type ByteChefAppPlanNames = {
  __typename?: 'ByteChefAppPlanNames';
  agents: Array<ByteChefAppPlanAgentName>;
  appName?: Maybe<Scalars['String']['output']>;
  projectId?: Maybe<Scalars['ID']['output']>;
  projectName?: Maybe<Scalars['String']['output']>;
  tableNames: Scalars['Map']['output'];
  workflowNames: Scalars['Map']['output'];
};

export type ByteChefAppPlanReview = {
  __typename?: 'ByteChefAppPlanReview';
  agents: Array<ByteChefAppPlanAgent>;
  builtWorkflowKeys: Array<Scalars['String']['output']>;
  changes: Array<Scalars['String']['output']>;
  fileColumnNames: Scalars['Map']['output'];
  links: Array<ByteChefAppPlanLink>;
  planDeploymentOpen: Scalars['Boolean']['output'];
  planPublishOpen: Scalars['Boolean']['output'];
  problems: Array<Scalars['String']['output']>;
  projectName?: Maybe<Scalars['String']['output']>;
  tableNames: Scalars['Map']['output'];
  triggeredWorkflowNames: Scalars['Map']['output'];
  workflowNames: Scalars['Map']['output'];
};

export type ByteChefAppPublishSource = {
  __typename?: 'ByteChefAppPublishSource';
  acceptedNeeds: AppNeeds;
  acceptedSha256: Scalars['String']['output'];
  acceptedSource: Scalars['String']['output'];
  appId: Scalars['ID']['output'];
  appName: Scalars['String']['output'];
  contentKey?: Maybe<Scalars['String']['output']>;
  publishedNeeds?: Maybe<AppNeeds>;
  publishedProjectVersion?: Maybe<Scalars['Int']['output']>;
  publishedSource?: Maybe<Scalars['String']['output']>;
  publishedSourceMissing: Scalars['Boolean']['output'];
};

export type ByteChefAppSourceDiff = {
  __typename?: 'ByteChefAppSourceDiff';
  accepted: Scalars['Boolean']['output'];
  acceptedSha256?: Maybe<Scalars['String']['output']>;
  acceptedSource?: Maybe<Scalars['String']['output']>;
  acceptedSourceAvailable: Scalars['Boolean']['output'];
  assetFileId: Scalars['ID']['output'];
  currentSha256: Scalars['String']['output'];
  currentSource: Scalars['String']['output'];
};

export type ByteChefAppSummary = {
  __typename?: 'ByteChefAppSummary';
  appId: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  pendingWorkflowKeys: Array<Scalars['String']['output']>;
  projectId: Scalars['ID']['output'];
};

export type Category = {
  __typename?: 'Category';
  id?: Maybe<Scalars['ID']['output']>;
  name?: Maybe<Scalars['String']['output']>;
};

export type ChatAgent = {
  __typename?: 'ChatAgent';
  agentName: Scalars['String']['output'];
  agentTitle: Scalars['String']['output'];
  aiAgentId: Scalars['ID']['output'];
  projectDeploymentId: Scalars['ID']['output'];
  workflowExecutionId: Scalars['String']['output'];
  workflowLabel: Scalars['String']['output'];
};

export type ChatWorkflow = {
  __typename?: 'ChatWorkflow';
  projectDeploymentId: Scalars['ID']['output'];
  projectId: Scalars['ID']['output'];
  projectName: Scalars['String']['output'];
  projectWorkflowId: Scalars['ID']['output'];
  workflowExecutionId: Scalars['String']['output'];
  workflowId: Scalars['ID']['output'];
  workflowLabel: Scalars['String']['output'];
};

export type ClusterElementDefinition = {
  __typename?: 'ClusterElementDefinition';
  componentName?: Maybe<Scalars['String']['output']>;
  componentVersion?: Maybe<Scalars['Int']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  help?: Maybe<Help>;
  icon?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  outputDefined: Scalars['Boolean']['output'];
  outputFunctionDefined: Scalars['Boolean']['output'];
  outputSchemaDefined?: Maybe<Scalars['Boolean']['output']>;
  properties: Array<Property>;
  riskLevel?: Maybe<RiskLevel>;
  title?: Maybe<Scalars['String']['output']>;
  type?: Maybe<ClusterElementType>;
};

export type ClusterElementType = {
  __typename?: 'ClusterElementType';
  key?: Maybe<Scalars['String']['output']>;
  label?: Maybe<Scalars['String']['output']>;
  multipleElements?: Maybe<Scalars['Boolean']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  required?: Maybe<Scalars['Boolean']['output']>;
};

export enum CodeWorkflowLanguage {
  Java = 'JAVA',
  Javascript = 'JAVASCRIPT',
  Python = 'PYTHON',
  Ruby = 'RUBY'
}

export type ColumnInput = {
  link?: InputMaybe<ColumnLinkInput>;
  name: Scalars['String']['input'];
  type: ColumnType;
};

export type ColumnLinkInput = {
  displayColumnName?: InputMaybe<Scalars['String']['input']>;
  onDelete?: InputMaybe<LinkDeleteRule>;
  targetDataTableId: Scalars['ID']['input'];
};

export enum ColumnType {
  Boolean = 'BOOLEAN',
  Date = 'DATE',
  DateTime = 'DATE_TIME',
  File = 'FILE',
  Integer = 'INTEGER',
  Link = 'LINK',
  Number = 'NUMBER',
  String = 'STRING'
}

export type ComponentCategory = {
  __typename?: 'ComponentCategory';
  label?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
};

export type ComponentConnection = {
  __typename?: 'ComponentConnection';
  componentName: Scalars['String']['output'];
  componentVersion: Scalars['Int']['output'];
  key: Scalars['String']['output'];
  required: Scalars['Boolean']['output'];
  workflowNodeName: Scalars['String']['output'];
};

export type ComponentDefinition = {
  __typename?: 'ComponentDefinition';
  actionClusterElementTypes?: Maybe<Scalars['Map']['output']>;
  actions?: Maybe<Array<ActionDefinition>>;
  actionsCount?: Maybe<Scalars['Int']['output']>;
  clusterElement?: Maybe<Scalars['Boolean']['output']>;
  clusterElementClusterElementTypes?: Maybe<Scalars['Map']['output']>;
  clusterElementTypes?: Maybe<Array<ClusterElementType>>;
  clusterElements?: Maybe<Array<ClusterElementDefinition>>;
  clusterElementsCount?: Maybe<Scalars['Map']['output']>;
  clusterRoot?: Maybe<Scalars['Boolean']['output']>;
  componentCategories?: Maybe<Array<ComponentCategory>>;
  connection?: Maybe<ConnectionDefinition>;
  connectionRequired?: Maybe<Scalars['Boolean']['output']>;
  deprecated?: Maybe<Scalars['Boolean']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  icon?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  resources?: Maybe<Resources>;
  tags?: Maybe<Array<Scalars['String']['output']>>;
  title?: Maybe<Scalars['String']['output']>;
  triggers?: Maybe<Array<TriggerDefinition>>;
  triggersCount?: Maybe<Scalars['Int']['output']>;
  unifiedApiCategory?: Maybe<UnifiedApiCategory>;
  version?: Maybe<Scalars['Int']['output']>;
};

export type ComponentDefinitionTuple = {
  __typename?: 'ComponentDefinitionTuple';
  key?: Maybe<Scalars['String']['output']>;
  value: Array<Maybe<ComponentDefinition>>;
};

export type ComponentOperationPolicy = {
  __typename?: 'ComponentOperationPolicy';
  componentName: Scalars['String']['output'];
  operationName: Scalars['String']['output'];
  operationType: ComponentPolicyOperationType;
};

export enum ComponentOperationType {
  Action = 'ACTION',
  ClusterElement = 'CLUSTER_ELEMENT',
  Trigger = 'TRIGGER'
}

export type ComponentPolicy = {
  __typename?: 'ComponentPolicy';
  description?: Maybe<Scalars['String']['output']>;
  enabled: Scalars['Boolean']['output'];
  icon?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  title?: Maybe<Scalars['String']['output']>;
  version: Scalars['Int']['output'];
};

export enum ComponentPolicyOperationType {
  Action = 'ACTION',
  Trigger = 'TRIGGER'
}

export type ComponentPolicyPage = {
  __typename?: 'ComponentPolicyPage';
  content: Array<ComponentPolicy>;
  number: Scalars['Int']['output'];
  size: Scalars['Int']['output'];
  totalElements: Scalars['Int']['output'];
  totalPages: Scalars['Int']['output'];
};

export type ComponentRule = {
  __typename?: 'ComponentRule';
  /**
   * Where a REQUIRE_APPROVAL rule announces its requests, besides the Approval Tasks page, which always lists them.
   * Anyone who can press the in-place buttons of a Slack, Telegram, Discord or WhatsApp channel can approve, admin
   * or not.
   */
  approvalChannels: Array<ComponentRuleApprovalChannel>;
  componentIcon?: Maybe<Scalars['String']['output']>;
  componentName: Scalars['String']['output'];
  componentTitle?: Maybe<Scalars['String']['output']>;
  condition: Scalars['String']['output'];
  description?: Maybe<Scalars['String']['output']>;
  enabled: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  phase: ComponentRulePhase;
  ruleAction: ComponentRuleActionType;
  strict: Scalars['Boolean']['output'];
  toolName?: Maybe<Scalars['String']['output']>;
  toolRiskLevel?: Maybe<RiskLevel>;
  /** The workspace this rule governs. Null means the rule applies to every workspace in the tenant. */
  workspaceId?: Maybe<Scalars['ID']['output']>;
};

export enum ComponentRuleActionType {
  Block = 'BLOCK',
  RequireApproval = 'REQUIRE_APPROVAL',
  Tag = 'TAG'
}

/** One channel that announces a REQUIRE_APPROVAL rule's requests: a cluster element of type APPROVAL_CHANNELS. */
export type ComponentRuleApprovalChannel = {
  __typename?: 'ComponentRuleApprovalChannel';
  clusterElementName: Scalars['String']['output'];
  componentName: Scalars['String']['output'];
  componentVersion: Scalars['Int']['output'];
  connectionId?: Maybe<Scalars['ID']['output']>;
  parameters?: Maybe<Scalars['Map']['output']>;
};

export type ComponentRuleApprovalChannelInput = {
  clusterElementName: Scalars['String']['input'];
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
  connectionId?: InputMaybe<Scalars['ID']['input']>;
  parameters?: InputMaybe<Scalars['Map']['input']>;
};

export enum ComponentRulePhase {
  After = 'AFTER',
  Before = 'BEFORE'
}

export type ComponentRuleSettings = {
  __typename?: 'ComponentRuleSettings';
  approvalExpiresInHours: Scalars['Int']['output'];
  /**
   * True when this workspace has no override of its own and is therefore following the tenant default, so the
   * client can say so. Always false when workspaceId was null, since the tenant default inherits from nothing.
   */
  inherited: Scalars['Boolean']['output'];
  observeMode: Scalars['Boolean']['output'];
};

export type ConfigurationMoveResult = {
  __typename?: 'ConfigurationMoveResult';
  movedConnectedUserIds: Array<Scalars['ID']['output']>;
  needsAttentionConnectedUserIds: Array<Scalars['ID']['output']>;
  skipped: Array<ConfigurationMoveSkipped>;
};

export type ConfigurationMoveSkipped = {
  __typename?: 'ConfigurationMoveSkipped';
  connectedUserId: Scalars['ID']['output'];
  reason: Scalars['String']['output'];
  workflowLabels: Array<Scalars['String']['output']>;
};

export type ConfigurationMoveWorkflowInputs = {
  inputs: Scalars['Map']['input'];
  workflowUuid: Scalars['ID']['input'];
};

export type ConnectedUser = {
  __typename?: 'ConnectedUser';
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['String']['output']>;
  environmentId: Scalars['ID']['output'];
  externalId: Scalars['String']['output'];
  id: Scalars['ID']['output'];
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  version?: Maybe<Scalars['Int']['output']>;
};

export type ConnectedUserAutomationProjectConfiguration = {
  __typename?: 'ConnectedUserAutomationProjectConfiguration';
  configurationEnabled: Scalars['Boolean']['output'];
  configurationId: Scalars['ID']['output'];
  configurationName: Scalars['String']['output'];
  configurationProjectVersion: Scalars['Int']['output'];
  enabled: Scalars['Boolean']['output'];
  projectId: Scalars['ID']['output'];
};

export type ConnectedUserCatalogWorkflowCopy = {
  __typename?: 'ConnectedUserCatalogWorkflowCopy';
  connectedUserEmail?: Maybe<Scalars['String']['output']>;
  connectedUserName?: Maybe<Scalars['String']['output']>;
  copiedFromWorkflowUuid: Scalars['ID']['output'];
  enabled: Scalars['Boolean']['output'];
  externalUserId: Scalars['String']['output'];
  workflowUuid: Scalars['ID']['output'];
};

export type ConnectedUserCodeWorkflowReference = {
  __typename?: 'ConnectedUserCodeWorkflowReference';
  automationUuid: Scalars['ID']['output'];
  dangling: Scalars['Boolean']['output'];
  danglingReason?: Maybe<Scalars['String']['output']>;
  enabled: Scalars['Boolean']['output'];
  environment: Scalars['String']['output'];
  externalUserId: Scalars['String']['output'];
};

export type ConnectedUserMcpServer = {
  __typename?: 'ConnectedUserMcpServer';
  automations: Array<ConnectedUserMcpServerAutomation>;
  enabled: Scalars['Boolean']['output'];
  environmentId: Scalars['ID']['output'];
  id: Scalars['ID']['output'];
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  tools: Array<ConnectedUserMcpServerTool>;
  workflows: Array<ConnectedUserMcpServerWorkflow>;
};

export type ConnectedUserMcpServerAutomation = {
  __typename?: 'ConnectedUserMcpServerAutomation';
  automationName: Scalars['String']['output'];
  available: Scalars['Boolean']['output'];
  connectedUserProjectWorkflowId: Scalars['ID']['output'];
  description?: Maybe<Scalars['String']['output']>;
  enabled: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  lastExecutionDate?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  workflowUuid: Scalars['String']['output'];
};

export type ConnectedUserMcpServerTool = {
  __typename?: 'ConnectedUserMcpServerTool';
  componentName: Scalars['String']['output'];
  componentVersion: Scalars['Int']['output'];
  enabled: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  integrationInstanceId: Scalars['ID']['output'];
  name: Scalars['String']['output'];
};

export type ConnectedUserMcpServerWorkflow = {
  __typename?: 'ConnectedUserMcpServerWorkflow';
  componentName: Scalars['String']['output'];
  description?: Maybe<Scalars['String']['output']>;
  enabled: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  integrationInstanceId: Scalars['ID']['output'];
  integrationVersion: Scalars['Int']['output'];
  lastExecutionDate?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  workflowId: Scalars['String']['output'];
};

export type ConnectedUserPage = {
  __typename?: 'ConnectedUserPage';
  content: Array<Maybe<ConnectedUser>>;
  number: Scalars['Int']['output'];
  size: Scalars['Int']['output'];
  totalElements: Scalars['Int']['output'];
  totalPages: Scalars['Int']['output'];
};

export type ConnectedUserProject = {
  __typename?: 'ConnectedUserProject';
  automationProjectConfigurations: Array<ConnectedUserAutomationProjectConfiguration>;
  connectedUser: ConnectedUser;
  connectedUserProjectWorkflows: Array<ConnectedUserProjectWorkflow>;
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['String']['output']>;
  environmentId: Scalars['ID']['output'];
  id: Scalars['ID']['output'];
  lastExecutionDate?: Maybe<Scalars['String']['output']>;
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  projectId: Scalars['ID']['output'];
  projectVersion?: Maybe<Scalars['Int']['output']>;
  version?: Maybe<Scalars['Int']['output']>;
};

export type ConnectedUserProjectWorkflow = {
  __typename?: 'ConnectedUserProjectWorkflow';
  attentionReason?: Maybe<Scalars['String']['output']>;
  automationUuid?: Maybe<Scalars['ID']['output']>;
  connectedUserId: Scalars['ID']['output'];
  copiedFromWorkflowUuid?: Maybe<Scalars['ID']['output']>;
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['String']['output']>;
  enabled: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  lastExecutionDate?: Maybe<Scalars['String']['output']>;
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  projectId: Scalars['ID']['output'];
  provisionedBy?: Maybe<Scalars['String']['output']>;
  staticWebhookUrl?: Maybe<Scalars['String']['output']>;
  toolOnly: Scalars['Boolean']['output'];
  version?: Maybe<Scalars['Int']['output']>;
  workflow: Workflow;
  workflowUuid: Scalars['ID']['output'];
  workflowVersion?: Maybe<Scalars['Int']['output']>;
};

export type ConnectedUserProjectWorkflowReferenceConnection = {
  __typename?: 'ConnectedUserProjectWorkflowReferenceConnection';
  componentName: Scalars['String']['output'];
  connectionId: Scalars['ID']['output'];
};

export type ConnectedUserProjectWorkflowReferenceValues = {
  __typename?: 'ConnectedUserProjectWorkflowReferenceValues';
  connections: Array<ConnectedUserProjectWorkflowReferenceConnection>;
  inputs: Scalars['Map']['output'];
};

export type ConnectedUserSearchResult = EmbeddedSearchResult & {
  __typename?: 'ConnectedUserSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  type: EmbeddedSearchAssetType;
};

export type ConnectedUserTriggerSubscription = {
  __typename?: 'ConnectedUserTriggerSubscription';
  connectedUser?: Maybe<TriggerSubscriptionConnectedUser>;
  triggerSubscription: TriggerSubscription;
};

export type ConnectedUserTriggerSubscriptionPage = {
  __typename?: 'ConnectedUserTriggerSubscriptionPage';
  content: Array<ConnectedUserTriggerSubscription>;
  number: Scalars['Int']['output'];
  size: Scalars['Int']['output'];
  totalElements: Scalars['Int']['output'];
  totalPages: Scalars['Int']['output'];
};

export type ConnectionDefinition = {
  __typename?: 'ConnectionDefinition';
  authorizationRequired: Scalars['Boolean']['output'];
  authorizations?: Maybe<Array<Authorization>>;
  baseUri?: Maybe<Scalars['String']['output']>;
  componentDescription?: Maybe<Scalars['String']['output']>;
  componentName: Scalars['String']['output'];
  componentTitle?: Maybe<Scalars['String']['output']>;
  properties?: Maybe<Array<Property>>;
  version: Scalars['Int']['output'];
};

/** A connection that needs reassignment, with metadata about its usage. */
export type ConnectionReassignmentItem = {
  __typename?: 'ConnectionReassignmentItem';
  connectionId: Scalars['ID']['output'];
  connectionName: Scalars['String']['output'];
  dependentWorkflowCount: Scalars['Int']['output'];
  environmentId: Scalars['Int']['output'];
  visibility: ResourceVisibility;
};

export type ConnectionSearchResult = SearchResult & {
  __typename?: 'ConnectionSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  type: SearchAssetType;
};

/** Connection status indicating the lifecycle state of a connection. */
export enum ConnectionStatus {
  Active = 'ACTIVE',
  PendingReassignment = 'PENDING_REASSIGNMENT',
  Revoked = 'REVOKED'
}

export type ConnectionWorkflow = {
  __typename?: 'ConnectionWorkflow';
  id: Scalars['ID']['output'];
  projectId: Scalars['ID']['output'];
  projectName: Scalars['String']['output'];
  projectVersion: Scalars['Int']['output'];
  usage: ConnectionWorkflowUsage;
  workflowId: Scalars['String']['output'];
  workflowName: Scalars['String']['output'];
  workflowUuid?: Maybe<Scalars['String']['output']>;
};

export enum ConnectionWorkflowUsage {
  Deployment = 'DEPLOYMENT',
  Editor = 'EDITOR'
}

export enum ControlType {
  ArrayBuilder = 'ARRAY_BUILDER',
  CodeEditor = 'CODE_EDITOR',
  Date = 'DATE',
  DateTime = 'DATE_TIME',
  Email = 'EMAIL',
  FileEntry = 'FILE_ENTRY',
  Integer = 'INTEGER',
  JsonSchemaBuilder = 'JSON_SCHEMA_BUILDER',
  MultiSelect = 'MULTI_SELECT',
  Null = 'NULL',
  Number = 'NUMBER',
  ObjectBuilder = 'OBJECT_BUILDER',
  Password = 'PASSWORD',
  Phone = 'PHONE',
  RichText = 'RICH_TEXT',
  Select = 'SELECT',
  Text = 'TEXT',
  TextArea = 'TEXT_AREA',
  Time = 'TIME',
  Url = 'URL'
}

export type CreateA2aProjectInput = {
  a2aServerId: Scalars['ID']['input'];
  projectId: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
  selectedWorkflowIds: Array<Scalars['String']['input']>;
  workflowConfigurations?: InputMaybe<Array<WorkflowConfigurationInput>>;
};

export type CreateA2aServerInput = {
  authenticationRequired?: InputMaybe<Scalars['Boolean']['input']>;
  description?: InputMaybe<Scalars['String']['input']>;
  environmentId: Scalars['ID']['input'];
  name: Scalars['String']['input'];
  workspaceId: Scalars['ID']['input'];
};

export type CreateAiAgentInput = {
  description?: InputMaybe<Scalars['String']['input']>;
  projectId?: InputMaybe<Scalars['ID']['input']>;
  title: Scalars['String']['input'];
  workspaceId: Scalars['ID']['input'];
};

export type CreateCustomRoleInput = {
  description?: InputMaybe<Scalars['String']['input']>;
  name: Scalars['String']['input'];
  /** Permission scope names to grant (must be names registered by the server's PermissionScopeProvider SPI) */
  scopes: Array<Scalars['String']['input']>;
};

export type CreateDataSyncInput = {
  description?: InputMaybe<Scalars['String']['input']>;
  projectId?: InputMaybe<Scalars['ID']['input']>;
  title: Scalars['String']['input'];
  workspaceId: Scalars['ID']['input'];
};

export type CreateDataTableInput = {
  baseName: Scalars['String']['input'];
  columns: Array<ColumnInput>;
  description?: InputMaybe<Scalars['String']['input']>;
  environmentId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};

export type CreateEmbeddedApiKeyInput = {
  environmentId: Scalars['ID']['input'];
  name: Scalars['String']['input'];
};

export type CreateEmbeddedMcpServerInput = {
  enabled?: InputMaybe<Scalars['Boolean']['input']>;
  environmentId: Scalars['ID']['input'];
  name: Scalars['String']['input'];
};

export type CreateMcpAutomationProjectConfigurationInput = {
  automationProjectConfigurationId: Scalars['ID']['input'];
  mcpServerId: Scalars['ID']['input'];
  workflowConfigurations?: InputMaybe<Array<McpAutomationWorkflowConfigurationInput>>;
  workflowUuids: Array<Scalars['String']['input']>;
};

export type CreateMcpIntegrationInstanceConfigurationInput = {
  integrationInstanceConfigurationId: Scalars['ID']['input'];
  mcpServerId: Scalars['ID']['input'];
  selectedWorkflowIds: Array<Scalars['String']['input']>;
  toolParameters?: InputMaybe<Array<WorkflowToolParametersInput>>;
};

export type CreateMcpProjectInput = {
  mcpServerId: Scalars['ID']['input'];
  projectId: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
  selectedWorkflowIds: Array<Scalars['String']['input']>;
  toolParameters?: InputMaybe<Array<WorkflowToolParametersInput>>;
  workflowConfigurations?: InputMaybe<Array<WorkflowConfigurationInput>>;
};

/** Input for creating a new organization connection. */
export type CreateOrganizationConnectionInput = {
  authorizationType?: InputMaybe<AuthorizationType>;
  componentName: Scalars['String']['input'];
  connectionVersion: Scalars['Int']['input'];
  environmentId: Scalars['Int']['input'];
  name: Scalars['String']['input'];
  parameters: Scalars['Map']['input'];
  tags?: InputMaybe<Array<TagInput>>;
};

export type CreateWorkspaceMcpServerInput = {
  authenticationRequired?: InputMaybe<Scalars['Boolean']['input']>;
  enabled?: InputMaybe<Scalars['Boolean']['input']>;
  environmentId: Scalars['ID']['input'];
  name: Scalars['String']['input'];
  type: PlatformType;
  workspaceId: Scalars['ID']['input'];
};

export type CustomComponent = {
  __typename?: 'CustomComponent';
  componentVersion?: Maybe<Scalars['Int']['output']>;
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  enabled?: Maybe<Scalars['Boolean']['output']>;
  icon?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  language?: Maybe<CustomComponentLanguage>;
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  name: Scalars['String']['output'];
  publishedDate?: Maybe<Scalars['Long']['output']>;
  status?: Maybe<CustomComponentStatus>;
  title?: Maybe<Scalars['String']['output']>;
  version?: Maybe<Scalars['Int']['output']>;
};

export type CustomComponentActionDefinition = {
  __typename?: 'CustomComponentActionDefinition';
  description?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  title?: Maybe<Scalars['String']['output']>;
};

export type CustomComponentDefinition = {
  __typename?: 'CustomComponentDefinition';
  actions: Array<CustomComponentActionDefinition>;
  triggers: Array<CustomComponentTriggerDefinition>;
};

export enum CustomComponentLanguage {
  Java = 'JAVA',
  Javascript = 'JAVASCRIPT',
  Python = 'PYTHON',
  Ruby = 'RUBY'
}

export enum CustomComponentStatus {
  Draft = 'DRAFT',
  Published = 'PUBLISHED'
}

export type CustomComponentTriggerDefinition = {
  __typename?: 'CustomComponentTriggerDefinition';
  description?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  title?: Maybe<Scalars['String']['output']>;
};

/** A custom permission role (EE) with a user-defined set of permission scopes */
export type CustomRole = {
  __typename?: 'CustomRole';
  createdDate?: Maybe<Scalars['String']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  /** Permission scope names granted by this role (e.g., WORKFLOW_VIEW, PROJECT_CREATE) */
  scopes: Array<Scalars['String']['output']>;
};

export type DataSync = {
  __typename?: 'DataSync';
  description?: Maybe<Scalars['String']['output']>;
  draftWorkflowId: Scalars['String']['output'];
  elements: Array<DataSyncElement>;
  id: Scalars['ID']['output'];
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  lastPublishedVersion: Scalars['Int']['output'];
  name: Scalars['String']['output'];
  projectId: Scalars['ID']['output'];
  projectWorkflowUuid: Scalars['String']['output'];
  title: Scalars['String']['output'];
  triggerParameters?: Maybe<Scalars['Map']['output']>;
  triggerType: DataSyncTriggerType;
  workspaceId?: Maybe<Scalars['ID']['output']>;
};

export type DataSyncDeployment = {
  __typename?: 'DataSyncDeployment';
  dataSyncId: Scalars['ID']['output'];
  dataSyncTitle: Scalars['String']['output'];
  enabled: Scalars['Boolean']['output'];
  environmentId: Scalars['Int']['output'];
  id: Scalars['ID']['output'];
  lastExecutionDate?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  projectId: Scalars['ID']['output'];
  projectVersion: Scalars['Int']['output'];
  triggerType: DataSyncTriggerType;
  workflowId: Scalars['String']['output'];
};

export type DataSyncElement = {
  __typename?: 'DataSyncElement';
  componentName: Scalars['String']['output'];
  componentVersion: Scalars['Int']['output'];
  connectionId?: Maybe<Scalars['ID']['output']>;
  id: Scalars['ID']['output'];
  kind: DataSyncElementKind;
  operationName: Scalars['String']['output'];
  parameters?: Maybe<Scalars['Map']['output']>;
};

export enum DataSyncElementKind {
  Destination = 'DESTINATION',
  Processor = 'PROCESSOR',
  Source = 'SOURCE'
}

export type DataSyncSearchResult = SearchResult & {
  __typename?: 'DataSyncSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  projectId: Scalars['ID']['output'];
  projectName: Scalars['String']['output'];
  type: SearchAssetType;
};

export enum DataSyncTriggerType {
  Manual = 'MANUAL',
  Schedule = 'SCHEDULE'
}

export type DataSyncVersion = {
  __typename?: 'DataSyncVersion';
  description?: Maybe<Scalars['String']['output']>;
  publishedDate?: Maybe<Scalars['String']['output']>;
  status: Scalars['String']['output'];
  version: Scalars['Int']['output'];
};

export type DataTable = {
  __typename?: 'DataTable';
  baseName: Scalars['String']['output'];
  columns: Array<DataTableColumn>;
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
};

export type DataTableColumn = {
  __typename?: 'DataTableColumn';
  id: Scalars['ID']['output'];
  link?: Maybe<DataTableColumnLink>;
  name: Scalars['String']['output'];
  type: ColumnType;
};

export type DataTableColumnLink = {
  __typename?: 'DataTableColumnLink';
  displayColumnName?: Maybe<Scalars['String']['output']>;
  onDelete: LinkDeleteRule;
  targetDataTableId: Scalars['ID']['output'];
  targetDataTableName: Scalars['String']['output'];
};

export type DataTableLinkOption = {
  __typename?: 'DataTableLinkOption';
  id: Scalars['ID']['output'];
  label: Scalars['String']['output'];
};

export type DataTableRow = {
  __typename?: 'DataTableRow';
  id: Scalars['ID']['output'];
  values: Scalars['Map']['output'];
};

export type DataTableRowPage = {
  __typename?: 'DataTableRowPage';
  hasMore: Scalars['Boolean']['output'];
  items: Array<DataTableRow>;
  nextOffset?: Maybe<Scalars['Int']['output']>;
};

export type DataTableSearchResult = SearchResult & {
  __typename?: 'DataTableSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  type: SearchAssetType;
};

export type DataTableStorageUsage = {
  __typename?: 'DataTableStorageUsage';
  limitBytes: Scalars['Long']['output'];
  percentage: Scalars['Float']['output'];
  unlimited: Scalars['Boolean']['output'];
  usedBytes: Scalars['Long']['output'];
};

export type DataTableTagsEntry = {
  __typename?: 'DataTableTagsEntry';
  tableId: Scalars['ID']['output'];
  tags: Array<Tag>;
};

export type DataTableWebhook = {
  __typename?: 'DataTableWebhook';
  environmentId: Scalars['Long']['output'];
  id: Scalars['ID']['output'];
  type: DataTableWebhookType;
  workflowExecutionId: Scalars['String']['output'];
};

export enum DataTableWebhookType {
  RecordCreated = 'RECORD_CREATED',
  RecordDeleted = 'RECORD_DELETED',
  RecordUpdated = 'RECORD_UPDATED'
}

export type DateProperty = Property & {
  __typename?: 'DateProperty';
  advancedOption?: Maybe<Scalars['Boolean']['output']>;
  controlType: ControlType;
  defaultValue?: Maybe<Scalars['String']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  displayCondition?: Maybe<Scalars['String']['output']>;
  exampleValue?: Maybe<Scalars['String']['output']>;
  expressionEnabled?: Maybe<Scalars['Boolean']['output']>;
  hidden?: Maybe<Scalars['Boolean']['output']>;
  label?: Maybe<Scalars['String']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  placeholder?: Maybe<Scalars['String']['output']>;
  required?: Maybe<Scalars['Boolean']['output']>;
  type: PropertyType;
};

export type DateTimeProperty = Property & {
  __typename?: 'DateTimeProperty';
  advancedOption?: Maybe<Scalars['Boolean']['output']>;
  controlType: ControlType;
  defaultValue?: Maybe<Scalars['String']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  displayCondition?: Maybe<Scalars['String']['output']>;
  exampleValue?: Maybe<Scalars['String']['output']>;
  expressionEnabled?: Maybe<Scalars['Boolean']['output']>;
  hidden?: Maybe<Scalars['Boolean']['output']>;
  label?: Maybe<Scalars['String']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  placeholder?: Maybe<Scalars['String']['output']>;
  required?: Maybe<Scalars['Boolean']['output']>;
  type: PropertyType;
};

export type DeleteAiHubChatArtifactInput = {
  artifactId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};

export type DeleteRowInput = {
  environmentId: Scalars['ID']['input'];
  id: Scalars['ID']['input'];
  tableId: Scalars['ID']['input'];
};

export type DiscoverEndpointsInput = {
  documentationUrl: Scalars['String']['input'];
  name: Scalars['String']['input'];
  userPrompt?: InputMaybe<Scalars['String']['input']>;
};

export type DiscoveredEndpoint = {
  __typename?: 'DiscoveredEndpoint';
  id: Scalars['ID']['output'];
  method: Scalars['String']['output'];
  path: Scalars['String']['output'];
  resource?: Maybe<Scalars['String']['output']>;
  summary?: Maybe<Scalars['String']['output']>;
};

export type DocumentStatusUpdate = {
  __typename?: 'DocumentStatusUpdate';
  documentId: Scalars['ID']['output'];
  message?: Maybe<Scalars['String']['output']>;
  status: Scalars['Int']['output'];
  timestamp: Scalars['Long']['output'];
};

export type DuplicateDataTableInput = {
  environmentId: Scalars['ID']['input'];
  newBaseName: Scalars['String']['input'];
  tableId: Scalars['ID']['input'];
};

export type DynamicPropertiesProperty = Property & {
  __typename?: 'DynamicPropertiesProperty';
  advancedOption?: Maybe<Scalars['Boolean']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  displayCondition?: Maybe<Scalars['String']['output']>;
  expressionEnabled?: Maybe<Scalars['Boolean']['output']>;
  header?: Maybe<Scalars['String']['output']>;
  hidden?: Maybe<Scalars['Boolean']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  propertiesDataSource?: Maybe<PropertiesDataSource>;
  required?: Maybe<Scalars['Boolean']['output']>;
  type: PropertyType;
};

/**
 * A memory an Embedded agent saved for one connected user: in an integration instance (principalType
 * INTEGRATION_INSTANCE) or in an automation deployment (principalType PROJECT_DEPLOYMENT).
 */
export type EmbeddedAiAutoMemory = {
  __typename?: 'EmbeddedAiAutoMemory';
  /**
   * The automation the connected user enabled, for an automation memory. Null for an integration memory, and for a
   * memory of the connected user's own workflows, which run in their own deployment.
   */
  automation?: Maybe<EmbeddedAiAutoMemoryAutomation>;
  /** Null when the owner's connected user was deleted while its memories remain. */
  connectedUser?: Maybe<EmbeddedAiAutoMemoryConnectedUserRef>;
  content: Scalars['String']['output'];
  createdAt?: Maybe<Scalars['Long']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  /** The Environment ordinal the memory belongs to. */
  environmentId: Scalars['Long']['output'];
  id: Scalars['ID']['output'];
  /** An integration instance's integration. Null for an automation memory, or when the integration was deleted. */
  integration?: Maybe<EmbeddedAiAutoMemoryIntegration>;
  name: Scalars['String']['output'];
  /** The integration instance or project deployment that holds the memory. */
  principalId: Scalars['Long']['output'];
  /** INTEGRATION_INSTANCE or PROJECT_DEPLOYMENT. Send it back with principalId to update or delete the memory. */
  principalType: AiAutoMemoryPrincipalType;
  title: Scalars['String']['output'];
  updatedAt?: Maybe<Scalars['Long']['output']>;
  /** Changes on every write. Send it back as UpdateEmbeddedAiAutoMemoryInput.expectedVersion. */
  version: Scalars['Long']['output'];
};

export type EmbeddedAiAutoMemoryAutomation = {
  __typename?: 'EmbeddedAiAutoMemoryAutomation';
  id: Scalars['ID']['output'];
  name?: Maybe<Scalars['String']['output']>;
};

/** A connected user holding at least one memory in the environment, for the Connected User filter. */
export type EmbeddedAiAutoMemoryConnectedUser = {
  __typename?: 'EmbeddedAiAutoMemoryConnectedUser';
  email?: Maybe<Scalars['String']['output']>;
  externalId: Scalars['String']['output'];
  id: Scalars['ID']['output'];
  memoryCount: Scalars['Int']['output'];
  name?: Maybe<Scalars['String']['output']>;
};

export type EmbeddedAiAutoMemoryConnectedUserRef = {
  __typename?: 'EmbeddedAiAutoMemoryConnectedUserRef';
  email?: Maybe<Scalars['String']['output']>;
  externalId: Scalars['String']['output'];
  id: Scalars['ID']['output'];
  name?: Maybe<Scalars['String']['output']>;
};

export type EmbeddedAiAutoMemoryIntegration = {
  __typename?: 'EmbeddedAiAutoMemoryIntegration';
  componentName?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name?: Maybe<Scalars['String']['output']>;
};

export type EmbeddedConnectionSearchResult = EmbeddedSearchResult & {
  __typename?: 'EmbeddedConnectionSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  type: EmbeddedSearchAssetType;
};

export type EmbeddedGettingStarted = {
  __typename?: 'EmbeddedGettingStarted';
  apiBaseUrl?: Maybe<Scalars['String']['output']>;
  apiKeyCreated: Scalars['Boolean']['output'];
  completed: Scalars['Boolean']['output'];
  componentName?: Maybe<Scalars['String']['output']>;
  componentVersion?: Maybe<Scalars['Int']['output']>;
  firstCallMade: Scalars['Boolean']['output'];
  integrationConfigurationCreated: Scalars['Boolean']['output'];
  integrationConfigurationEnabled: Scalars['Boolean']['output'];
  integrationCreated: Scalars['Boolean']['output'];
  integrationHasWorkflows: Scalars['Boolean']['output'];
  integrationId?: Maybe<Scalars['Long']['output']>;
  integrationInstanceConfigurationId?: Maybe<Scalars['Long']['output']>;
  integrationPublished: Scalars['Boolean']['output'];
  lastFailedCall?: Maybe<EmbeddedGettingStartedFailedCall>;
  testUserAdded: Scalars['Boolean']['output'];
  testUserConnected: Scalars['Boolean']['output'];
  testUserExternalId?: Maybe<Scalars['String']['output']>;
  testUserId?: Maybe<Scalars['Long']['output']>;
};

export type EmbeddedGettingStartedFailedCall = {
  __typename?: 'EmbeddedGettingStartedFailedCall';
  createdDate: Scalars['Long']['output'];
  errorMessage?: Maybe<Scalars['String']['output']>;
  status: Scalars['String']['output'];
};

export type EmbeddedMcpComponentWithToolsInput = {
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
  connectionId?: InputMaybe<Scalars['ID']['input']>;
  mcpServerId: Scalars['ID']['input'];
  tools: Array<McpToolInputForComponent>;
  version?: InputMaybe<Scalars['Int']['input']>;
};

export type EmbeddedMcpServerSearchResult = EmbeddedSearchResult & {
  __typename?: 'EmbeddedMcpServerSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  type: EmbeddedSearchAssetType;
};

export type EmbeddedMcpServerUpdateInput = {
  authenticationRequired?: InputMaybe<Scalars['Boolean']['input']>;
  enabled?: InputMaybe<Scalars['Boolean']['input']>;
  name?: InputMaybe<Scalars['String']['input']>;
};

export enum EmbeddedSearchAssetType {
  AutomationProject = 'AUTOMATION_PROJECT',
  AutomationProjectConfiguration = 'AUTOMATION_PROJECT_CONFIGURATION',
  AutomationWorkflow = 'AUTOMATION_WORKFLOW',
  ConnectedUser = 'CONNECTED_USER',
  Connection = 'CONNECTION',
  Integration = 'INTEGRATION',
  IntegrationInstanceConfiguration = 'INTEGRATION_INSTANCE_CONFIGURATION',
  IntegrationWorkflow = 'INTEGRATION_WORKFLOW',
  McpServer = 'MCP_SERVER'
}

export type EmbeddedSearchResult = {
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  type: EmbeddedSearchAssetType;
};

export type EmbeddedUser = {
  __typename?: 'EmbeddedUser';
  createdDate?: Maybe<Scalars['String']['output']>;
  /** Custom role ID, null if using a built-in role */
  customRoleId?: Maybe<Scalars['ID']['output']>;
  /** Built-in embedded role, null if using a custom role */
  embeddedRole?: Maybe<WorkspaceRole>;
  /** The environment this role applies to, or null when it applies to every environment */
  environment?: Maybe<EnvironmentEnum>;
  /** Membership row id, or null for an inherited entry which has no row */
  id?: Maybe<Scalars['ID']['output']>;
  /** True when the entry is a tenant admin, who administers the embedded side and has no row */
  inherited: Scalars['Boolean']['output'];
  /** The person behind the membership, or null when no account answers to `userId` */
  user?: Maybe<WorkspaceUserInfo>;
  userId: Scalars['ID']['output'];
};

export type EndpointDefinitionInput = {
  description?: InputMaybe<Scalars['String']['input']>;
  httpMethod: HttpMethod;
  operationId: Scalars['String']['input'];
  parameters?: InputMaybe<Array<ParameterDefinitionInput>>;
  path: Scalars['String']['input'];
  requestBody?: InputMaybe<RequestBodyDefinitionInput>;
  responses?: InputMaybe<Array<ResponseDefinitionInput>>;
  summary?: InputMaybe<Scalars['String']['input']>;
};

export type EndpointDiscoveryResult = {
  __typename?: 'EndpointDiscoveryResult';
  endpoints?: Maybe<Array<DiscoveredEndpoint>>;
  errorMessage?: Maybe<Scalars['String']['output']>;
  jobId: Scalars['String']['output'];
  status: GenerationJobStatusEnum;
};

export type Environment = {
  __typename?: 'Environment';
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
};

export enum EnvironmentEnum {
  Development = 'DEVELOPMENT',
  Production = 'PRODUCTION',
  Staging = 'STAGING'
}

/**
 * A dry-run preview of promoting one resource from its source environment to a target environment, returned before
 * the caller commits to `promoteToEnvironment`.
 */
export type EnvironmentPromotionPreview = {
  __typename?: 'EnvironmentPromotionPreview';
  changes: Array<PromotionChange>;
  connections: Array<PromotionConnectionMapping>;
  destructiveChangesHash: Scalars['String']['output'];
  existingTargetId?: Maybe<Scalars['ID']['output']>;
  existingTargetName?: Maybe<Scalars['String']['output']>;
  /** When the source has no linked target yet, the resources in the target environment it can be linked to. */
  linkCandidates: Array<PromotionLinkCandidate>;
  resourceType: PromotionResourceType;
  sourceEnvironmentId: Scalars['ID']['output'];
  sourceId: Scalars['ID']['output'];
  targetEnvironmentId: Scalars['ID']['output'];
  warnings: Array<Scalars['String']['output']>;
};

/** The outcome of promoting one resource to a target environment. */
export type EnvironmentPromotionResult = {
  __typename?: 'EnvironmentPromotionResult';
  created: Scalars['Boolean']['output'];
  targetId: Scalars['ID']['output'];
  targetUrl?: Maybe<Scalars['String']['output']>;
  unresolvedConnectionIds: Array<Scalars['ID']['output']>;
  /** What the promotion did differently than asked, such as a workflow added disabled. */
  warnings: Array<Scalars['String']['output']>;
};

export enum EvaluatorFunctionCategory {
  Collection = 'COLLECTION',
  DateTime = 'DATE_TIME',
  Map = 'MAP',
  String = 'STRING',
  Type = 'TYPE',
  Utility = 'UTILITY'
}

export type EvaluatorFunctionDefinition = {
  __typename?: 'EvaluatorFunctionDefinition';
  category: EvaluatorFunctionCategory;
  description: Scalars['String']['output'];
  example: Scalars['String']['output'];
  name: Scalars['String']['output'];
  parameters: Array<EvaluatorFunctionParameter>;
  returnType: EvaluatorFunctionType;
  summary: Scalars['String']['output'];
  title: Scalars['String']['output'];
};

export type EvaluatorFunctionParameter = {
  __typename?: 'EvaluatorFunctionParameter';
  description: Scalars['String']['output'];
  name: Scalars['String']['output'];
  required: Scalars['Boolean']['output'];
  type: EvaluatorFunctionType;
};

export enum EvaluatorFunctionType {
  Any = 'ANY',
  Boolean = 'BOOLEAN',
  Byte = 'BYTE',
  Character = 'CHARACTER',
  Datetime = 'DATETIME',
  Double = 'DOUBLE',
  Float = 'FLOAT',
  Integer = 'INTEGER',
  List = 'LIST',
  Long = 'LONG',
  Map = 'MAP',
  Number = 'NUMBER',
  Short = 'SHORT',
  String = 'STRING'
}

export type ExecutionError = {
  __typename?: 'ExecutionError';
  message?: Maybe<Scalars['String']['output']>;
  stackTrace?: Maybe<Array<Maybe<Scalars['String']['output']>>>;
};

export type ExplainPropertyValueInput = {
  environmentId: Scalars['Int']['input'];
  propertyPath: Scalars['String']['input'];
  propertyType?: InputMaybe<Scalars['String']['input']>;
  value: Scalars['String']['input'];
  workflowId: Scalars['ID']['input'];
  workflowNodeName: Scalars['String']['input'];
};

export type ExplainPropertyValuePayload = {
  __typename?: 'ExplainPropertyValuePayload';
  error?: Maybe<Scalars['String']['output']>;
  explanation: Scalars['String']['output'];
};

export type ExternalInvocationLogPageType = {
  __typename?: 'ExternalInvocationLogPageType';
  content: Array<ExternalInvocationLogType>;
  number: Scalars['Int']['output'];
  size: Scalars['Int']['output'];
  totalElements: Scalars['Int']['output'];
  totalPages: Scalars['Int']['output'];
};

export type ExternalInvocationLogType = {
  __typename?: 'ExternalInvocationLogType';
  a2aServerId?: Maybe<Scalars['Long']['output']>;
  appId?: Maybe<Scalars['Long']['output']>;
  appInstanceId?: Maybe<Scalars['Long']['output']>;
  componentName?: Maybe<Scalars['String']['output']>;
  componentVersion?: Maybe<Scalars['Int']['output']>;
  connectedUserId?: Maybe<Scalars['Long']['output']>;
  connectionId?: Maybe<Scalars['Long']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  durationMs: Scalars['Int']['output'];
  environment?: Maybe<Scalars['Int']['output']>;
  errorMessage?: Maybe<Scalars['String']['output']>;
  errorType?: Maybe<Scalars['String']['output']>;
  externalUserId?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  integrationInstanceId?: Maybe<Scalars['Long']['output']>;
  invocationName?: Maybe<Scalars['String']['output']>;
  jobId?: Maybe<Scalars['Long']['output']>;
  kind: Scalars['String']['output'];
  mcpServerId?: Maybe<Scalars['Long']['output']>;
  operationName?: Maybe<Scalars['String']['output']>;
  source: Scalars['String']['output'];
  status: Scalars['String']['output'];
  userId?: Maybe<Scalars['Long']['output']>;
  userName?: Maybe<Scalars['String']['output']>;
  workflowName?: Maybe<Scalars['String']['output']>;
  workspaceId?: Maybe<Scalars['Long']['output']>;
};

export type FileEntry = {
  __typename?: 'FileEntry';
  extension?: Maybe<Scalars['String']['output']>;
  mimeType?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  url: Scalars['String']['output'];
};

export type FileEntryProperty = Property & {
  __typename?: 'FileEntryProperty';
  advancedOption?: Maybe<Scalars['Boolean']['output']>;
  controlType: ControlType;
  defaultValue?: Maybe<Scalars['Map']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  displayCondition?: Maybe<Scalars['String']['output']>;
  exampleValue?: Maybe<Scalars['Map']['output']>;
  expressionEnabled?: Maybe<Scalars['Boolean']['output']>;
  hidden?: Maybe<Scalars['Boolean']['output']>;
  label?: Maybe<Scalars['String']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  placeholder?: Maybe<Scalars['String']['output']>;
  required?: Maybe<Scalars['Boolean']['output']>;
  type: PropertyType;
};

export type GenerateForEndpointsInput = {
  documentationUrl: Scalars['String']['input'];
  icon?: InputMaybe<Scalars['String']['input']>;
  name: Scalars['String']['input'];
  selectedEndpoints: Array<SelectedEndpointInput>;
};

export type GenerateFromDocumentationInput = {
  documentationUrl: Scalars['String']['input'];
  icon?: InputMaybe<Scalars['String']['input']>;
  name: Scalars['String']['input'];
  userPrompt?: InputMaybe<Scalars['String']['input']>;
};

export type GeneratePropertyValueInput = {
  currentValue?: InputMaybe<Scalars['String']['input']>;
  dynamic: Scalars['Boolean']['input'];
  environmentId: Scalars['Int']['input'];
  mode: PropertyCopilotMode;
  prompt: Scalars['String']['input'];
  propertyPath: Scalars['String']['input'];
  propertyType?: InputMaybe<Scalars['String']['input']>;
  workflowId: Scalars['ID']['input'];
  workflowNodeName: Scalars['String']['input'];
};

export type GeneratePropertyValuePayload = {
  __typename?: 'GeneratePropertyValuePayload';
  message?: Maybe<Scalars['String']['output']>;
  valid: Scalars['Boolean']['output'];
  value: Scalars['String']['output'];
};

export type GenerateSpecificationInput = {
  baseUrl?: InputMaybe<Scalars['String']['input']>;
  endpoints: Array<EndpointDefinitionInput>;
  name: Scalars['String']['input'];
};

export type GenerateSpecificationResponse = {
  __typename?: 'GenerateSpecificationResponse';
  specification?: Maybe<Scalars['String']['output']>;
};

export type GenerateWorkflowDescriptionInput = {
  environmentId: Scalars['Int']['input'];
  workflowId: Scalars['ID']['input'];
  workflowNodeName?: InputMaybe<Scalars['String']['input']>;
};

export type GenerateWorkflowDescriptionPayload = {
  __typename?: 'GenerateWorkflowDescriptionPayload';
  value: Scalars['String']['output'];
};

export type GenerationJobStatus = {
  __typename?: 'GenerationJobStatus';
  errorMessage?: Maybe<Scalars['String']['output']>;
  jobId: Scalars['String']['output'];
  specification?: Maybe<Scalars['String']['output']>;
  status: GenerationJobStatusEnum;
};

export enum GenerationJobStatusEnum {
  Cancelled = 'CANCELLED',
  Completed = 'COMPLETED',
  Failed = 'FAILED',
  Pending = 'PENDING',
  Processing = 'PROCESSING'
}

export type Help = {
  __typename?: 'Help';
  description?: Maybe<Scalars['String']['output']>;
  documentationUrl?: Maybe<Scalars['String']['output']>;
};

export enum HttpMethod {
  Delete = 'DELETE',
  Get = 'GET',
  Patch = 'PATCH',
  Post = 'POST',
  Put = 'PUT'
}

export type IdentityProviderInput = {
  autoProvision?: InputMaybe<Scalars['Boolean']['input']>;
  clientId?: InputMaybe<Scalars['String']['input']>;
  clientSecret?: InputMaybe<Scalars['String']['input']>;
  defaultAuthority?: InputMaybe<Scalars['String']['input']>;
  domains: Array<Scalars['String']['input']>;
  enabled?: InputMaybe<Scalars['Boolean']['input']>;
  enforced?: InputMaybe<Scalars['Boolean']['input']>;
  issuerUri?: InputMaybe<Scalars['String']['input']>;
  metadataUri?: InputMaybe<Scalars['String']['input']>;
  mfaMethod?: InputMaybe<Scalars['String']['input']>;
  mfaRequired?: InputMaybe<Scalars['Boolean']['input']>;
  name: Scalars['String']['input'];
  nameIdFormat?: InputMaybe<Scalars['String']['input']>;
  scopes?: InputMaybe<Scalars['String']['input']>;
  signingCertificate?: InputMaybe<Scalars['String']['input']>;
  type?: InputMaybe<Scalars['String']['input']>;
};

export type IdentityProviderType = {
  __typename?: 'IdentityProviderType';
  autoProvision: Scalars['Boolean']['output'];
  clientId?: Maybe<Scalars['String']['output']>;
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  defaultAuthority: Scalars['String']['output'];
  domains: Array<Scalars['String']['output']>;
  enabled: Scalars['Boolean']['output'];
  enforced: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  issuerUri?: Maybe<Scalars['String']['output']>;
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  metadataUri?: Maybe<Scalars['String']['output']>;
  mfaMethod?: Maybe<Scalars['String']['output']>;
  mfaRequired: Scalars['Boolean']['output'];
  name: Scalars['String']['output'];
  nameIdFormat?: Maybe<Scalars['String']['output']>;
  registrationId: Scalars['String']['output'];
  scimKeyConfigured: Scalars['Boolean']['output'];
  scopes?: Maybe<Scalars['String']['output']>;
  signingCertificate?: Maybe<Scalars['String']['output']>;
  type: Scalars['String']['output'];
};

export type ImportCsvInput = {
  csv: Scalars['String']['input'];
  environmentId: Scalars['ID']['input'];
  tableId: Scalars['ID']['input'];
};

export type ImportOpenApiSpecificationInput = {
  icon?: InputMaybe<Scalars['String']['input']>;
  name: Scalars['String']['input'];
  specification: Scalars['String']['input'];
  version?: InputMaybe<Scalars['Int']['input']>;
};

export type InsertRowInput = {
  environmentId: Scalars['ID']['input'];
  tableId: Scalars['ID']['input'];
  values: Scalars['Map']['input'];
};

export type IntegerProperty = Property & {
  __typename?: 'IntegerProperty';
  advancedOption?: Maybe<Scalars['Boolean']['output']>;
  controlType: ControlType;
  defaultValue?: Maybe<Scalars['Long']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  displayCondition?: Maybe<Scalars['String']['output']>;
  exampleValue?: Maybe<Scalars['Long']['output']>;
  expressionEnabled?: Maybe<Scalars['Boolean']['output']>;
  hidden?: Maybe<Scalars['Boolean']['output']>;
  label?: Maybe<Scalars['String']['output']>;
  maxValue?: Maybe<Scalars['Long']['output']>;
  minValue?: Maybe<Scalars['Long']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  options?: Maybe<Array<Option>>;
  optionsDataSource?: Maybe<OptionsDataSource>;
  placeholder?: Maybe<Scalars['String']['output']>;
  required?: Maybe<Scalars['Boolean']['output']>;
  type: PropertyType;
};

export type Integration = {
  __typename?: 'Integration';
  componentName: Scalars['String']['output'];
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  permissionExpression?: Maybe<Scalars['String']['output']>;
};

export type IntegrationConnectionWorkflow = {
  __typename?: 'IntegrationConnectionWorkflow';
  id: Scalars['ID']['output'];
  parentId: Scalars['ID']['output'];
  parentName: Scalars['String']['output'];
  parentType: IntegrationConnectionWorkflowParentType;
  parentVersion: Scalars['Int']['output'];
  usage: IntegrationConnectionWorkflowUsage;
  workflowId: Scalars['String']['output'];
  workflowName: Scalars['String']['output'];
  workflowUuid?: Maybe<Scalars['String']['output']>;
};

export enum IntegrationConnectionWorkflowParentType {
  ConnectedUser = 'CONNECTED_USER',
  Integration = 'INTEGRATION'
}

export enum IntegrationConnectionWorkflowUsage {
  Deployment = 'DEPLOYMENT',
  Editor = 'EDITOR'
}

export type IntegrationInstanceConfigurationSearchResult = EmbeddedSearchResult & {
  __typename?: 'IntegrationInstanceConfigurationSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  integrationId: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  type: EmbeddedSearchAssetType;
};

export type IntegrationInstanceConfigurationWorkflow = {
  __typename?: 'IntegrationInstanceConfigurationWorkflow';
  connections: Array<IntegrationInstanceConfigurationWorkflowConnection>;
  enabled: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  inputs?: Maybe<Scalars['Map']['output']>;
  integrationInstanceConfigurationId: Scalars['ID']['output'];
  version: Scalars['Int']['output'];
  workflowId: Scalars['String']['output'];
};

export type IntegrationInstanceConfigurationWorkflowConnection = {
  __typename?: 'IntegrationInstanceConfigurationWorkflowConnection';
  connectionId?: Maybe<Scalars['ID']['output']>;
  workflowConnectionKey: Scalars['String']['output'];
  workflowNodeName: Scalars['String']['output'];
};

export type IntegrationSearchResult = EmbeddedSearchResult & {
  __typename?: 'IntegrationSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  type: EmbeddedSearchAssetType;
};

export type IntegrationWorkflow = {
  __typename?: 'IntegrationWorkflow';
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  integrationWorkflowId: Scalars['ID']['output'];
  label: Scalars['String']['output'];
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  permissionExpression?: Maybe<Scalars['String']['output']>;
  workflowTaskComponentNames: Array<Scalars['String']['output']>;
  workflowTriggerComponentNames: Array<Scalars['String']['output']>;
  workflowUuid?: Maybe<Scalars['String']['output']>;
};

export type IntegrationWorkflowSearchResult = EmbeddedSearchResult & {
  __typename?: 'IntegrationWorkflowSearchResult';
  codeWorkflow: Scalars['Boolean']['output'];
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  integrationId: Scalars['ID']['output'];
  integrationName: Scalars['String']['output'];
  name: Scalars['String']['output'];
  type: EmbeddedSearchAssetType;
};

export type KnowledgeBase = {
  __typename?: 'KnowledgeBase';
  createdDate?: Maybe<Scalars['Long']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  documents?: Maybe<Array<Maybe<KnowledgeBaseDocument>>>;
  id: Scalars['ID']['output'];
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  maxChunkSize?: Maybe<Scalars['Int']['output']>;
  minChunkSizeChars?: Maybe<Scalars['Int']['output']>;
  name: Scalars['String']['output'];
  overlap?: Maybe<Scalars['Int']['output']>;
};

export type KnowledgeBaseDocument = {
  __typename?: 'KnowledgeBaseDocument';
  chunks?: Maybe<Array<Maybe<KnowledgeBaseDocumentChunk>>>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  document?: Maybe<FileEntry>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  status: Scalars['Int']['output'];
  tags?: Maybe<Array<Scalars['String']['output']>>;
};

export type KnowledgeBaseDocumentChunk = {
  __typename?: 'KnowledgeBaseDocumentChunk';
  content?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  knowledgeBaseDocumentId: Scalars['ID']['output'];
  metadata?: Maybe<Scalars['Map']['output']>;
  score?: Maybe<Scalars['Float']['output']>;
};

export type KnowledgeBaseDocumentChunkInput = {
  content: Scalars['String']['input'];
};

export type KnowledgeBaseDocumentSearchResult = SearchResult & {
  __typename?: 'KnowledgeBaseDocumentSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  knowledgeBaseId: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  type: SearchAssetType;
};

export type KnowledgeBaseDocumentTagsEntry = {
  __typename?: 'KnowledgeBaseDocumentTagsEntry';
  knowledgeBaseDocumentId: Scalars['ID']['output'];
  tags: Array<Scalars['String']['output']>;
};

export type KnowledgeBaseInput = {
  description?: InputMaybe<Scalars['String']['input']>;
  maxChunkSize?: InputMaybe<Scalars['Int']['input']>;
  minChunkSizeChars?: InputMaybe<Scalars['Int']['input']>;
  name: Scalars['String']['input'];
  overlap?: InputMaybe<Scalars['Int']['input']>;
};

export type KnowledgeBaseSearchResult = SearchResult & {
  __typename?: 'KnowledgeBaseSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  type: SearchAssetType;
};

export type KnowledgeBaseStorageUsage = {
  __typename?: 'KnowledgeBaseStorageUsage';
  limitBytes: Scalars['Long']['output'];
  percentage: Scalars['Float']['output'];
  unlimited: Scalars['Boolean']['output'];
  usedBytes: Scalars['Long']['output'];
};

export type KnowledgeBaseTagsEntry = {
  __typename?: 'KnowledgeBaseTagsEntry';
  knowledgeBaseId: Scalars['ID']['output'];
  tags: Array<Tag>;
};

export enum LinkDeleteRule {
  Block = 'BLOCK',
  Clear = 'CLEAR'
}

/** Input for linking a resource in the target environment to the source being promoted. */
export type LinkEnvironmentPromotionTargetInput = {
  resourceType: PromotionResourceType;
  sourceEnvironmentId: Scalars['ID']['input'];
  sourceId: Scalars['ID']['input'];
  targetId: Scalars['ID']['input'];
};

export type LogEntry = {
  __typename?: 'LogEntry';
  clusterElementCallId?: Maybe<Scalars['String']['output']>;
  clusterElementWorkflowNodeName?: Maybe<Scalars['String']['output']>;
  componentName: Scalars['String']['output'];
  componentOperationName?: Maybe<Scalars['String']['output']>;
  exceptionMessage?: Maybe<Scalars['String']['output']>;
  exceptionType?: Maybe<Scalars['String']['output']>;
  level: LogLevel;
  message: Scalars['String']['output'];
  stackTrace?: Maybe<Scalars['String']['output']>;
  taskExecutionId: Scalars['ID']['output'];
  timestamp: Scalars['String']['output'];
  triggerExecutionId?: Maybe<Scalars['ID']['output']>;
};

export type LogFilterInput = {
  clusterElementCallId?: InputMaybe<Scalars['String']['input']>;
  componentName?: InputMaybe<Scalars['String']['input']>;
  fromTimestamp?: InputMaybe<Scalars['String']['input']>;
  minLevel?: InputMaybe<LogLevel>;
  searchText?: InputMaybe<Scalars['String']['input']>;
  taskExecutionId?: InputMaybe<Scalars['ID']['input']>;
  toTimestamp?: InputMaybe<Scalars['String']['input']>;
};

export enum LogLevel {
  Debug = 'DEBUG',
  Error = 'ERROR',
  Info = 'INFO',
  Trace = 'TRACE',
  Warn = 'WARN'
}

export type LogPage = {
  __typename?: 'LogPage';
  content: Array<LogEntry>;
  hasNext: Scalars['Boolean']['output'];
  hasPrevious: Scalars['Boolean']['output'];
  pageNumber: Scalars['Int']['output'];
  pageSize: Scalars['Int']['output'];
  totalElements: Scalars['Int']['output'];
  totalPages: Scalars['Int']['output'];
};

export type ManagementMcpTool = {
  __typename?: 'ManagementMcpTool';
  adminOnly: Scalars['Boolean']['output'];
  area: ManagementMcpToolAreaId;
  description?: Maybe<Scalars['String']['output']>;
  enabled: Scalars['Boolean']['output'];
  name: Scalars['String']['output'];
  section: ManagementMcpToolSectionId;
  title: Scalars['String']['output'];
};

export type ManagementMcpToolArea = {
  __typename?: 'ManagementMcpToolArea';
  alwaysOn: Scalars['Boolean']['output'];
  description: Scalars['String']['output'];
  enabled: Scalars['Boolean']['output'];
  id: ManagementMcpToolAreaId;
  title: Scalars['String']['output'];
  tools: Array<ManagementMcpTool>;
};

export enum ManagementMcpToolAreaId {
  AiAgents = 'AI_AGENTS',
  ApiPlatform = 'API_PLATFORM',
  AssetFiles = 'ASSET_FILES',
  BytechefApps = 'BYTECHEF_APPS',
  Core = 'CORE',
  CustomComponents = 'CUSTOM_COMPONENTS',
  DataSyncs = 'DATA_SYNCS',
  DataTables = 'DATA_TABLES',
  KnowledgeBases = 'KNOWLEDGE_BASES',
  McpAndA2AServers = 'MCP_AND_A2A_SERVERS'
}

export type ManagementMcpToolSection = {
  __typename?: 'ManagementMcpToolSection';
  alwaysOn: Scalars['Boolean']['output'];
  areas: Array<ManagementMcpToolArea>;
  description: Scalars['String']['output'];
  enabled: Scalars['Boolean']['output'];
  id: ManagementMcpToolSectionId;
  title: Scalars['String']['output'];
  tools: Array<ManagementMcpTool>;
};

export enum ManagementMcpToolSectionId {
  Automation = 'AUTOMATION',
  Embedded = 'EMBEDDED',
  Platform = 'PLATFORM'
}

export type McpAutomationProjectConfiguration = {
  __typename?: 'McpAutomationProjectConfiguration';
  automationProjectConfigurationEnabled: Scalars['Boolean']['output'];
  automationProjectConfigurationId: Scalars['ID']['output'];
  automationProjectConfigurationName: Scalars['String']['output'];
  id: Scalars['ID']['output'];
  mcpServerId: Scalars['ID']['output'];
  projectId: Scalars['ID']['output'];
  projectName: Scalars['String']['output'];
  projectVersion: Scalars['Int']['output'];
  workflows: Array<McpAutomationProjectConfigurationWorkflow>;
};

export type McpAutomationProjectConfigurationWorkflow = {
  __typename?: 'McpAutomationProjectConfigurationWorkflow';
  available: Scalars['Boolean']['output'];
  enabled: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  label?: Maybe<Scalars['String']['output']>;
  parameters?: Maybe<Scalars['Map']['output']>;
  workflowId?: Maybe<Scalars['String']['output']>;
  workflowUuid: Scalars['String']['output'];
};

export type McpAutomationWorkflowConfigurationInput = {
  parameters?: InputMaybe<Scalars['Map']['input']>;
  workflowUuid: Scalars['String']['input'];
};

export type McpClientTool = {
  __typename?: 'McpClientTool';
  description?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  readOnly: Scalars['Boolean']['output'];
  title?: Maybe<Scalars['String']['output']>;
};

export type McpComponent = {
  __typename?: 'McpComponent';
  componentName: Scalars['String']['output'];
  componentVersion: Scalars['Int']['output'];
  connectionId?: Maybe<Scalars['ID']['output']>;
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  id: Scalars['ID']['output'];
  integrationId?: Maybe<Scalars['ID']['output']>;
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  mcpServerCatalogEntry?: Maybe<McpServerCatalogEntry>;
  mcpServerId: Scalars['ID']['output'];
  mcpTools?: Maybe<Array<Maybe<McpTool>>>;
  requiredAuthorities: Array<Scalars['String']['output']>;
  title?: Maybe<Scalars['String']['output']>;
  version?: Maybe<Scalars['Int']['output']>;
};

export type McpComponentInput = {
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
  connectionId?: InputMaybe<Scalars['ID']['input']>;
  mcpServerId: Scalars['ID']['input'];
};

export type McpComponentWithToolsInput = {
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
  connectionId?: InputMaybe<Scalars['ID']['input']>;
  mcpServerId: Scalars['ID']['input'];
  requiredAuthorities?: InputMaybe<Array<Scalars['String']['input']>>;
  tools: Array<McpToolInputForComponent>;
  version?: InputMaybe<Scalars['Int']['input']>;
};

export type McpIntegrationInstanceConfiguration = {
  __typename?: 'McpIntegrationInstanceConfiguration';
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  id: Scalars['ID']['output'];
  integration?: Maybe<Integration>;
  integrationInstanceConfigurationId: Scalars['ID']['output'];
  integrationInstanceConfigurationName?: Maybe<Scalars['String']['output']>;
  integrationVersion?: Maybe<Scalars['Int']['output']>;
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  mcpIntegrationInstanceConfigurationWorkflows?: Maybe<Array<Maybe<McpIntegrationInstanceConfigurationWorkflow>>>;
  mcpServerId: Scalars['ID']['output'];
  version?: Maybe<Scalars['Int']['output']>;
};

export type McpIntegrationInstanceConfigurationWorkflow = {
  __typename?: 'McpIntegrationInstanceConfigurationWorkflow';
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  enabled: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  integrationInstanceConfigurationWorkflow?: Maybe<IntegrationInstanceConfigurationWorkflow>;
  integrationInstanceConfigurationWorkflowId: Scalars['Long']['output'];
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  mcpIntegrationInstanceConfigurationId: Scalars['Long']['output'];
  parameters?: Maybe<Scalars['Map']['output']>;
  version?: Maybe<Scalars['Int']['output']>;
  workflow?: Maybe<Workflow>;
};

export type McpIntegrationInstanceConfigurationWorkflowInput = {
  integrationInstanceConfigurationWorkflowId: Scalars['Long']['input'];
  mcpIntegrationInstanceConfigurationId: Scalars['Long']['input'];
};

export type McpIntegrationInstanceConfigurationWorkflowUpdateInput = {
  enabled?: InputMaybe<Scalars['Boolean']['input']>;
  integrationInstanceConfigurationWorkflowId?: InputMaybe<Scalars['Long']['input']>;
  mcpIntegrationInstanceConfigurationId?: InputMaybe<Scalars['Long']['input']>;
  parameters?: InputMaybe<Scalars['Map']['input']>;
};

export type McpProject = {
  __typename?: 'McpProject';
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  id: Scalars['ID']['output'];
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  mcpProjectWorkflows?: Maybe<Array<Maybe<McpProjectWorkflow>>>;
  mcpServerId: Scalars['ID']['output'];
  project?: Maybe<Project>;
  projectDeploymentId: Scalars['ID']['output'];
  projectVersion?: Maybe<Scalars['Int']['output']>;
  version?: Maybe<Scalars['Int']['output']>;
};

export type McpProjectWorkflow = {
  __typename?: 'McpProjectWorkflow';
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  enabled: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  mcpProjectId: Scalars['Long']['output'];
  parameters?: Maybe<Scalars['Map']['output']>;
  projectDeploymentWorkflow?: Maybe<ProjectDeploymentWorkflow>;
  projectDeploymentWorkflowId: Scalars['Long']['output'];
  version?: Maybe<Scalars['Int']['output']>;
  workflow?: Maybe<Workflow>;
};

export type McpProjectWorkflowInput = {
  mcpProjectId: Scalars['Long']['input'];
  projectDeploymentWorkflowId: Scalars['Long']['input'];
};

export type McpProjectWorkflowUpdateInput = {
  enabled?: InputMaybe<Scalars['Boolean']['input']>;
  mcpProjectId?: InputMaybe<Scalars['Long']['input']>;
  parameters?: InputMaybe<Scalars['Map']['input']>;
  projectDeploymentWorkflowId?: InputMaybe<Scalars['Long']['input']>;
};

export type McpServer = {
  __typename?: 'McpServer';
  authenticationRequired: Scalars['Boolean']['output'];
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  enabled: Scalars['Boolean']['output'];
  enforceToolAuthorization: Scalars['Boolean']['output'];
  environmentId: Scalars['ID']['output'];
  id: Scalars['ID']['output'];
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  mcpComponents?: Maybe<Array<Maybe<McpComponent>>>;
  name: Scalars['String']['output'];
  secretKey?: Maybe<Scalars['String']['output']>;
  tags?: Maybe<Array<Maybe<Tag>>>;
  type: PlatformType;
  url: Scalars['String']['output'];
  version?: Maybe<Scalars['Int']['output']>;
};

export type McpServerCatalogAuthentication = {
  __typename?: 'McpServerCatalogAuthentication';
  authorizationUrl?: Maybe<Scalars['String']['output']>;
  clientIdMetadataDocument?: Maybe<Scalars['Boolean']['output']>;
  dynamicClientRegistration?: Maybe<Scalars['Boolean']['output']>;
  headers?: Maybe<Array<McpServerCatalogHeader>>;
  pkce?: Maybe<Scalars['Boolean']['output']>;
  scopes?: Maybe<Array<Scalars['String']['output']>>;
  tokenUrl?: Maybe<Scalars['String']['output']>;
  type: Scalars['String']['output'];
};

export type McpServerCatalogEntry = {
  __typename?: 'McpServerCatalogEntry';
  authentication: McpServerCatalogAuthentication;
  component?: Maybe<Scalars['String']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  slug: Scalars['String']['output'];
  title: Scalars['String']['output'];
  transportType: Scalars['String']['output'];
  url: Scalars['String']['output'];
  urlParameters?: Maybe<Array<Scalars['String']['output']>>;
  websiteUrl?: Maybe<Scalars['String']['output']>;
};

export type McpServerCatalogHeader = {
  __typename?: 'McpServerCatalogHeader';
  description?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  prefix?: Maybe<Scalars['String']['output']>;
  secret?: Maybe<Scalars['Boolean']['output']>;
};

export type McpServerSearchResult = SearchResult & {
  __typename?: 'McpServerSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  type: SearchAssetType;
};

export type McpServerUpdateInput = {
  authenticationRequired?: InputMaybe<Scalars['Boolean']['input']>;
  enabled?: InputMaybe<Scalars['Boolean']['input']>;
  enforceToolAuthorization?: InputMaybe<Scalars['Boolean']['input']>;
  name?: InputMaybe<Scalars['String']['input']>;
};

export type McpTool = {
  __typename?: 'McpTool';
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  enabled: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  mcpComponentId: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  parameters?: Maybe<Scalars['Map']['output']>;
  title?: Maybe<Scalars['String']['output']>;
  version?: Maybe<Scalars['Int']['output']>;
};

export type McpToolInput = {
  mcpComponentId: Scalars['ID']['input'];
  name: Scalars['String']['input'];
  parameters?: InputMaybe<Scalars['Map']['input']>;
  version?: InputMaybe<Scalars['Int']['input']>;
};

export type McpToolInputForComponent = {
  name: Scalars['String']['input'];
  parameters?: InputMaybe<Scalars['Map']['input']>;
};

export type Mutation = {
  __typename?: 'Mutation';
  _placeholder?: Maybe<Scalars['Boolean']['output']>;
  acceptAppDraft: AppDraft;
  addAiAgentChannel: AiAgentChannel;
  addAiAgentElement: AiAgentElement;
  addDataTableColumn: Scalars['Boolean']['output'];
  /** Add a user as an embedded member with a built-in role. */
  addEmbeddedUser: EmbeddedUser;
  /** Add an existing user, found by email, as an embedded member with a built-in role. */
  addEmbeddedUserByEmail: EmbeddedUser;
  /**
   * Add a user to a workspace. Requires the WORKSPACE_MEMBER_MANAGE scope in every environment of the
   * workspace, so a member holding it in only some of them is denied. Supply exactly one of `role` or
   * `customRoleId`. Every custom role is tenant-global and assignable in any workspace, so the only
   * requirement on `customRoleId` is that the role exists.
   */
  addWorkspaceUser: WorkspaceUser;
  /**
   * Replace a member's built-in role with a custom one. The role must exist; every custom role is
   * tenant-global and assignable in any workspace. Requires the WORKSPACE_MEMBER_MANAGE scope in every
   * environment of the workspace.
   */
  assignWorkspaceUserCustomRole: WorkspaceUser;
  /** Archives the caller's active workflow chats in the environment. Returns the number archived. */
  bulkArchiveWorkflowChatAiHubChats: Scalars['Int']['output'];
  cancelAiAgentEvalRun: AiAgentEvalRun;
  /**
   * Cancels the in-flight agent run of a chat. Returns {@code true} when a live run was cancelled and
   * {@code false} when none was in flight. The optional {@code runId} is the AG-UI run id of the turn being
   * stopped; when supplied the server tombstones it so a Stop that arrives before the run registers still sticks.
   */
  cancelAiHubRun: Scalars['Boolean']['output'];
  cancelAppRelease: AppDeployment;
  cancelGenerationJob: Scalars['Boolean']['output'];
  /** Stops the in-flight turn of a workflow chat. Returns true when a live turn was cancelled. */
  cancelWorkflowChatTurn: Scalars['Boolean']['output'];
  changeAutomationProjectConfigurationConnectedUserVersion: ConfigurationMoveResult;
  confirmAppNeeds: AppConfirmedNeeds;
  createA2aProject?: Maybe<A2aProject>;
  createA2aServer?: Maybe<A2aServer>;
  createAdditionalFilesInSkill: AiSkill;
  createAiAgent: AiAgent;
  createAiAgentEvalScenario: AiAgentEvalScenario;
  createAiAgentEvalTest: AiAgentEvalTest;
  createAiAgentJudge: AiAgentJudge;
  createAiAgentScenarioJudge: AiAgentScenarioJudge;
  createAiAgentScenarioToolSimulation: AiAgentScenarioToolSimulation;
  /**
   * Creates a new chat, or returns the existing one if the same {@code threadId} is reused. Idempotent
   * on (workspace, user, environment, threadId).
   */
  createAiHubChat: AiHubChat;
  createAiHubToolApprovalRule: AiHubToolApprovalRule;
  createAiSkill: AiSkill;
  createAiSkillFromInstructions: AiSkill;
  createApiKey: Scalars['String']['output'];
  createApp: App;
  createApprovalTask?: Maybe<ApprovalTask>;
  createAutomationProject: Scalars['ID']['output'];
  createAutomationProjectCodeWorkflow: Scalars['ID']['output'];
  createAutomationProjectConfiguration: Scalars['ID']['output'];
  createAutomationProjectWorkflow: Scalars['ID']['output'];
  createCodeWorkflow: Scalars['ID']['output'];
  createCustomComponent: CustomComponent;
  /** Create a tenant-global custom role, assignable in every workspace. Requires tenant admin. */
  createCustomRole: CustomRole;
  createDataSync: DataSync;
  createDataTable: Scalars['Boolean']['output'];
  createEmbeddedApiKey?: Maybe<Scalars['String']['output']>;
  createEmbeddedMcpComponent?: Maybe<McpComponent>;
  createEmbeddedMcpServer?: Maybe<McpServer>;
  createIdentityProvider: IdentityProviderType;
  createIntegrationCodeWorkflow: Scalars['ID']['output'];
  createKnowledgeBase?: Maybe<KnowledgeBase>;
  createMcpAutomationProjectConfiguration: McpAutomationProjectConfiguration;
  createMcpComponent?: Maybe<McpComponent>;
  createMcpComponentWithTools?: Maybe<McpComponent>;
  createMcpIntegrationInstanceConfiguration?: Maybe<McpIntegrationInstanceConfiguration>;
  createMcpIntegrationInstanceConfigurationWorkflow?: Maybe<McpIntegrationInstanceConfigurationWorkflow>;
  createMcpProject?: Maybe<McpProject>;
  createMcpProjectWorkflow?: Maybe<McpProjectWorkflow>;
  createMcpTool?: Maybe<McpTool>;
  /** Create a new connection with ORGANIZATION visibility. (admin only, EE only) */
  createOrganizationConnection: Scalars['ID']['output'];
  /**
   * Creates a workflow chat bound to a workflow execution id. Always inserts a new chat. The caller needs the
   * workspace VIEWER role and the WORKFLOW_VIEW scope, and the workflow must be one the workspace may chat with;
   * otherwise the call is refused as forbidden.
   */
  createWorkflowChatAiHubChat: AiHubChat;
  createWorkspaceApiKey: Scalars['String']['output'];
  createWorkspaceMcpServer?: Maybe<McpServer>;
  /**
   * Submits the decision on an approval a deployed workflow or agent asked for in a workflow chat. {@code data} holds
   * the comment or the form values sent along. Leave {@code approved} out to answer a form or a question. Returns the AG-UI run id that streams the rest of the run into the chat.
   * Fails with CONFLICT when the approval is closed or refused, or while another turn is running in the chat.
   */
  decideAiHubWorkflowChatApproval: Scalars['String']['output'];
  /**
   * Approves or rejects the pending approval a task tracks, with the current user as the reviewer. Allowed to tenant
   * admins and, for a component rule approval scoped to a workspace, to that workspace's admins. Approving a component
   * rule approval of a run the current user started fails and leaves the approval pending.
   */
  decideApprovalTask?: Maybe<ApprovalTask>;
  deleteA2aProject?: Maybe<Scalars['Boolean']['output']>;
  deleteA2aServer?: Maybe<Scalars['Boolean']['output']>;
  deleteAiAgent: Scalars['Boolean']['output'];
  deleteAiAgentChannel: Scalars['Boolean']['output'];
  deleteAiAgentElement: Scalars['Boolean']['output'];
  deleteAiAgentEvalScenario: Scalars['Boolean']['output'];
  deleteAiAgentEvalTest: Scalars['Boolean']['output'];
  deleteAiAgentJudge: Scalars['Boolean']['output'];
  deleteAiAgentScenarioJudge: Scalars['Boolean']['output'];
  deleteAiAgentScenarioToolSimulation: Scalars['Boolean']['output'];
  /**
   * Deletes a memory by primary key, resolved within the supplied environment. Returns true on success; throws
   * NotFound when the row does not exist, lives in another environment, or is not addressable by the caller.
   * Deleting a PROJECT_DEPLOYMENT-owned memory or another user's memory requires ROLE_ADMIN; a non-admin gets NotFound, not a forbidden error.
   * Fails with CONFLICT when another write changes the memory while it is being deleted; reload it and retry.
   */
  deleteAiAutoMemory: Scalars['Boolean']['output'];
  /**
   * Hard-deletes a chat, its artifacts and its approvals, and removes its session messages. Returns true on
   * success.
   */
  deleteAiHubChat: Scalars['Boolean']['output'];
  /**
   * Removes an artifact row from a chat's artifact list, whatever its action. The resource itself is not touched.
   * Returns `true` on success or when the row was already gone (idempotent). Throws on ownership / workspace mismatch.
   */
  deleteAiHubChatArtifact: Scalars['Boolean']['output'];
  deleteAiHubToolApprovalRule: Scalars['Boolean']['output'];
  deleteAiSkill: Scalars['Boolean']['output'];
  deleteApiConnector: Scalars['Boolean']['output'];
  deleteApiKey: Scalars['Boolean']['output'];
  deleteApp: Scalars['Boolean']['output'];
  deleteApprovalTask?: Maybe<Scalars['Boolean']['output']>;
  deleteAssetFile: Scalars['Boolean']['output'];
  deleteAutomationProject: Scalars['Boolean']['output'];
  deleteAutomationProjectConfiguration: Scalars['Boolean']['output'];
  deleteAutomationProjectWorkflow: Scalars['Boolean']['output'];
  /** Deletes a rule. Admin-only. */
  deleteComponentRule: Scalars['Boolean']['output'];
  deleteConnectedUserMcpServer?: Maybe<Scalars['Boolean']['output']>;
  deleteConnectedUserProjectWorkflow?: Maybe<Scalars['Boolean']['output']>;
  deleteCustomComponent: Scalars['Boolean']['output'];
  /** Delete a custom role. Fails if it is still assigned to any member. Requires tenant admin. */
  deleteCustomRole: Scalars['Boolean']['output'];
  deleteDataSync: Scalars['Boolean']['output'];
  deleteDataTableRow: Scalars['Boolean']['output'];
  deleteDormantApp: Scalars['Boolean']['output'];
  /**
   * Deletes an Embedded memory. Fails with NOT_FOUND when the owner holds no such memory in the environment or is not
   * an Embedded owner. Admin only.
   */
  deleteEmbeddedAiAutoMemory: Scalars['Boolean']['output'];
  deleteEmbeddedApiKey?: Maybe<Scalars['Boolean']['output']>;
  deleteEmbeddedMcpComponent?: Maybe<Scalars['Boolean']['output']>;
  deleteEmbeddedMcpServer?: Maybe<Scalars['Boolean']['output']>;
  deleteEmbeddedMcpTool?: Maybe<Scalars['Boolean']['output']>;
  deleteIdentityProvider: Scalars['Boolean']['output'];
  deleteJobFileLogs: Scalars['Boolean']['output'];
  deleteKnowledgeBase?: Maybe<Scalars['Boolean']['output']>;
  deleteKnowledgeBaseDocument?: Maybe<Scalars['Boolean']['output']>;
  deleteKnowledgeBaseDocumentChunk?: Maybe<Scalars['Boolean']['output']>;
  deleteMcpAutomationProjectConfiguration?: Maybe<Scalars['Boolean']['output']>;
  deleteMcpAutomationProjectConfigurationWorkflow?: Maybe<Scalars['Boolean']['output']>;
  deleteMcpComponent?: Maybe<Scalars['Boolean']['output']>;
  deleteMcpIntegrationInstanceConfiguration?: Maybe<Scalars['Boolean']['output']>;
  deleteMcpIntegrationInstanceConfigurationWorkflow?: Maybe<Scalars['Boolean']['output']>;
  deleteMcpProject?: Maybe<Scalars['Boolean']['output']>;
  deleteMcpProjectWorkflow?: Maybe<Scalars['Boolean']['output']>;
  deleteMcpServer?: Maybe<Scalars['Boolean']['output']>;
  deleteMcpTool?: Maybe<Scalars['Boolean']['output']>;
  /** Delete an organization connection. Fails if the connection is not ORGANIZATION-scoped. (admin only, EE only) */
  deleteOrganizationConnection: Scalars['Boolean']['output'];
  deleteRegisteredClient: Scalars['Boolean']['output'];
  deleteSharedProject: Scalars['Boolean']['output'];
  deleteSharedWorkflow: Scalars['Boolean']['output'];
  deleteTriggerSubscription?: Maybe<Scalars['Boolean']['output']>;
  deleteUser: Scalars['Boolean']['output'];
  deleteWebSearchProvider?: Maybe<Scalars['Boolean']['output']>;
  deleteWorkspaceApiKey: Scalars['Boolean']['output'];
  deleteWorkspaceMcpServer?: Maybe<Scalars['Boolean']['output']>;
  disableAssetFilePublicLink: AssetFile;
  discardAppNeedsProposal: AppDraft;
  /** Unlink a connection from all deployed workflows and test configurations, without deleting the connection itself. */
  disconnectConnection: Scalars['Boolean']['output'];
  /** Remove a connection from one workflow that uses it. The id is the one returned by connectionWorkflows. */
  disconnectConnectionFromWorkflow: Scalars['Boolean']['output'];
  dropDataTable: Scalars['Boolean']['output'];
  duplicateAutomationProject: Scalars['ID']['output'];
  duplicateAutomationProjectWorkflow: Scalars['ID']['output'];
  duplicateDataTable: Scalars['Boolean']['output'];
  enableApiConnector: Scalars['Boolean']['output'];
  enableAppInstance: AppInstance;
  enableAssetFilePublicLink: AssetFile;
  enableAutomationProjectConfiguration: Scalars['Boolean']['output'];
  enableAutomationProjectConfigurationWorkflow: Scalars['Boolean']['output'];
  enableConnectedUserAutomationProjectConfiguration: Scalars['Boolean']['output'];
  enableConnectedUserMcpAutomation?: Maybe<ConnectedUserMcpServerAutomation>;
  enableConnectedUserMcpServer?: Maybe<Scalars['Boolean']['output']>;
  enableConnectedUserMcpTool?: Maybe<Scalars['Boolean']['output']>;
  enableConnectedUserMcpWorkflow?: Maybe<Scalars['Boolean']['output']>;
  enableConnectedUserProjectWorkflow?: Maybe<Scalars['Boolean']['output']>;
  enableCustomComponent: Scalars['Boolean']['output'];
  enableTriggerSubscription?: Maybe<Scalars['Boolean']['output']>;
  enableWebSearchProvider?: Maybe<Scalars['Boolean']['output']>;
  explainPropertyValue: ExplainPropertyValuePayload;
  exportSharedProject?: Maybe<Scalars['Boolean']['output']>;
  exportSharedWorkflow: Scalars['Boolean']['output'];
  /**
   * Compares the open requests of a workflow chat with their runs. A request that was answered elsewhere, or whose run
   * ended, is closed, and the run's answer or its next request is added to the chat.
   */
  followAiHubWorkflowChatRequests: AiHubWorkflowChatRequestUpdate;
  /**
   * Generates a title for a chat with the title-generation service, then saves it. Returns the current state
   * without calling the LLM when the title is no longer auto-generated. Fails with a typed error code when the
   * upstream model is unavailable so the client can surface a retryable error.
   */
  generateAiHubChatTitle: AiHubChat;
  generateIdentityProviderScimKey: Scalars['String']['output'];
  generatePropertyValue: GeneratePropertyValuePayload;
  generateSpecification: GenerateSpecificationResponse;
  generateWorkflowDescription: GenerateWorkflowDescriptionPayload;
  grantAppInstanceAccess: Scalars['Boolean']['output'];
  /** Grant a named workspace member access to a connection its owner has withheld. Idempotent. (owner or admin, EE only) */
  grantConnectionAccess: Scalars['Boolean']['output'];
  /** Grant a named workspace member access to a project its owner has withheld. Idempotent. (owner or admin, EE only) */
  grantProjectAccess: Scalars['Boolean']['output'];
  importAiAgent: AiAgent;
  importDataTableCsv: Scalars['Boolean']['output'];
  importOpenApiSpecification: ApiConnector;
  importProjectTemplate: Scalars['ID']['output'];
  importWorkflowTemplate: Scalars['ID']['output'];
  insertDataTableRow: DataTableRow;
  /**
   * Invite a user, who sets their own password on the mailed invitation link.
   * Optionally place the invitee into workspaces; an empty or omitted list provisions an account
   * belonging to no workspace, which is how a second tenant admin is created.
   */
  inviteUser: Scalars['Boolean']['output'];
  /**
   * Invite someone into a workspace by email, provisioning a tenant account and mailing a claim link
   * when no account exists yet. An address that already has an account is reused, not rejected.
   * Requires the WORKSPACE_MEMBER_MANAGE scope in every environment of the workspace.
   */
  inviteWorkspaceUser: WorkspaceUser;
  /**
   * Link a resource in the target environment to the source, so that promoting the source updates it instead of
   * creating a new one.
   */
  linkEnvironmentPromotionTarget: Scalars['Boolean']['output'];
  /** Mark all of a user's connections as pending reassignment. Returns per-row outcome so partial failures surface; a silent no-op batch does not look like an error. (admin only) */
  markConnectionsPendingReassignment: BulkReassignResult;
  moveAutomationProjectConfigurationConnectedUsers: ConfigurationMoveResult;
  /** Promote a resource into another environment: creates the counterpart on first promotion, syncs it afterwards. */
  promoteToEnvironment: EnvironmentPromotionResult;
  provisionConnectedUserMcpServer?: Maybe<Scalars['Boolean']['output']>;
  provisionConnectedUserProjectWorkflows?: Maybe<Scalars['Boolean']['output']>;
  publishAutomationProject: Scalars['Boolean']['output'];
  publishCustomComponent: CustomComponent;
  /** Reassign all of a user's unresolved connections to a new owner. (admin only) */
  reassignAllConnections: Scalars['Boolean']['output'];
  /** Reassign a single connection to a new owner. Resets status to ACTIVE if pending. (admin only) */
  reassignConnection: Scalars['Boolean']['output'];
  recordAppLaunch: Scalars['Boolean']['output'];
  /**
   * Records a user-attached workflow reference as a chat
   * artifact so it appears in the sidebar artifact list. Idempotent - re-attaching the same resource hits
   * the existing row instead of creating a duplicate. Used by the composer plus-button menu when the user
   * references an artifact in a chat.
   */
  recordReferencedAiHubChatArtifact: AiHubChatArtifact;
  removeDataTableColumn: Scalars['Boolean']['output'];
  /** Remove a user from the embedded members. */
  removeEmbeddedUser: Scalars['Boolean']['output'];
  /** Remove an embedded member's role in one environment. */
  removeEmbeddedUserEnvironmentRole: Scalars['Boolean']['output'];
  removeFileInSkill: AiSkill;
  /**
   * Remove a user from a workspace. Requires the WORKSPACE_MEMBER_MANAGE scope in every environment of
   * the workspace.
   */
  removeWorkspaceUser: Scalars['Boolean']['output'];
  /**
   * Remove a member's role in one environment, denying them there. Removing their last
   * environment role turns it into a workspace-wide role, so the member keeps that role in
   * every environment; that widening requires the WORKSPACE_MEMBER_MANAGE scope in every
   * environment. Fails when the member holds no role specific to that environment, including
   * a member whose access there comes from a workspace-wide role. Requires the
   * WORKSPACE_MEMBER_MANAGE scope in the named environment.
   */
  removeWorkspaceUserEnvironmentRole: Scalars['Boolean']['output'];
  renameDataTable: Scalars['Boolean']['output'];
  renameDataTableColumn: Scalars['Boolean']['output'];
  /**
   * Removes the workspace's own settings so it follows the tenant default again, and returns that default with
   * inherited set. Admin-only.
   */
  resetComponentRuleSettings: ComponentRuleSettings;
  resolveAiHubToolApproval: AiHubToolApprovalResolution;
  restoreAssetFileVersion: AssetFile;
  restoreAutomationProjectVersion: Scalars['Boolean']['output'];
  retryAppRelease: AppDeployment;
  revokeAppInstanceAccess: Scalars['Boolean']['output'];
  /** Revoke a grant. Silent when no grant exists. (owner or admin, EE only) */
  revokeConnectionAccess: Scalars['Boolean']['output'];
  revokeIdentityProviderScimKey: Scalars['Boolean']['output'];
  /** Revoke a grant. Silent when no grant exists. (owner or admin, EE only) */
  revokeProjectAccess: Scalars['Boolean']['output'];
  revokeRegisteredClientGrant: Scalars['Boolean']['output'];
  revokeRegisteredClientGrants: Scalars['Boolean']['output'];
  rotateAppInstanceSecretKey: AppInstanceSecretKey;
  rotateAppPreviewKey: AppInstanceSecretKey;
  rotateTriggerSubscriptionWebhookSecret: TriggerSubscriptionWebhookSettings;
  runDataSyncDeployment: Scalars['ID']['output'];
  saveClusterElementTestConfigurationConnection?: Maybe<Scalars['Boolean']['output']>;
  saveClusterElementTestOutput?: Maybe<WorkflowNodeTestOutputResult>;
  /**
   * Creates a rule when id is absent, updates that rule when it is present. Rejects a BLOCK or REQUIRE_APPROVAL rule
   * in the AFTER phase — the tool has already run by then — and a condition that is not a valid ByteChef formula
   * expression, as typed errors. Admin-only; a rule whose workspaceId is null applies to every workspace in the
   * tenant.
   */
  saveComponentRule: ComponentRule;
  saveWorkflowTestConfigurationConnection?: Maybe<Scalars['Boolean']['output']>;
  sendTriggerSubscriptionTestEvent: TriggerSubscriptionTestEventResult;
  setAppCommit: AppCommit;
  setAppFavorite: Scalars['Boolean']['output'];
  setAppInstanceVisibility: Scalars['Boolean']['output'];
  setAppPreviewChoices: AppPreview;
  setByteChefAppSourceDraft: Scalars['Boolean']['output'];
  /** Set a connection's reach. PRIVATE withholds it from the workspace; WORKSPACE shares it. ORGANIZATION is set through createOrganizationConnection instead and is rejected here. Narrowing to PRIVATE fails while any deployment references the connection. (owner or admin, EE only) */
  setConnectionVisibility: Scalars['Boolean']['output'];
  setDataSyncElement: DataSyncElement;
  /** Give an embedded member a role in one environment. */
  setEmbeddedUserEnvironmentRole: EmbeddedUser;
  /** Set a project's reach. PRIVATE withholds it (and its workflows, deployments and executions) from the workspace; WORKSPACE shares it. ORGANIZATION is not supported for projects. (owner or admin, EE only) */
  setProjectVisibility: Scalars['Boolean']['output'];
  /**
   * Give a member a role in one environment. The first such call switches the member from a
   * single workspace-wide role to per-environment roles, deleting their workspace-wide row.
   * Environments the member has no row for are then denied. Fails when the user is not a member
   * of the workspace; add them first. Supply exactly one of `role` or `customRoleId`. Requires
   * the WORKSPACE_MEMBER_MANAGE scope in the named environment.
   */
  setWorkspaceUserEnvironmentRole: WorkspaceUser;
  startAiAgentEvalRun: AiAgentEvalRun;
  startDiscoverEndpoints: EndpointDiscoveryResult;
  startGenerateForEndpoints: GenerationJobStatus;
  startGenerateFromDocumentationPreview: GenerationJobStatus;
  stopScriptTest: Scalars['Boolean']['output'];
  testClusterElementScript: ScriptTestExecution;
  testWebSearchProvider: WebSearchProviderTestResult;
  testWorkflowNodeScript: ScriptTestExecution;
  /**
   * Truncates the chat history at the message with id {@code messageId}: every message after it is deleted, and the
   * message itself too unless {@code keepMessage} is true. Returns the number of session events deleted, or null
   * when the chat holds no message with that id. Fails with CONFLICT while a turn is running in the chat, before
   * anything is deleted.
   */
  truncateAiHubChatMessages?: Maybe<Scalars['Int']['output']>;
  undoByteChefAppSource: Scalars['String']['output'];
  updateA2aProject?: Maybe<A2aProject>;
  updateA2aProjectWorkflowEnabled?: Maybe<A2aProjectWorkflow>;
  updateA2aProjectWorkflowParameters?: Maybe<A2aProjectWorkflow>;
  updateA2aServer?: Maybe<A2aServer>;
  updateA2aServerTags?: Maybe<Array<Maybe<Tag>>>;
  updateAiAgent: AiAgent;
  updateAiAgentChannel: Scalars['Boolean']['output'];
  updateAiAgentElement: Scalars['Boolean']['output'];
  updateAiAgentEvalScenario: AiAgentEvalScenario;
  updateAiAgentEvalTest: AiAgentEvalTest;
  updateAiAgentJudge: AiAgentJudge;
  updateAiAgentRespondents: Scalars['Boolean']['output'];
  updateAiAgentScenarioJudge: AiAgentScenarioJudge;
  updateAiAgentScenarioToolSimulation: AiAgentScenarioToolSimulation;
  updateAiAgentSettings: Scalars['Boolean']['output'];
  /**
   * Partial update of a memory by primary key, resolved within the supplied environment and scoped to the
   * resolved principal. The environment identifies which row the key addresses, not a value to write — a memory's
   * environment is immutable post-create, and a row in another environment throws NotFound. Updating a
   * PROJECT_DEPLOYMENT-owned memory requires ROLE_ADMIN: it changes how a live agent behaves on its next run. Nobody,
   * admins included, can update another user's memory. A caller who may not update the memory gets NotFound, not a
   * forbidden error, like any other memory it may not address. Fails with CONFLICT
   * when the memory has changed since expectedVersion, or when another write races this one; reload it and retry.
   */
  updateAiAutoMemory: AiAutoMemory;
  /**
   * Partial update of a chat by primary key. At least one of {@code title}, {@code lastPreview}, {@code status}
   * must be non-null; an all-null patch is rejected with BAD_REQUEST.
   */
  updateAiHubChat: AiHubChat;
  /**
   * Switches a component, or one of its tools when {@code toolName} is given, on or off for the caller. Applies to one
   * chat when {@code threadId} is given, otherwise to all their chats of the workspace.
   */
  updateAiHubToolEnabled: Scalars['Boolean']['output'];
  updateAiSkill: AiSkill;
  updateAiSkillContent: AiSkill;
  updateAiSkillTags: AiSkill;
  updateApiConnector: ApiConnector;
  updateApiKey: Scalars['Boolean']['output'];
  updateApp: App;
  updateAppInstance: AppInstance;
  updateAppInstanceConfiguration: AppInstance;
  updateAppInstanceDeploymentSettings: AppInstance;
  updateAppInstanceUserAuth: AppInstance;
  updateAppNeeds: AppDraft;
  updateAppPreviewUserAuth: AppPreview;
  updateAppStatus: App;
  updateAppTags: App;
  updateApprovalTask?: Maybe<ApprovalTask>;
  updateAssetFile: AssetFile;
  updateAssetFileTags: AssetFile;
  updateAssetFileTextContent: AssetFile;
  updateAutomationProject: Scalars['Boolean']['output'];
  updateAutomationProjectCodeWorkflowSource: Scalars['Boolean']['output'];
  updateAutomationProjectConfiguration: Scalars['Boolean']['output'];
  updateAutomationProjectConfigurationWorkflow: Scalars['Boolean']['output'];
  updateAutomationProjectWorkflow: Scalars['Boolean']['output'];
  updateAutomationProjectWorkflowMultipleCopiesAllowed: Scalars['Boolean']['output'];
  updateAutomationProjectWorkflowPermissionExpression: Scalars['Boolean']['output'];
  updateAutomationProjectWorkflowReferencesAllowed: Scalars['Boolean']['output'];
  updateCodeWorkflowSource: Scalars['Boolean']['output'];
  /** Disables (enabled: false) or re-enables (enabled: true) a single action or trigger tenant-wide. Admin-only. */
  updateComponentOperationPolicy: Scalars['Boolean']['output'];
  /** Enables or disables a component tenant-wide. Admin-only. */
  updateComponentPolicy: ComponentPolicy;
  /**
   * Sets rule settings for the given workspace. A null workspaceId sets the tenant default. Observe mode evaluates
   * every rule and enforces none. approvalExpiresInHours must be between 1 and 2160 (90 days). Admin-only.
   */
  updateComponentRuleSettings: ComponentRuleSettings;
  /**
   * Replace an existing connection's authorization parameters. A parameter that is not submitted is cleared.
   * Succeeding means the values were stored, not that they work.
   */
  updateConnectionCredentials: Scalars['Boolean']['output'];
  updateCustomComponentSource: CustomComponent;
  /** Update a custom role. Requires tenant admin. */
  updateCustomRole: CustomRole;
  updateDataSync: DataSync;
  updateDataSyncElement: Scalars['Boolean']['output'];
  updateDataSyncTrigger: Scalars['Boolean']['output'];
  updateDataTableRow: DataTableRow;
  updateDataTableTags: Scalars['Boolean']['output'];
  /**
   * Partial update of an Embedded memory. Fails with NOT_FOUND when the owner holds no such memory in the environment
   * or is not an Embedded owner, and with CONFLICT when it changed since expectedVersion. Admin only.
   */
  updateEmbeddedAiAutoMemory: EmbeddedAiAutoMemory;
  updateEmbeddedApiKey?: Maybe<ApiKey>;
  updateEmbeddedMcpComponent?: Maybe<McpComponent>;
  updateEmbeddedMcpServer?: Maybe<McpServer>;
  updateEmbeddedMcpServerTags?: Maybe<Array<Maybe<Tag>>>;
  updateEmbeddedMcpServerUrl?: Maybe<McpServer>;
  updateEmbeddedMcpTool?: Maybe<McpTool>;
  updateEmbeddedMcpToolEnabled?: Maybe<McpTool>;
  /** Update an embedded member's role. */
  updateEmbeddedUserRole: EmbeddedUser;
  updateIdentityProvider: IdentityProviderType;
  updateIntegrationCodeWorkflowSource: Scalars['Boolean']['output'];
  updateIntegrationWorkflowPermissionExpression?: Maybe<IntegrationWorkflow>;
  updateKnowledgeBase?: Maybe<KnowledgeBase>;
  updateKnowledgeBaseDocumentChunk?: Maybe<KnowledgeBaseDocumentChunk>;
  updateKnowledgeBaseDocumentTags: Scalars['Boolean']['output'];
  updateKnowledgeBaseTags: Scalars['Boolean']['output'];
  updateManagementMcpServerUrl: Scalars['String']['output'];
  updateManagementMcpToolAreaEnabled: Scalars['Boolean']['output'];
  updateManagementMcpToolEnabled: Scalars['Boolean']['output'];
  updateManagementMcpToolSectionEnabled: Scalars['Boolean']['output'];
  updateMcpAutomationProjectConfiguration: McpAutomationProjectConfiguration;
  updateMcpAutomationProjectConfigurationWorkflowEnabled: McpAutomationProjectConfigurationWorkflow;
  updateMcpAutomationProjectConfigurationWorkflowParameters: McpAutomationProjectConfigurationWorkflow;
  updateMcpComponentWithTools?: Maybe<McpComponent>;
  updateMcpIntegrationInstanceConfiguration?: Maybe<McpIntegrationInstanceConfiguration>;
  updateMcpIntegrationInstanceConfigurationWorkflow?: Maybe<McpIntegrationInstanceConfigurationWorkflow>;
  updateMcpProject?: Maybe<McpProject>;
  updateMcpProjectWorkflow?: Maybe<McpProjectWorkflow>;
  updateMcpServer?: Maybe<McpServer>;
  updateMcpServerTags?: Maybe<Array<Maybe<Tag>>>;
  updateMcpServerUrl: Scalars['String']['output'];
  updateMcpTool?: Maybe<McpTool>;
  /** Update an organization connection's name and tags. (admin only, EE only) */
  updateOrganizationConnection: Scalars['Boolean']['output'];
  updateTriggerSubscriptionWebhookUrl: TriggerSubscriptionWebhookSettings;
  updateUser: AdminUser;
  updateWebSearchProvider?: Maybe<Scalars['Boolean']['output']>;
  updateWorkspaceApiKey: Scalars['Boolean']['output'];
  updateWorkspaceMcpToolEnabled?: Maybe<McpTool>;
  /**
   * Update a workspace user's role. Requires the WORKSPACE_MEMBER_MANAGE scope in every environment of
   * the workspace.
   */
  updateWorkspaceUserRole: WorkspaceUser;
  upgradeAutomationProjectConfigurationConnectedUsers: ConfigurationMoveResult;
  withdrawAppNeed: AppConfirmedNeeds;
};


export type MutationAcceptAppDraftArgs = {
  acceptedSourceSha256?: InputMaybe<Scalars['String']['input']>;
  appId: Scalars['ID']['input'];
  needsSha256: Scalars['String']['input'];
  sourceSha256?: InputMaybe<Scalars['String']['input']>;
};


export type MutationAddAiAgentChannelArgs = {
  input: AddAiAgentChannelInput;
};


export type MutationAddAiAgentElementArgs = {
  input: AddAiAgentElementInput;
};


export type MutationAddDataTableColumnArgs = {
  input: AddColumnInput;
};


export type MutationAddEmbeddedUserArgs = {
  role: WorkspaceRole;
  userId: Scalars['ID']['input'];
};


export type MutationAddEmbeddedUserByEmailArgs = {
  email: Scalars['String']['input'];
  role: WorkspaceRole;
};


export type MutationAddWorkspaceUserArgs = {
  customRoleId?: InputMaybe<Scalars['ID']['input']>;
  role?: InputMaybe<WorkspaceRole>;
  userId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationAssignWorkspaceUserCustomRoleArgs = {
  customRoleId: Scalars['ID']['input'];
  userId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationBulkArchiveWorkflowChatAiHubChatsArgs = {
  environment: Scalars['Int']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationCancelAiAgentEvalRunArgs = {
  id: Scalars['ID']['input'];
};


export type MutationCancelAiHubRunArgs = {
  id: Scalars['ID']['input'];
  runId?: InputMaybe<Scalars['String']['input']>;
  workspaceId: Scalars['ID']['input'];
};


export type MutationCancelAppReleaseArgs = {
  appInstanceId: Scalars['ID']['input'];
  appReleaseId: Scalars['ID']['input'];
};


export type MutationCancelGenerationJobArgs = {
  jobId: Scalars['String']['input'];
};


export type MutationCancelWorkflowChatTurnArgs = {
  id: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationChangeAutomationProjectConfigurationConnectedUserVersionArgs = {
  connectedUserId: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
  sourceId: Scalars['ID']['input'];
  targetId?: InputMaybe<Scalars['ID']['input']>;
  workflowInputs?: InputMaybe<Array<ConfigurationMoveWorkflowInputs>>;
};


export type MutationConfirmAppNeedsArgs = {
  appInstanceId: Scalars['ID']['input'];
  choices: AppNeedChoicesInput;
  projectVersion: Scalars['Int']['input'];
};


export type MutationCreateA2aProjectArgs = {
  input: CreateA2aProjectInput;
};


export type MutationCreateA2aServerArgs = {
  input: CreateA2aServerInput;
};


export type MutationCreateAdditionalFilesInSkillArgs = {
  additionalFiles: Scalars['Map']['input'];
  id: Scalars['ID']['input'];
};


export type MutationCreateAiAgentArgs = {
  input: CreateAiAgentInput;
};


export type MutationCreateAiAgentEvalScenarioArgs = {
  agentEvalTestId: Scalars['ID']['input'];
  expectedOutput?: InputMaybe<Scalars['String']['input']>;
  maxTurns?: InputMaybe<Scalars['Int']['input']>;
  name: Scalars['String']['input'];
  numberOfRuns?: InputMaybe<Scalars['Int']['input']>;
  personaPrompt?: InputMaybe<Scalars['String']['input']>;
  type: AiAgentScenarioType;
  userMessage?: InputMaybe<Scalars['String']['input']>;
};


export type MutationCreateAiAgentEvalTestArgs = {
  description?: InputMaybe<Scalars['String']['input']>;
  name: Scalars['String']['input'];
  workflowId: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};


export type MutationCreateAiAgentJudgeArgs = {
  configuration: Scalars['Map']['input'];
  name: Scalars['String']['input'];
  type: AiAgentJudgeType;
  workflowId: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};


export type MutationCreateAiAgentScenarioJudgeArgs = {
  agentEvalScenarioId: Scalars['ID']['input'];
  configuration: Scalars['Map']['input'];
  name: Scalars['String']['input'];
  type: AiAgentJudgeType;
};


export type MutationCreateAiAgentScenarioToolSimulationArgs = {
  agentEvalScenarioId: Scalars['ID']['input'];
  responsePrompt: Scalars['String']['input'];
  simulationModel?: InputMaybe<Scalars['String']['input']>;
  toolName: Scalars['String']['input'];
};


export type MutationCreateAiHubChatArgs = {
  environment: Scalars['Int']['input'];
  threadId: Scalars['String']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationCreateAiHubToolApprovalRuleArgs = {
  mode: AiHubToolApprovalRuleMode;
  toolName: Scalars['String']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationCreateAiSkillArgs = {
  description?: InputMaybe<Scalars['String']['input']>;
  fileBytes: Scalars['String']['input'];
  filename: Scalars['String']['input'];
  name: Scalars['String']['input'];
};


export type MutationCreateAiSkillFromInstructionsArgs = {
  description?: InputMaybe<Scalars['String']['input']>;
  instructions: Scalars['String']['input'];
  name: Scalars['String']['input'];
};


export type MutationCreateApiKeyArgs = {
  environmentId?: InputMaybe<Scalars['ID']['input']>;
  name: Scalars['String']['input'];
  type?: InputMaybe<PlatformType>;
};


export type MutationCreateAppArgs = {
  input: AppInput;
  projectId: Scalars['ID']['input'];
};


export type MutationCreateApprovalTaskArgs = {
  approvalTask: ApprovalTaskInput;
};


export type MutationCreateAutomationProjectArgs = {
  category?: InputMaybe<Scalars['String']['input']>;
  description?: InputMaybe<Scalars['String']['input']>;
  name: Scalars['String']['input'];
  permissionExpression?: InputMaybe<Scalars['String']['input']>;
  tags?: InputMaybe<Array<Scalars['String']['input']>>;
};


export type MutationCreateAutomationProjectCodeWorkflowArgs = {
  category?: InputMaybe<Scalars['String']['input']>;
  description?: InputMaybe<Scalars['String']['input']>;
  language: CodeWorkflowLanguage;
  name: Scalars['String']['input'];
  permissionExpression?: InputMaybe<Scalars['String']['input']>;
  tags?: InputMaybe<Array<Scalars['String']['input']>>;
};


export type MutationCreateAutomationProjectConfigurationArgs = {
  automationHubVisible: Scalars['Boolean']['input'];
  enabled: Scalars['Boolean']['input'];
  environmentId: Scalars['ID']['input'];
  name: Scalars['String']['input'];
  permissionExpression?: InputMaybe<Scalars['String']['input']>;
  projectId: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
};


export type MutationCreateAutomationProjectWorkflowArgs = {
  definition?: InputMaybe<Scalars['String']['input']>;
  permissionExpression?: InputMaybe<Scalars['String']['input']>;
  projectId: Scalars['ID']['input'];
};


export type MutationCreateCodeWorkflowArgs = {
  categoryId?: InputMaybe<Scalars['ID']['input']>;
  description?: InputMaybe<Scalars['String']['input']>;
  language: CodeWorkflowLanguage;
  name: Scalars['String']['input'];
  tags?: InputMaybe<Array<Scalars['String']['input']>>;
  workspaceId: Scalars['ID']['input'];
};


export type MutationCreateCustomComponentArgs = {
  language: CustomComponentLanguage;
  name: Scalars['String']['input'];
};


export type MutationCreateCustomRoleArgs = {
  input: CreateCustomRoleInput;
};


export type MutationCreateDataSyncArgs = {
  input: CreateDataSyncInput;
};


export type MutationCreateDataTableArgs = {
  input: CreateDataTableInput;
};


export type MutationCreateEmbeddedApiKeyArgs = {
  input: CreateEmbeddedApiKeyInput;
};


export type MutationCreateEmbeddedMcpComponentArgs = {
  input: EmbeddedMcpComponentWithToolsInput;
  integrationId: Scalars['ID']['input'];
};


export type MutationCreateEmbeddedMcpServerArgs = {
  input: CreateEmbeddedMcpServerInput;
};


export type MutationCreateIdentityProviderArgs = {
  input: IdentityProviderInput;
};


export type MutationCreateIntegrationCodeWorkflowArgs = {
  categoryId?: InputMaybe<Scalars['ID']['input']>;
  componentName: Scalars['String']['input'];
  description?: InputMaybe<Scalars['String']['input']>;
  language: CodeWorkflowLanguage;
  name?: InputMaybe<Scalars['String']['input']>;
  permissionExpression?: InputMaybe<Scalars['String']['input']>;
  tags?: InputMaybe<Array<Scalars['String']['input']>>;
};


export type MutationCreateKnowledgeBaseArgs = {
  environmentId: Scalars['ID']['input'];
  knowledgeBase: KnowledgeBaseInput;
  workspaceId: Scalars['ID']['input'];
};


export type MutationCreateMcpAutomationProjectConfigurationArgs = {
  input: CreateMcpAutomationProjectConfigurationInput;
};


export type MutationCreateMcpComponentArgs = {
  input: McpComponentInput;
};


export type MutationCreateMcpComponentWithToolsArgs = {
  input: McpComponentWithToolsInput;
};


export type MutationCreateMcpIntegrationInstanceConfigurationArgs = {
  input: CreateMcpIntegrationInstanceConfigurationInput;
};


export type MutationCreateMcpIntegrationInstanceConfigurationWorkflowArgs = {
  input: McpIntegrationInstanceConfigurationWorkflowInput;
};


export type MutationCreateMcpProjectArgs = {
  input: CreateMcpProjectInput;
};


export type MutationCreateMcpProjectWorkflowArgs = {
  input: McpProjectWorkflowInput;
};


export type MutationCreateMcpToolArgs = {
  input: McpToolInput;
};


export type MutationCreateOrganizationConnectionArgs = {
  input: CreateOrganizationConnectionInput;
};


export type MutationCreateWorkflowChatAiHubChatArgs = {
  environment: Scalars['Int']['input'];
  title?: InputMaybe<Scalars['String']['input']>;
  workflowExecutionId: Scalars['String']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationCreateWorkspaceApiKeyArgs = {
  environmentId: Scalars['ID']['input'];
  name: Scalars['String']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationCreateWorkspaceMcpServerArgs = {
  input: CreateWorkspaceMcpServerInput;
};


export type MutationDecideAiHubWorkflowChatApprovalArgs = {
  approved?: InputMaybe<Scalars['Boolean']['input']>;
  data?: InputMaybe<Scalars['Map']['input']>;
  id: Scalars['ID']['input'];
  resumeId: Scalars['String']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationDecideApprovalTaskArgs = {
  approved: Scalars['Boolean']['input'];
  comment?: InputMaybe<Scalars['String']['input']>;
  id: Scalars['ID']['input'];
};


export type MutationDeleteA2aProjectArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteA2aServerArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteAiAgentArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteAiAgentChannelArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteAiAgentElementArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteAiAgentEvalScenarioArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteAiAgentEvalTestArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteAiAgentJudgeArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteAiAgentScenarioJudgeArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteAiAgentScenarioToolSimulationArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteAiAutoMemoryArgs = {
  environment: Scalars['Int']['input'];
  id: Scalars['ID']['input'];
  principal?: InputMaybe<AiAutoMemoryPrincipalInput>;
  workspaceId: Scalars['ID']['input'];
};


export type MutationDeleteAiHubChatArgs = {
  id: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationDeleteAiHubChatArtifactArgs = {
  input: DeleteAiHubChatArtifactInput;
};


export type MutationDeleteAiHubToolApprovalRuleArgs = {
  ruleId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationDeleteAiSkillArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteApiConnectorArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteApiKeyArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteAppArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteApprovalTaskArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteAssetFileArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteAutomationProjectArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteAutomationProjectConfigurationArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteAutomationProjectWorkflowArgs = {
  workflowUuid: Scalars['ID']['input'];
};


export type MutationDeleteComponentRuleArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteConnectedUserMcpServerArgs = {
  connectedUserId: Scalars['ID']['input'];
  mcpServerId: Scalars['ID']['input'];
};


export type MutationDeleteConnectedUserProjectWorkflowArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteCustomComponentArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteCustomRoleArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteDataSyncArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteDataTableRowArgs = {
  input: DeleteRowInput;
};


export type MutationDeleteDormantAppArgs = {
  appInstanceId: Scalars['ID']['input'];
};


export type MutationDeleteEmbeddedAiAutoMemoryArgs = {
  environment: Scalars['Int']['input'];
  id: Scalars['ID']['input'];
  principalId: Scalars['ID']['input'];
  principalType: AiAutoMemoryPrincipalType;
};


export type MutationDeleteEmbeddedApiKeyArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteEmbeddedMcpComponentArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteEmbeddedMcpServerArgs = {
  mcpServerId: Scalars['ID']['input'];
};


export type MutationDeleteEmbeddedMcpToolArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteIdentityProviderArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteJobFileLogsArgs = {
  jobId: Scalars['ID']['input'];
};


export type MutationDeleteKnowledgeBaseArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteKnowledgeBaseDocumentArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteKnowledgeBaseDocumentChunkArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteMcpAutomationProjectConfigurationArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteMcpAutomationProjectConfigurationWorkflowArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteMcpComponentArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteMcpIntegrationInstanceConfigurationArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteMcpIntegrationInstanceConfigurationWorkflowArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteMcpProjectArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteMcpProjectWorkflowArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteMcpServerArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteMcpToolArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteOrganizationConnectionArgs = {
  connectionId: Scalars['ID']['input'];
};


export type MutationDeleteRegisteredClientArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteSharedProjectArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteSharedWorkflowArgs = {
  workflowId: Scalars['String']['input'];
};


export type MutationDeleteTriggerSubscriptionArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDeleteUserArgs = {
  login: Scalars['String']['input'];
};


export type MutationDeleteWebSearchProviderArgs = {
  environment: Scalars['ID']['input'];
  name: Scalars['String']['input'];
};


export type MutationDeleteWorkspaceApiKeyArgs = {
  apiKeyId: Scalars['ID']['input'];
};


export type MutationDeleteWorkspaceMcpServerArgs = {
  mcpServerId: Scalars['ID']['input'];
};


export type MutationDisableAssetFilePublicLinkArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDiscardAppNeedsProposalArgs = {
  appId: Scalars['ID']['input'];
  expectedNeedsSha256: Scalars['String']['input'];
};


export type MutationDisconnectConnectionArgs = {
  connectionId: Scalars['ID']['input'];
};


export type MutationDisconnectConnectionFromWorkflowArgs = {
  connectionId: Scalars['ID']['input'];
  id: Scalars['ID']['input'];
  usage: ConnectionWorkflowUsage;
};


export type MutationDropDataTableArgs = {
  input: RemoveTableInput;
};


export type MutationDuplicateAutomationProjectArgs = {
  id: Scalars['ID']['input'];
};


export type MutationDuplicateAutomationProjectWorkflowArgs = {
  workflowUuid: Scalars['ID']['input'];
};


export type MutationDuplicateDataTableArgs = {
  input: DuplicateDataTableInput;
};


export type MutationEnableApiConnectorArgs = {
  enable: Scalars['Boolean']['input'];
  id: Scalars['ID']['input'];
};


export type MutationEnableAppInstanceArgs = {
  enable: Scalars['Boolean']['input'];
  id: Scalars['ID']['input'];
};


export type MutationEnableAssetFilePublicLinkArgs = {
  id: Scalars['ID']['input'];
};


export type MutationEnableAutomationProjectConfigurationArgs = {
  enable: Scalars['Boolean']['input'];
  id: Scalars['ID']['input'];
};


export type MutationEnableAutomationProjectConfigurationWorkflowArgs = {
  enable: Scalars['Boolean']['input'];
  id: Scalars['ID']['input'];
  workflowUuid: Scalars['ID']['input'];
};


export type MutationEnableConnectedUserAutomationProjectConfigurationArgs = {
  connectedUserId: Scalars['ID']['input'];
  enable: Scalars['Boolean']['input'];
  projectId: Scalars['ID']['input'];
};


export type MutationEnableConnectedUserMcpAutomationArgs = {
  connectedUserId: Scalars['ID']['input'];
  enable: Scalars['Boolean']['input'];
  id: Scalars['ID']['input'];
};


export type MutationEnableConnectedUserMcpServerArgs = {
  connectedUserId: Scalars['ID']['input'];
  enable: Scalars['Boolean']['input'];
  mcpServerId: Scalars['ID']['input'];
};


export type MutationEnableConnectedUserMcpToolArgs = {
  enable: Scalars['Boolean']['input'];
  id: Scalars['ID']['input'];
};


export type MutationEnableConnectedUserMcpWorkflowArgs = {
  enable: Scalars['Boolean']['input'];
  id: Scalars['ID']['input'];
};


export type MutationEnableConnectedUserProjectWorkflowArgs = {
  enable: Scalars['Boolean']['input'];
  id: Scalars['ID']['input'];
};


export type MutationEnableCustomComponentArgs = {
  enable: Scalars['Boolean']['input'];
  id: Scalars['ID']['input'];
};


export type MutationEnableTriggerSubscriptionArgs = {
  enable: Scalars['Boolean']['input'];
  id: Scalars['ID']['input'];
};


export type MutationEnableWebSearchProviderArgs = {
  enabled: Scalars['Boolean']['input'];
  environment: Scalars['ID']['input'];
  name: Scalars['String']['input'];
};


export type MutationExplainPropertyValueArgs = {
  input: ExplainPropertyValueInput;
};


export type MutationExportSharedProjectArgs = {
  description?: InputMaybe<Scalars['String']['input']>;
  id: Scalars['ID']['input'];
};


export type MutationExportSharedWorkflowArgs = {
  description?: InputMaybe<Scalars['String']['input']>;
  workflowId: Scalars['String']['input'];
};


export type MutationFollowAiHubWorkflowChatRequestsArgs = {
  id: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationGenerateAiHubChatTitleArgs = {
  id: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationGenerateIdentityProviderScimKeyArgs = {
  id: Scalars['ID']['input'];
};


export type MutationGeneratePropertyValueArgs = {
  input: GeneratePropertyValueInput;
};


export type MutationGenerateSpecificationArgs = {
  input: GenerateSpecificationInput;
};


export type MutationGenerateWorkflowDescriptionArgs = {
  input: GenerateWorkflowDescriptionInput;
};


export type MutationGrantAppInstanceAccessArgs = {
  appInstanceId: Scalars['ID']['input'];
  userId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationGrantConnectionAccessArgs = {
  connectionId: Scalars['ID']['input'];
  userId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationGrantProjectAccessArgs = {
  projectId: Scalars['ID']['input'];
  userId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationImportAiAgentArgs = {
  json: Scalars['String']['input'];
  projectId?: InputMaybe<Scalars['ID']['input']>;
  workspaceId: Scalars['ID']['input'];
};


export type MutationImportDataTableCsvArgs = {
  input: ImportCsvInput;
};


export type MutationImportOpenApiSpecificationArgs = {
  input: ImportOpenApiSpecificationInput;
};


export type MutationImportProjectTemplateArgs = {
  id: Scalars['String']['input'];
  sharedProject: Scalars['Boolean']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationImportWorkflowTemplateArgs = {
  id: Scalars['String']['input'];
  projectId: Scalars['ID']['input'];
  sharedWorkflow: Scalars['Boolean']['input'];
};


export type MutationInsertDataTableRowArgs = {
  input: InsertRowInput;
};


export type MutationInviteUserArgs = {
  email: Scalars['String']['input'];
  role: Scalars['String']['input'];
  workspaces?: InputMaybe<Array<WorkspaceAssignmentInput>>;
};


export type MutationInviteWorkspaceUserArgs = {
  customRoleId?: InputMaybe<Scalars['ID']['input']>;
  email: Scalars['String']['input'];
  role?: InputMaybe<WorkspaceRole>;
  workspaceId: Scalars['ID']['input'];
};


export type MutationLinkEnvironmentPromotionTargetArgs = {
  input: LinkEnvironmentPromotionTargetInput;
};


export type MutationMarkConnectionsPendingReassignmentArgs = {
  userLogin: Scalars['String']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationMoveAutomationProjectConfigurationConnectedUsersArgs = {
  connectedUserIds: Array<Scalars['ID']['input']>;
  sourceId: Scalars['ID']['input'];
  targetId: Scalars['ID']['input'];
  workflowInputs?: InputMaybe<Array<ConfigurationMoveWorkflowInputs>>;
};


export type MutationPromoteToEnvironmentArgs = {
  input: PromoteToEnvironmentInput;
};


export type MutationProvisionConnectedUserMcpServerArgs = {
  connectedUserId: Scalars['ID']['input'];
  mcpServerId: Scalars['ID']['input'];
};


export type MutationProvisionConnectedUserProjectWorkflowsArgs = {
  configurationId: Scalars['ID']['input'];
  connectedUserId: Scalars['ID']['input'];
  workflows: Array<ProvisionConnectedUserProjectWorkflowInput>;
};


export type MutationPublishAutomationProjectArgs = {
  description?: InputMaybe<Scalars['String']['input']>;
  id: Scalars['ID']['input'];
};


export type MutationPublishCustomComponentArgs = {
  id: Scalars['ID']['input'];
};


export type MutationReassignAllConnectionsArgs = {
  newOwnerLogin: Scalars['String']['input'];
  userLogin: Scalars['String']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationReassignConnectionArgs = {
  connectionId: Scalars['ID']['input'];
  newOwnerLogin: Scalars['String']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationRecordAppLaunchArgs = {
  appInstanceId: Scalars['ID']['input'];
};


export type MutationRecordReferencedAiHubChatArtifactArgs = {
  input: RecordReferencedAiHubChatArtifactInput;
};


export type MutationRemoveDataTableColumnArgs = {
  input: RemoveColumnInput;
};


export type MutationRemoveEmbeddedUserArgs = {
  userId: Scalars['ID']['input'];
};


export type MutationRemoveEmbeddedUserEnvironmentRoleArgs = {
  environment: EnvironmentEnum;
  userId: Scalars['ID']['input'];
};


export type MutationRemoveFileInSkillArgs = {
  id: Scalars['ID']['input'];
  path: Scalars['String']['input'];
};


export type MutationRemoveWorkspaceUserArgs = {
  userId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationRemoveWorkspaceUserEnvironmentRoleArgs = {
  environment: EnvironmentEnum;
  userId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationRenameDataTableArgs = {
  input: RenameDataTableInput;
};


export type MutationRenameDataTableColumnArgs = {
  input: RenameColumnInput;
};


export type MutationResetComponentRuleSettingsArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type MutationResolveAiHubToolApprovalArgs = {
  approvalId: Scalars['ID']['input'];
  approved: Scalars['Boolean']['input'];
  comment?: InputMaybe<Scalars['String']['input']>;
  workspaceId: Scalars['ID']['input'];
};


export type MutationRestoreAssetFileVersionArgs = {
  id: Scalars['ID']['input'];
  versionId: Scalars['ID']['input'];
};


export type MutationRestoreAutomationProjectVersionArgs = {
  id: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
};


export type MutationRetryAppReleaseArgs = {
  appInstanceId: Scalars['ID']['input'];
};


export type MutationRevokeAppInstanceAccessArgs = {
  appInstanceId: Scalars['ID']['input'];
  userId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationRevokeConnectionAccessArgs = {
  connectionId: Scalars['ID']['input'];
  userId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationRevokeIdentityProviderScimKeyArgs = {
  id: Scalars['ID']['input'];
};


export type MutationRevokeProjectAccessArgs = {
  projectId: Scalars['ID']['input'];
  userId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationRevokeRegisteredClientGrantArgs = {
  principalName: Scalars['String']['input'];
  registeredClientId: Scalars['ID']['input'];
};


export type MutationRevokeRegisteredClientGrantsArgs = {
  registeredClientId: Scalars['ID']['input'];
};


export type MutationRotateAppInstanceSecretKeyArgs = {
  id: Scalars['ID']['input'];
};


export type MutationRotateAppPreviewKeyArgs = {
  appId: Scalars['ID']['input'];
};


export type MutationRotateTriggerSubscriptionWebhookSecretArgs = {
  environmentId: Scalars['ID']['input'];
};


export type MutationRunDataSyncDeploymentArgs = {
  id: Scalars['ID']['input'];
  projectDeploymentId: Scalars['ID']['input'];
};


export type MutationSaveClusterElementTestConfigurationConnectionArgs = {
  clusterElementType: Scalars['String']['input'];
  clusterElementWorkflowNodeName: Scalars['String']['input'];
  connectionId: Scalars['Long']['input'];
  environmentId: Scalars['Long']['input'];
  workflowConnectionKey: Scalars['String']['input'];
  workflowId: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};


export type MutationSaveClusterElementTestOutputArgs = {
  clusterElementType: Scalars['String']['input'];
  clusterElementWorkflowNodeName: Scalars['String']['input'];
  environmentId: Scalars['Long']['input'];
  inputParameters?: InputMaybe<Scalars['Map']['input']>;
  workflowId: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};


export type MutationSaveComponentRuleArgs = {
  approvalChannels?: InputMaybe<Array<ComponentRuleApprovalChannelInput>>;
  componentName: Scalars['String']['input'];
  condition: Scalars['String']['input'];
  description?: InputMaybe<Scalars['String']['input']>;
  enabled: Scalars['Boolean']['input'];
  id?: InputMaybe<Scalars['ID']['input']>;
  phase: ComponentRulePhase;
  ruleAction: ComponentRuleActionType;
  strict: Scalars['Boolean']['input'];
  toolName?: InputMaybe<Scalars['String']['input']>;
  workspaceId?: InputMaybe<Scalars['ID']['input']>;
};


export type MutationSaveWorkflowTestConfigurationConnectionArgs = {
  connectionId: Scalars['Long']['input'];
  environmentId: Scalars['Long']['input'];
  workflowConnectionKey: Scalars['String']['input'];
  workflowId: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};


export type MutationSendTriggerSubscriptionTestEventArgs = {
  environmentId: Scalars['ID']['input'];
};


export type MutationSetAppCommitArgs = {
  appId: Scalars['ID']['input'];
  gitCommitSha: Scalars['String']['input'];
  gitRef?: InputMaybe<Scalars['String']['input']>;
};


export type MutationSetAppFavoriteArgs = {
  appId: Scalars['ID']['input'];
  favorite: Scalars['Boolean']['input'];
};


export type MutationSetAppInstanceVisibilityArgs = {
  appInstanceId: Scalars['ID']['input'];
  visibility: ResourceVisibility;
  workspaceId: Scalars['ID']['input'];
};


export type MutationSetAppPreviewChoicesArgs = {
  acceptedNeedsSha256?: InputMaybe<Scalars['String']['input']>;
  appId: Scalars['ID']['input'];
  choices: AppNeedChoicesInput;
  workflowProjectDeploymentId?: InputMaybe<Scalars['ID']['input']>;
};


export type MutationSetByteChefAppSourceDraftArgs = {
  appId: Scalars['ID']['input'];
  assetFileId: Scalars['ID']['input'];
};


export type MutationSetConnectionVisibilityArgs = {
  connectionId: Scalars['ID']['input'];
  visibility: ResourceVisibility;
  workspaceId: Scalars['ID']['input'];
};


export type MutationSetDataSyncElementArgs = {
  input: SetDataSyncElementInput;
};


export type MutationSetEmbeddedUserEnvironmentRoleArgs = {
  environment: EnvironmentEnum;
  role: WorkspaceRole;
  userId: Scalars['ID']['input'];
};


export type MutationSetProjectVisibilityArgs = {
  projectId: Scalars['ID']['input'];
  visibility: ResourceVisibility;
  workspaceId: Scalars['ID']['input'];
};


export type MutationSetWorkspaceUserEnvironmentRoleArgs = {
  customRoleId?: InputMaybe<Scalars['ID']['input']>;
  environment: EnvironmentEnum;
  role?: InputMaybe<WorkspaceRole>;
  userId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationStartAiAgentEvalRunArgs = {
  agentEvalTestId: Scalars['ID']['input'];
  aiAgentJudgeIds?: InputMaybe<Array<Scalars['ID']['input']>>;
  environmentId: Scalars['ID']['input'];
  name: Scalars['String']['input'];
  scenarioIds?: InputMaybe<Array<Scalars['ID']['input']>>;
};


export type MutationStartDiscoverEndpointsArgs = {
  input: DiscoverEndpointsInput;
};


export type MutationStartGenerateForEndpointsArgs = {
  input: GenerateForEndpointsInput;
};


export type MutationStartGenerateFromDocumentationPreviewArgs = {
  input: GenerateFromDocumentationInput;
};


export type MutationStopScriptTestArgs = {
  executionId: Scalars['String']['input'];
};


export type MutationTestClusterElementScriptArgs = {
  clusterElementType: Scalars['String']['input'];
  clusterElementWorkflowNodeName: Scalars['String']['input'];
  environmentId: Scalars['Long']['input'];
  executionId?: InputMaybe<Scalars['String']['input']>;
  inputParameters?: InputMaybe<Scalars['Map']['input']>;
  workflowId: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};


export type MutationTestWebSearchProviderArgs = {
  apiKey?: InputMaybe<Scalars['String']['input']>;
  baseUrl?: InputMaybe<Scalars['String']['input']>;
  environment: Scalars['ID']['input'];
  name: Scalars['String']['input'];
};


export type MutationTestWorkflowNodeScriptArgs = {
  environmentId: Scalars['Long']['input'];
  executionId?: InputMaybe<Scalars['String']['input']>;
  inputParameters?: InputMaybe<Scalars['Map']['input']>;
  workflowId: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};


export type MutationTruncateAiHubChatMessagesArgs = {
  id: Scalars['ID']['input'];
  keepMessage: Scalars['Boolean']['input'];
  messageId: Scalars['String']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationUndoByteChefAppSourceArgs = {
  appId: Scalars['ID']['input'];
  expectedSha256: Scalars['String']['input'];
};


export type MutationUpdateA2aProjectArgs = {
  id: Scalars['ID']['input'];
  input: UpdateA2aProjectInput;
};


export type MutationUpdateA2aProjectWorkflowEnabledArgs = {
  enabled: Scalars['Boolean']['input'];
  id: Scalars['ID']['input'];
};


export type MutationUpdateA2aProjectWorkflowParametersArgs = {
  id: Scalars['ID']['input'];
  input: A2aProjectWorkflowParametersInput;
};


export type MutationUpdateA2aServerArgs = {
  id: Scalars['ID']['input'];
  input: UpdateA2aServerInput;
};


export type MutationUpdateA2aServerTagsArgs = {
  id: Scalars['ID']['input'];
  tags: Array<TagInput>;
};


export type MutationUpdateAiAgentArgs = {
  input: UpdateAiAgentInput;
};


export type MutationUpdateAiAgentChannelArgs = {
  input: UpdateAiAgentChannelInput;
};


export type MutationUpdateAiAgentElementArgs = {
  input: UpdateAiAgentElementInput;
};


export type MutationUpdateAiAgentEvalScenarioArgs = {
  expectedOutput?: InputMaybe<Scalars['String']['input']>;
  id: Scalars['ID']['input'];
  maxTurns?: InputMaybe<Scalars['Int']['input']>;
  name?: InputMaybe<Scalars['String']['input']>;
  numberOfRuns?: InputMaybe<Scalars['Int']['input']>;
  personaPrompt?: InputMaybe<Scalars['String']['input']>;
  userMessage?: InputMaybe<Scalars['String']['input']>;
};


export type MutationUpdateAiAgentEvalTestArgs = {
  description?: InputMaybe<Scalars['String']['input']>;
  id: Scalars['ID']['input'];
  name?: InputMaybe<Scalars['String']['input']>;
};


export type MutationUpdateAiAgentJudgeArgs = {
  configuration?: InputMaybe<Scalars['Map']['input']>;
  id: Scalars['ID']['input'];
  name?: InputMaybe<Scalars['String']['input']>;
};


export type MutationUpdateAiAgentRespondentsArgs = {
  baseRespondents: Array<AiAgentRespondentInput>;
  id: Scalars['ID']['input'];
  respondents: Array<AiAgentRespondentInput>;
};


export type MutationUpdateAiAgentScenarioJudgeArgs = {
  configuration?: InputMaybe<Scalars['Map']['input']>;
  id: Scalars['ID']['input'];
  name?: InputMaybe<Scalars['String']['input']>;
};


export type MutationUpdateAiAgentScenarioToolSimulationArgs = {
  id: Scalars['ID']['input'];
  responsePrompt?: InputMaybe<Scalars['String']['input']>;
  simulationModel?: InputMaybe<Scalars['String']['input']>;
  toolName?: InputMaybe<Scalars['String']['input']>;
};


export type MutationUpdateAiAgentSettingsArgs = {
  id: Scalars['ID']['input'];
  settings: Scalars['Map']['input'];
};


export type MutationUpdateAiAutoMemoryArgs = {
  input: UpdateAiAutoMemoryInput;
};


export type MutationUpdateAiHubChatArgs = {
  input: AiHubChatPatchInput;
};


export type MutationUpdateAiHubToolEnabledArgs = {
  componentName: Scalars['String']['input'];
  enabled: Scalars['Boolean']['input'];
  threadId?: InputMaybe<Scalars['String']['input']>;
  toolName?: InputMaybe<Scalars['String']['input']>;
  workspaceId: Scalars['ID']['input'];
};


export type MutationUpdateAiSkillArgs = {
  description?: InputMaybe<Scalars['String']['input']>;
  id: Scalars['ID']['input'];
  name: Scalars['String']['input'];
};


export type MutationUpdateAiSkillContentArgs = {
  content: Scalars['String']['input'];
  id: Scalars['ID']['input'];
  path?: InputMaybe<Scalars['String']['input']>;
};


export type MutationUpdateAiSkillTagsArgs = {
  id: Scalars['ID']['input'];
  tags?: InputMaybe<Array<AiSkillTagInput>>;
};


export type MutationUpdateApiConnectorArgs = {
  id: Scalars['ID']['input'];
  input: UpdateApiConnectorInput;
};


export type MutationUpdateApiKeyArgs = {
  id: Scalars['ID']['input'];
  name: Scalars['String']['input'];
};


export type MutationUpdateAppArgs = {
  id: Scalars['ID']['input'];
  input: AppUpdateInput;
};


export type MutationUpdateAppInstanceArgs = {
  id: Scalars['ID']['input'];
  input: AppInstanceUpdateInput;
};


export type MutationUpdateAppInstanceConfigurationArgs = {
  configuration: Scalars['Map']['input'];
  id: Scalars['ID']['input'];
};


export type MutationUpdateAppInstanceDeploymentSettingsArgs = {
  id: Scalars['ID']['input'];
  input: AppInstanceDeploymentSettingsInput;
};


export type MutationUpdateAppInstanceUserAuthArgs = {
  id: Scalars['ID']['input'];
  userAuthMode: AppUserAuthMode;
};


export type MutationUpdateAppNeedsArgs = {
  appId: Scalars['ID']['input'];
  expectedNeedsSha256?: InputMaybe<Scalars['String']['input']>;
  needs: AppNeedsInput;
};


export type MutationUpdateAppPreviewUserAuthArgs = {
  appId: Scalars['ID']['input'];
  userAuthMode: AppUserAuthMode;
};


export type MutationUpdateAppStatusArgs = {
  id: Scalars['ID']['input'];
  status: AppStatus;
};


export type MutationUpdateAppTagsArgs = {
  id: Scalars['ID']['input'];
  tags: Array<TagInput>;
};


export type MutationUpdateApprovalTaskArgs = {
  approvalTask: ApprovalTaskInput;
};


export type MutationUpdateAssetFileArgs = {
  input: UpdateAssetFileInput;
};


export type MutationUpdateAssetFileTagsArgs = {
  input: UpdateAssetFileTagsInput;
};


export type MutationUpdateAssetFileTextContentArgs = {
  content: Scalars['String']['input'];
  id: Scalars['ID']['input'];
};


export type MutationUpdateAutomationProjectArgs = {
  category?: InputMaybe<Scalars['String']['input']>;
  description?: InputMaybe<Scalars['String']['input']>;
  id: Scalars['ID']['input'];
  name: Scalars['String']['input'];
  permissionExpression?: InputMaybe<Scalars['String']['input']>;
  tags?: InputMaybe<Array<Scalars['String']['input']>>;
};


export type MutationUpdateAutomationProjectCodeWorkflowSourceArgs = {
  automationProjectId: Scalars['ID']['input'];
  content: Scalars['String']['input'];
};


export type MutationUpdateAutomationProjectConfigurationArgs = {
  automationHubVisible: Scalars['Boolean']['input'];
  enabled: Scalars['Boolean']['input'];
  id: Scalars['ID']['input'];
  name: Scalars['String']['input'];
  permissionExpression?: InputMaybe<Scalars['String']['input']>;
  projectVersion: Scalars['Int']['input'];
};


export type MutationUpdateAutomationProjectConfigurationWorkflowArgs = {
  id: Scalars['ID']['input'];
  providedConnections?: InputMaybe<Scalars['Map']['input']>;
  providedInputs?: InputMaybe<Scalars['Map']['input']>;
  workflowUuid: Scalars['ID']['input'];
};


export type MutationUpdateAutomationProjectWorkflowArgs = {
  description?: InputMaybe<Scalars['String']['input']>;
  label: Scalars['String']['input'];
  workflowUuid: Scalars['ID']['input'];
};


export type MutationUpdateAutomationProjectWorkflowMultipleCopiesAllowedArgs = {
  multipleCopiesAllowed: Scalars['Boolean']['input'];
  workflowUuid: Scalars['ID']['input'];
};


export type MutationUpdateAutomationProjectWorkflowPermissionExpressionArgs = {
  permissionExpression?: InputMaybe<Scalars['String']['input']>;
  workflowUuid: Scalars['ID']['input'];
};


export type MutationUpdateAutomationProjectWorkflowReferencesAllowedArgs = {
  referencesAllowed: Scalars['Boolean']['input'];
  workflowUuid: Scalars['ID']['input'];
};


export type MutationUpdateCodeWorkflowSourceArgs = {
  content: Scalars['String']['input'];
  projectId: Scalars['ID']['input'];
};


export type MutationUpdateComponentOperationPolicyArgs = {
  componentName: Scalars['String']['input'];
  enabled: Scalars['Boolean']['input'];
  operationName: Scalars['String']['input'];
  operationType: ComponentPolicyOperationType;
};


export type MutationUpdateComponentPolicyArgs = {
  enabled: Scalars['Boolean']['input'];
  name: Scalars['String']['input'];
};


export type MutationUpdateComponentRuleSettingsArgs = {
  approvalExpiresInHours: Scalars['Int']['input'];
  observeMode: Scalars['Boolean']['input'];
  workspaceId?: InputMaybe<Scalars['ID']['input']>;
};


export type MutationUpdateConnectionCredentialsArgs = {
  input: UpdateConnectionCredentialsInput;
};


export type MutationUpdateCustomComponentSourceArgs = {
  content: Scalars['String']['input'];
  id: Scalars['ID']['input'];
};


export type MutationUpdateCustomRoleArgs = {
  id: Scalars['ID']['input'];
  input: UpdateCustomRoleInput;
};


export type MutationUpdateDataSyncArgs = {
  input: UpdateDataSyncInput;
};


export type MutationUpdateDataSyncElementArgs = {
  input: UpdateDataSyncElementInput;
};


export type MutationUpdateDataSyncTriggerArgs = {
  input: UpdateDataSyncTriggerInput;
};


export type MutationUpdateDataTableRowArgs = {
  input: UpdateRowInput;
};


export type MutationUpdateDataTableTagsArgs = {
  input: UpdateDataTableTagsInput;
};


export type MutationUpdateEmbeddedAiAutoMemoryArgs = {
  input: UpdateEmbeddedAiAutoMemoryInput;
};


export type MutationUpdateEmbeddedApiKeyArgs = {
  input: UpdateEmbeddedApiKeyInput;
};


export type MutationUpdateEmbeddedMcpComponentArgs = {
  id: Scalars['ID']['input'];
  input: EmbeddedMcpComponentWithToolsInput;
  integrationId?: InputMaybe<Scalars['ID']['input']>;
};


export type MutationUpdateEmbeddedMcpServerArgs = {
  id: Scalars['ID']['input'];
  input: EmbeddedMcpServerUpdateInput;
};


export type MutationUpdateEmbeddedMcpServerTagsArgs = {
  id: Scalars['ID']['input'];
  tags: Array<TagInput>;
};


export type MutationUpdateEmbeddedMcpServerUrlArgs = {
  id: Scalars['ID']['input'];
};


export type MutationUpdateEmbeddedMcpToolArgs = {
  id: Scalars['ID']['input'];
  input: McpToolInput;
};


export type MutationUpdateEmbeddedMcpToolEnabledArgs = {
  enabled: Scalars['Boolean']['input'];
  id: Scalars['ID']['input'];
};


export type MutationUpdateEmbeddedUserRoleArgs = {
  role: WorkspaceRole;
  userId: Scalars['ID']['input'];
};


export type MutationUpdateIdentityProviderArgs = {
  id: Scalars['ID']['input'];
  input: IdentityProviderInput;
};


export type MutationUpdateIntegrationCodeWorkflowSourceArgs = {
  content: Scalars['String']['input'];
  integrationId: Scalars['ID']['input'];
};


export type MutationUpdateIntegrationWorkflowPermissionExpressionArgs = {
  integrationWorkflowId: Scalars['ID']['input'];
  permissionExpression?: InputMaybe<Scalars['String']['input']>;
};


export type MutationUpdateKnowledgeBaseArgs = {
  id: Scalars['ID']['input'];
  knowledgeBase: KnowledgeBaseInput;
};


export type MutationUpdateKnowledgeBaseDocumentChunkArgs = {
  id: Scalars['ID']['input'];
  knowledgeBaseDocumentChunk: KnowledgeBaseDocumentChunkInput;
};


export type MutationUpdateKnowledgeBaseDocumentTagsArgs = {
  input: UpdateKnowledgeBaseDocumentTagsInput;
};


export type MutationUpdateKnowledgeBaseTagsArgs = {
  input: UpdateKnowledgeBaseTagsInput;
};


export type MutationUpdateManagementMcpToolAreaEnabledArgs = {
  area: ManagementMcpToolAreaId;
  enabled: Scalars['Boolean']['input'];
};


export type MutationUpdateManagementMcpToolEnabledArgs = {
  enabled: Scalars['Boolean']['input'];
  toolName: Scalars['String']['input'];
};


export type MutationUpdateManagementMcpToolSectionEnabledArgs = {
  enabled: Scalars['Boolean']['input'];
  section: ManagementMcpToolSectionId;
};


export type MutationUpdateMcpAutomationProjectConfigurationArgs = {
  id: Scalars['ID']['input'];
  input: UpdateMcpAutomationProjectConfigurationInput;
};


export type MutationUpdateMcpAutomationProjectConfigurationWorkflowEnabledArgs = {
  enabled: Scalars['Boolean']['input'];
  id: Scalars['ID']['input'];
};


export type MutationUpdateMcpAutomationProjectConfigurationWorkflowParametersArgs = {
  id: Scalars['ID']['input'];
  parameters: Scalars['Map']['input'];
};


export type MutationUpdateMcpComponentWithToolsArgs = {
  id: Scalars['ID']['input'];
  input: McpComponentWithToolsInput;
};


export type MutationUpdateMcpIntegrationInstanceConfigurationArgs = {
  id: Scalars['ID']['input'];
  input: UpdateMcpIntegrationInstanceConfigurationInput;
};


export type MutationUpdateMcpIntegrationInstanceConfigurationWorkflowArgs = {
  id: Scalars['ID']['input'];
  input: McpIntegrationInstanceConfigurationWorkflowUpdateInput;
};


export type MutationUpdateMcpProjectArgs = {
  id: Scalars['ID']['input'];
  input: UpdateMcpProjectInput;
};


export type MutationUpdateMcpProjectWorkflowArgs = {
  id: Scalars['ID']['input'];
  input: McpProjectWorkflowUpdateInput;
};


export type MutationUpdateMcpServerArgs = {
  id: Scalars['ID']['input'];
  input: McpServerUpdateInput;
};


export type MutationUpdateMcpServerTagsArgs = {
  id: Scalars['ID']['input'];
  tags: Array<TagInput>;
};


export type MutationUpdateMcpServerUrlArgs = {
  id: Scalars['ID']['input'];
};


export type MutationUpdateMcpToolArgs = {
  id: Scalars['ID']['input'];
  input: McpToolInput;
};


export type MutationUpdateOrganizationConnectionArgs = {
  connectionId: Scalars['ID']['input'];
  name: Scalars['String']['input'];
  tagIds?: InputMaybe<Array<Scalars['ID']['input']>>;
  version: Scalars['Int']['input'];
};


export type MutationUpdateTriggerSubscriptionWebhookUrlArgs = {
  environmentId: Scalars['ID']['input'];
  webhookUrl: Scalars['String']['input'];
};


export type MutationUpdateUserArgs = {
  login: Scalars['String']['input'];
  role: Scalars['String']['input'];
};


export type MutationUpdateWebSearchProviderArgs = {
  apiKey?: InputMaybe<Scalars['String']['input']>;
  baseUrl?: InputMaybe<Scalars['String']['input']>;
  environment: Scalars['ID']['input'];
  name: Scalars['String']['input'];
};


export type MutationUpdateWorkspaceApiKeyArgs = {
  apiKeyId: Scalars['ID']['input'];
  name: Scalars['String']['input'];
};


export type MutationUpdateWorkspaceMcpToolEnabledArgs = {
  enabled: Scalars['Boolean']['input'];
  id: Scalars['ID']['input'];
};


export type MutationUpdateWorkspaceUserRoleArgs = {
  role: WorkspaceRole;
  userId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type MutationUpgradeAutomationProjectConfigurationConnectedUsersArgs = {
  connectedUserIds: Array<Scalars['ID']['input']>;
  targetId: Scalars['ID']['input'];
  workflowInputs?: InputMaybe<Array<ConfigurationMoveWorkflowInputs>>;
};


export type MutationWithdrawAppNeedArgs = {
  appInstanceId: Scalars['ID']['input'];
  key: Scalars['String']['input'];
  kind: AppNeedKind;
  needHash: Scalars['String']['input'];
};

export type NodeValidationIssue = {
  __typename?: 'NodeValidationIssue';
  kind: WorkflowIssueKind;
  message: Scalars['String']['output'];
  nodeName: Scalars['String']['output'];
  propertyPath?: Maybe<Scalars['String']['output']>;
  severity: WorkflowIssueSeverity;
};

export type NullProperty = Property & {
  __typename?: 'NullProperty';
  advancedOption?: Maybe<Scalars['Boolean']['output']>;
  controlType: ControlType;
  description?: Maybe<Scalars['String']['output']>;
  displayCondition?: Maybe<Scalars['String']['output']>;
  expressionEnabled?: Maybe<Scalars['Boolean']['output']>;
  hidden?: Maybe<Scalars['Boolean']['output']>;
  label?: Maybe<Scalars['String']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  placeholder?: Maybe<Scalars['String']['output']>;
  required?: Maybe<Scalars['Boolean']['output']>;
  type: PropertyType;
};

export type NumberProperty = Property & {
  __typename?: 'NumberProperty';
  advancedOption?: Maybe<Scalars['Boolean']['output']>;
  controlType: ControlType;
  defaultValue?: Maybe<Scalars['Float']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  displayCondition?: Maybe<Scalars['String']['output']>;
  exampleValue?: Maybe<Scalars['Float']['output']>;
  expressionEnabled?: Maybe<Scalars['Boolean']['output']>;
  hidden?: Maybe<Scalars['Boolean']['output']>;
  label?: Maybe<Scalars['String']['output']>;
  maxValue?: Maybe<Scalars['Float']['output']>;
  minValue?: Maybe<Scalars['Float']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  options?: Maybe<Array<Option>>;
  optionsDataSource?: Maybe<OptionsDataSource>;
  placeholder?: Maybe<Scalars['String']['output']>;
  required?: Maybe<Scalars['Boolean']['output']>;
  type: PropertyType;
};

export type OAuth2ConsentClient = {
  __typename?: 'OAuth2ConsentClient';
  clientId: Scalars['String']['output'];
  clientName?: Maybe<Scalars['String']['output']>;
  redirectHosts: Array<Scalars['String']['output']>;
};

export type ObjectProperty = Property & {
  __typename?: 'ObjectProperty';
  additionalProperties?: Maybe<Array<Property>>;
  advancedOption?: Maybe<Scalars['Boolean']['output']>;
  controlType: ControlType;
  defaultValue?: Maybe<Scalars['Map']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  displayCondition?: Maybe<Scalars['String']['output']>;
  exampleValue?: Maybe<Scalars['Map']['output']>;
  expressionEnabled?: Maybe<Scalars['Boolean']['output']>;
  hidden?: Maybe<Scalars['Boolean']['output']>;
  label?: Maybe<Scalars['String']['output']>;
  multipleValues?: Maybe<Scalars['Boolean']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  options?: Maybe<Array<Option>>;
  optionsDataSource?: Maybe<OptionsDataSource>;
  placeholder?: Maybe<Scalars['String']['output']>;
  properties?: Maybe<Array<Property>>;
  required?: Maybe<Scalars['Boolean']['output']>;
  type: PropertyType;
};

export type Option = {
  __typename?: 'Option';
  description?: Maybe<Scalars['String']['output']>;
  label?: Maybe<Scalars['String']['output']>;
  value?: Maybe<Scalars['Any']['output']>;
};

export type OptionsDataSource = {
  __typename?: 'OptionsDataSource';
  optionsLookupDependsOn?: Maybe<Array<Scalars['String']['output']>>;
};

/** An organization-scoped connection visible to all members across all workspaces. */
export type OrganizationConnection = {
  __typename?: 'OrganizationConnection';
  componentName: Scalars['String']['output'];
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['String']['output']>;
  environmentId: Scalars['Int']['output'];
  id: Scalars['ID']['output'];
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  visibility: ResourceVisibility;
};

export type ParameterDefinitionInput = {
  description?: InputMaybe<Scalars['String']['input']>;
  example?: InputMaybe<Scalars['String']['input']>;
  location: ParameterLocation;
  name: Scalars['String']['input'];
  required?: InputMaybe<Scalars['Boolean']['input']>;
  type: ParameterType;
};

export enum ParameterLocation {
  Header = 'HEADER',
  Path = 'PATH',
  Query = 'QUERY'
}

export enum ParameterType {
  Array = 'ARRAY',
  Boolean = 'BOOLEAN',
  Integer = 'INTEGER',
  Number = 'NUMBER',
  Object = 'OBJECT',
  String = 'STRING'
}

export type PendingApproval = {
  __typename?: 'PendingApproval';
  createdDate?: Maybe<Scalars['String']['output']>;
  expiresAt?: Maybe<Scalars['String']['output']>;
  formUrl?: Maybe<Scalars['String']['output']>;
  jobId: Scalars['ID']['output'];
  workflowLabel: Scalars['String']['output'];
};

/**
 * The permission scopes one module contributed, so a role editor groups them under the module's heading
 * instead of presenting one undifferentiated list.
 */
export type PermissionScopeGroup = {
  __typename?: 'PermissionScopeGroup';
  /** The owning module, as a scope-style name (e.g. WORKSPACE, API_KEY) */
  name: Scalars['String']['output'];
  /** The module's scope names, in the order the module declares them */
  scopes: Array<Scalars['String']['output']>;
};

export enum PlatformType {
  Automation = 'AUTOMATION',
  Embedded = 'EMBEDDED'
}

export type PortalApp = {
  __typename?: 'PortalApp';
  categoryId?: Maybe<Scalars['ID']['output']>;
  categoryName?: Maybe<Scalars['String']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  favorite: Scalars['Boolean']['output'];
  hasIcon: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  instances: Array<PortalAppInstance>;
  lastUsedDate?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
};

export type PortalAppInstance = {
  __typename?: 'PortalAppInstance';
  id: Scalars['ID']['output'];
  lastUsedDate?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  url: Scalars['String']['output'];
  useCount: Scalars['Int']['output'];
  workspaceId: Scalars['ID']['output'];
  workspaceName: Scalars['String']['output'];
};

export type Project = {
  __typename?: 'Project';
  category?: Maybe<Category>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  tags?: Maybe<Array<Maybe<Tag>>>;
  visibility: ResourceVisibility;
};

export type ProjectDeployment = {
  __typename?: 'ProjectDeployment';
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['String']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  enabled: Scalars['Boolean']['output'];
  environment: Environment;
  id: Scalars['ID']['output'];
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  project: Project;
  projectDeploymentWorkflows: Array<ProjectDeploymentWorkflow>;
  projectId: Scalars['ID']['output'];
  projectVersion: Scalars['Int']['output'];
  tags?: Maybe<Array<Maybe<Tag>>>;
  version: Scalars['Int']['output'];
};

export type ProjectDeploymentSearchResult = SearchResult & {
  __typename?: 'ProjectDeploymentSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  projectName: Scalars['String']['output'];
  type: SearchAssetType;
};

export type ProjectDeploymentWorkflow = {
  __typename?: 'ProjectDeploymentWorkflow';
  connections: Array<ProjectDeploymentWorkflowConnection>;
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['String']['output']>;
  enabled: Scalars['Boolean']['output'];
  id: Scalars['ID']['output'];
  inputs?: Maybe<Scalars['Map']['output']>;
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  projectDeploymentId: Scalars['ID']['output'];
  projectWorkflow: ProjectWorkflow;
  staticWebhookUrl?: Maybe<Scalars['String']['output']>;
  version: Scalars['Int']['output'];
  workflowExecutionId?: Maybe<Scalars['String']['output']>;
  workflowId: Scalars['String']['output'];
};

export type ProjectDeploymentWorkflowConnection = {
  __typename?: 'ProjectDeploymentWorkflowConnection';
  connectionId?: Maybe<Scalars['ID']['output']>;
  workflowConnectionKey: Scalars['String']['output'];
  workflowNodeName: Scalars['String']['output'];
};

export type ProjectInfo = {
  __typename?: 'ProjectInfo';
  description?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
};

export type ProjectSearchResult = SearchResult & {
  __typename?: 'ProjectSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  /**
   * The project workflow to open for this project: the one with the lowest id in the project's current version.
   * Null when the project has no workflow.
   */
  projectWorkflowId?: Maybe<Scalars['ID']['output']>;
  type: SearchAssetType;
};

export type ProjectTemplate = {
  __typename?: 'ProjectTemplate';
  authorEmail?: Maybe<Scalars['String']['output']>;
  authorName?: Maybe<Scalars['String']['output']>;
  authorRole?: Maybe<Scalars['String']['output']>;
  authorSocialLinks: Array<Maybe<Scalars['String']['output']>>;
  categories: Array<Scalars['String']['output']>;
  components: Array<ComponentDefinitionTuple>;
  description?: Maybe<Scalars['String']['output']>;
  featured: Scalars['Boolean']['output'];
  id?: Maybe<Scalars['ID']['output']>;
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  project?: Maybe<ProjectInfo>;
  projectVersion?: Maybe<Scalars['Int']['output']>;
  publicUrl?: Maybe<Scalars['String']['output']>;
  workflows: Array<WorkflowInfo>;
};

export type ProjectWorkflow = {
  __typename?: 'ProjectWorkflow';
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  projectId: Scalars['ID']['output'];
  projectVersion: Scalars['Int']['output'];
  sseStreamResponse: Scalars['Boolean']['output'];
  uuid?: Maybe<Scalars['String']['output']>;
  version: Scalars['Int']['output'];
  workflow: Workflow;
  workflowId: Scalars['String']['output'];
};

/** Input for promoting a resource into another environment. */
export type PromoteToEnvironmentInput = {
  connectionMappings: Array<PromotionConnectionMappingInput>;
  expectedDestructiveChangesHash?: InputMaybe<Scalars['String']['input']>;
  parameters?: InputMaybe<Array<PromotionParameterInput>>;
  resourceType: PromotionResourceType;
  sourceEnvironmentId: Scalars['ID']['input'];
  sourceId: Scalars['ID']['input'];
  targetEnvironmentId: Scalars['ID']['input'];
};

/**
 * One asset promoting a resource creates, updates or deletes in the target environment, such as a project version
 * move or a data table column change. The optional detail describes the change, for example "v2 → v3" or
 * "STRING → INTEGER". A destructive change removes or irreversibly alters target data.
 */
export type PromotionChange = {
  __typename?: 'PromotionChange';
  assetType: Scalars['String']['output'];
  destructive: Scalars['Boolean']['output'];
  detail?: Maybe<Scalars['String']['output']>;
  key: Scalars['String']['output'];
  kind: PromotionChangeKind;
  name: Scalars['String']['output'];
  parentName?: Maybe<Scalars['String']['output']>;
};

/** The kinds of change promoting a resource applies to a single asset in the target environment. */
export enum PromotionChangeKind {
  Create = 'CREATE',
  Delete = 'DELETE',
  Update = 'UPDATE'
}

/** A connection in the target environment that a source connection can be rewired to. */
export type PromotionConnectionCandidate = {
  __typename?: 'PromotionConnectionCandidate';
  connectionId: Scalars['ID']['output'];
  name: Scalars['String']['output'];
};

/**
 * A connection referenced by the source resource being promoted, together with a suggestion for which connection in
 * the target environment it should be rewired to.
 */
export type PromotionConnectionMapping = {
  __typename?: 'PromotionConnectionMapping';
  componentName: Scalars['String']['output'];
  connectionVersion: Scalars['Int']['output'];
  /**
   * The distinct target connections the steps using the source connection have now. With more than one, omit the source
   * connection from the mappings of `promoteToEnvironment` to let every step keep its own.
   */
  existingTargetConnectionIds: Array<Scalars['ID']['output']>;
  sourceConnectionId: Scalars['ID']['output'];
  sourceConnectionName: Scalars['String']['output'];
  suggestedTargetConnectionId?: Maybe<Scalars['ID']['output']>;
  targetCandidates: Array<PromotionConnectionCandidate>;
  usedBy: Array<Scalars['String']['output']>;
};

/** An explicit source-connection-to-target-connection mapping supplied by the caller for `promoteToEnvironment`. */
export type PromotionConnectionMappingInput = {
  sourceConnectionId: Scalars['ID']['input'];
  targetConnectionId: Scalars['ID']['input'];
};

/**
 * A resource in the target environment that is not linked to the source being promoted but can be linked to it with
 * `linkEnvironmentPromotionTarget`, so that promoting the source updates it instead of creating a new one.
 */
export type PromotionLinkCandidate = {
  __typename?: 'PromotionLinkCandidate';
  name: Scalars['String']['output'];
  targetId: Scalars['ID']['output'];
};

/**
 * A resource-specific promotion parameter, such as the app version an app instance should be promoted with. Keys must
 * be unique within one request.
 */
export type PromotionParameterInput = {
  key: Scalars['String']['input'];
  value: Scalars['String']['input'];
};

/**
 * The kinds of environment-scoped automation and embedded resources that can be promoted from one environment to
 * another. Each promotion module adds its own values with extend enum.
 */
export enum PromotionResourceType {
  A2AServer = 'A2A_SERVER',
  ApiCollection = 'API_COLLECTION',
  AutomationConfiguration = 'AUTOMATION_CONFIGURATION',
  DataTable = 'DATA_TABLE',
  IntegrationInstanceConfiguration = 'INTEGRATION_INSTANCE_CONFIGURATION',
  KnowledgeBase = 'KNOWLEDGE_BASE',
  McpServer = 'MCP_SERVER',
  ProjectDeployment = 'PROJECT_DEPLOYMENT'
}

export type PropertiesDataSource = {
  __typename?: 'PropertiesDataSource';
  propertiesLookupDependsOn?: Maybe<Array<Scalars['String']['output']>>;
};

export type Property = {
  advancedOption?: Maybe<Scalars['Boolean']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  displayCondition?: Maybe<Scalars['String']['output']>;
  expressionEnabled?: Maybe<Scalars['Boolean']['output']>;
  hidden?: Maybe<Scalars['Boolean']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  required?: Maybe<Scalars['Boolean']['output']>;
  type: PropertyType;
};

export enum PropertyCopilotMode {
  Formula = 'FORMULA',
  Text = 'TEXT'
}

export enum PropertyType {
  Array = 'ARRAY',
  Boolean = 'BOOLEAN',
  Date = 'DATE',
  DateTime = 'DATE_TIME',
  DynamicProperties = 'DYNAMIC_PROPERTIES',
  FileEntry = 'FILE_ENTRY',
  Integer = 'INTEGER',
  Null = 'NULL',
  Number = 'NUMBER',
  Object = 'OBJECT',
  String = 'STRING',
  Task = 'TASK',
  Time = 'TIME'
}

export type ProvisionConnectedUserProjectWorkflowConnectionInput = {
  componentName: Scalars['String']['input'];
  connectionId: Scalars['ID']['input'];
};

export type ProvisionConnectedUserProjectWorkflowInput = {
  connections?: InputMaybe<Array<ProvisionConnectedUserProjectWorkflowConnectionInput>>;
  inputs?: InputMaybe<Scalars['Map']['input']>;
  workflowUuid: Scalars['ID']['input'];
};

export type ProvisionableConnectedUserMcpServer = {
  __typename?: 'ProvisionableConnectedUserMcpServer';
  coveredAutomationNames: Array<Scalars['String']['output']>;
  coveredComponentNames: Array<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  missingAutomationNames: Array<Scalars['String']['output']>;
  missingComponentNames: Array<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  provisioned: Scalars['Boolean']['output'];
};

export type ProvisionableConnectedUserProject = {
  __typename?: 'ProvisionableConnectedUserProject';
  assignedConfigurationId?: Maybe<Scalars['ID']['output']>;
  configurations: Array<ProvisionableConnectedUserProjectConfiguration>;
  name: Scalars['String']['output'];
  projectId: Scalars['ID']['output'];
  projectVersion: Scalars['Int']['output'];
  workflows: Array<ProvisionableConnectedUserProjectWorkflow>;
};

export type ProvisionableConnectedUserProjectConfiguration = {
  __typename?: 'ProvisionableConnectedUserProjectConfiguration';
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  projectVersion: Scalars['Int']['output'];
  selfServe: Scalars['Boolean']['output'];
  workflows: Array<ProvisionableConnectedUserProjectWorkflow>;
};

export type ProvisionableConnectedUserProjectWorkflow = {
  __typename?: 'ProvisionableConnectedUserProjectWorkflow';
  components: Array<ProvisionableConnectedUserProjectWorkflowComponent>;
  dangling: Scalars['Boolean']['output'];
  inputs: Array<ProvisionableConnectedUserProjectWorkflowInputDefinition>;
  label?: Maybe<Scalars['String']['output']>;
  provisioned: Scalars['Boolean']['output'];
  workflowUuid: Scalars['ID']['output'];
};

export type ProvisionableConnectedUserProjectWorkflowComponent = {
  __typename?: 'ProvisionableConnectedUserProjectWorkflowComponent';
  icon?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  title?: Maybe<Scalars['String']['output']>;
};

export type ProvisionableConnectedUserProjectWorkflowInputDefinition = {
  __typename?: 'ProvisionableConnectedUserProjectWorkflowInputDefinition';
  label?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  required: Scalars['Boolean']['output'];
  type?: Maybe<Scalars['String']['output']>;
};

export type Query = {
  __typename?: 'Query';
  _placeholder?: Maybe<Scalars['Boolean']['output']>;
  a2aEligibleProjectVersionWorkflows: Array<ProjectWorkflow>;
  a2aProjectWorkflowsByA2aProjectId?: Maybe<Array<Maybe<A2aProjectWorkflow>>>;
  a2aProjects?: Maybe<Array<Maybe<A2aProject>>>;
  a2aProjectsByServerId?: Maybe<Array<Maybe<A2aProject>>>;
  a2aServerTags?: Maybe<Array<Maybe<Tag>>>;
  a2aServers?: Maybe<Array<Maybe<A2aServer>>>;
  actionDefinition: ActionDefinition;
  actionDefinitions: Array<ActionDefinition>;
  adminApiKeys?: Maybe<Array<Maybe<ApiKey>>>;
  /** Get workflows that would be affected by reassigning a user's connections. (admin only) */
  affectedWorkflows: Array<AffectedWorkflow>;
  aiAgent?: Maybe<AiAgent>;
  aiAgentChannelDefinitions: Array<AiAgentChannelDefinition>;
  aiAgentDeployments: Array<AiAgentDeployment>;
  aiAgentEvalResult?: Maybe<AiAgentEvalResult>;
  aiAgentEvalResultTranscript?: Maybe<Scalars['String']['output']>;
  aiAgentEvalRun?: Maybe<AiAgentEvalRun>;
  aiAgentEvalRuns: Array<AiAgentEvalRun>;
  aiAgentEvalTest?: Maybe<AiAgentEvalTest>;
  aiAgentEvalTests: Array<AiAgentEvalTest>;
  aiAgentJudges: Array<AiAgentJudge>;
  aiAgentMcpClientTools: Array<McpClientTool>;
  aiAgentVersions: Array<AiAgentVersion>;
  aiAgents: Array<AiAgent>;
  /**
   * Lists memories in the workspace, scoped to the supplied environment so DEVELOPMENT preferences do not bleed
   * into PRODUCTION sessions and vice versa. Ordered by updatedAt DESC.
   *
   * Omitting principal is the All scope: every owner the caller may address — their own USER memories (every
   * user's for ROLE_ADMIN) and every PROJECT_DEPLOYMENT memory in the workspace, except deployments of embedded connected-user projects. Note this is
   * the OPPOSITE default to aiAutoMemory and the mutations, where omitting it means the signed-in user — there the
   * principal decides authorization for one row rather than the breadth of a listing.
   * For a non-admin, a USER principal other than the caller returns an empty list rather than an error, so ids stay unenumerable.
   * Requesting INTEGRATION_INSTANCE is rejected with BAD_REQUEST — those rows are not workspace-isolated.
   */
  aiAutoMemories: Array<AiAutoMemory>;
  /**
   * Returns a single memory by id, resolved within the supplied environment and verified against the resolved
   * principal. Returns null when missing, in another environment, or not addressable by the caller — the same
   * shape on every one of those so a probe cannot enumerate ids across workspaces or environments. Requesting
   * INTEGRATION_INSTANCE is rejected with BAD_REQUEST.
   */
  aiAutoMemory?: Maybe<AiAutoMemory>;
  /**
   * The owners that actually hold memory in this workspace and environment, for the Memories page's owner picker.
   * Applies the same per-principal rules as the read operations: the caller's own USER entry (every USER entry
   * for ROLE_ADMIN), every
   * PROJECT_DEPLOYMENT entry except deployments of embedded connected-user projects, and never INTEGRATION_INSTANCE.
   *
   * environment, here and in every operation, is the Environment ordinal (0 DEVELOPMENT, 1 STAGING, 2 PRODUCTION).
   */
  aiAutoMemoryPrincipals: Array<AiAutoMemoryPrincipal>;
  aiDefaultModel?: Maybe<AiDefaultModel>;
  /**
   * Returns the run id of the chat's turn that is in flight on any server, or null when none is. A chat the caller
   * may not view is reported as not found.
   */
  aiHubChatActiveRunId?: Maybe<Scalars['String']['output']>;
  /**
   * Returns the artifact log for a chat, ordered newest-first. A chat the caller may not view is reported as
   * not found.
   */
  aiHubChatArtifactsByAiHubChat: Array<AiHubChatArtifact>;
  /** Returns the message history for a chat. A chat the caller may not view is reported as not found. */
  aiHubChatMessages: Array<AiHubChatMessage>;
  /**
   * Lists the caller's chats in the given workspace, scoped to the supplied environment, filtered by
   * lifecycle status (default {@code ACTIVE}).
   */
  aiHubChats: Array<AiHubChat>;
  /**
   * Returns what the caller switched off in all their chats of the workspace and, when {@code threadId} is given, what
   * they switched off in that chat only. The chat need not exist yet.
   */
  aiHubDisabledTools: Array<AiHubDisabledTool>;
  /**
   * Returns the ids of the caller's active chats in the given workspace and environment whose turn is in flight on any
   * server.
   */
  aiHubRunningChatIds: Array<Scalars['ID']['output']>;
  aiHubToolApprovalDefaultToolNames: Array<Scalars['String']['output']>;
  aiHubToolApprovalRules: Array<AiHubToolApprovalRule>;
  aiHubToolApprovals: Array<AiHubToolApproval>;
  aiProviderCatalog: Array<AiProviderCatalogItem>;
  aiSkill: AiSkill;
  aiSkillFileContent: Scalars['String']['output'];
  aiSkillFilePaths: Array<Scalars['String']['output']>;
  aiSkillTags: Array<Tag>;
  aiSkills: Array<AiSkill>;
  apiConnector?: Maybe<ApiConnector>;
  apiConnectors: Array<ApiConnector>;
  apiKey?: Maybe<ApiKey>;
  apiKeys?: Maybe<Array<Maybe<ApiKey>>>;
  app: App;
  appAgents: Array<AppAgent>;
  appApiCollections: Array<AppApiCollectionBinding>;
  appBindableAgents: Array<AppBindableAgent>;
  appBindableApiCollections: Array<AppBindableApiCollection>;
  appBindableConnections: Array<AppBindableConnection>;
  appBindableWorkflows: Array<AppBindableWorkflow>;
  appBindings: Array<AppBinding>;
  appCategories: Array<Category>;
  appComponentOperations: AppComponentOperations;
  appConfirmedNeeds: AppConfirmedNeeds;
  appDataTables: Array<AppDataTableBinding>;
  appDraft: AppDraft;
  appInstance: AppInstance;
  appInstanceAgents: Array<AppAgent>;
  appInstanceGrants: Array<Scalars['Long']['output']>;
  appMissingNeeds: Array<AppMissingNeed>;
  appPreview: AppPreview;
  appReleases: Array<AppDeployment>;
  appTags: Array<Tag>;
  appUserAuthAvailable: Scalars['Boolean']['output'];
  appVersions: Array<AppVersion>;
  appWorkflows: Array<AppWorkflowBinding>;
  approvalTask?: Maybe<ApprovalTask>;
  approvalTasks?: Maybe<Array<Maybe<ApprovalTask>>>;
  approvalTasksByIds?: Maybe<Array<Maybe<ApprovalTask>>>;
  apps: Array<App>;
  appsLeavingDraftCount: Scalars['Int']['output'];
  assetFile?: Maybe<AssetFile>;
  assetFileTags: Array<Tag>;
  assetFileTextContent?: Maybe<Scalars['String']['output']>;
  assetFileVersions: Array<AssetFileVersion>;
  assetFiles: Array<AssetFile>;
  auditEventTypes: Array<Scalars['String']['output']>;
  auditEvents: AuditEventPageType;
  authorities: Array<Scalars['String']['output']>;
  automationGettingStarted: AutomationGettingStarted;
  automationGettingStartedCompleted: Scalars['Boolean']['output'];
  automationProjectCategories: Array<AutomationProjectCategory>;
  automationProjectCodeWorkflowSource: AutomationProjectCodeWorkflowSource;
  automationProjectConfigurationConnectedUsers: Array<AutomationProjectConfigurationConnectedUser>;
  automationProjectConfigurationDeleteImpact: AutomationProjectConfigurationDeleteImpact;
  automationProjectConfigurationMoveImpact: AutomationProjectConfigurationMoveImpact;
  automationProjectConfigurationUpgradeImpact: AutomationProjectConfigurationMoveImpact;
  automationProjectConfigurationVersionImpact: AutomationProjectConfigurationVersionImpact;
  automationProjectConfigurationWorkflowInputOptions: Array<AutomationProjectConfigurationInputOption>;
  automationProjectConfigurationWorkflowProvidableValues: AutomationProjectConfigurationWorkflowProvidableValues;
  automationProjectConfigurations: Array<AutomationProjectConfiguration>;
  automationProjectTags: Array<AutomationProjectTag>;
  automationProjectVersionWorkflowChange: VersionWorkflowChange;
  automationProjectVersionWorkflowChanges: VersionWorkflowChanges;
  automationProjectVersionWorkflows: Array<AutomationProjectVersionWorkflow>;
  automationProjectVersions: Array<AutomationProjectVersion>;
  automationProjectWorkflowInputOptions: Array<AutomationProjectConfigurationInputOption>;
  automationProjectWorkflowProvidableValues: AutomationProjectConfigurationWorkflowProvidableValues;
  automationProjects: Array<AutomationProject>;
  automationSearch: Array<SearchResult>;
  /**
   * The built-in workspace roles and every scope each grants, least privileged first. Requires
   * authentication: like the scope catalogue, this is static metadata about what the server was built
   * with, identical for every tenant.
   */
  builtInRoles: Array<BuiltInRole>;
  byteChefAppBuilderState: ByteChefAppBuilderState;
  byteChefAppPlanNames: ByteChefAppPlanNames;
  byteChefAppPlanReview: ByteChefAppPlanReview;
  byteChefAppPublishSource: ByteChefAppPublishSource;
  byteChefAppSourceDiff?: Maybe<ByteChefAppSourceDiff>;
  byteChefApps: Array<ByteChefAppSummary>;
  clusterElementComponentConnections: Array<ComponentConnection>;
  clusterElementDefinition: ClusterElementDefinition;
  clusterElementDefinitions: Array<ClusterElementDefinition>;
  clusterElementDynamicProperties: Array<Property>;
  clusterElementMissingRequiredProperties: Array<Scalars['String']['output']>;
  clusterElementOptions: Array<Option>;
  clusterElementScriptInput?: Maybe<Scalars['Map']['output']>;
  codeWorkflowSource: Scalars['String']['output'];
  componentDefinition: ComponentDefinition;
  componentDefinitionSearch: Array<ComponentDefinition>;
  componentDefinitionVersions: Array<ComponentDefinition>;
  componentDefinitions: Array<ComponentDefinition>;
  /** Lists the disabled operations of a component (deny-list rows only). Admin-only. */
  componentOperationPolicies: Array<ComponentOperationPolicy>;
  /**
   * Lists a page of the registry components, sorted by title, with their tenant-wide visibility flag. The search matches
   * the title or the name. A page holds at most 100 components. Components with no policy row are reported enabled.
   * Admin-only.
   */
  componentPolicies: ComponentPolicyPage;
  componentPropertyDisplayConditions: Scalars['Map']['output'];
  /**
   * Rule settings for the given workspace: its own override if it has one, else the tenant default. A null
   * workspaceId asks for the tenant default directly. Admin-only.
   */
  componentRuleSettings: ComponentRuleSettings;
  /**
   * Lists configured component rules. Omit componentName to list every rule in the tenant, which is what the flat
   * Rules list renders. Omit workspaceId, or pass null, to list every rule regardless of the workspace it governs;
   * passing a workspaceId narrows to that workspace's own rules plus the tenant-wide ones. Admin-only.
   */
  componentRules: Array<ComponentRule>;
  connectedUser?: Maybe<ConnectedUser>;
  connectedUserCatalogWorkflowCopies: Array<ConnectedUserCatalogWorkflowCopy>;
  connectedUserCodeWorkflowReferences: Array<ConnectedUserCodeWorkflowReference>;
  connectedUserMcpServers: Array<ConnectedUserMcpServer>;
  connectedUserProjectWorkflowReferenceValues: ConnectedUserProjectWorkflowReferenceValues;
  connectedUserProjects: Array<ConnectedUserProject>;
  connectedUserTriggerSubscriptions: Array<TriggerSubscription>;
  connectedUsers?: Maybe<ConnectedUserPage>;
  connectionComponentDefinition: ComponentDefinition;
  connectionDefinition: ConnectionDefinition;
  connectionDefinitions: Array<ConnectionDefinition>;
  /** The users a private connection has been granted to. Owner or admin only — an ordinary viewer of a shared connection must not learn who else it was handed to. (EE only) */
  connectionGrants: Array<Scalars['Long']['output']>;
  /** The workflows that use a connection, through a deployment or through the workflow editor. */
  connectionWorkflows: Array<ConnectionWorkflow>;
  customComponent?: Maybe<CustomComponent>;
  customComponentDefinition?: Maybe<CustomComponentDefinition>;
  customComponentSource: Scalars['String']['output'];
  customComponents: Array<CustomComponent>;
  /**
   * List every custom role in the tenant. Roles are tenant-global: defined once, assignable in any
   * workspace. Pass a workspaceId to read as that workspace's member manager (requires the
   * WORKSPACE_MEMBER_MANAGE scope there — the id is authorization context, not a filter), or omit it
   * for the tenant-admin management view.
   */
  customRoles: Array<CustomRole>;
  dataSync?: Maybe<DataSync>;
  dataSyncDeployments: Array<DataSyncDeployment>;
  dataSyncVersions: Array<DataSyncVersion>;
  dataSyncs: Array<DataSync>;
  dataTableFileStorageUsage: DataTableStorageUsage;
  dataTableLinkOptions: Array<DataTableLinkOption>;
  dataTableRows: Array<DataTableRow>;
  dataTableRowsPage: DataTableRowPage;
  dataTableStorageUsage: DataTableStorageUsage;
  dataTableTags: Array<Tag>;
  dataTableTagsByTable: Array<DataTableTagsEntry>;
  dataTableWebhooks: Array<DataTableWebhook>;
  dataTables: Array<DataTable>;
  editorJobFileLogs: LogPage;
  editorJobFileLogsExist: Scalars['Boolean']['output'];
  editorTaskExecutionFileLogs: Array<LogEntry>;
  /**
   * Lists the memories of every Embedded integration instance and automation deployment in the environment (the Environment ordinal: 0
   * DEVELOPMENT, 1 STAGING, 2 PRODUCTION). connectedUserId narrows the list. Admin only.
   */
  embeddedAiAutoMemories: Array<EmbeddedAiAutoMemory>;
  /** The connected users holding at least one memory in the environment. Admin only. */
  embeddedAiAutoMemoryConnectedUsers: Array<EmbeddedAiAutoMemoryConnectedUser>;
  embeddedApiKey?: Maybe<ApiKey>;
  embeddedApiKeys?: Maybe<Array<Maybe<ApiKey>>>;
  embeddedGettingStarted: EmbeddedGettingStarted;
  embeddedGettingStartedCompleted: Scalars['Boolean']['output'];
  embeddedMcpComponentsByServerId?: Maybe<Array<Maybe<McpComponent>>>;
  embeddedMcpServerTags?: Maybe<Array<Maybe<Tag>>>;
  embeddedMcpServers?: Maybe<Array<Maybe<McpServer>>>;
  embeddedMcpToolsByComponentId?: Maybe<Array<Maybe<McpTool>>>;
  embeddedSearch: Array<EmbeddedSearchResult>;
  /** List the embedded members of the tenant. Requires the embedded member view scope. */
  embeddedUsers: Array<EmbeddedUser>;
  endpointDiscoveryStatus?: Maybe<EndpointDiscoveryResult>;
  /**
   * Preview what promoting a resource into another environment will do (create vs. update, the changes to its assets,
   * suggested connection re-bindings, warnings).
   */
  environmentPromotionPreview: EnvironmentPromotionPreview;
  environments?: Maybe<Array<Maybe<Environment>>>;
  evaluatorFunctionDefinition: EvaluatorFunctionDefinition;
  evaluatorFunctionDefinitions: Array<EvaluatorFunctionDefinition>;
  exportAiAgent: Scalars['String']['output'];
  exportDataTableCsv: Scalars['String']['output'];
  externalInvocationLogs: ExternalInvocationLogPageType;
  generationJobStatus?: Maybe<GenerationJobStatus>;
  identityProvider?: Maybe<IdentityProviderType>;
  identityProviders: Array<Maybe<IdentityProviderType>>;
  integrationCodeWorkflowSource: Scalars['String']['output'];
  integrationConnectionWorkflows: Array<IntegrationConnectionWorkflow>;
  integrationVersionWorkflowChange: VersionWorkflowChange;
  integrationVersionWorkflowChanges: VersionWorkflowChanges;
  integrationWorkflows: Array<IntegrationWorkflow>;
  integrationWorkflowsByIntegrationId: Array<IntegrationWorkflow>;
  jobFileLogs: LogPage;
  jobFileLogsExist: Scalars['Boolean']['output'];
  knowledgeBase?: Maybe<KnowledgeBase>;
  knowledgeBaseDocument?: Maybe<KnowledgeBaseDocument>;
  knowledgeBaseDocumentChunks?: Maybe<Array<Maybe<KnowledgeBaseDocumentChunk>>>;
  knowledgeBaseDocumentStatus?: Maybe<DocumentStatusUpdate>;
  knowledgeBaseDocumentTags?: Maybe<Array<Scalars['String']['output']>>;
  knowledgeBaseDocumentTagsByDocument?: Maybe<Array<KnowledgeBaseDocumentTagsEntry>>;
  knowledgeBaseEmbeddingActive: Scalars['Boolean']['output'];
  knowledgeBaseStorageUsage: KnowledgeBaseStorageUsage;
  knowledgeBaseTags?: Maybe<Array<Tag>>;
  knowledgeBaseTagsByKnowledgeBase?: Maybe<Array<KnowledgeBaseTagsEntry>>;
  knowledgeBases?: Maybe<Array<Maybe<KnowledgeBase>>>;
  managementMcpServerCanonicalUrl: Scalars['String']['output'];
  managementMcpServerUrl?: Maybe<Scalars['String']['output']>;
  managementMcpToolSections: Array<ManagementMcpToolSection>;
  mcpAutomationProjectConfigurationToolWorkflowUuids: Array<Scalars['String']['output']>;
  mcpAutomationProjectConfigurationWorkflowProperties?: Maybe<Array<Maybe<Property>>>;
  mcpAutomationProjectConfigurationsByServerId: Array<McpAutomationProjectConfiguration>;
  mcpComponent?: Maybe<McpComponent>;
  mcpComponentDefinitions: Array<ComponentDefinition>;
  mcpComponentIntegrations: Array<Integration>;
  mcpComponents?: Maybe<Array<Maybe<McpComponent>>>;
  mcpComponentsByServerId?: Maybe<Array<Maybe<McpComponent>>>;
  mcpIntegrationInstanceConfiguration?: Maybe<McpIntegrationInstanceConfiguration>;
  mcpIntegrationInstanceConfigurationWorkflow?: Maybe<McpIntegrationInstanceConfigurationWorkflow>;
  mcpIntegrationInstanceConfigurationWorkflowProperties?: Maybe<Array<Maybe<Property>>>;
  mcpIntegrationInstanceConfigurationWorkflows?: Maybe<Array<Maybe<McpIntegrationInstanceConfigurationWorkflow>>>;
  mcpIntegrationInstanceConfigurationWorkflowsByMcpIntegrationInstanceConfigurationId?: Maybe<Array<Maybe<McpIntegrationInstanceConfigurationWorkflow>>>;
  mcpIntegrationInstanceConfigurations?: Maybe<Array<Maybe<McpIntegrationInstanceConfiguration>>>;
  mcpIntegrationInstanceConfigurationsByServerId?: Maybe<Array<Maybe<McpIntegrationInstanceConfiguration>>>;
  mcpProject?: Maybe<McpProject>;
  mcpProjectWorkflow?: Maybe<McpProjectWorkflow>;
  mcpProjectWorkflowProperties?: Maybe<Array<Maybe<Property>>>;
  mcpProjectWorkflowsByMcpProjectId?: Maybe<Array<Maybe<McpProjectWorkflow>>>;
  mcpProjects?: Maybe<Array<Maybe<McpProject>>>;
  mcpProjectsByServerId?: Maybe<Array<Maybe<McpProject>>>;
  mcpServer?: Maybe<McpServer>;
  mcpServerCatalog: Array<McpServerCatalogEntry>;
  mcpServerMcpClientTools: Array<McpClientTool>;
  mcpTool?: Maybe<McpTool>;
  mcpTools?: Maybe<Array<Maybe<McpTool>>>;
  mcpToolsByComponentId?: Maybe<Array<Maybe<McpTool>>>;
  /**
   * Returns the embedded scope names the current user holds. With `environment`, only the scopes held in that
   * environment. Without it, the scopes held in at least one environment.
   */
  myEmbeddedScopes: Array<Scalars['String']['output']>;
  /** Returns the workspace role name for the current user in the given workspace */
  myWorkspaceRole?: Maybe<Scalars['String']['output']>;
  /**
   * Returns the permission scope names the current user has in the given workspace. With `environment`, only the
   * scopes the user holds in that environment, and none when they hold no role there. Without it, the scopes held
   * in any environment.
   */
  myWorkspaceScopes: Array<Scalars['String']['output']>;
  oauth2ConsentClient?: Maybe<OAuth2ConsentClient>;
  /** Get all organization-level connections, optionally filtered by environment. (admin only, EE only) */
  organizationConnections: Array<OrganizationConnection>;
  pendingApprovals?: Maybe<Array<Maybe<PendingApproval>>>;
  /**
   * Every permission scope the server recognises, grouped by the module that owns it, for composing a
   * role. Requires authentication: this is static metadata about what the server was built with,
   * identical for every tenant.
   */
  permissionScopeGroups: Array<PermissionScopeGroup>;
  portalApps: Array<PortalApp>;
  preBuiltProjectTemplates: Array<ProjectTemplate>;
  preBuiltWorkflowTemplates: Array<WorkflowTemplate>;
  project?: Maybe<Project>;
  projectAppPublishReview: Array<AppPublishReview>;
  projectApps: Array<App>;
  projectDeploymentApps: Array<AppInstance>;
  projectDeploymentWorkflow?: Maybe<ProjectDeploymentWorkflow>;
  /** The users a private project has been granted to. Owner or admin only; an ordinary viewer of a shared project must not learn who else it was handed to. (EE only) */
  projectGrants: Array<Scalars['Long']['output']>;
  projectTemplate?: Maybe<ProjectTemplate>;
  projectVersionWorkflowChange: VersionWorkflowChange;
  projectVersionWorkflowChanges: VersionWorkflowChanges;
  projects?: Maybe<Array<Maybe<Project>>>;
  provisionableConnectedUserMcpServers: Array<ProvisionableConnectedUserMcpServer>;
  provisionableConnectedUserProjects: Array<ProvisionableConnectedUserProject>;
  registeredClientGrants?: Maybe<Array<Maybe<RegisteredClientGrant>>>;
  registeredClients?: Maybe<Array<Maybe<RegisteredClient>>>;
  searchKnowledgeBase?: Maybe<Array<Maybe<KnowledgeBaseDocumentChunk>>>;
  sharedProject?: Maybe<SharedProject>;
  sharedWorkflow?: Maybe<SharedWorkflow>;
  taskDispatcherDefinition: TaskDispatcherDefinition;
  taskDispatcherDefinitionVersions: Array<TaskDispatcherDefinition>;
  taskDispatcherDefinitions: Array<TaskDispatcherDefinition>;
  taskExecutionFileLogs: Array<LogEntry>;
  toolEligibleAutomationProjectConfigurationWorkflowProperties?: Maybe<Array<Maybe<Property>>>;
  toolEligibleIntegrationInstanceConfigurationWorkflowProperties?: Maybe<Array<Maybe<Property>>>;
  toolEligibleIntegrationInstanceConfigurationWorkflows: Array<IntegrationWorkflow>;
  toolEligibleIntegrationVersionWorkflows: Array<IntegrationWorkflow>;
  toolEligibleProjectVersionWorkflows: Array<ProjectWorkflow>;
  toolEligibleWorkflowProperties?: Maybe<Array<Maybe<Property>>>;
  triggerDefinition: TriggerDefinition;
  triggerDefinitions: Array<TriggerDefinition>;
  triggerExecutionFileLogs: LogPage;
  triggerExecutionFileLogsExist: Scalars['Boolean']['output'];
  triggerSubscriptionComponentNames: Array<Scalars['String']['output']>;
  triggerSubscriptionWebhookSettings: TriggerSubscriptionWebhookSettings;
  triggerSubscriptions: ConnectedUserTriggerSubscriptionPage;
  unifiedApiComponentDefinitions: Array<ComponentDefinition>;
  /** Get all connections owned by a user within a workspace, with metadata about how many workflows depend on each. (admin only) */
  unresolvedConnections: Array<ConnectionReassignmentItem>;
  user?: Maybe<AdminUser>;
  users?: Maybe<AdminUserPage>;
  validateWorkflow: WorkflowValidationResult;
  validateWorkflowById: WorkflowValidationResult;
  webSearchProviders: Array<WebSearchProvider>;
  workflowNodeComponentConnections: Array<ComponentConnection>;
  workflowNodeMcpClientTools: Array<McpClientTool>;
  workflowNodeMissingRequiredProperties: Array<Scalars['String']['output']>;
  workflowNodeScriptInput?: Maybe<Scalars['Map']['output']>;
  workflowTemplate?: Maybe<WorkflowTemplate>;
  workspaceApiKeys: Array<ApiKey>;
  workspaceAppAgents: Array<AppWorkspaceAgent>;
  workspaceChatAgents: Array<ChatAgent>;
  workspaceChatWorkflows: Array<ChatWorkflow>;
  workspaceExternalInvocationLogs: ExternalInvocationLogPageType;
  workspaceMcpServerTags?: Maybe<Array<Maybe<Tag>>>;
  workspaceMcpServers?: Maybe<Array<Maybe<McpServer>>>;
  workspaceProjectDeployments: Array<ProjectDeployment>;
  /** List all users of a workspace. Requires the WORKSPACE_VIEW scope. */
  workspaceUsers: Array<WorkspaceUser>;
};


export type QueryA2aEligibleProjectVersionWorkflowsArgs = {
  projectId: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
};


export type QueryA2aProjectWorkflowsByA2aProjectIdArgs = {
  a2aProjectId: Scalars['ID']['input'];
};


export type QueryA2aProjectsArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryA2aProjectsByServerIdArgs = {
  a2aServerId: Scalars['ID']['input'];
};


export type QueryA2aServerTagsArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryA2aServersArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryActionDefinitionArgs = {
  actionName: Scalars['String']['input'];
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
};


export type QueryActionDefinitionsArgs = {
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
};


export type QueryAffectedWorkflowsArgs = {
  userLogin: Scalars['String']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryAiAgentArgs = {
  id: Scalars['ID']['input'];
};


export type QueryAiAgentDeploymentsArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryAiAgentEvalResultArgs = {
  id: Scalars['ID']['input'];
};


export type QueryAiAgentEvalResultTranscriptArgs = {
  id: Scalars['ID']['input'];
};


export type QueryAiAgentEvalRunArgs = {
  id: Scalars['ID']['input'];
};


export type QueryAiAgentEvalRunsArgs = {
  agentEvalTestId: Scalars['ID']['input'];
  limit?: InputMaybe<Scalars['Int']['input']>;
  offset?: InputMaybe<Scalars['Int']['input']>;
};


export type QueryAiAgentEvalTestArgs = {
  id: Scalars['ID']['input'];
};


export type QueryAiAgentEvalTestsArgs = {
  workflowId: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};


export type QueryAiAgentJudgesArgs = {
  workflowId: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};


export type QueryAiAgentMcpClientToolsArgs = {
  agentId: Scalars['ID']['input'];
  connectionId: Scalars['ID']['input'];
};


export type QueryAiAgentVersionsArgs = {
  id: Scalars['ID']['input'];
};


export type QueryAiAgentsArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryAiAutoMemoriesArgs = {
  environment: Scalars['Int']['input'];
  principal?: InputMaybe<AiAutoMemoryPrincipalInput>;
  workspaceId: Scalars['ID']['input'];
};


export type QueryAiAutoMemoryArgs = {
  environment: Scalars['Int']['input'];
  id: Scalars['ID']['input'];
  principal?: InputMaybe<AiAutoMemoryPrincipalInput>;
  workspaceId: Scalars['ID']['input'];
};


export type QueryAiAutoMemoryPrincipalsArgs = {
  environment: Scalars['Int']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryAiDefaultModelArgs = {
  environment: Scalars['ID']['input'];
};


export type QueryAiHubChatActiveRunIdArgs = {
  id: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryAiHubChatArtifactsByAiHubChatArgs = {
  id: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryAiHubChatMessagesArgs = {
  id: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryAiHubChatsArgs = {
  environment: Scalars['Int']['input'];
  status?: InputMaybe<AiHubChatStatus>;
  workspaceId: Scalars['ID']['input'];
};


export type QueryAiHubDisabledToolsArgs = {
  threadId?: InputMaybe<Scalars['String']['input']>;
  workspaceId: Scalars['ID']['input'];
};


export type QueryAiHubRunningChatIdsArgs = {
  environment: Scalars['Int']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryAiHubToolApprovalRulesArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryAiHubToolApprovalsArgs = {
  chatId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryAiProviderCatalogArgs = {
  environment: Scalars['ID']['input'];
};


export type QueryAiSkillArgs = {
  id: Scalars['ID']['input'];
};


export type QueryAiSkillFileContentArgs = {
  id: Scalars['ID']['input'];
  path: Scalars['String']['input'];
};


export type QueryAiSkillFilePathsArgs = {
  id: Scalars['ID']['input'];
};


export type QueryApiConnectorArgs = {
  id: Scalars['ID']['input'];
};


export type QueryApiKeyArgs = {
  id: Scalars['ID']['input'];
};


export type QueryApiKeysArgs = {
  environmentId: Scalars['ID']['input'];
  type: PlatformType;
};


export type QueryAppArgs = {
  id: Scalars['ID']['input'];
};


export type QueryAppAgentsArgs = {
  agents?: InputMaybe<Array<AppAgentNeedInput>>;
  appId: Scalars['ID']['input'];
};


export type QueryAppApiCollectionsArgs = {
  appInstanceId: Scalars['ID']['input'];
};


export type QueryAppBindableAgentsArgs = {
  appInstanceId: Scalars['ID']['input'];
};


export type QueryAppBindableApiCollectionsArgs = {
  appInstanceId: Scalars['ID']['input'];
};


export type QueryAppBindableConnectionsArgs = {
  appInstanceId: Scalars['ID']['input'];
};


export type QueryAppBindableWorkflowsArgs = {
  appInstanceId: Scalars['ID']['input'];
};


export type QueryAppBindingsArgs = {
  appInstanceId: Scalars['ID']['input'];
};


export type QueryAppCategoriesArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryAppComponentOperationsArgs = {
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
};


export type QueryAppConfirmedNeedsArgs = {
  appInstanceId: Scalars['ID']['input'];
};


export type QueryAppDataTablesArgs = {
  appInstanceId: Scalars['ID']['input'];
};


export type QueryAppDraftArgs = {
  appId: Scalars['ID']['input'];
};


export type QueryAppInstanceArgs = {
  id: Scalars['ID']['input'];
};


export type QueryAppInstanceAgentsArgs = {
  appInstanceId: Scalars['ID']['input'];
  choices?: InputMaybe<AppNeedChoicesInput>;
  projectVersion?: InputMaybe<Scalars['Int']['input']>;
};


export type QueryAppInstanceGrantsArgs = {
  appInstanceId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryAppMissingNeedsArgs = {
  appInstanceId: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
};


export type QueryAppPreviewArgs = {
  appId: Scalars['ID']['input'];
};


export type QueryAppReleasesArgs = {
  appInstanceId: Scalars['ID']['input'];
  limit?: InputMaybe<Scalars['Int']['input']>;
};


export type QueryAppTagsArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryAppUserAuthAvailableArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryAppVersionsArgs = {
  appId: Scalars['ID']['input'];
};


export type QueryAppWorkflowsArgs = {
  appInstanceId: Scalars['ID']['input'];
};


export type QueryApprovalTaskArgs = {
  id: Scalars['ID']['input'];
};


export type QueryApprovalTasksArgs = {
  environmentId?: InputMaybe<Scalars['Int']['input']>;
};


export type QueryApprovalTasksByIdsArgs = {
  ids: Array<Scalars['ID']['input']>;
};


export type QueryAppsArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryAppsLeavingDraftCountArgs = {
  projectId: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
};


export type QueryAssetFileArgs = {
  id: Scalars['ID']['input'];
};


export type QueryAssetFileTagsArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryAssetFileTextContentArgs = {
  id: Scalars['ID']['input'];
};


export type QueryAssetFileVersionsArgs = {
  id: Scalars['ID']['input'];
};


export type QueryAssetFilesArgs = {
  environment?: InputMaybe<Scalars['Int']['input']>;
  mimeTypePrefix?: InputMaybe<Scalars['String']['input']>;
  tagIds?: InputMaybe<Array<Scalars['ID']['input']>>;
  workspaceId: Scalars['ID']['input'];
};


export type QueryAuditEventsArgs = {
  eventType?: InputMaybe<Scalars['String']['input']>;
  fromDate?: InputMaybe<Scalars['Long']['input']>;
  page?: InputMaybe<Scalars['Int']['input']>;
  platform?: InputMaybe<PlatformType>;
  search?: InputMaybe<Scalars['String']['input']>;
  size?: InputMaybe<Scalars['Int']['input']>;
  toDate?: InputMaybe<Scalars['Long']['input']>;
};


export type QueryAutomationGettingStartedArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryAutomationGettingStartedCompletedArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryAutomationProjectCodeWorkflowSourceArgs = {
  automationProjectId: Scalars['ID']['input'];
};


export type QueryAutomationProjectConfigurationConnectedUsersArgs = {
  id: Scalars['ID']['input'];
};


export type QueryAutomationProjectConfigurationDeleteImpactArgs = {
  id: Scalars['ID']['input'];
};


export type QueryAutomationProjectConfigurationMoveImpactArgs = {
  connectedUserIds: Array<Scalars['ID']['input']>;
  sourceId: Scalars['ID']['input'];
  targetId: Scalars['ID']['input'];
};


export type QueryAutomationProjectConfigurationUpgradeImpactArgs = {
  connectedUserIds: Array<Scalars['ID']['input']>;
  targetId: Scalars['ID']['input'];
};


export type QueryAutomationProjectConfigurationVersionImpactArgs = {
  id: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
};


export type QueryAutomationProjectConfigurationWorkflowInputOptionsArgs = {
  connectionId: Scalars['ID']['input'];
  id: Scalars['ID']['input'];
  inputName: Scalars['String']['input'];
  lookupDependsOnValues?: InputMaybe<Scalars['Map']['input']>;
  projectVersion?: InputMaybe<Scalars['Int']['input']>;
  propertyName: Scalars['String']['input'];
  searchText?: InputMaybe<Scalars['String']['input']>;
  workflowUuid: Scalars['ID']['input'];
};


export type QueryAutomationProjectConfigurationWorkflowProvidableValuesArgs = {
  id: Scalars['ID']['input'];
  projectVersion?: InputMaybe<Scalars['Int']['input']>;
  workflowUuid: Scalars['ID']['input'];
};


export type QueryAutomationProjectConfigurationsArgs = {
  environmentId?: InputMaybe<Scalars['ID']['input']>;
  projectId: Scalars['ID']['input'];
};


export type QueryAutomationProjectVersionWorkflowChangeArgs = {
  id: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
  workflowUuid: Scalars['String']['input'];
};


export type QueryAutomationProjectVersionWorkflowChangesArgs = {
  id: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
};


export type QueryAutomationProjectVersionWorkflowsArgs = {
  id: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
};


export type QueryAutomationProjectVersionsArgs = {
  id: Scalars['ID']['input'];
};


export type QueryAutomationProjectWorkflowInputOptionsArgs = {
  connectionId: Scalars['ID']['input'];
  environmentId: Scalars['ID']['input'];
  inputName: Scalars['String']['input'];
  lookupDependsOnValues?: InputMaybe<Scalars['Map']['input']>;
  projectId: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
  propertyName: Scalars['String']['input'];
  searchText?: InputMaybe<Scalars['String']['input']>;
  workflowUuid: Scalars['ID']['input'];
};


export type QueryAutomationProjectWorkflowProvidableValuesArgs = {
  environmentId: Scalars['ID']['input'];
  projectId: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
  workflowUuid: Scalars['ID']['input'];
};


export type QueryAutomationProjectsArgs = {
  environmentId?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryAutomationSearchArgs = {
  environmentId?: InputMaybe<Scalars['ID']['input']>;
  limit?: InputMaybe<Scalars['Int']['input']>;
  query: Scalars['String']['input'];
  types?: InputMaybe<Array<SearchAssetType>>;
  workspaceId?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryByteChefAppBuilderStateArgs = {
  appId: Scalars['ID']['input'];
};


export type QueryByteChefAppPlanNamesArgs = {
  appId?: InputMaybe<Scalars['ID']['input']>;
  plan: Scalars['Map']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryByteChefAppPlanReviewArgs = {
  appId?: InputMaybe<Scalars['ID']['input']>;
  expectedPlanSha256?: InputMaybe<Scalars['String']['input']>;
  plan: Scalars['Map']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryByteChefAppPublishSourceArgs = {
  appId: Scalars['ID']['input'];
};


export type QueryByteChefAppSourceDiffArgs = {
  appId: Scalars['ID']['input'];
};


export type QueryByteChefAppsArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryClusterElementComponentConnectionsArgs = {
  clusterElementType: Scalars['String']['input'];
  clusterElementWorkflowNodeName: Scalars['String']['input'];
  workflowId: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};


export type QueryClusterElementDefinitionArgs = {
  clusterElementName: Scalars['String']['input'];
  clusterElementType?: InputMaybe<Scalars['String']['input']>;
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
};


export type QueryClusterElementDefinitionsArgs = {
  clusterElementType: Scalars['String']['input'];
  rootComponentName: Scalars['String']['input'];
  rootComponentVersion: Scalars['Int']['input'];
};


export type QueryClusterElementDynamicPropertiesArgs = {
  clusterElementName: Scalars['String']['input'];
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
  connectionId?: InputMaybe<Scalars['Long']['input']>;
  inputParameters?: InputMaybe<Scalars['Map']['input']>;
  lookupDependsOnPaths?: InputMaybe<Array<Scalars['String']['input']>>;
  mcpComponentId?: InputMaybe<Scalars['ID']['input']>;
  mcpServerId?: InputMaybe<Scalars['ID']['input']>;
  propertyName: Scalars['String']['input'];
};


export type QueryClusterElementMissingRequiredPropertiesArgs = {
  clusterElementType: Scalars['String']['input'];
  clusterElementWorkflowNodeName: Scalars['String']['input'];
  workflowId: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};


export type QueryClusterElementOptionsArgs = {
  clusterElementName: Scalars['String']['input'];
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
  connectionId?: InputMaybe<Scalars['Long']['input']>;
  inputParameters?: InputMaybe<Scalars['Map']['input']>;
  lookupDependsOnPaths?: InputMaybe<Array<Scalars['String']['input']>>;
  mcpComponentId?: InputMaybe<Scalars['ID']['input']>;
  mcpServerId?: InputMaybe<Scalars['ID']['input']>;
  propertyName: Scalars['String']['input'];
};


export type QueryClusterElementScriptInputArgs = {
  clusterElementType: Scalars['String']['input'];
  clusterElementWorkflowNodeName: Scalars['String']['input'];
  environmentId: Scalars['Long']['input'];
  workflowId: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};


export type QueryCodeWorkflowSourceArgs = {
  projectId: Scalars['ID']['input'];
};


export type QueryComponentDefinitionArgs = {
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
};


export type QueryComponentDefinitionSearchArgs = {
  platformType: PlatformType;
  query: Scalars['String']['input'];
};


export type QueryComponentDefinitionVersionsArgs = {
  componentName: Scalars['String']['input'];
};


export type QueryComponentDefinitionsArgs = {
  actionDefinitions?: InputMaybe<Scalars['Boolean']['input']>;
  clusterElementDefinitions?: InputMaybe<Scalars['Boolean']['input']>;
  connectionDefinitions?: InputMaybe<Scalars['Boolean']['input']>;
  include?: InputMaybe<Array<InputMaybe<Scalars['String']['input']>>>;
  platformType: PlatformType;
  triggerDefinitions?: InputMaybe<Scalars['Boolean']['input']>;
};


export type QueryComponentOperationPoliciesArgs = {
  componentName: Scalars['String']['input'];
};


export type QueryComponentPoliciesArgs = {
  pageNumber?: Scalars['Int']['input'];
  pageSize?: Scalars['Int']['input'];
  search?: InputMaybe<Scalars['String']['input']>;
};


export type QueryComponentPropertyDisplayConditionsArgs = {
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
  operationName: Scalars['String']['input'];
  operationType: ComponentOperationType;
  parameters?: InputMaybe<Scalars['Map']['input']>;
};


export type QueryComponentRuleSettingsArgs = {
  workspaceId?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryComponentRulesArgs = {
  componentName?: InputMaybe<Scalars['String']['input']>;
  workspaceId?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryConnectedUserArgs = {
  id?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryConnectedUserCatalogWorkflowCopiesArgs = {
  automationUuids: Array<Scalars['ID']['input']>;
  environmentId: Scalars['ID']['input'];
};


export type QueryConnectedUserCodeWorkflowReferencesArgs = {
  automationUuids: Array<Scalars['ID']['input']>;
  environmentId: Scalars['ID']['input'];
};


export type QueryConnectedUserMcpServersArgs = {
  connectedUserId: Scalars['ID']['input'];
};


export type QueryConnectedUserProjectWorkflowReferenceValuesArgs = {
  id: Scalars['ID']['input'];
};


export type QueryConnectedUserProjectsArgs = {
  connectedUserId?: InputMaybe<Scalars['ID']['input']>;
  environmentId?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryConnectedUserTriggerSubscriptionsArgs = {
  connectedUserId: Scalars['ID']['input'];
};


export type QueryConnectedUsersArgs = {
  createDateFrom?: InputMaybe<Scalars['String']['input']>;
  createDateTo?: InputMaybe<Scalars['String']['input']>;
  environmentId?: InputMaybe<Scalars['ID']['input']>;
  integrationId?: InputMaybe<Scalars['ID']['input']>;
  name?: InputMaybe<Scalars['String']['input']>;
  pageNumber?: InputMaybe<Scalars['Int']['input']>;
};


export type QueryConnectionComponentDefinitionArgs = {
  componentName: Scalars['String']['input'];
  connectionVersion: Scalars['Int']['input'];
};


export type QueryConnectionDefinitionArgs = {
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
};


export type QueryConnectionDefinitionsArgs = {
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
};


export type QueryConnectionGrantsArgs = {
  connectionId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryConnectionWorkflowsArgs = {
  connectionId: Scalars['ID']['input'];
};


export type QueryCustomComponentArgs = {
  id: Scalars['ID']['input'];
};


export type QueryCustomComponentDefinitionArgs = {
  id: Scalars['ID']['input'];
};


export type QueryCustomComponentSourceArgs = {
  id: Scalars['ID']['input'];
};


export type QueryCustomRolesArgs = {
  workspaceId?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryDataSyncArgs = {
  id: Scalars['ID']['input'];
};


export type QueryDataSyncDeploymentsArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryDataSyncVersionsArgs = {
  id: Scalars['ID']['input'];
};


export type QueryDataSyncsArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryDataTableFileStorageUsageArgs = {
  environmentId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryDataTableLinkOptionsArgs = {
  columnName: Scalars['String']['input'];
  environmentId: Scalars['ID']['input'];
  limit?: InputMaybe<Scalars['Int']['input']>;
  search?: InputMaybe<Scalars['String']['input']>;
  tableId: Scalars['ID']['input'];
};


export type QueryDataTableRowsArgs = {
  environmentId: Scalars['ID']['input'];
  expand?: InputMaybe<Array<Scalars['String']['input']>>;
  tableId: Scalars['ID']['input'];
};


export type QueryDataTableRowsPageArgs = {
  environmentId: Scalars['ID']['input'];
  expand?: InputMaybe<Array<Scalars['String']['input']>>;
  limit?: InputMaybe<Scalars['Int']['input']>;
  offset?: InputMaybe<Scalars['Int']['input']>;
  tableId: Scalars['ID']['input'];
};


export type QueryDataTableTagsArgs = {
  environmentId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryDataTableTagsByTableArgs = {
  environmentId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryDataTableWebhooksArgs = {
  environmentId: Scalars['ID']['input'];
  tableId: Scalars['ID']['input'];
};


export type QueryDataTablesArgs = {
  environmentId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryEditorJobFileLogsArgs = {
  filter?: InputMaybe<LogFilterInput>;
  jobId: Scalars['ID']['input'];
  page?: InputMaybe<Scalars['Int']['input']>;
  size?: InputMaybe<Scalars['Int']['input']>;
};


export type QueryEditorJobFileLogsExistArgs = {
  jobId: Scalars['ID']['input'];
};


export type QueryEditorTaskExecutionFileLogsArgs = {
  jobId: Scalars['ID']['input'];
  taskExecutionId: Scalars['ID']['input'];
};


export type QueryEmbeddedAiAutoMemoriesArgs = {
  connectedUserId?: InputMaybe<Scalars['ID']['input']>;
  environment: Scalars['Int']['input'];
};


export type QueryEmbeddedAiAutoMemoryConnectedUsersArgs = {
  environment: Scalars['Int']['input'];
};


export type QueryEmbeddedApiKeyArgs = {
  id: Scalars['ID']['input'];
};


export type QueryEmbeddedApiKeysArgs = {
  environmentId: Scalars['ID']['input'];
};


export type QueryEmbeddedMcpComponentsByServerIdArgs = {
  mcpServerId: Scalars['ID']['input'];
};


export type QueryEmbeddedMcpToolsByComponentIdArgs = {
  mcpComponentId: Scalars['ID']['input'];
};


export type QueryEmbeddedSearchArgs = {
  environmentId?: InputMaybe<Scalars['ID']['input']>;
  limit?: InputMaybe<Scalars['Int']['input']>;
  query: Scalars['String']['input'];
  types?: InputMaybe<Array<EmbeddedSearchAssetType>>;
};


export type QueryEndpointDiscoveryStatusArgs = {
  jobId: Scalars['String']['input'];
};


export type QueryEnvironmentPromotionPreviewArgs = {
  parameters?: InputMaybe<Array<PromotionParameterInput>>;
  resourceType: PromotionResourceType;
  sourceEnvironmentId: Scalars['ID']['input'];
  sourceId: Scalars['ID']['input'];
  targetEnvironmentId: Scalars['ID']['input'];
};


export type QueryEvaluatorFunctionDefinitionArgs = {
  name: Scalars['String']['input'];
};


export type QueryEvaluatorFunctionDefinitionsArgs = {
  name?: InputMaybe<Scalars['String']['input']>;
};


export type QueryExportAiAgentArgs = {
  id: Scalars['ID']['input'];
};


export type QueryExportDataTableCsvArgs = {
  environmentId: Scalars['ID']['input'];
  tableId: Scalars['ID']['input'];
};


export type QueryExternalInvocationLogsArgs = {
  a2aServerId?: InputMaybe<Scalars['Long']['input']>;
  appId?: InputMaybe<Scalars['Long']['input']>;
  connectedUserId?: InputMaybe<Scalars['Long']['input']>;
  environmentId?: InputMaybe<Scalars['ID']['input']>;
  fromDate?: InputMaybe<Scalars['Long']['input']>;
  integrationInstanceId?: InputMaybe<Scalars['Long']['input']>;
  mcpServerId?: InputMaybe<Scalars['Long']['input']>;
  page?: InputMaybe<Scalars['Int']['input']>;
  source?: InputMaybe<Scalars['String']['input']>;
  status?: InputMaybe<Scalars['String']['input']>;
  toDate?: InputMaybe<Scalars['Long']['input']>;
  type: PlatformType;
};


export type QueryGenerationJobStatusArgs = {
  jobId: Scalars['String']['input'];
};


export type QueryIdentityProviderArgs = {
  id: Scalars['ID']['input'];
};


export type QueryIntegrationCodeWorkflowSourceArgs = {
  integrationId: Scalars['ID']['input'];
};


export type QueryIntegrationConnectionWorkflowsArgs = {
  connectionId: Scalars['ID']['input'];
};


export type QueryIntegrationVersionWorkflowChangeArgs = {
  integrationId: Scalars['ID']['input'];
  integrationVersion: Scalars['Int']['input'];
  workflowUuid: Scalars['String']['input'];
};


export type QueryIntegrationVersionWorkflowChangesArgs = {
  integrationId: Scalars['ID']['input'];
  integrationVersion: Scalars['Int']['input'];
};


export type QueryIntegrationWorkflowsByIntegrationIdArgs = {
  integrationId: Scalars['ID']['input'];
};


export type QueryJobFileLogsArgs = {
  filter?: InputMaybe<LogFilterInput>;
  jobId: Scalars['ID']['input'];
  page?: InputMaybe<Scalars['Int']['input']>;
  size?: InputMaybe<Scalars['Int']['input']>;
};


export type QueryJobFileLogsExistArgs = {
  jobId: Scalars['ID']['input'];
};


export type QueryKnowledgeBaseArgs = {
  id: Scalars['ID']['input'];
};


export type QueryKnowledgeBaseDocumentArgs = {
  id: Scalars['ID']['input'];
};


export type QueryKnowledgeBaseDocumentChunksArgs = {
  id: Scalars['ID']['input'];
};


export type QueryKnowledgeBaseDocumentStatusArgs = {
  id: Scalars['ID']['input'];
};


export type QueryKnowledgeBaseDocumentTagsArgs = {
  knowledgeBaseId: Scalars['ID']['input'];
};


export type QueryKnowledgeBaseDocumentTagsByDocumentArgs = {
  knowledgeBaseId: Scalars['ID']['input'];
};


export type QueryKnowledgeBaseEmbeddingActiveArgs = {
  environment: Scalars['Int']['input'];
};


export type QueryKnowledgeBaseTagsArgs = {
  environmentId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryKnowledgeBaseTagsByKnowledgeBaseArgs = {
  environmentId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryKnowledgeBasesArgs = {
  environmentId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryMcpAutomationProjectConfigurationToolWorkflowUuidsArgs = {
  automationProjectConfigurationId: Scalars['ID']['input'];
};


export type QueryMcpAutomationProjectConfigurationWorkflowPropertiesArgs = {
  mcpAutomationProjectConfigurationWorkflowId: Scalars['ID']['input'];
};


export type QueryMcpAutomationProjectConfigurationsByServerIdArgs = {
  mcpServerId: Scalars['ID']['input'];
};


export type QueryMcpComponentArgs = {
  id?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryMcpComponentsByServerIdArgs = {
  mcpServerId?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryMcpIntegrationInstanceConfigurationArgs = {
  id?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryMcpIntegrationInstanceConfigurationWorkflowArgs = {
  id?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryMcpIntegrationInstanceConfigurationWorkflowPropertiesArgs = {
  mcpIntegrationInstanceConfigurationWorkflowId: Scalars['ID']['input'];
};


export type QueryMcpIntegrationInstanceConfigurationWorkflowsByMcpIntegrationInstanceConfigurationIdArgs = {
  mcpIntegrationInstanceConfigurationId?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryMcpIntegrationInstanceConfigurationsByServerIdArgs = {
  mcpServerId?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryMcpProjectArgs = {
  id?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryMcpProjectWorkflowArgs = {
  id?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryMcpProjectWorkflowPropertiesArgs = {
  mcpProjectWorkflowId: Scalars['ID']['input'];
};


export type QueryMcpProjectWorkflowsByMcpProjectIdArgs = {
  mcpProjectId?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryMcpProjectsArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryMcpProjectsByServerIdArgs = {
  mcpServerId?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryMcpServerArgs = {
  id?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryMcpServerMcpClientToolsArgs = {
  connectionId: Scalars['ID']['input'];
  mcpServerId: Scalars['ID']['input'];
};


export type QueryMcpToolArgs = {
  id?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryMcpToolsByComponentIdArgs = {
  mcpComponentId?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryMyEmbeddedScopesArgs = {
  environment?: InputMaybe<EnvironmentEnum>;
};


export type QueryMyWorkspaceRoleArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryMyWorkspaceScopesArgs = {
  environment?: InputMaybe<EnvironmentEnum>;
  workspaceId: Scalars['ID']['input'];
};


export type QueryOauth2ConsentClientArgs = {
  clientId: Scalars['String']['input'];
};


export type QueryOrganizationConnectionsArgs = {
  environmentId?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryPendingApprovalsArgs = {
  environmentId?: InputMaybe<Scalars['Int']['input']>;
};


export type QueryPortalAppsArgs = {
  environmentId: Scalars['ID']['input'];
};


export type QueryPreBuiltProjectTemplatesArgs = {
  category?: InputMaybe<Scalars['String']['input']>;
  query?: InputMaybe<Scalars['String']['input']>;
};


export type QueryPreBuiltWorkflowTemplatesArgs = {
  category?: InputMaybe<Scalars['String']['input']>;
  query?: InputMaybe<Scalars['String']['input']>;
};


export type QueryProjectArgs = {
  id?: InputMaybe<Scalars['ID']['input']>;
};


export type QueryProjectAppPublishReviewArgs = {
  projectId: Scalars['ID']['input'];
};


export type QueryProjectAppsArgs = {
  projectId: Scalars['ID']['input'];
};


export type QueryProjectDeploymentAppsArgs = {
  projectDeploymentId: Scalars['ID']['input'];
};


export type QueryProjectDeploymentWorkflowArgs = {
  id: Scalars['String']['input'];
};


export type QueryProjectGrantsArgs = {
  projectId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryProjectTemplateArgs = {
  id: Scalars['String']['input'];
  sharedProject: Scalars['Boolean']['input'];
};


export type QueryProjectVersionWorkflowChangeArgs = {
  projectId: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
  workflowUuid: Scalars['String']['input'];
};


export type QueryProjectVersionWorkflowChangesArgs = {
  projectId: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
};


export type QueryProvisionableConnectedUserMcpServersArgs = {
  connectedUserId: Scalars['ID']['input'];
};


export type QueryProvisionableConnectedUserProjectsArgs = {
  connectedUserId: Scalars['ID']['input'];
};


export type QueryRegisteredClientGrantsArgs = {
  registeredClientId: Scalars['ID']['input'];
};


export type QuerySearchKnowledgeBaseArgs = {
  id: Scalars['ID']['input'];
  metadataFilters?: InputMaybe<Scalars['String']['input']>;
  query: Scalars['String']['input'];
};


export type QuerySharedProjectArgs = {
  projectUuid: Scalars['String']['input'];
};


export type QuerySharedWorkflowArgs = {
  workflowUuid: Scalars['String']['input'];
};


export type QueryTaskDispatcherDefinitionArgs = {
  name: Scalars['String']['input'];
  version: Scalars['Int']['input'];
};


export type QueryTaskDispatcherDefinitionVersionsArgs = {
  name: Scalars['String']['input'];
};


export type QueryTaskExecutionFileLogsArgs = {
  jobId: Scalars['ID']['input'];
  taskExecutionId: Scalars['ID']['input'];
};


export type QueryToolEligibleAutomationProjectConfigurationWorkflowPropertiesArgs = {
  automationProjectConfigurationId: Scalars['ID']['input'];
  workflowUuid: Scalars['String']['input'];
};


export type QueryToolEligibleIntegrationInstanceConfigurationWorkflowPropertiesArgs = {
  integrationInstanceConfigurationId: Scalars['ID']['input'];
  workflowId: Scalars['String']['input'];
};


export type QueryToolEligibleIntegrationInstanceConfigurationWorkflowsArgs = {
  integrationInstanceConfigurationId: Scalars['ID']['input'];
};


export type QueryToolEligibleIntegrationVersionWorkflowsArgs = {
  integrationId: Scalars['ID']['input'];
  integrationVersion: Scalars['Int']['input'];
};


export type QueryToolEligibleProjectVersionWorkflowsArgs = {
  projectId: Scalars['ID']['input'];
  projectVersion: Scalars['Int']['input'];
};


export type QueryToolEligibleWorkflowPropertiesArgs = {
  projectId: Scalars['ID']['input'];
  workflowId: Scalars['String']['input'];
};


export type QueryTriggerDefinitionArgs = {
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
  triggerName: Scalars['String']['input'];
};


export type QueryTriggerDefinitionsArgs = {
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
};


export type QueryTriggerExecutionFileLogsArgs = {
  filter?: InputMaybe<LogFilterInput>;
  page?: InputMaybe<Scalars['Int']['input']>;
  size?: InputMaybe<Scalars['Int']['input']>;
  triggerExecutionId: Scalars['ID']['input'];
};


export type QueryTriggerExecutionFileLogsExistArgs = {
  triggerExecutionId: Scalars['ID']['input'];
};


export type QueryTriggerSubscriptionComponentNamesArgs = {
  environmentId: Scalars['ID']['input'];
};


export type QueryTriggerSubscriptionWebhookSettingsArgs = {
  environmentId: Scalars['ID']['input'];
};


export type QueryTriggerSubscriptionsArgs = {
  componentName?: InputMaybe<Scalars['String']['input']>;
  connectedUserId?: InputMaybe<Scalars['ID']['input']>;
  environmentId: Scalars['ID']['input'];
  pageNumber?: InputMaybe<Scalars['Int']['input']>;
  status?: InputMaybe<TriggerSubscriptionStatus>;
};


export type QueryUnifiedApiComponentDefinitionsArgs = {
  category: UnifiedApiCategory;
};


export type QueryUnresolvedConnectionsArgs = {
  userLogin: Scalars['String']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryUserArgs = {
  login: Scalars['String']['input'];
};


export type QueryUsersArgs = {
  pageNumber?: InputMaybe<Scalars['Int']['input']>;
  pageSize?: InputMaybe<Scalars['Int']['input']>;
};


export type QueryValidateWorkflowArgs = {
  environmentId?: InputMaybe<Scalars['Long']['input']>;
  workflow: Scalars['String']['input'];
  workflowId?: InputMaybe<Scalars['String']['input']>;
};


export type QueryValidateWorkflowByIdArgs = {
  environmentId?: InputMaybe<Scalars['Long']['input']>;
  workflowId: Scalars['String']['input'];
};


export type QueryWebSearchProvidersArgs = {
  environment: Scalars['ID']['input'];
};


export type QueryWorkflowNodeComponentConnectionsArgs = {
  workflowId: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};


export type QueryWorkflowNodeMcpClientToolsArgs = {
  clusterElementWorkflowNodeName: Scalars['String']['input'];
  environmentId: Scalars['ID']['input'];
  workflowId: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};


export type QueryWorkflowNodeMissingRequiredPropertiesArgs = {
  workflowId: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};


export type QueryWorkflowNodeScriptInputArgs = {
  environmentId: Scalars['Long']['input'];
  workflowId: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};


export type QueryWorkflowTemplateArgs = {
  id: Scalars['String']['input'];
  sharedWorkflow: Scalars['Boolean']['input'];
};


export type QueryWorkspaceApiKeysArgs = {
  environmentId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryWorkspaceAppAgentsArgs = {
  projectId?: InputMaybe<Scalars['ID']['input']>;
  workspaceId: Scalars['ID']['input'];
};


export type QueryWorkspaceChatAgentsArgs = {
  environmentId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryWorkspaceChatWorkflowsArgs = {
  environmentId: Scalars['ID']['input'];
  workspaceId: Scalars['ID']['input'];
};


export type QueryWorkspaceExternalInvocationLogsArgs = {
  a2aServerId?: InputMaybe<Scalars['Long']['input']>;
  appId?: InputMaybe<Scalars['Long']['input']>;
  appInstanceId?: InputMaybe<Scalars['Long']['input']>;
  connectedUserId?: InputMaybe<Scalars['Long']['input']>;
  environmentId: Scalars['ID']['input'];
  fromDate?: InputMaybe<Scalars['Long']['input']>;
  integrationInstanceId?: InputMaybe<Scalars['Long']['input']>;
  mcpServerId?: InputMaybe<Scalars['Long']['input']>;
  page?: InputMaybe<Scalars['Int']['input']>;
  source?: InputMaybe<Scalars['String']['input']>;
  status?: InputMaybe<Scalars['String']['input']>;
  toDate?: InputMaybe<Scalars['Long']['input']>;
  type: PlatformType;
  workspaceId: Scalars['ID']['input'];
};


export type QueryWorkspaceMcpServerTagsArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryWorkspaceMcpServersArgs = {
  workspaceId: Scalars['ID']['input'];
};


export type QueryWorkspaceProjectDeploymentsArgs = {
  environmentId: Scalars['ID']['input'];
  projectId?: InputMaybe<Scalars['ID']['input']>;
  tagId?: InputMaybe<Scalars['ID']['input']>;
  workspaceId: Scalars['ID']['input'];
};


export type QueryWorkspaceUsersArgs = {
  workspaceId: Scalars['ID']['input'];
};

export enum ReasoningEffort {
  Extra = 'EXTRA',
  High = 'HIGH',
  Low = 'LOW',
  Max = 'MAX',
  Medium = 'MEDIUM',
  Off = 'OFF'
}

export type RecordReferencedAiHubChatArtifactInput = {
  artifactId: Scalars['String']['input'];
  artifactName: Scalars['String']['input'];
  chatId: Scalars['ID']['input'];
  /**
   * Optional JSON map of side-channel context the artifact needs to be quick-openable from the sidebar.
   * For a WORKFLOW reference this carries `projectId` and `projectWorkflowId` so the sidebar row can open
   * the workflow tab (which routes by parent project). Persisted as-is in `metadata_json`.
   */
  metadataJson?: InputMaybe<Scalars['String']['input']>;
  type: Scalars['String']['input'];
  workspaceId: Scalars['ID']['input'];
};

export type RegisteredClient = {
  __typename?: 'RegisteredClient';
  authorizationGrantTypes?: Maybe<Array<Maybe<Scalars['String']['output']>>>;
  clientId?: Maybe<Scalars['String']['output']>;
  clientIdIssuedAt?: Maybe<Scalars['Long']['output']>;
  clientName?: Maybe<Scalars['String']['output']>;
  deletable?: Maybe<Scalars['Boolean']['output']>;
  grantCount?: Maybe<Scalars['Int']['output']>;
  grantedScopes?: Maybe<Array<Maybe<Scalars['String']['output']>>>;
  id?: Maybe<Scalars['ID']['output']>;
  redirectUris?: Maybe<Array<Maybe<Scalars['String']['output']>>>;
  scopes?: Maybe<Array<Maybe<Scalars['String']['output']>>>;
};

export type RegisteredClientGrant = {
  __typename?: 'RegisteredClientGrant';
  authorizedAt?: Maybe<Scalars['Long']['output']>;
  expiresAt?: Maybe<Scalars['Long']['output']>;
  lastIssuedAt?: Maybe<Scalars['Long']['output']>;
  mcpServers?: Maybe<Array<Maybe<Scalars['String']['output']>>>;
  principalName?: Maybe<Scalars['String']['output']>;
  scopes?: Maybe<Array<Maybe<Scalars['String']['output']>>>;
};

export type RemoveColumnInput = {
  columnId: Scalars['ID']['input'];
  environmentId: Scalars['ID']['input'];
  tableId: Scalars['ID']['input'];
};

export type RemoveTableInput = {
  environmentId: Scalars['ID']['input'];
  tableId: Scalars['ID']['input'];
};

export type RenameColumnInput = {
  columnId: Scalars['ID']['input'];
  environmentId: Scalars['ID']['input'];
  newName: Scalars['String']['input'];
  tableId: Scalars['ID']['input'];
};

export type RenameDataTableInput = {
  environmentId: Scalars['ID']['input'];
  newBaseName: Scalars['String']['input'];
  tableId: Scalars['ID']['input'];
};

export type RequestBodyDefinitionInput = {
  contentType: Scalars['String']['input'];
  description?: InputMaybe<Scalars['String']['input']>;
  required?: InputMaybe<Scalars['Boolean']['input']>;
  schema: Scalars['String']['input'];
};

/** Visibility scope controlling which users can see and use a connection. */
export enum ResourceVisibility {
  Organization = 'ORGANIZATION',
  Private = 'PRIVATE',
  Workspace = 'WORKSPACE'
}

export type Resources = {
  __typename?: 'Resources';
  documentationUrl?: Maybe<Scalars['String']['output']>;
};

export type ResponseDefinitionInput = {
  contentType?: InputMaybe<Scalars['String']['input']>;
  description: Scalars['String']['input'];
  schema?: InputMaybe<Scalars['String']['input']>;
  statusCode: Scalars['String']['input'];
};

export enum RiskLevel {
  Critical = 'CRITICAL',
  High = 'HIGH',
  Low = 'LOW',
  Medium = 'MEDIUM'
}

export type ScriptTestExecution = {
  __typename?: 'ScriptTestExecution';
  error?: Maybe<ExecutionError>;
  output?: Maybe<Scalars['Map']['output']>;
};

export enum SearchAssetType {
  A2AServer = 'A2A_SERVER',
  AiAgent = 'AI_AGENT',
  ApiCollection = 'API_COLLECTION',
  ApiEndpoint = 'API_ENDPOINT',
  AssetFile = 'ASSET_FILE',
  Connection = 'CONNECTION',
  DataSync = 'DATA_SYNC',
  DataTable = 'DATA_TABLE',
  Deployment = 'DEPLOYMENT',
  KnowledgeBase = 'KNOWLEDGE_BASE',
  KnowledgeBaseDocument = 'KNOWLEDGE_BASE_DOCUMENT',
  McpServer = 'MCP_SERVER',
  Project = 'PROJECT',
  Workflow = 'WORKFLOW'
}

export type SearchResult = {
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
  type: SearchAssetType;
};

export type SelectedEndpointInput = {
  method: Scalars['String']['input'];
  path: Scalars['String']['input'];
};

export type SetDataSyncElementInput = {
  componentName: Scalars['String']['input'];
  componentVersion: Scalars['Int']['input'];
  connectionId?: InputMaybe<Scalars['ID']['input']>;
  dataSyncId: Scalars['ID']['input'];
  kind: DataSyncElementKind;
  operationName: Scalars['String']['input'];
  parameters?: InputMaybe<Scalars['Map']['input']>;
};

export type SharedProject = {
  __typename?: 'SharedProject';
  description?: Maybe<Scalars['String']['output']>;
  exported: Scalars['Boolean']['output'];
  projectVersion?: Maybe<Scalars['Int']['output']>;
  publicUrl?: Maybe<Scalars['String']['output']>;
};

export type SharedWorkflow = {
  __typename?: 'SharedWorkflow';
  description?: Maybe<Scalars['String']['output']>;
  exported: Scalars['Boolean']['output'];
  projectVersion?: Maybe<Scalars['Int']['output']>;
  publicUrl?: Maybe<Scalars['String']['output']>;
};

export type StringProperty = Property & {
  __typename?: 'StringProperty';
  advancedOption?: Maybe<Scalars['Boolean']['output']>;
  controlType: ControlType;
  defaultValue?: Maybe<Scalars['String']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  displayCondition?: Maybe<Scalars['String']['output']>;
  exampleValue?: Maybe<Scalars['String']['output']>;
  expressionEnabled?: Maybe<Scalars['Boolean']['output']>;
  hidden?: Maybe<Scalars['Boolean']['output']>;
  label?: Maybe<Scalars['String']['output']>;
  languageId?: Maybe<Scalars['String']['output']>;
  maxLength?: Maybe<Scalars['Int']['output']>;
  minLength?: Maybe<Scalars['Int']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  options?: Maybe<Array<Option>>;
  optionsDataSource?: Maybe<OptionsDataSource>;
  optionsLoadedDynamically?: Maybe<Scalars['Boolean']['output']>;
  placeholder?: Maybe<Scalars['String']['output']>;
  regex?: Maybe<Scalars['String']['output']>;
  required?: Maybe<Scalars['Boolean']['output']>;
  type: PropertyType;
};

export type Tag = {
  __typename?: 'Tag';
  id: Scalars['ID']['output'];
  name: Scalars['String']['output'];
};

export type TagInput = {
  id?: InputMaybe<Scalars['ID']['input']>;
  name: Scalars['String']['input'];
};

export type TaskDispatcherDefinition = {
  __typename?: 'TaskDispatcherDefinition';
  description?: Maybe<Scalars['String']['output']>;
  icon?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  outputDefined: Scalars['Boolean']['output'];
  outputFunctionDefined?: Maybe<Scalars['Boolean']['output']>;
  outputSchemaDefined?: Maybe<Scalars['Boolean']['output']>;
  properties: Array<Property>;
  resources?: Maybe<Resources>;
  taskProperties: Array<Property>;
  title?: Maybe<Scalars['String']['output']>;
  variablePropertiesDefined?: Maybe<Scalars['Boolean']['output']>;
  version: Scalars['Int']['output'];
};

export type TaskProperty = Property & {
  __typename?: 'TaskProperty';
  advancedOption?: Maybe<Scalars['Boolean']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  displayCondition?: Maybe<Scalars['String']['output']>;
  expressionEnabled?: Maybe<Scalars['Boolean']['output']>;
  hidden?: Maybe<Scalars['Boolean']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  required?: Maybe<Scalars['Boolean']['output']>;
  type: PropertyType;
};

export type TimeProperty = Property & {
  __typename?: 'TimeProperty';
  advancedOption?: Maybe<Scalars['Boolean']['output']>;
  controlType: ControlType;
  defaultValue?: Maybe<Scalars['String']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  displayCondition?: Maybe<Scalars['String']['output']>;
  exampleValue?: Maybe<Scalars['String']['output']>;
  expressionEnabled?: Maybe<Scalars['Boolean']['output']>;
  hidden?: Maybe<Scalars['Boolean']['output']>;
  label?: Maybe<Scalars['String']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  placeholder?: Maybe<Scalars['String']['output']>;
  required?: Maybe<Scalars['Boolean']['output']>;
  type: PropertyType;
};

export type TriggerDefinition = {
  __typename?: 'TriggerDefinition';
  componentName?: Maybe<Scalars['String']['output']>;
  componentVersion?: Maybe<Scalars['Int']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  help?: Maybe<Help>;
  name: Scalars['String']['output'];
  outputDefined: Scalars['Boolean']['output'];
  outputFunctionDefined: Scalars['Boolean']['output'];
  outputSchemaDefined?: Maybe<Scalars['Boolean']['output']>;
  properties: Array<Property>;
  title?: Maybe<Scalars['String']['output']>;
  type: TriggerType;
  workflowNodeDescriptionDefined?: Maybe<Scalars['Boolean']['output']>;
};

export type TriggerSubscription = {
  __typename?: 'TriggerSubscription';
  componentName: Scalars['String']['output'];
  componentVersion: Scalars['Int']['output'];
  createdDate?: Maybe<Scalars['Long']['output']>;
  errorCode?: Maybe<Scalars['String']['output']>;
  errorMessage?: Maybe<Scalars['String']['output']>;
  externalId?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  lastDeliveryError?: Maybe<Scalars['String']['output']>;
  lastDeliveryStatus?: Maybe<Scalars['String']['output']>;
  lastEventDate?: Maybe<Scalars['Long']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  staticWebhookUrl?: Maybe<Scalars['String']['output']>;
  status: TriggerSubscriptionStatus;
  triggerName: Scalars['String']['output'];
  webhookUrl?: Maybe<Scalars['String']['output']>;
};

export type TriggerSubscriptionConnectedUser = {
  __typename?: 'TriggerSubscriptionConnectedUser';
  email?: Maybe<Scalars['String']['output']>;
  externalId: Scalars['String']['output'];
  id: Scalars['ID']['output'];
  name?: Maybe<Scalars['String']['output']>;
};

export enum TriggerSubscriptionStatus {
  ConnectionError = 'CONNECTION_ERROR',
  Disabled = 'DISABLED',
  Enabled = 'ENABLED',
  Failed = 'FAILED'
}

export type TriggerSubscriptionTestEventResult = {
  __typename?: 'TriggerSubscriptionTestEventResult';
  error?: Maybe<Scalars['String']['output']>;
  statusCode?: Maybe<Scalars['Int']['output']>;
  success: Scalars['Boolean']['output'];
};

export type TriggerSubscriptionWebhookSettings = {
  __typename?: 'TriggerSubscriptionWebhookSettings';
  signingSecret?: Maybe<Scalars['String']['output']>;
  webhookUrl?: Maybe<Scalars['String']['output']>;
};

export enum TriggerType {
  Callable = 'CALLABLE',
  DynamicWebhook = 'DYNAMIC_WEBHOOK',
  Hybrid = 'HYBRID',
  Listener = 'LISTENER',
  Polling = 'POLLING',
  StaticWebhook = 'STATIC_WEBHOOK'
}

export enum UnifiedApiCategory {
  Accounting = 'ACCOUNTING',
  Ats = 'ATS',
  Crm = 'CRM',
  ECommerce = 'E_COMMERCE',
  FileStorage = 'FILE_STORAGE',
  Hris = 'HRIS',
  MarketingAutomation = 'MARKETING_AUTOMATION',
  Ticketing = 'TICKETING'
}

export type UpdateA2aProjectInput = {
  selectedWorkflowIds: Array<Scalars['String']['input']>;
  workflowConfigurations?: InputMaybe<Array<WorkflowConfigurationInput>>;
};

export type UpdateA2aServerInput = {
  authenticationRequired?: InputMaybe<Scalars['Boolean']['input']>;
  description?: InputMaybe<Scalars['String']['input']>;
  enabled?: InputMaybe<Scalars['Boolean']['input']>;
  name?: InputMaybe<Scalars['String']['input']>;
};

export type UpdateAiAgentChannelInput = {
  connectionId?: InputMaybe<Scalars['ID']['input']>;
  id: Scalars['ID']['input'];
  parameters?: InputMaybe<Scalars['Map']['input']>;
};

export type UpdateAiAgentElementInput = {
  connectionId?: InputMaybe<Scalars['ID']['input']>;
  id: Scalars['ID']['input'];
  parameters?: InputMaybe<Scalars['Map']['input']>;
};

export type UpdateAiAgentInput = {
  description?: InputMaybe<Scalars['String']['input']>;
  id: Scalars['ID']['input'];
  instructions?: InputMaybe<Scalars['String']['input']>;
  title?: InputMaybe<Scalars['String']['input']>;
};

/**
 * A partial update. An omitted field keeps the stored value; a blank description clears it, while a blank title or
 * content is rejected. Title and description must be a single line. At least one of title, description and content is
 * required.
 */
export type UpdateAiAutoMemoryInput = {
  content?: InputMaybe<Scalars['String']['input']>;
  description?: InputMaybe<Scalars['String']['input']>;
  environment: Scalars['Int']['input'];
  /** The version the edit is based on. When the memory has changed since, the update fails with CONFLICT. */
  expectedVersion: Scalars['Long']['input'];
  id: Scalars['ID']['input'];
  principal?: InputMaybe<AiAutoMemoryPrincipalInput>;
  title?: InputMaybe<Scalars['String']['input']>;
  workspaceId: Scalars['ID']['input'];
};

export type UpdateApiConnectorInput = {
  description?: InputMaybe<Scalars['String']['input']>;
  icon?: InputMaybe<Scalars['String']['input']>;
  name?: InputMaybe<Scalars['String']['input']>;
  title?: InputMaybe<Scalars['String']['input']>;
  version?: InputMaybe<Scalars['Int']['input']>;
};

export type UpdateAssetFileInput = {
  description?: InputMaybe<Scalars['String']['input']>;
  id: Scalars['ID']['input'];
  name?: InputMaybe<Scalars['String']['input']>;
};

export type UpdateAssetFileTagsInput = {
  id: Scalars['ID']['input'];
  tags: Array<TagInput>;
};

export type UpdateConnectionCredentialsInput = {
  connectionId: Scalars['ID']['input'];
  parameters: Scalars['Map']['input'];
  version: Scalars['Int']['input'];
};

export type UpdateCustomRoleInput = {
  description?: InputMaybe<Scalars['String']['input']>;
  name: Scalars['String']['input'];
  /** Permission scope names to grant (must be names registered by the server's PermissionScopeProvider SPI) */
  scopes: Array<Scalars['String']['input']>;
};

export type UpdateDataSyncElementInput = {
  connectionId?: InputMaybe<Scalars['ID']['input']>;
  id: Scalars['ID']['input'];
  parameters?: InputMaybe<Scalars['Map']['input']>;
};

export type UpdateDataSyncInput = {
  description?: InputMaybe<Scalars['String']['input']>;
  id: Scalars['ID']['input'];
  title?: InputMaybe<Scalars['String']['input']>;
};

export type UpdateDataSyncTriggerInput = {
  id: Scalars['ID']['input'];
  triggerParameters?: InputMaybe<Scalars['Map']['input']>;
  triggerType: DataSyncTriggerType;
};

export type UpdateDataTableTagsInput = {
  tableId: Scalars['ID']['input'];
  tags?: InputMaybe<Array<TagInput>>;
};

/**
 * A partial update. An omitted field keeps the stored value; a blank description clears it, while a blank title or
 * content is rejected.
 */
export type UpdateEmbeddedAiAutoMemoryInput = {
  content?: InputMaybe<Scalars['String']['input']>;
  description?: InputMaybe<Scalars['String']['input']>;
  environment: Scalars['Int']['input'];
  expectedVersion: Scalars['Long']['input'];
  id: Scalars['ID']['input'];
  /** The memory's principalId. */
  principalId: Scalars['ID']['input'];
  /** The memory's principalType. */
  principalType: AiAutoMemoryPrincipalType;
  title?: InputMaybe<Scalars['String']['input']>;
};

export type UpdateEmbeddedApiKeyInput = {
  id: Scalars['ID']['input'];
  name: Scalars['String']['input'];
};

export type UpdateKnowledgeBaseDocumentTagsInput = {
  knowledgeBaseDocumentId: Scalars['ID']['input'];
  tags?: InputMaybe<Array<Scalars['String']['input']>>;
};

export type UpdateKnowledgeBaseTagsInput = {
  knowledgeBaseId: Scalars['ID']['input'];
  tags?: InputMaybe<Array<TagInput>>;
};

export type UpdateMcpAutomationProjectConfigurationInput = {
  workflowConfigurations?: InputMaybe<Array<McpAutomationWorkflowConfigurationInput>>;
  workflowUuids: Array<Scalars['String']['input']>;
};

export type UpdateMcpIntegrationInstanceConfigurationInput = {
  selectedWorkflowIds: Array<Scalars['String']['input']>;
  toolParameters?: InputMaybe<Array<WorkflowToolParametersInput>>;
};

export type UpdateMcpProjectInput = {
  selectedWorkflowIds: Array<Scalars['String']['input']>;
  toolParameters?: InputMaybe<Array<WorkflowToolParametersInput>>;
  workflowConfigurations?: InputMaybe<Array<WorkflowConfigurationInput>>;
};

export type UpdateRowInput = {
  environmentId: Scalars['ID']['input'];
  id: Scalars['ID']['input'];
  tableId: Scalars['ID']['input'];
  values: Scalars['Map']['input'];
};

export type VersionWorkflowChange = {
  __typename?: 'VersionWorkflowChange';
  baseVersion?: Maybe<Scalars['Int']['output']>;
  changeType: WorkflowChangeType;
  changes: Array<WorkflowDefinitionChange>;
  label?: Maybe<Scalars['String']['output']>;
  newDefinition?: Maybe<Scalars['String']['output']>;
  oldDefinition?: Maybe<Scalars['String']['output']>;
  version: Scalars['Int']['output'];
  workflowUuid: Scalars['String']['output'];
};

export type VersionWorkflowChangeSummary = {
  __typename?: 'VersionWorkflowChangeSummary';
  changeCount: Scalars['Int']['output'];
  changeType: WorkflowChangeType;
  label?: Maybe<Scalars['String']['output']>;
  workflowUuid: Scalars['String']['output'];
};

export type VersionWorkflowChanges = {
  __typename?: 'VersionWorkflowChanges';
  baseVersion?: Maybe<Scalars['Int']['output']>;
  version: Scalars['Int']['output'];
  workflows: Array<VersionWorkflowChangeSummary>;
};

export type WebSearchProvider = {
  __typename?: 'WebSearchProvider';
  apiKeyFromProperties: Scalars['Boolean']['output'];
  baseUrl: Scalars['String']['output'];
  defaultBaseUrl: Scalars['String']['output'];
  description: Scalars['String']['output'];
  enabled: Scalars['Boolean']['output'];
  icon?: Maybe<Scalars['String']['output']>;
  label: Scalars['String']['output'];
  maskedApiKey?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
};

export type WebSearchProviderTestResult = {
  __typename?: 'WebSearchProviderTestResult';
  errorMessage?: Maybe<Scalars['String']['output']>;
  success: Scalars['Boolean']['output'];
};

export type Workflow = {
  __typename?: 'Workflow';
  createdBy?: Maybe<Scalars['String']['output']>;
  createdDate?: Maybe<Scalars['Long']['output']>;
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  label: Scalars['String']['output'];
  lastModifiedBy?: Maybe<Scalars['String']['output']>;
  lastModifiedDate?: Maybe<Scalars['Long']['output']>;
  tasks: Array<WorkflowTask>;
  triggers: Array<WorkflowTrigger>;
  version?: Maybe<Scalars['Int']['output']>;
};

export enum WorkflowChangeType {
  Added = 'ADDED',
  Modified = 'MODIFIED',
  Removed = 'REMOVED',
  Unchanged = 'UNCHANGED'
}

export type WorkflowConfigurationInput = {
  connections?: InputMaybe<Array<WorkflowConnectionInput>>;
  inputs?: InputMaybe<Scalars['Map']['input']>;
  workflowId: Scalars['String']['input'];
};

export type WorkflowConnectionInput = {
  connectionId: Scalars['ID']['input'];
  workflowConnectionKey: Scalars['String']['input'];
  workflowNodeName: Scalars['String']['input'];
};

export type WorkflowDefinitionChange = {
  __typename?: 'WorkflowDefinitionChange';
  kind: WorkflowNodeChangeKind;
  label?: Maybe<Scalars['String']['output']>;
  name?: Maybe<Scalars['String']['output']>;
  parentPath?: Maybe<Scalars['String']['output']>;
  target: WorkflowNodeChangeTarget;
  type?: Maybe<Scalars['String']['output']>;
  valueChanges: Array<WorkflowDefinitionValueChange>;
};

export type WorkflowDefinitionValueChange = {
  __typename?: 'WorkflowDefinitionValueChange';
  newValue?: Maybe<Scalars['String']['output']>;
  oldValue?: Maybe<Scalars['String']['output']>;
  path: Scalars['String']['output'];
};

export type WorkflowInfo = {
  __typename?: 'WorkflowInfo';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['String']['output'];
  label: Scalars['String']['output'];
  workflow: Workflow;
};

export enum WorkflowIssueKind {
  BrokenReference = 'BROKEN_REFERENCE',
  DuplicateNodeName = 'DUPLICATE_NODE_NAME',
  InvalidConnection = 'INVALID_CONNECTION',
  MissingClusterElement = 'MISSING_CLUSTER_ELEMENT',
  MissingConnection = 'MISSING_CONNECTION',
  MissingRequired = 'MISSING_REQUIRED',
  MissingResource = 'MISSING_RESOURCE',
  Other = 'OTHER',
  TaskOrder = 'TASK_ORDER',
  TypeMismatch = 'TYPE_MISMATCH'
}

export enum WorkflowIssueSeverity {
  Error = 'ERROR',
  Warning = 'WARNING'
}

export enum WorkflowNodeChangeKind {
  Added = 'ADDED',
  Modified = 'MODIFIED',
  Moved = 'MOVED',
  Removed = 'REMOVED'
}

export enum WorkflowNodeChangeTarget {
  ClusterElement = 'CLUSTER_ELEMENT',
  Input = 'INPUT',
  Output = 'OUTPUT',
  Task = 'TASK',
  Trigger = 'TRIGGER',
  Workflow = 'WORKFLOW'
}

export type WorkflowNodeTestOutputResult = {
  __typename?: 'WorkflowNodeTestOutputResult';
  id: Scalars['Long']['output'];
  workflowId: Scalars['String']['output'];
  workflowNodeName: Scalars['String']['output'];
};

export type WorkflowSearchResult = SearchResult & {
  __typename?: 'WorkflowSearchResult';
  description?: Maybe<Scalars['String']['output']>;
  id: Scalars['ID']['output'];
  label: Scalars['String']['output'];
  name: Scalars['String']['output'];
  projectId: Scalars['ID']['output'];
  projectName: Scalars['String']['output'];
  type: SearchAssetType;
};

export type WorkflowTask = {
  __typename?: 'WorkflowTask';
  clusterElements?: Maybe<Scalars['Map']['output']>;
  clusterRoot: Scalars['Boolean']['output'];
  description?: Maybe<Scalars['String']['output']>;
  label?: Maybe<Scalars['String']['output']>;
  metadata?: Maybe<Scalars['Map']['output']>;
  name: Scalars['String']['output'];
  node?: Maybe<Scalars['String']['output']>;
  parameters?: Maybe<Scalars['Map']['output']>;
  type: Scalars['String']['output'];
};

export type WorkflowTemplate = {
  __typename?: 'WorkflowTemplate';
  authorEmail?: Maybe<Scalars['String']['output']>;
  authorName?: Maybe<Scalars['String']['output']>;
  authorRole?: Maybe<Scalars['String']['output']>;
  authorSocialLinks: Array<Maybe<Scalars['String']['output']>>;
  categories: Array<Scalars['String']['output']>;
  components: Array<ComponentDefinition>;
  description?: Maybe<Scalars['String']['output']>;
  id?: Maybe<Scalars['ID']['output']>;
  lastModifiedDate?: Maybe<Scalars['String']['output']>;
  projectVersion?: Maybe<Scalars['Int']['output']>;
  publicUrl?: Maybe<Scalars['String']['output']>;
  workflow: Workflow;
};

export type WorkflowToolParametersInput = {
  parameters?: InputMaybe<Scalars['Map']['input']>;
  workflowId: Scalars['String']['input'];
};

export type WorkflowTrigger = {
  __typename?: 'WorkflowTrigger';
  description?: Maybe<Scalars['String']['output']>;
  label?: Maybe<Scalars['String']['output']>;
  name: Scalars['String']['output'];
  parameters?: Maybe<Scalars['Map']['output']>;
  type: Scalars['String']['output'];
};

export type WorkflowValidationResult = {
  __typename?: 'WorkflowValidationResult';
  errors: Array<Scalars['String']['output']>;
  nodeIssues: Array<NodeValidationIssue>;
  warnings: Array<Scalars['String']['output']>;
};

export type WorkspaceAssignmentInput = {
  /** WorkspaceRole name, e.g. ADMIN, EDITOR or VIEWER */
  roleName: Scalars['String']['input'];
  workspaceId: Scalars['ID']['input'];
};

export enum WorkspaceRole {
  Admin = 'ADMIN',
  Editor = 'EDITOR',
  Viewer = 'VIEWER'
}

export type WorkspaceUser = {
  __typename?: 'WorkspaceUser';
  createdDate?: Maybe<Scalars['String']['output']>;
  /** Custom role ID (EE only), null if using a built-in role */
  customRoleId?: Maybe<Scalars['ID']['output']>;
  /** The environment this role applies to, or null when it applies to every environment */
  environment?: Maybe<EnvironmentEnum>;
  /** Membership row id, or null for an inherited entry which has no row */
  id?: Maybe<Scalars['ID']['output']>;
  /**
   * True when the entry is not a stored membership but a tenant admin, who administers every workspace.
   * Such entries are locked: their role cannot be changed and they cannot be removed, because there is
   * no row to change. Revoke tenant admin instead.
   */
  inherited: Scalars['Boolean']['output'];
  /** The person behind the membership, or null when no account answers to `userId` */
  user?: Maybe<WorkspaceUserInfo>;
  userId: Scalars['ID']['output'];
  workspaceId: Scalars['ID']['output'];
  /** Built-in workspace role, null if using a custom role */
  workspaceRole?: Maybe<WorkspaceRole>;
};

export type WorkspaceUserInfo = {
  __typename?: 'WorkspaceUserInfo';
  email: Scalars['String']['output'];
  firstName?: Maybe<Scalars['String']['output']>;
  lastName?: Maybe<Scalars['String']['output']>;
};
