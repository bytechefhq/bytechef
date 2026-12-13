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

package com.bytechef.component.assetfile.action;

import static com.bytechef.component.assetfile.constant.AssetFileConstants.CREATED_AFTER;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.CREATED_BEFORE;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.LIMIT;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.MIME_TYPES;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.MODIFIED_AFTER;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.MODIFIED_BEFORE;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.NAME;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.NAME_MATCH;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.SORT_BY;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.SORT_DIRECTION;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.SOURCE;
import static com.bytechef.component.assetfile.constant.AssetFileConstants.TAG_IDS;
import static com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.dateTime;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.domain.AssetFileSource;
import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.automation.assetfile.service.AssetFileTagService;
import com.bytechef.component.assetfile.AssetFileContextResolver;
import com.bytechef.component.assetfile.util.AssetFileNameMatcher;
import com.bytechef.component.assetfile.util.AssetFileNameMatcher.Mode;
import com.bytechef.component.assetfile.util.AssetFileUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition.OptionsFunction;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property.ValueProperty;
import com.bytechef.platform.tag.domain.Tag;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * @author Ivica Cardic
 */
public class AssetFileFindAction {

    private static final String WILDCARD_SUBTYPE = "/*";

    private final AssetFileSystemFacade assetFileSystemFacade;
    private final AssetFileTagService assetFileTagService;
    private final AssetFileContextResolver contextResolver;

    @SuppressFBWarnings("EI")
    public static ModifiableActionDefinition of(
        AssetFileSystemFacade assetFileSystemFacade, AssetFileTagService assetFileTagService,
        AssetFileContextResolver contextResolver) {

        return new AssetFileFindAction(assetFileSystemFacade, assetFileTagService, contextResolver).build();
    }

    private AssetFileFindAction(
        AssetFileSystemFacade assetFileSystemFacade, AssetFileTagService assetFileTagService,
        AssetFileContextResolver contextResolver) {

        this.assetFileSystemFacade = assetFileSystemFacade;
        this.assetFileTagService = assetFileTagService;
        this.contextResolver = contextResolver;
    }

    private ModifiableActionDefinition build() {
        return action("findAssetFiles")
            .title("Find Asset Files")
            .description(
                "List the asset files of the workspace owning this workflow, in the environment the workflow runs " +
                    "in. Optionally filter by tags, name, MIME type, source and dates, then sort and limit the result.")
            .properties(
                array(TAG_IDS)
                    .label("Tags")
                    .description("Only files tagged with at least one of the given tags are returned.")
                    .items(integer())
                    .options((OptionsFunction<Long>) this::getTagOptions),
                string(NAME)
                    .label("Name")
                    .description("Only files whose name matches this value are returned. Case is ignored."),
                string(NAME_MATCH)
                    .label("Name Match")
                    .description("How the name is compared with each file name.")
                    .options(
                        option("Contains", Mode.CONTAINS.name(), "The file name contains the value."),
                        option("Starts with", Mode.STARTS_WITH.name(), "The file name starts with the value."),
                        option("Ends with", Mode.ENDS_WITH.name(), "The file name ends with the value."),
                        option("Equals", Mode.EQUALS.name(), "The file name is exactly the value."),
                        option(
                            "Glob", Mode.GLOB.name(),
                            "The whole file name matches a glob, where * is any run of characters and ? is one " +
                                "character, e.g. invoice-*.pdf."),
                        option(
                            "Regular expression", Mode.REGEX.name(),
                            "The file name contains a match of a Java regular expression; anchor it with ^ and $ " +
                                "to match the whole name."))
                    .defaultValue(Mode.CONTAINS.name()),
                array(MIME_TYPES)
                    .label("MIME Types")
                    .description(
                        "Only files of one of the given MIME types are returned. Use type/* for a whole family, " +
                            "e.g. image/*.")
                    .items(string())
                    .exampleValue("application/pdf", "image/*"),
                string(SOURCE)
                    .label("Source")
                    .description("Only files from this source are returned.")
                    .options(
                        option("Uploaded", AssetFileSource.USER_UPLOAD.name(), "Files uploaded by a user."),
                        option("AI generated", AssetFileSource.AI_GENERATED.name(), "Files created by an AI agent.")),
                dateTime(CREATED_AFTER)
                    .label("Created After")
                    .description("Only files created at or after this date and time are returned."),
                dateTime(CREATED_BEFORE)
                    .label("Created Before")
                    .description("Only files created before this date and time are returned."),
                dateTime(MODIFIED_AFTER)
                    .label("Modified After")
                    .description("Only files last modified at or after this date and time are returned."),
                dateTime(MODIFIED_BEFORE)
                    .label("Modified Before")
                    .description("Only files last modified before this date and time are returned."),
                string(SORT_BY)
                    .label("Sort By")
                    .description("The field the files are sorted by.")
                    .options(
                        option("Name", SortBy.NAME.name()),
                        option("Size", SortBy.SIZE.name()),
                        option("Created date", SortBy.CREATED_DATE.name()),
                        option("Last modified date", SortBy.LAST_MODIFIED_DATE.name()))
                    .defaultValue(SortBy.LAST_MODIFIED_DATE.name()),
                string(SORT_DIRECTION)
                    .label("Sort Direction")
                    .description("The sort direction. By default names sort A to Z, and sizes and dates sort " +
                        "largest or newest first.")
                    .options(
                        option("Ascending", SortDirection.ASC.name()),
                        option("Descending", SortDirection.DESC.name())),
                integer(LIMIT)
                    .label("Limit")
                    .description("The maximum number of files to return. Leave empty to return every match.")
                    .minValue(1))
            .output(outputSchema(array().items((ValueProperty<?>) AssetFileUtils.assetFileItemSchema())))
            .perform(this::perform);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private List<Option<Long>> getTagOptions(
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> lookupDependsOnPaths,
        String searchText, ActionContext actionContext) {

        long workspaceId = contextResolver.resolveWorkspaceId(actionContext);

        String lowerCaseSearchText = searchText == null ? "" : searchText.toLowerCase(Locale.ROOT);

        List<Tag> tags = assetFileTagService.getAllTags(workspaceId);

        return tags.stream()
            .filter(tag -> containsIgnoreCase(tag.getName(), lowerCaseSearchText))
            .sorted(Comparator.comparing(Tag::getName, String.CASE_INSENSITIVE_ORDER))
            .map(AssetFileFindAction::toTagOption)
            .toList();
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private List<Map<String, Object>> perform(
        Parameters inputParameters, Parameters connectionParameters, ActionContext actionContext) {

        Predicate<AssetFile> filter = buildFilter(inputParameters);
        Comparator<AssetFile> comparator = buildComparator(inputParameters);
        Integer limit = inputParameters.getInteger(LIMIT);

        if (limit != null && limit < 1) {
            throw new IllegalArgumentException("The limit must be at least 1");
        }

        long workspaceId = contextResolver.resolveWorkspaceId(actionContext);
        int environment = contextResolver.resolveEnvironment(actionContext);

        List<Long> tagIds = inputParameters.getList(TAG_IDS, Long.class, List.of());

        List<AssetFile> assetFiles = assetFileSystemFacade.findAllByWorkspaceIdAndEnvironment(
            workspaceId, environment, tagIds);

        List<AssetFile> matchingAssetFiles = assetFiles.stream()
            .filter(filter)
            .sorted(comparator)
            .limit(limit == null ? Long.MAX_VALUE : limit)
            .toList();

        return AssetFileUtils.toMaps(matchingAssetFiles);
    }

    private static Predicate<AssetFile> buildFilter(Parameters inputParameters) {
        Predicate<AssetFile> filter = assetFile -> true;

        String name = inputParameters.getString(NAME);

        if (name != null && !name.isEmpty()) {
            Mode mode = Mode.valueOf(inputParameters.getString(NAME_MATCH, Mode.CONTAINS.name()));

            AssetFileNameMatcher nameMatcher = AssetFileNameMatcher.of(mode, name);

            filter = filter.and(assetFile -> nameMatcher.matches(assetFile.getName()));
        }

        List<String> mimeTypes = inputParameters.getList(MIME_TYPES, String.class, List.of());

        List<String> lowerCaseMimeTypes = mimeTypes.stream()
            .filter(mimeType -> mimeType != null && !mimeType.isBlank())
            .map(AssetFileFindAction::normalizeMimeType)
            .toList();

        if (!lowerCaseMimeTypes.isEmpty()) {
            filter = filter.and(assetFile -> matchesMimeType(assetFile.getMimeType(), lowerCaseMimeTypes));
        }

        String source = inputParameters.getString(SOURCE);

        if (source != null && !source.isEmpty()) {
            AssetFileSource assetFileSource = AssetFileSource.valueOf(source);

            filter = filter.and(assetFile -> assetFile.getSource() == assetFileSource);
        }

        filter = andAtOrAfter(filter, inputParameters.getLocalDateTime(CREATED_AFTER), AssetFile::getCreatedDate);
        filter = andBefore(filter, inputParameters.getLocalDateTime(CREATED_BEFORE), AssetFile::getCreatedDate);
        filter = andAtOrAfter(
            filter, inputParameters.getLocalDateTime(MODIFIED_AFTER), AssetFile::getLastModifiedDate);
        filter = andBefore(filter, inputParameters.getLocalDateTime(MODIFIED_BEFORE), AssetFile::getLastModifiedDate);

        return filter;
    }

    private static Predicate<AssetFile> andAtOrAfter(
        Predicate<AssetFile> filter, LocalDateTime localDateTime, Function<AssetFile, Instant> dateGetter) {

        if (localDateTime == null) {
            return filter;
        }

        Instant instant = toInstant(localDateTime);

        return filter.and(assetFile -> {
            Instant date = dateGetter.apply(assetFile);

            return date != null && !date.isBefore(instant);
        });
    }

    private static Predicate<AssetFile> andBefore(
        Predicate<AssetFile> filter, LocalDateTime localDateTime, Function<AssetFile, Instant> dateGetter) {

        if (localDateTime == null) {
            return filter;
        }

        Instant instant = toInstant(localDateTime);

        return filter.and(assetFile -> {
            Instant date = dateGetter.apply(assetFile);

            return date != null && date.isBefore(instant);
        });
    }

    private static Comparator<AssetFile> buildComparator(Parameters inputParameters) {
        SortBy sortBy = SortBy.valueOf(inputParameters.getString(SORT_BY, SortBy.LAST_MODIFIED_DATE.name()));

        String sortDirectionName = inputParameters.getString(SORT_DIRECTION);

        SortDirection sortDirection = sortDirectionName == null || sortDirectionName.isEmpty()
            ? sortBy.defaultDirection : SortDirection.valueOf(sortDirectionName);

        Comparator<AssetFile> comparator = switch (sortBy) {
            case NAME -> Comparator.comparing(
                AssetFile::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
            case SIZE -> Comparator.comparingLong(AssetFile::getSizeBytes);
            case CREATED_DATE -> Comparator.comparing(
                AssetFile::getCreatedDate, Comparator.nullsLast(Comparator.naturalOrder()));
            case LAST_MODIFIED_DATE -> Comparator.comparing(
                AssetFile::getLastModifiedDate, Comparator.nullsLast(Comparator.naturalOrder()));
        };

        if (sortDirection == SortDirection.DESC) {
            comparator = comparator.reversed();
        }

        return comparator.thenComparing(AssetFile::getId, Comparator.nullsLast(Comparator.naturalOrder()));
    }

    private static boolean containsIgnoreCase(String value, String lowerCaseSearchText) {
        if (lowerCaseSearchText.isEmpty()) {
            return true;
        }

        if (value == null) {
            return false;
        }

        String lowerCaseValue = value.toLowerCase(Locale.ROOT);

        return lowerCaseValue.contains(lowerCaseSearchText);
    }

    private static boolean matchesMimeType(String mimeType, List<String> lowerCaseMimeTypes) {
        if (mimeType == null) {
            return false;
        }

        int parameterIndex = mimeType.indexOf(';');

        String baseMimeType = parameterIndex < 0 ? mimeType : mimeType.substring(0, parameterIndex);

        String lowerCaseBaseMimeType = normalizeMimeType(baseMimeType);

        for (String lowerCaseMimeType : lowerCaseMimeTypes) {
            if (lowerCaseMimeType.equals("*") || lowerCaseMimeType.equals("*/*")) {
                return true;
            }

            if (lowerCaseMimeType.endsWith(WILDCARD_SUBTYPE)) {
                String type = lowerCaseMimeType.substring(0, lowerCaseMimeType.length() - 1);

                if (lowerCaseBaseMimeType.startsWith(type)) {
                    return true;
                }
            } else if (lowerCaseBaseMimeType.equals(lowerCaseMimeType)) {
                return true;
            }
        }

        return false;
    }

    private static String normalizeMimeType(String mimeType) {
        String strippedMimeType = mimeType.strip();

        return strippedMimeType.toLowerCase(Locale.ROOT);
    }

    private static Option<Long> toTagOption(Tag tag) {
        long tagId = Objects.requireNonNull(tag.getId(), "tag id");

        return option(tag.getName(), tagId);
    }

    private static Instant toInstant(LocalDateTime localDateTime) {
        ZonedDateTime zonedDateTime = localDateTime.atZone(ZoneId.systemDefault());

        return zonedDateTime.toInstant();
    }

    private enum SortBy {
        NAME(SortDirection.ASC),
        SIZE(SortDirection.DESC),
        CREATED_DATE(SortDirection.DESC),
        LAST_MODIFIED_DATE(SortDirection.DESC);

        private final SortDirection defaultDirection;

        SortBy(SortDirection defaultDirection) {
            this.defaultDirection = defaultDirection;
        }
    }

    private enum SortDirection {
        ASC, DESC
    }
}
