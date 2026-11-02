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

package com.bytechef.platform.security.repository;

import com.bytechef.platform.security.domain.ApiKey;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * @author Ivica Cardic
 */
@Repository
public interface ApiKeyRepository extends ListCrudRepository<ApiKey, Long> {

    boolean existsBySecretKeyAndEnvironmentAndType(String secretKey, int environment, int type);

    Optional<ApiKey> findBySecretKey(String secretKey);

    Optional<ApiKey> findBySecretKeyAndEnvironment(String secretKey, int environment);

    List<ApiKey> findAllByTypeIsNull();

    List<ApiKey> findAllByUserId(long userId);

    List<ApiKey> findAllByEnvironmentAndType(int environment, int type);

    /**
     * Every key a user owns, across environments and types. Written out rather than derived because {@code userId} is
     * an {@code AggregateReference}, whose derived-query handling of a bare id is the sort of thing that resolves at
     * context startup rather than at compile time.
     */
    @Query("SELECT * FROM api_key WHERE user_id = :userId")
    List<ApiKey> findAllByUserId(@Param("userId") long userId);

    @Modifying
    @Query("""
        UPDATE api_key SET last_used_date = :lastUsedDate
        WHERE id = :id AND (last_used_date IS NULL OR last_used_date < :staleBefore)
        """)
    int updateLastUsedDate(
        @Param("id") long id, @Param("lastUsedDate") Instant lastUsedDate, @Param("staleBefore") Instant staleBefore);
}
