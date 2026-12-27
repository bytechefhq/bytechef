import {McpComponent} from '@/shared/middleware/graphql';

export type EmbeddedMcpComponentType = Omit<McpComponent, 'requiredAuthorities'>;
