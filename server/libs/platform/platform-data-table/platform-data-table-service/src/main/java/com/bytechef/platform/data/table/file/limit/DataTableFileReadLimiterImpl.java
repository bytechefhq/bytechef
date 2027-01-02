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

package com.bytechef.platform.data.table.file.limit;

import com.bytechef.commons.util.KeyedPlaces;
import com.bytechef.commons.util.KeyedPlaces.Limit;
import com.bytechef.commons.util.KeyedRateWindow;
import com.bytechef.platform.data.table.domain.DataTableFileReader;
import com.bytechef.platform.data.table.exception.DataTableFileReadLimitExceededException;
import java.time.Clock;
import java.time.Duration;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class DataTableFileReadLimiterImpl implements DataTableFileReadLimiter {

    private static final long MAX_TRACKED_READERS = 100_000;
    private static final Duration MAX_WAIT = Duration.ofSeconds(5);
    private static final int READER_PLACES = 4;
    private static final long READS_PER_MINUTE = 600;
    private static final long RETRY_AFTER_SECONDS = 2;
    private static final int SERVER_PLACES = 10;

    private static final Logger log = LoggerFactory.getLogger(DataTableFileReadLimiterImpl.class);

    private final KeyedPlaces<PlaceKey> keyedPlaces;
    private final KeyedRateWindow<DataTableFileReader> keyedRateWindow;

    @Autowired
    public DataTableFileReadLimiterImpl() {
        this(Clock.systemUTC(), MAX_WAIT);
    }

    DataTableFileReadLimiterImpl(Clock clock, Duration maxWait) {
        this.keyedPlaces = new KeyedPlaces<>(READER_PLACES, SERVER_PLACES, maxWait);
        this.keyedRateWindow = new KeyedRateWindow<>(clock, MAX_TRACKED_READERS);
    }

    @Override
    public <T> T read(DataTableFileReader reader, Supplier<T> supplier) {
        long retryAfterSeconds = keyedRateWindow.count(reader, READS_PER_MINUTE);

        if (retryAfterSeconds > 0) {
            throw new DataTableFileReadLimitExceededException(retryAfterSeconds);
        }

        return keyedPlaces.run(PlaceKey.of(reader), supplier, limit -> refuse(reader, limit));
    }

    private static DataTableFileReadLimitExceededException refuse(DataTableFileReader reader, Limit limit) {
        log.info(
            "A read of a data table file found no free place, app instance {}, limit {}", reader.appInstanceId(),
            limit);

        return new DataTableFileReadLimitExceededException(RETRY_AFTER_SECONDS);
    }

    private record PlaceKey(String tenantId, @Nullable String login, @Nullable Long visitorAppInstanceId) {

        private static PlaceKey of(DataTableFileReader reader) {
            if (reader.login() == null) {
                return new PlaceKey(reader.tenantId(), null, reader.appInstanceId());
            }

            return new PlaceKey(reader.tenantId(), reader.login(), null);
        }
    }
}
