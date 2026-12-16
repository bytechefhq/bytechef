---
paths:
  - '**/config/liquibase/**'
---

Migrations run on PostgreSQL 14 and newer and on H2 (`SPRING_PROFILES_ACTIVE=prod,h2`). A migration that fails stops the server from starting.

**Released migrations**

- Never edit the SQL or the changes of a changeset that has been released or that other developers have run. Liquibase compares checksums and refuses to start. Add a new changeset instead.
- The `dbms` attribute and `preConditions` are not part of the checksum, so they can be added to an existing changeset.

**SQL that differs between databases**

- Prefer Liquibase changes (`addColumn`, `createIndex`, ...) over `<sql>`.
- If a changeset has `dbms="postgresql"`, add an H2 changeset next to it, or say in the PR why H2 does not need one.
- H2 does not support these:

  | PostgreSQL | H2 |
  |---|---|
  | `DELETE ... USING` | `DELETE ... WHERE id NOT IN (SELECT ...)` |
  | `ON CONFLICT DO NOTHING` | `WHERE NOT EXISTS (SELECT ...)` |
  | `gen_random_uuid()` | `RANDOM_UUID()` |
  | Index with a `WHERE` clause | Index on all rows |
  | Unique index on `COALESCE(column, '')` | `CREATE UNIQUE NULLS NOT DISTINCT INDEX` |
  | Index on an expression | Index on a generated column |
  | `DO $$ ... $$` | `customChange` class |

- PostgreSQL 14 does not support `regexp_like` or `UNIQUE NULLS NOT DISTINCT`. Use something that works on every version, or add one changeset for each version with a `server_version_num` precondition, as in `20261215120000_platform_configuration_property_unique_constraint_nulls_not_distinct.xml`.

**Existing rows**

- Before `addNotNullConstraint` or `addUniqueConstraint`, fill in or remove the rows that break it, on every database. An empty test database does not show this problem.
- If a migration changes existing rows, add a test that inserts rows before it runs.

**Before you commit**

Run all migrations on PostgreSQL and on H2:

```bash
./gradlew :server:apps:server-app:testIntegration --tests '*Liquibase*MigrationIntTest' --tests '*LiquibaseMigrationRunnerIntTest'
```
