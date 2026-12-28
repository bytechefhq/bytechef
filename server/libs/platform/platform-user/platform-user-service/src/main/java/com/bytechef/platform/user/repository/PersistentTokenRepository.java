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

package com.bytechef.platform.user.repository;

import com.bytechef.platform.user.domain.PersistentToken;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * @author Ivica Cardic
 */
@Repository
public interface PersistentTokenRepository extends ListCrudRepository<PersistentToken, String> {

    @Modifying
    @Query("DELETE FROM persistent_token WHERE user_id = :userId")
    void deleteAllByUserId(@Param("userId") long userId);

    List<PersistentToken> findAllByUserId(long userId);

    List<PersistentToken> findAllByTokenDateBefore(LocalDate localDate);

    @Modifying
    @Query("""
        UPDATE persistent_token
        SET token_value = :tokenValue, token_date = :tokenDate, ip_address = :ipAddress, user_agent = :userAgent
        WHERE series = :series
        """)
    int refresh(
        @Param("series") String series, @Param("tokenValue") String tokenValue,
        @Param("tokenDate") LocalDate tokenDate, @Param("ipAddress") String ipAddress,
        @Param("userAgent") String userAgent);

    @Modifying
    @Query("UPDATE persistent_token SET two_factor_verified = FALSE WHERE user_id = :userId")
    void resetTwoFactorVerified(@Param("userId") long userId);
}
