import {AppDataTableOperation, AppServerSetValueType, ColumnType} from '@/shared/middleware/graphql';
import * as z from 'zod';

const idSchema = z.union([z.number().int().nonnegative(), z.string().regex(/^\d{1,19}$/)]).transform(String);

const optionalIdSchema = idSchema.nullish();

const optionalTextSchema = z.string().nullish();

const listOf = <ItemType extends z.ZodType>(itemSchema: ItemType) =>
    z
        .array(itemSchema)
        .nullish()
        .transform((items) => items ?? []);

const mapOf = <ItemType extends z.ZodType>(itemSchema: ItemType) =>
    z
        .record(z.string(), itemSchema)
        .nullish()
        .transform((items) => items ?? ({} as Record<string, z.output<ItemType>>));

const plannedTableSchema = z.strictObject({
    columns: listOf(z.string()),
    dataTableId: optionalIdSchema,
    key: z.string(),
    links: mapOf(
        z.strictObject({
            columns: listOf(z.string()),
            dataTableId: optionalIdSchema,
            labelColumn: optionalTextSchema,
        })
    ),
    newColumns: listOf(
        z.strictObject({
            linkTo: z.strictObject({dataTableId: optionalIdSchema, tableKey: optionalTextSchema}).nullish(),
            name: z.string(),
            type: z.enum(ColumnType),
        })
    ),
    newTableName: optionalTextSchema,
    operations: listOf(z.enum(AppDataTableOperation)),
    ownerColumn: optionalTextSchema,
    serverSetValues: mapOf(
        z.strictObject({
            type: z.enum(AppServerSetValueType),
            value: z.union([z.string(), z.number(), z.boolean()]).nullish(),
        })
    ),
    writableColumns: listOf(z.string()),
});

const plannedWorkflowSchema = z.strictObject({
    key: z.string(),
    projectDeploymentId: optionalIdSchema,
    purpose: optionalTextSchema,
    workflowUuid: optionalTextSchema,
});

const plannedAgentSchema = z.strictObject({
    key: z.string(),
    projectDeploymentId: optionalIdSchema,
    workflowUuid: z.string(),
});

const planSchema = z.strictObject({
    agents: listOf(plannedAgentSchema),
    description: optionalTextSchema,
    name: z.string(),
    projectId: optionalIdSchema,
    screens: listOf(z.string()),
    tables: listOf(plannedTableSchema),
    workflows: listOf(plannedWorkflowSchema),
});

const createArgumentsSchema = z.strictObject({plan: planSchema});

const updateArgumentsSchema = z.strictObject({appId: idSchema, expectedPlanSha256: z.string(), plan: planSchema});

const appChangeArgumentsSchema = z.strictObject({appId: idSchema, request: z.string().regex(/\S/)});

const publishArgumentsSchema = z.strictObject({
    contentKeys: z.array(z.string()),
    description: optionalTextSchema,
    projectId: idSchema,
    unreadKeys: z.array(z.string()),
});

export type AppChangeArgumentsType = z.infer<typeof appChangeArgumentsSchema>;

export type ByteChefAppPlanType = z.infer<typeof planSchema>;

export type PlannedAgentType = z.infer<typeof plannedAgentSchema>;

export type PlannedTableType = z.infer<typeof plannedTableSchema>;

export type PlannedWorkflowType = z.infer<typeof plannedWorkflowSchema>;

export interface ByteChefAppPlanArgumentsI {
    appId?: string;
    expectedPlanSha256?: string;
    plan: ByteChefAppPlanType;
}

export type PublishArgumentsType = z.infer<typeof publishArgumentsSchema>;

const isShownAsSent = (value: unknown): boolean => {
    if (typeof value === 'number') {
        return Number.isFinite(value) && (!Number.isInteger(value) || Number.isSafeInteger(value));
    }

    if (value === null || typeof value !== 'object') {
        return true;
    }

    return !Object.hasOwn(value, '__proto__') && Object.values(value).every(isShownAsSent);
};

const parse = <OutputType>(schema: z.ZodType<OutputType>, value: unknown): OutputType | undefined =>
    isShownAsSent(value) ? schema.safeParse(value).data : undefined;

export const parseAppChangeArguments = (args: Record<string, unknown>): AppChangeArgumentsType | undefined =>
    parse(appChangeArgumentsSchema, args);

export const parsePlan = (plan: unknown): ByteChefAppPlanType | undefined => parse(planSchema, plan);

export const parseCreateArguments = (args: Record<string, unknown>): ByteChefAppPlanArgumentsI | undefined =>
    parse(createArgumentsSchema, args);

export const parseUpdateArguments = (args: Record<string, unknown>): ByteChefAppPlanArgumentsI | undefined =>
    parse(updateArgumentsSchema, args);

export const parsePublishArguments = (args: Record<string, unknown>): PublishArgumentsType | undefined =>
    parse(publishArgumentsSchema, args);
