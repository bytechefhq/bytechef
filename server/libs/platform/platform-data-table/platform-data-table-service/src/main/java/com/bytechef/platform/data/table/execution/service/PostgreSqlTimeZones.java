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

package com.bytechef.platform.data.table.execution.service;

import com.bytechef.platform.data.table.execution.exception.DataTableUnknownTimeZoneException;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
final class PostgreSqlTimeZones {

    static final Map<String, String> CURRENT_NAMES = Map.ofEntries(
        Map.entry("Africa/Asmera", "Africa/Asmara"),
        Map.entry("America/Argentina/ComodRivadavia", "America/Argentina/Catamarca"),
        Map.entry("America/Buenos_Aires", "America/Argentina/Buenos_Aires"),
        Map.entry("America/Catamarca", "America/Argentina/Catamarca"),
        Map.entry("America/Cordoba", "America/Argentina/Cordoba"),
        Map.entry("America/Fort_Wayne", "America/Indiana/Indianapolis"),
        Map.entry("America/Godthab", "America/Nuuk"),
        Map.entry("America/Indianapolis", "America/Indiana/Indianapolis"),
        Map.entry("America/Jujuy", "America/Argentina/Jujuy"),
        Map.entry("America/Knox_IN", "America/Indiana/Knox"),
        Map.entry("America/Louisville", "America/Kentucky/Louisville"),
        Map.entry("America/Mendoza", "America/Argentina/Mendoza"),
        Map.entry("America/Rosario", "America/Argentina/Cordoba"),
        Map.entry("Antarctica/South_Pole", "Antarctica/McMurdo"),
        Map.entry("Asia/Ashkhabad", "Asia/Ashgabat"),
        Map.entry("Asia/Calcutta", "Asia/Kolkata"),
        Map.entry("Asia/Choibalsan", "Asia/Ulaanbaatar"),
        Map.entry("Asia/Chungking", "Asia/Shanghai"),
        Map.entry("Asia/Dacca", "Asia/Dhaka"),
        Map.entry("Asia/Katmandu", "Asia/Kathmandu"),
        Map.entry("Asia/Macao", "Asia/Macau"),
        Map.entry("Asia/Rangoon", "Asia/Yangon"),
        Map.entry("Asia/Saigon", "Asia/Ho_Chi_Minh"),
        Map.entry("Asia/Thimbu", "Asia/Thimphu"),
        Map.entry("Asia/Ujung_Pandang", "Asia/Makassar"),
        Map.entry("Asia/Ulan_Bator", "Asia/Ulaanbaatar"),
        Map.entry("Atlantic/Faeroe", "Atlantic/Faroe"),
        Map.entry("Australia/ACT", "Australia/Sydney"),
        Map.entry("Australia/LHI", "Australia/Lord_Howe"),
        Map.entry("Australia/NSW", "Australia/Sydney"),
        Map.entry("Australia/North", "Australia/Darwin"),
        Map.entry("Australia/Queensland", "Australia/Brisbane"),
        Map.entry("Australia/South", "Australia/Adelaide"),
        Map.entry("Australia/Tasmania", "Australia/Hobart"),
        Map.entry("Australia/Victoria", "Australia/Melbourne"),
        Map.entry("Australia/West", "Australia/Perth"),
        Map.entry("Brazil/Acre", "America/Rio_Branco"),
        Map.entry("Brazil/DeNoronha", "America/Noronha"),
        Map.entry("Brazil/East", "America/Sao_Paulo"),
        Map.entry("Brazil/West", "America/Manaus"),
        Map.entry("CET", "Europe/Brussels"),
        Map.entry("CST6CDT", "America/Chicago"),
        Map.entry("Canada/Atlantic", "America/Halifax"),
        Map.entry("Canada/Central", "America/Winnipeg"),
        Map.entry("Canada/Eastern", "America/Toronto"),
        Map.entry("Canada/Mountain", "America/Edmonton"),
        Map.entry("Canada/Newfoundland", "America/St_Johns"),
        Map.entry("Canada/Pacific", "America/Vancouver"),
        Map.entry("Canada/Saskatchewan", "America/Regina"),
        Map.entry("Canada/Yukon", "America/Whitehorse"),
        Map.entry("Chile/Continental", "America/Santiago"),
        Map.entry("Chile/EasterIsland", "Pacific/Easter"),
        Map.entry("Cuba", "America/Havana"),
        Map.entry("EET", "Europe/Athens"),
        Map.entry("EST5EDT", "America/New_York"),
        Map.entry("Egypt", "Africa/Cairo"),
        Map.entry("Eire", "Europe/Dublin"),
        Map.entry("Europe/Kiev", "Europe/Kyiv"),
        Map.entry("Europe/Uzhgorod", "Europe/Kyiv"),
        Map.entry("Europe/Zaporozhye", "Europe/Kyiv"),
        Map.entry("GB", "Europe/London"),
        Map.entry("GB-Eire", "Europe/London"),
        Map.entry("Hongkong", "Asia/Hong_Kong"),
        Map.entry("Iceland", "Atlantic/Reykjavik"),
        Map.entry("Iran", "Asia/Tehran"),
        Map.entry("Israel", "Asia/Jerusalem"),
        Map.entry("Jamaica", "America/Jamaica"),
        Map.entry("Japan", "Asia/Tokyo"),
        Map.entry("Kwajalein", "Pacific/Kwajalein"),
        Map.entry("Libya", "Africa/Tripoli"),
        Map.entry("MET", "Europe/Brussels"),
        Map.entry("MST7MDT", "America/Denver"),
        Map.entry("Mexico/BajaNorte", "America/Tijuana"),
        Map.entry("Mexico/BajaSur", "America/Mazatlan"),
        Map.entry("Mexico/General", "America/Mexico_City"),
        Map.entry("NZ", "Pacific/Auckland"),
        Map.entry("NZ-CHAT", "Pacific/Chatham"),
        Map.entry("Navajo", "America/Denver"),
        Map.entry("PRC", "Asia/Shanghai"),
        Map.entry("PST8PDT", "America/Los_Angeles"),
        Map.entry("Pacific/Enderbury", "Pacific/Kanton"),
        Map.entry("Pacific/Ponape", "Pacific/Pohnpei"),
        Map.entry("Pacific/Truk", "Pacific/Chuuk"),
        Map.entry("Poland", "Europe/Warsaw"),
        Map.entry("Portugal", "Europe/Lisbon"),
        Map.entry("ROK", "Asia/Seoul"),
        Map.entry("Singapore", "Asia/Singapore"),
        Map.entry("Turkey", "Europe/Istanbul"),
        Map.entry("US/Alaska", "America/Anchorage"),
        Map.entry("US/Aleutian", "America/Adak"),
        Map.entry("US/Arizona", "America/Phoenix"),
        Map.entry("US/Central", "America/Chicago"),
        Map.entry("US/East-Indiana", "America/Indiana/Indianapolis"),
        Map.entry("US/Eastern", "America/New_York"),
        Map.entry("US/Hawaii", "Pacific/Honolulu"),
        Map.entry("US/Indiana-Starke", "America/Indiana/Knox"),
        Map.entry("US/Michigan", "America/Detroit"),
        Map.entry("US/Mountain", "America/Denver"),
        Map.entry("US/Pacific", "America/Los_Angeles"),
        Map.entry("US/Samoa", "Pacific/Pago_Pago"),
        Map.entry("W-SU", "Europe/Moscow"),
        Map.entry("WET", "Europe/Lisbon"));

    private static final String SYSTEM_V_PREFIX = "SystemV/";

    private PostgreSqlTimeZones() {
    }

    static String getName(ZoneId timeZone) {
        if (timeZone.normalized() instanceof ZoneOffset zoneOffset) {
            int totalSeconds = zoneOffset.getTotalSeconds();

            return totalSeconds == 0 ? "UTC" : String.valueOf(ZoneOffset.ofTotalSeconds(-totalSeconds));
        }

        String id = timeZone.getId();

        if (id.startsWith(SYSTEM_V_PREFIX)) {
            throw new DataTableUnknownTimeZoneException(timeZone);
        }

        return CURRENT_NAMES.getOrDefault(id, id);
    }
}
