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

import com.bytechef.platform.user.domain.User;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.relational.core.sql.LockMode;
import org.springframework.data.relational.repository.Lock;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.ListPagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * @author Ivica Cardic
 */
@Repository
public interface UserRepository extends ListCrudRepository<User, Long>, ListPagingAndSortingRepository<User, Long> {

    String USERS_BY_LOGIN_CACHE = "UserRepository.usersByLogin";
    String USERS_BY_EMAIL_CACHE = "UserRepository.usersByEmail";

    @Modifying
    @Query("""
        UPDATE "user"
        SET activation_key = NULL, version = version + 1
        WHERE id = :id AND activation_key = :activationKey
        """)
    int clearActivationKey(@Param("id") long id, @Param("activationKey") String activationKey);

    long countAllByActivatedIsTrue();

    List<User> findAllByActivatedIsFalseAndActivationKeyIsNotNullAndCreatedDateBefore(LocalDateTime dateTime);

    @Cacheable(cacheNames = USERS_BY_EMAIL_CACHE)
    List<User> findAllByEmailIgnoreCase(String email);

    List<User> findAllByEmailIgnoreCaseOrderById(String email);

    List<User> findAllByExternalIdOrderById(String externalId);

    List<User> findAllByIdentityProviderId(long identityProviderId);

    Page<User> findAllByIdNotNullAndActivatedIsTrue(Pageable pageable);

    @Query("""
        SELECT id FROM "user"
        WHERE activated = true AND id IN (
            SELECT user_authority.user_id FROM user_authority
            JOIN authority ON authority.id = user_authority.authority_id
            WHERE authority.name = :authorityName)
        """)
    List<Long> findActiveUserIdsByAuthorityName(@Param("authorityName") String authorityName);

    Optional<User> findByActivationKey(String activationKey);

    Optional<User> findByAuthProviderAndProviderId(String authProvider, String providerId);

    @Cacheable(cacheNames = USERS_BY_LOGIN_CACHE)
    Optional<User> findByLogin(String login);

    Optional<User> findByResetKey(String resetKey);

    @Modifying
    @Query("""
        UPDATE "user"
        SET failed_password_attempts =
                CASE WHEN password_lockout_until IS NULL THEN failed_password_attempts + 1 ELSE 1 END,
            password_lockout_until =
                CASE
                    WHEN CASE WHEN password_lockout_until IS NULL THEN failed_password_attempts + 1 ELSE 1 END
                        >= :maxFailedAttempts
                    THEN CAST(:lockoutUntil AS TIMESTAMP)
                END
        WHERE id = :id AND (password_lockout_until IS NULL OR password_lockout_until <= :now)
        """)
    int registerPasswordAttempt(
        @Param("id") long id, @Param("maxFailedAttempts") int maxFailedAttempts, @Param("now") Instant now,
        @Param("lockoutUntil") Instant lockoutUntil);

    @Modifying
    @Query("UPDATE \"user\" SET failed_password_attempts = 0, password_lockout_until = NULL WHERE id = :id")
    void resetPasswordAttempts(@Param("id") long id);

    @Modifying
    @Query("""
        UPDATE "user"
        SET version = version + 1,
            failed_totp_attempts = failed_totp_attempts + 1,
            totp_lockout_until =
                CASE WHEN failed_totp_attempts + 1 >= :maxFailedAttempts THEN :lockoutUntil ELSE totp_lockout_until END
        WHERE id = :id AND (totp_lockout_until IS NULL OR totp_lockout_until <= :now)
        """)
    int registerTotpAttempt(
        @Param("id") long id, @Param("maxFailedAttempts") int maxFailedAttempts, @Param("now") Instant now,
        @Param("lockoutUntil") Instant lockoutUntil);

    @Modifying
    @Query("""
        UPDATE "user"
        SET failed_totp_attempts = 0, totp_lockout_until = NULL, version = version + 1
        WHERE id = :id
        """)
    void resetTotpAttempts(@Param("id") long id);

    @Lock(LockMode.PESSIMISTIC_WRITE)
    Optional<User> findLockedByActivationKey(String activationKey);

    @Lock(LockMode.PESSIMISTIC_WRITE)
    Optional<User> findLockedByAuthProviderAndProviderId(String authProvider, String providerId);

    @Lock(LockMode.PESSIMISTIC_WRITE)
    Optional<User> findLockedById(long id);

    @Lock(LockMode.PESSIMISTIC_WRITE)
    List<User> findAllLockedByEmailIgnoreCaseOrderById(String email);

    Optional<User> findStoredByLogin(String login);

    @Modifying
    @Query("""
        UPDATE "user"
        SET identity_provider_id = NULL, scim_user_name = NULL, scim_user_name_key = NULL, version = version + 1
        WHERE identity_provider_id = :identityProviderId
        """)
    void unbindIdentityProvider(@Param("identityProviderId") long identityProviderId);

    @Query("SELECT activated FROM \"user\" WHERE login = :login")
    Optional<Boolean> isActivatedByLogin(@Param("login") String login);

    @Query("""
        SELECT id FROM "user"
        WHERE activated = true AND id IN (
            SELECT user_authority.user_id FROM user_authority
            JOIN authority ON authority.id = user_authority.authority_id
            WHERE authority.name = :authorityName)
        ORDER BY id
        FOR UPDATE
        """)
    List<Long> lockActiveUserIdsByAuthorityName(@Param("authorityName") String authorityName);

    @Query("""
        SELECT id FROM "user"
        WHERE id = :id AND activated = false AND activation_key = :activationKey
        FOR UPDATE SKIP LOCKED
        """)
    Optional<Long> lockPendingRegistration(@Param("id") long id, @Param("activationKey") String activationKey);
}
