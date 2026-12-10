/*
 * Copyright (Change Date see Readme), gematik GmbH
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * ******
 *
 * For additional notes and disclaimer from gematik and in case of changes by gematik find details in the "Readme" file.
 */

package de.gematik.prepare;

import static de.gematik.combine.model.ItemRole.CANDIDATE;
import static de.gematik.combine.model.ItemRole.PARTNER;
import static de.gematik.prepare.pooling.strategies.MatchStrategy.MATCHING;
import static de.gematik.utils.Utils.ensureDirectory;
import static de.gematik.utils.Utils.getItemAsString;
import static de.gematik.utils.Utils.writeErrors;
import static java.lang.String.format;
import static java.lang.String.join;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Objects.nonNull;
import static java.util.stream.Collectors.toCollection;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.gematik.BaseMojo;
import de.gematik.combine.model.CombineItem;
import de.gematik.combine.model.ItemRole;
import de.gematik.prepare.pooling.GroupMatchStrategyType;
import de.gematik.prepare.pooling.GroupMatcher;
import de.gematik.prepare.pooling.PoolGroup;
import de.gematik.prepare.pooling.PoolGroupParser;
import de.gematik.prepare.pooling.Pooler;
import de.gematik.utils.request.ApiRequester;
import de.gematik.utils.request.RequesterClient;
import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.inject.Inject;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.SneakyThrows;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.logging.Log;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.json.JSONObject;

/** Plugin for filling empty gherkin tables with generated combinations */
@Mojo(name = "prepare-items", defaultPhase = LifecyclePhase.GENERATE_TEST_SOURCES)
@Setter
@RequiredArgsConstructor(onConstructor_ = @Inject)
public class PrepareItemsMojo extends BaseMojo {

  public static final String FAILED_REQ_WARN_MESSAGE =
      "=== Caution!!! The generated file contains less items than your input! ==="
          + "\n             === This is because of the following errors: ===";
  public static final String CONFIG_FAIL_WARN_MESSAGE =
      "=== Caution!!! The generated file is significantly different from your input! ==="
          + "\n          === This is because of the following config errors: ===";
  public static final String USED_GROUPS_FILE_NAME = "usedGroups.json";

  @Getter @Setter private static PrepareItemsMojo instance;
  private final RequesterClient requesterClient;
  private final ApiRequester apiRequester;

  /** Location to info */
  @Parameter(property = "infoResourceLocation")
  String infoResourceLocation;

  /** Expression and tag to set if expression is true */
  @Parameter(property = "tagExpressions")
  List<TagExpression> tagExpressions;

  /** List of Expressions that set as property */
  @Parameter(property = "propertyExpressions")
  List<PropertyExpression> propertyExpressions;

  /** Name a list of lists that should be used and how often. */
  @Parameter(property = "poolGroups")
  @Getter
  List<PoolGroup> poolGroups;

  /** Name of all groups of items in combine_items.json explicitly not to use */
  @Parameter(property = "excludedGroups")
  List<String> excludedGroups;

  /** Size of to use different groups */
  @Parameter(property = "poolSize", defaultValue = "0")
  int poolSize;

  /**
   * This is another way to define poolGroups. Will override 'poolGroups' Pattern GroupPattern is
   * mandatory. Amount == (0 || null) means all, Strategy == null -> default strategy
   * <PoolGroup><GroupPattern>|<GroupPattern>,<Amount>,<Strategy></PoolGroup>;<PoolGroup><GroupPattern>|<GroupPattern>,<Amount>,<Strategy></PoolGroup>
   */
  @Parameter(property = "poolGroupString")
  String poolGroupString;

  /**
   * Activates candidate/partner mode together with {@link #partnerGroupString}. Same syntax as
   * {@link #poolGroupString}. Every selected item gets the role CANDIDATE. Candidates are tested
   * against partners instead of against each other.
   */
  @Parameter(property = "candidateGroupString")
  String candidateGroupString;

  /**
   * Activates candidate/partner mode together with {@link #candidateGroupString}. Same syntax as
   * {@link #poolGroupString}. Every selected item gets the role PARTNER (fixed reference partner).
   */
  @Parameter(property = "partnerGroupString")
  String partnerGroupString;

  /** Default matching strategy. If no strategy is named in poolGroup this will be applied */
  @Parameter(property = "defaultMatchStrategy", defaultValue = "WILDCARD")
  @Getter
  GroupMatchStrategyType defaultMatchStrategy;

  /** Parameter to decide if prepare-execution should be run */
  @Parameter(property = "skipPrep", defaultValue = "false")
  boolean skipPrep;

  /** Parameter to decide what format the environment variables should have */
  @Parameter(property = "envVarFormat")
  String envVarFormat;

  /**
   * Fields not known to the info API will be evaluated as false, instead of null and leading to an
   * error.
   */
  @Parameter(property = "acceptUnknownInfo", defaultValue = "true")
  boolean acceptUnknownInfo;

  private ItemsCreator itemsCreator;
  private List<CombineItem> items;
  private Pooler pooler;
  private PrepareItemsConfig config;
  private List<PoolGroup> candidatePoolGroups = List.of();
  private List<PoolGroup> partnerPoolGroups = List.of();
  private boolean candidatePartnerMode;

  public static Log getPluginLog() {
    return instance.getLog();
  }

  @Override
  public void execute() throws MojoExecutionException, MojoFailureException {
    if (this.isSkip() || skipPrep) {
      getLog().warn("Preparation of items file got skipped due configuration");
      return;
    }
    setInstance(this);
    checkExpressionSetCorrectly();
    getLog().info("Going to preprocess " + getCombineItemsFile());
    candidatePartnerMode = isCandidatePartnerMode();
    if (candidatePartnerMode) {
      items = poolCandidatesAndPartners();
    } else {
      items = poolItems();
    }
    writeUsedGroupsToFile(items);
    requesterClient
        .proxy(getProxyHost(), getProxyPort())
        .noProxyHosts(getNoProxyHosts())
        .tls(getTruststore(), getTruststorePw(), getClientCertStore(), getClientCertStorePw())
        .build();
    apiRequester.setAllowedResponses(
        config.getAcceptedResponseFamilies(), config.getAllowedResponseCodes());
    run();
  }

  private List<CombineItem> poolItems() throws MojoExecutionException {
    if (StringUtils.isNotBlank(poolGroupString)) {
      getLog().info("String is used to create poolGroups. Overrides other configuration!");
      this.poolGroups = new PoolGroupParser().transformStringToGroups(poolGroupString);
    }
    poolGroups = withDefaultStrategy(poolGroups);
    config = getCreateItemsConfig();
    itemsCreator = new ItemsCreator(config);
    pooler = new Pooler(config);
    return pooler.pool();
  }

  private boolean isCandidatePartnerMode() throws MojoExecutionException {
    boolean candidatesSet = StringUtils.isNotBlank(candidateGroupString);
    boolean partnersSet = StringUtils.isNotBlank(partnerGroupString);
    if (candidatesSet != partnersSet) {
      throw new MojoExecutionException(
          "Candidate/partner mode needs both 'candidateGroupString' and 'partnerGroupString'");
    }
    if (!candidatesSet) {
      return false;
    }
    if (StringUtils.isNotBlank(poolGroupString) || (nonNull(poolGroups) && !poolGroups.isEmpty())) {
      throw new MojoExecutionException(
          "'poolGroupString'/'poolGroups' must not be used together with "
              + "'candidateGroupString' and 'partnerGroupString'");
    }
    if (poolSize > 0) {
      throw new MojoExecutionException(
          "'poolSize' must not be used together with "
              + "'candidateGroupString' and 'partnerGroupString'");
    }
    return true;
  }

  private List<CombineItem> poolCandidatesAndPartners() throws MojoExecutionException {
    getLog().info("Candidate/partner mode is active");
    PoolGroupParser parser = new PoolGroupParser();
    candidatePoolGroups = withDefaultStrategy(parser.transformStringToGroups(candidateGroupString));
    partnerPoolGroups = withDefaultStrategy(parser.transformStringToGroups(partnerGroupString));
    poolGroups = new ArrayList<>(candidatePoolGroups);
    poolGroups.addAll(partnerPoolGroups);
    config = getCreateItemsConfig();
    itemsCreator = new ItemsCreator(config);
    pooler = new Pooler(config);

    List<CombineItem> candidates =
        new Pooler(config.toBuilder().poolGroups(candidatePoolGroups).build()).pool();
    List<CombineItem> partners =
        new Pooler(config.toBuilder().poolGroups(partnerPoolGroups).build()).pool();
    checkNoOverlap(candidates, partners);

    candidates.forEach(item -> item.setRole(CANDIDATE));
    partners.forEach(item -> item.setRole(PARTNER));
    List<CombineItem> result = new ArrayList<>(candidates);
    result.addAll(partners);
    return result;
  }

  private void checkNoOverlap(List<CombineItem> candidates, List<CombineItem> partners)
      throws MojoExecutionException {
    List<String> overlaps =
        candidates.stream()
            .filter(partners::contains)
            .map(
                item ->
                    format(
                        "%s (groups %s) matches candidate pattern(s) %s and partner pattern(s) %s",
                        getItemAsString(item),
                        item.getGroups(),
                        groupsContainingItem(item, candidatePoolGroups),
                        groupsContainingItem(item, partnerPoolGroups)))
            .toList();
    if (!overlaps.isEmpty()) {
      throw new MojoExecutionException(
          "Items must not be candidate and partner at the same time ->\n"
              + join("\n", overlaps));
    }
  }

  private static List<String> groupsContainingItem(CombineItem item, List<PoolGroup> groups) {
    return groups.stream()
        .filter(
            group ->
                new GroupMatcher(group.getGroupPattern(), group.getStrategy())
                    .order(item)
                    .equals(MATCHING))
        .map(PoolGroup::toPoolGroupString)
        .toList();
  }

  private List<PoolGroup> withDefaultStrategy(List<PoolGroup> groups) {
    return groups.stream()
        .map(
            poolGroup -> {
              if (poolGroup.getStrategy() == null) {
                poolGroup.setStrategy(defaultMatchStrategy);
              }
              return poolGroup;
            })
        .collect(toCollection(ArrayList::new));

  }

  protected void checkExpressionSetCorrectly() throws MojoExecutionException {
    Optional<TagExpression> checkTag =
        tagExpressions.stream()
            .filter(tagExpression ->
                tagExpression.getExpression() == null || tagExpression.getTag() == null)
            .findAny();
    if (checkTag.isPresent()) {
      throw new MojoExecutionException(
          format(
              "Erroneous configuration: missing %s in %s",
              checkTag.get().getExpression() == null ? "expression" : "tag", checkTag.get()));
    }
    Optional<PropertyExpression> checkProperty =
        propertyExpressions.stream()
            .filter(propertyExpression ->
                propertyExpression.getExpression() == null
                    || propertyExpression.getProperty() == null)
            .findAny();
    if (checkProperty.isPresent()) {
      throw new MojoExecutionException(
          format(
              "Erroneous configuration: missing %s in %s",
              checkProperty.get().getExpression() == null ? "expression" : "property",
              checkProperty.get()));
    }
  }

  protected void run() throws MojoExecutionException {
    List<CombineItem> processedItems =
        items.stream().map(this::processItem).filter(Objects::nonNull).toList();
    boolean requestsOk = apiErrors.isEmpty() || !isBreakOnFailedRequest();
    boolean contextOk = itemsCreator.getContextErrors().isEmpty() || !isBreakOnContextError();
    writeErrors(
        getGeneratedCombineItemsDir(),
        getClass().getSimpleName(),
        apiErrors,
        FAILED_REQ_WARN_MESSAGE,
        false);
    writeErrors(
        getGeneratedCombineItemsDir(),
        getClass().getSimpleName(),
        itemsCreator.getContextErrors(),
        CONFIG_FAIL_WARN_MESSAGE,
        apiErrors.isEmpty());
    if (requestsOk && contextOk) {
      getLog()
          .info(
              format(
                  "Successfully processed %s items, writing to file %s",
                  processedItems.size(), getCombineItemsFile()));
      writeItemsToFile(processedItems);
    }
    if (!requestsOk) {
      throw new MojoExecutionException(
          "Error occurred for following API`s ->\n" + join("\n", apiErrors));
    }
    if (!contextOk) {
      throw new MojoExecutionException(
          "Different tags or properties where found ->\n"
              + join("\n", itemsCreator.getContextErrors()));
    }
  }

  private CombineItem processItem(CombineItem item) {
    String url = item.getUrl() == null ? item.getValue() : item.getUrl();
    try {
      getLog().info("Connecting to " + url);
      Map<?, ?> apiInfo =
          getApiInfo(nonNull(infoResourceLocation) ? url + infoResourceLocation : url);
      itemsCreator.evaluateExpressions(item, apiInfo);
      return item;
    } catch (MojoExecutionException ex) {
      apiErrors.add(getItemAsString(item) + " -> not reachable");
      getLog().error("Could not connect to api: " + getItemAsString(item) + "\n" + ex.getMessage());
    } catch (JsonProcessingException ex) {
      apiErrors.add(url + " -> could not parse JSON");
      getLog().error("Could not parse JSON from " + url, ex);
    }
    return null;
  }

  private Map<?, ?> getApiInfo(String url) throws MojoExecutionException, JsonProcessingException {
    String apiResponse = apiRequester.getApiResponse(url);
    return new ObjectMapper().readValue(apiResponse, Map.class);
  }

  @SneakyThrows
  private void writeItemsToFile(List<CombineItem> items) {
    File file =
        new File(
            ensureDirectory(getGeneratedCombineItemsDir()),
            new File(getCombineItemsFile()).getName());
    getLog().info("Created new combine item file -> " + file.getAbsolutePath());
    FileUtils.writeStringToFile(
        file, new ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(items), UTF_8);
  }

  @SneakyThrows
  private void writeUsedGroupsToFile(List<CombineItem> finalListOfItems) {
    Map<String, List<String>> usedGroups = mapUsedGroups(finalListOfItems);
    List<String> usedItems =
        finalListOfItems.stream().map(CombineItem::produceValueUrl).toList();
    JSONObject result = new JSONObject();
    result.put("usedGroups", usedGroups);
    result.put("excludedGroups", excludedGroups);
    result.put("poolGroups", poolGroups);
    result.put("usedItems", usedItems);
    if (candidatePartnerMode) {
      Map<String, List<String>> candidateGroups =
          mapUsedGroups(itemsWithRole(finalListOfItems, CANDIDATE));
      Map<String, List<String>> partnerGroups =
          mapUsedGroups(itemsWithRole(finalListOfItems, PARTNER));
      result.put("candidateGroups", candidateGroups);
      result.put("partnerGroups", partnerGroups);
      System.setProperty("cutest.plugin.groups.candidates", mapGroupsToString(candidateGroups));
      System.setProperty("cutest.plugin.groups.partners", mapGroupsToString(partnerGroups));
    }
    File file = getUsedGroupsFile();
    ensureDirectory(file.getParentFile());
    FileUtils.writeStringToFile(file, result.toString(), UTF_8);
    System.setProperty("cutest.plugin.groups.usedGroups", mapGroupsToString(usedGroups));
    System.setProperty("cutest.plugin.groups.excluded", mapToString(",", excludedGroups));
    System.setProperty(
        "cutest.plugin.groups.poolGroupString",
        mapToString(";", poolGroups.stream().map(PoolGroup::toPoolGroupString).toList()));
    System.setProperty("cutest.plugin.groups.usedItems", mapToString(",", usedItems));
    getLog().info("Created new used group file -> " + file.getAbsolutePath());
  }

  public File getUsedGroupsFile() {
    return new File(getGeneratedCombineItemsDir(), USED_GROUPS_FILE_NAME);
  }

  private Map<String, List<String>> mapUsedGroups(List<CombineItem> itemList) {
    return itemList.stream()
        .map(CombineItem::getGroups)
        .flatMap(Collection::stream)
        .distinct()
        .filter(pooler::matchAny)
        .collect(
            Collectors.toMap(
                String::toString,
                group ->
                    itemList.stream()
                        .filter(item -> item.getGroups().contains(group))
                        .map(CombineItem::produceValueUrl)
                        .toList()));
  }

  private static List<CombineItem> itemsWithRole(List<CombineItem> itemList, ItemRole role) {
    return itemList.stream().filter(item -> item.getRole() == role).toList();
  }

  private String mapGroupsToString(Map<String, List<String>> map) {
    StringBuilder sb = new StringBuilder();
    map.forEach(
        (group, itemList) -> sb.append(" [" + group + "]: " + mapToString(" | ", itemList)));
    return sb.toString();
  }

  private String mapToString(String defaultDelimiter, List<String> usedItems) {
    if ("html".equalsIgnoreCase(envVarFormat)) {
      return usedItems.stream()
          .map(item -> "<div>" + item + "</div>")
          .collect(Collectors.joining());
    }
    return join(defaultDelimiter, usedItems);
  }

  private PrepareItemsConfig getCreateItemsConfig() {
    return PrepareItemsConfig.builder()
        .combineItemsFile(getCombineItemsFile())
        .infoResourceLocation(infoResourceLocation)
        .tagExpressions(tagExpressions)
        .propertyExpressions(propertyExpressions)
        .poolGroups(poolGroups)
        .excludedGroups(excludedGroups)
        .poolSize(poolSize)
        .defaultMatchStrategy(defaultMatchStrategy)
        .acceptedResponseFamilies(getAcceptedResponseFamilies())
        .allowedResponseCodes(getAllowedResponseCodes())
        .acceptUnknownInfo(acceptUnknownInfo)
        .build();
  }
}
