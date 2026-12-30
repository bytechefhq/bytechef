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

package com.bytechef.test.util;

import java.time.Duration;
import org.awaitility.Awaitility;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @author Ivica Cardic
 */
public class PostgreSQLLockUtils {

    private PostgreSQLLockUtils() {
    }

    /**
     * Waits until a transaction that uses the table waits for a lock.
     */
    public static void awaitBlockedTransaction(JdbcTemplate jdbcTemplate, String tableName) {
        Awaitility.await()
            .atMost(Duration.ofSeconds(30))
            .until(() -> {
                Integer blockedCount = jdbcTemplate.queryForObject(
                    """
                        SELECT COUNT(*)
                        FROM pg_locks waiting_lock
                        JOIN pg_locks table_lock ON table_lock.pid = waiting_lock.pid
                        WHERE NOT waiting_lock.granted
                          AND table_lock.locktype = 'relation'
                          AND table_lock.relation = ?::regclass
                          AND table_lock.database = (SELECT oid FROM pg_database WHERE datname = current_database())
                        """,
                    Integer.class, tableName);

                return blockedCount != null && blockedCount > 0;
            });
    }
}
