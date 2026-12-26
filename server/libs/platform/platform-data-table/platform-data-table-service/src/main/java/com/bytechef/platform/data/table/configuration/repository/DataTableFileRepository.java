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

package com.bytechef.platform.data.table.configuration.repository;

import com.bytechef.platform.data.table.configuration.domain.DataTableFile;
import com.bytechef.platform.data.table.domain.DataTableFileLocation;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.jdbc.core.RowMapper;

/**
 * @author Ivica Cardic
 */
public interface DataTableFileRepository extends CrudRepository<DataTableFile, Long> {

    @Modifying
    @Query("""
        UPDATE data_table_file
        SET state = :attachedState
        WHERE upload_id = :uploadId
        AND state = :waitingState
        AND storage_url IS NOT NULL
        AND data_table_id = :dataTableId
        AND environment_id = :environmentId
        AND column_name = :columnName
        AND uploaded_by = :uploadedBy
        AND app_instance_id = :appInstanceId
        """)
    int attachByUploadId(
        @Param("uploadId") String uploadId, @Param("dataTableId") long dataTableId,
        @Param("environmentId") long environmentId, @Param("columnName") String columnName,
        @Param("uploadedBy") long uploadedBy, @Param("appInstanceId") long appInstanceId,
        @Param("waitingState") int waitingState, @Param("attachedState") int attachedState);

    @Modifying
    @Query("DELETE FROM data_table_file WHERE id = :id AND state = :state")
    int deleteByIdAndState(@Param("id") long id, @Param("state") int state);

    List<DataTableFile> findAllByDataTableIdAndEnvironmentIdAndIdIn(
        long dataTableId, long environmentId, Collection<Long> ids);

    List<DataTableFile> findAllByIdInAndStateOrderById(Collection<Long> ids, int state);

    List<DataTableFile> findAllByStateAndIdGreaterThanOrderById(int state, long id, Limit limit);

    @Query("SELECT id FROM data_table_file WHERE upload_id = :uploadId")
    long findIdByUploadId(@Param("uploadId") String uploadId);

    @Query("""
        SELECT id FROM data_table_file
        WHERE state = :state AND uploaded_by = :uploadedBy AND app_instance_id = :appInstanceId
        ORDER BY id
        """)
    List<Long> findIdsByUploadedByAndAppInstanceId(
        @Param("uploadedBy") long uploadedBy, @Param("appInstanceId") long appInstanceId, @Param("state") int state);

    @Query(
        value = """
            SELECT storage_name, storage_url FROM data_table_file
            WHERE id = :id AND data_table_id = :dataTableId AND environment_id = :environmentId AND state = :state
            AND storage_url IS NOT NULL
            """,
        rowMapperClass = DataTableFileLocationRowMapper.class)
    Optional<DataTableFileLocation> findLocation(
        @Param("id") long id, @Param("dataTableId") long dataTableId, @Param("environmentId") long environmentId,
        @Param("state") int state);

    @Query("""
        SELECT id FROM data_table_file
        WHERE data_table_id = :dataTableId AND environment_id = :environmentId AND state IN (:states)
        ORDER BY id
        FOR UPDATE
        """)
    List<Long> lockIds(
        @Param("dataTableId") long dataTableId, @Param("environmentId") long environmentId,
        @Param("states") Collection<Integer> states);

    @Query("""
        SELECT id FROM data_table_file
        WHERE data_table_id = :dataTableId AND environment_id = :environmentId AND id IN (:ids) AND state IN (:states)
        ORDER BY id
        FOR UPDATE
        """)
    List<Long> lockIdsByIds(
        @Param("dataTableId") long dataTableId, @Param("environmentId") long environmentId,
        @Param("ids") Collection<Long> ids, @Param("states") Collection<Integer> states);

    @Query("""
        SELECT id FROM data_table_file
        WHERE data_table_id = :dataTableId AND environment_id = :environmentId AND column_name = :columnName
        AND state IN (:states)
        ORDER BY id
        FOR UPDATE
        """)
    List<Long> lockIdsByColumnName(
        @Param("dataTableId") long dataTableId, @Param("environmentId") long environmentId,
        @Param("columnName") String columnName, @Param("states") Collection<Integer> states);

    @Query("""
        SELECT CAST(COALESCE(SUM(data_table_file.size_bytes), 0) AS BIGINT)
        FROM data_table_file
        JOIN data_table ON data_table.id = data_table_file.data_table_id
        JOIN data_table target_data_table ON target_data_table.id = :dataTableId
        WHERE data_table_file.id IN (:ids)
        AND data_table_file.environment_id = :environmentId
        AND data_table_file.state = :state
        AND data_table.workspace_id IS NOT DISTINCT FROM target_data_table.workspace_id
        """)
    long sumSizeBytesByIdsInWorkspaceOf(
        @Param("dataTableId") long dataTableId, @Param("environmentId") long environmentId,
        @Param("ids") Collection<Long> ids, @Param("state") int state);

    @Query("""
        SELECT CAST(COALESCE(SUM(data_table_file.size_bytes), 0) AS BIGINT)
        FROM data_table_file
        JOIN data_table ON data_table.id = data_table_file.data_table_id
        WHERE data_table.workspace_id = :workspaceId
        AND data_table_file.environment_id = :environmentId
        AND data_table_file.state IN (:states)
        """)
    long sumSizeBytesByWorkspaceId(
        @Param("workspaceId") long workspaceId, @Param("environmentId") long environmentId,
        @Param("states") Collection<Integer> states);

    @Query("""
        SELECT CAST(COALESCE(SUM(data_table_file.size_bytes), 0) AS BIGINT)
        FROM data_table_file
        JOIN data_table ON data_table.id = data_table_file.data_table_id
        WHERE data_table.workspace_id IS NULL
        AND data_table_file.environment_id = :environmentId
        AND data_table_file.state IN (:states)
        """)
    long sumSizeBytesWithoutWorkspace(
        @Param("environmentId") long environmentId, @Param("states") Collection<Integer> states);

    @Query("""
        SELECT id FROM data_table_file
        WHERE state = :state AND created_date < :createdBefore
        ORDER BY id
        FOR UPDATE SKIP LOCKED
        """)
    List<Long> lockUnlockedIdsByCreatedDateBefore(
        @Param("createdBefore") Instant createdBefore, @Param("state") int state);

    @Query("""
        SELECT id FROM data_table_file
        WHERE id IN (:ids) AND state = :state
        ORDER BY id
        FOR UPDATE SKIP LOCKED
        """)
    List<Long> lockUnlockedIdsByIds(@Param("ids") Collection<Long> ids, @Param("state") int state);

    @Modifying
    @Query("""
        UPDATE data_table_file SET column_name = :toColumnName
        WHERE data_table_id = :dataTableId AND environment_id = :environmentId AND column_name = :fromColumnName
        """)
    int updateColumnName(
        @Param("dataTableId") long dataTableId, @Param("environmentId") long environmentId,
        @Param("fromColumnName") String fromColumnName, @Param("toColumnName") String toColumnName);

    @Modifying
    @Query("UPDATE data_table_file SET state = :state WHERE id IN (:ids)")
    int updateState(@Param("ids") Collection<Long> ids, @Param("state") int state);

    @Modifying
    @Query("UPDATE data_table_file SET state = :toState WHERE id IN (:ids) AND state = :fromState")
    int updateStateByState(
        @Param("ids") Collection<Long> ids, @Param("fromState") int fromState, @Param("toState") int toState);

    @Modifying
    @Query("UPDATE data_table_file SET storage_url = :storageUrl WHERE id = :id AND state = :state")
    int updateStorageUrl(
        @Param("id") long id, @Param("storageUrl") String storageUrl, @Param("state") int state);

    class DataTableFileLocationRowMapper implements RowMapper<DataTableFileLocation> {

        @Override
        public DataTableFileLocation mapRow(ResultSet resultSet, int rowNum) throws SQLException {
            return new DataTableFileLocation(resultSet.getString("storage_name"), resultSet.getString("storage_url"));
        }
    }
}
