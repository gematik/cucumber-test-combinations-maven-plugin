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
import static de.gematik.prepare.pooling.GroupMatchStrategyType.WILDCARD;
import static de.gematik.utils.Utils.getItemsToCombine;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Arrays.stream;
import static java.util.Comparator.comparing;
import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import de.gematik.combine.model.CombineItem;
import de.gematik.prepare.pooling.PoolGroup;
import lombok.SneakyThrows;
import org.apache.commons.io.FileUtils;
import org.apache.maven.plugin.MojoExecutionException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

class PrepareItemsMojoTest extends AbstractPrepareTest {

  public static final String ONLY_VALUE_JSON = "src/test/resources/input/inputOnlyValue.json";
  public static final String URL_VALUE_JSON = "src/test/resources/input/inputValueAndUrl.json";
  public static final String POOL_TEST = "src/test/resources/input/poolTest.json";
  
  private static final String CANDIDATE_GROUP = "A";
  private static final String PARTNER_GROUP = "C";
  private static final String TESTDRIVER_WITH_SAME_GROUP = "B";

  @Test
  @SneakyThrows
  void shouldCreateNewCombineItemsFileAndGiveItToCombineMojo() {
    // arrange
    mojo.setCombineItemsFile(ONLY_VALUE_JSON);
    mojo.setItems(getItemsToCombine(new File(ONLY_VALUE_JSON), mojo));
    File outputDir = mojo.getGeneratedCombineItemsDir();
    FileUtils.deleteDirectory(mojo.getGeneratedCombineItemsDir());
    outputDir.mkdirs();
    long filesBefore =
        stream(requireNonNull(outputDir.listFiles()))
            .filter(e -> e.getName().endsWith(".json"))
            .count();
    // act
    mojo.run();
    // assert
    long filesAfter =
        stream(requireNonNull(outputDir.listFiles()))
            .filter(e -> e.getName().endsWith(".json"))
            .count();
    assertThat(filesBefore + 1).isEqualTo(filesAfter);
  }

  @Test
  @SneakyThrows
  void shouldUseUrlNotValue() {
    // arrange
    mojo.setCombineItemsFile(URL_VALUE_JSON);
    mojo.setItems(getItemsToCombine(new File(URL_VALUE_JSON), mojo));
    mojo.getGeneratedCombineItemsDir().mkdirs();
    // act
    mojo.run();
    // assert
    verify(apiRequester, times(3)).getApiResponse(startsWith("http://localhost:80"));
  }

  @Test
  @SneakyThrows
  void shouldUseValueBecauseUrlNotPresent() {
    // arrange
    mojo.setCombineItemsFile(ONLY_VALUE_JSON);
    mojo.setItems(getItemsToCombine(new File(ONLY_VALUE_JSON), mojo));
    mojo.getGeneratedCombineItemsDir().mkdirs();
    // act
    mojo.run();
    // assert
    verify(apiRequester, times(3)).getApiResponse(startsWith("API-"));
  }

  @Test
  @SneakyThrows
  void shouldNotThrowButDeleteNotReachableApi() {
    // arrange
    List<CombineItem> items = getItemsToCombine(new File(ONLY_VALUE_JSON), mojo);
    int amountBefore = items.size();
    mojo.setItems(items);
    mojo.setCombineItemsFile(ONLY_VALUE_JSON);
    mojo.setBreakOnFailedRequest(false);
    doThrow(new MojoExecutionException("Could not reach"))
        .when(apiRequester)
        .getApiResponse(items.get(1).getValue());
    // assert
    assertThatNoException().isThrownBy(mojo::run);
    String fileName = new File(ONLY_VALUE_JSON).getName();
    File generatedFile =
        stream(requireNonNull(mojo.getGeneratedCombineItemsDir().listFiles()))
            .filter(e -> e.getName().endsWith(fileName))
            .max(comparing(File::getName))
            .orElseThrow();
    List<CombineItem> itemsToCombine =
        getItemsToCombine(new File(generatedFile.getAbsolutePath()), mojo);
    assertThat(itemsToCombine).hasSize(amountBefore - 1);
  }

  static Stream<Arguments> getWrong() {
    return Stream.of(
        Arguments.of("property", List.of(new PropertyExpression(null, "exp")), List.of()),
        Arguments.of("expression", List.of(new PropertyExpression("prop", null)), List.of()),
        Arguments.of("tag", List.of(), List.of(new TagExpression(null, "exp"))),
        Arguments.of("expression", List.of(), List.of(new TagExpression("tag", null))));
  }

  @ParameterizedTest
  @SneakyThrows
  @MethodSource("getWrong")
  void shouldThrowExceptionIfValueIsMissingInExpression(
      String missingType, List<PropertyExpression> properties, List<TagExpression> tags) {
    // arrange

    mojo.setTagExpressions(tags);
    mojo.setPropertyExpressions(properties);
    // assert
    assertThatThrownBy(() -> mojo.checkExpressionSetCorrectly())
        .isInstanceOf(MojoExecutionException.class)
        .message()
        .startsWith("Erroneous configuration: missing " + missingType + " in ");
  }

  @Test
  @SneakyThrows
  void shouldThrowExceptionIfTagOrPropertyMismatch() {
    when(itemsCreator.getContextErrors()).thenReturn(List.of("Some Error"));
    mojo.setItems(List.of());
    mojo.setBreakOnContextError(true);
    assertThatThrownBy(() -> mojo.run())
        .isInstanceOf(MojoExecutionException.class)
        .message()
        .startsWith("Different tags or properties where found");
  }

  @Test
  @SneakyThrows
  @SuppressWarnings("java:S2699")
  void shouldNotThrowExceptionIfTagOrPropertyMismatch() {
    when(itemsCreator.getContextErrors()).thenReturn(List.of("Some Error"));
    mojo.setItems(List.of());
    mojo.setBreakOnContextError(false);
    mojo.setCombineItemsFile(ONLY_VALUE_JSON);
    mojo.run();
  }

  @Test
  @SneakyThrows
  void shouldCreateUsedGroupCorrectly() {
    // arrange
    mojo.setCombineItemsFile(POOL_TEST);
    mojo.setDefaultMatchStrategy(WILDCARD);
    mojo.setPropertyExpressions(List.of());
    mojo.setTagExpressions(List.of());
    mojo.setExcludedGroups(List.of("excluded"));
    mojo.setPoolGroupString("A");
    // act
    mojo.execute();
    // assert
    String jsonString = FileUtils.readFileToString(mojo.getUsedGroupsFile(), UTF_8);
    List<String> usedItems = JsonPath.read(jsonString, "$.usedItems");
    List<PoolGroup> poolGroups = JsonPath.read(jsonString, "$.poolGroups");
    List<String> usedGroups = JsonPath.read(jsonString, "$.usedGroups.A");
    Assertions.assertAll(
        () -> assertThat(usedItems).hasSize(2),
        () -> assertThat(poolGroups).hasSize(1),
        () -> assertThat(usedGroups).hasSize(2),
        () -> assertThat(usedGroups).containsExactlyInAnyOrder("API-1", "API-2"));
  }

  @Test
  @SneakyThrows
  void shouldAddRandomlySelectedGroupToPoolGroups() {
    // arrange
    mojo.setCombineItemsFile(POOL_TEST);
    mojo.setDefaultMatchStrategy(WILDCARD);
    mojo.setPropertyExpressions(List.of());
    mojo.setTagExpressions(List.of());
    mojo.setExcludedGroups(List.of("excluded"));
    mojo.setPoolGroupString("C");
    mojo.setPoolSize(2);
    // act
    mojo.execute();
    // assert
    String jsonString = FileUtils.readFileToString(mojo.getUsedGroupsFile(), UTF_8);
    List<String> usedItems = JsonPath.read(jsonString, "$.usedItems");
    List<PoolGroup> poolGroups = JsonPath.read(jsonString, "$.poolGroups");
    Map<String, List<String>> usedGroups = JsonPath.read(jsonString, "$.usedGroups");
    Assertions.assertAll(
        () -> assertThat(usedItems).as("1").hasSize(3),
        () -> assertThat(poolGroups).as("2").hasSize(2),
        () -> assertThat(usedGroups).containsKey("C"),
        () -> assertThat(usedGroups.keySet()).hasSize(2));
  }

  @Test
  @SneakyThrows
  void shouldWriteCandidateAndPartnerItemsToUsedGroupsFile() {
    // arrange
    configureCandidatePartnerModeWithPoolTestItems(CANDIDATE_GROUP, PARTNER_GROUP);
    // act
    mojo.execute();
    // assert
    String usedGroupsJson = FileUtils.readFileToString(mojo.getUsedGroupsFile(), UTF_8);
    List<String> itemsOfCandidateGroup =
        JsonPath.read(usedGroupsJson, "$.candidateGroups." + CANDIDATE_GROUP);
    List<String> itemsOfPartnerGroup =
        JsonPath.read(usedGroupsJson, "$.partnerGroups." + PARTNER_GROUP);
    assertThat(itemsOfCandidateGroup).containsExactlyInAnyOrder("API-1", "API-2");
    assertThat(itemsOfPartnerGroup).containsExactly("API-3");
  }

  @Test
  @SneakyThrows
  void shouldAssignCandidateAndPartnerRoleToGeneratedItems() {
    // arrange
    configureCandidatePartnerModeWithPoolTestItems(CANDIDATE_GROUP, PARTNER_GROUP);
    File generatedItemsFile =
        new File(mojo.getGeneratedCombineItemsDir(), new File(POOL_TEST).getName());
    // act
    mojo.execute();
    // assert
    List<CombineItem> generatedItems = getItemsToCombine(generatedItemsFile, mojo);
    assertThat(generatedItems)
        .extracting(CombineItem::getValue, CombineItem::getRole)
        .containsExactlyInAnyOrder(
            tuple("API-1", CANDIDATE), tuple("API-2", CANDIDATE), tuple("API-3", PARTNER));
  }

  @Test
  void shouldThrowIfOnlyCandidatesAreGiven() {
    // arrange
    configureCandidatePartnerModeWithPoolTestItems(CANDIDATE_GROUP, null);
    // act & assert
    assertThatThrownBy(() -> mojo.execute())
        .isInstanceOf(MojoExecutionException.class)
        .hasMessageContaining("needs both");
  }

  @Test
  void shouldThrowIfPoolGroupStringIsCombinedWithCandidatePartnerMode() {
    // arrange
    configureCandidatePartnerModeWithPoolTestItems(CANDIDATE_GROUP, PARTNER_GROUP);
    mojo.setPoolGroupString("B");
    // act & assert
    assertThatThrownBy(() -> mojo.execute())
        .isInstanceOf(MojoExecutionException.class)
        .hasMessageContaining("'poolGroupString'/'poolGroups' must not be used");
  }

  @Test
  void shouldThrowIfPoolSizeIsCombinedWithCandidatePartnerMode() {
    // arrange
    configureCandidatePartnerModeWithPoolTestItems(CANDIDATE_GROUP, PARTNER_GROUP);
    mojo.setPoolSize(2);
    // act & assert
    assertThatThrownBy(() -> mojo.execute())
        .isInstanceOf(MojoExecutionException.class)
        .hasMessageContaining("'poolSize' must not be used");
  }

  @Test
  void shouldThrowIfItemIsCandidateAndPartner() {
    // arrange
    configureCandidatePartnerModeWithPoolTestItems(
        CANDIDATE_GROUP, TESTDRIVER_WITH_SAME_GROUP);
    // act & assert
    assertThatThrownBy(() -> mojo.execute())
        .isInstanceOf(MojoExecutionException.class)
        .hasMessageContaining("must not be candidate and partner")
        .hasMessageContaining("API-2");
  }

  private void configureCandidatePartnerModeWithPoolTestItems(
      String candidateGroupString, String partnerGroupString) {
    mojo.setCombineItemsFile(POOL_TEST);
    mojo.setDefaultMatchStrategy(WILDCARD);
    mojo.setPropertyExpressions(List.of());
    mojo.setTagExpressions(List.of());
    mojo.setExcludedGroups(List.of("excluded"));
    mojo.setCandidateGroupString(candidateGroupString);
    mojo.setPartnerGroupString(partnerGroupString);
  }

  @Test
  @SneakyThrows
  void shouldWriteGeneratedFilesToCustomBuildDirectory(@TempDir File tempDir) {
    // arrange
    File buildDirectory = new File(tempDir, "targetCustom");
    File defaultGeneratedDir = new File("target", "generated-combine");
    FileUtils.deleteDirectory(defaultGeneratedDir);
    mojo.setBuildDirectory(buildDirectory);
    mojo.setCombineItemsFile(POOL_TEST);
    mojo.setDefaultMatchStrategy(WILDCARD);
    mojo.setPropertyExpressions(List.of());
    mojo.setTagExpressions(List.of());
    mojo.setExcludedGroups(List.of("excluded"));
    mojo.setPoolGroupString("A");
    // act
    mojo.execute();
    // assert
    File expectedDir = new File(buildDirectory, "generated-combine");
    Assertions.assertAll(
        () -> assertThat(mojo.getGeneratedCombineItemsDir()).isEqualTo(expectedDir),
        () -> assertThat(new File(expectedDir, new File(POOL_TEST).getName())).isFile(),
        () -> assertThat(new File(expectedDir, "usedGroups.json")).isFile(),
        () -> assertThat(mojo.getUsedGroupsFile()).isEqualTo(new File(expectedDir, "usedGroups.json")),
        () -> assertThat(defaultGeneratedDir).doesNotExist());
  }

  @Test
  @SneakyThrows
  void shouldWriteGeneratedFilesToTargetForDefaultBuildDirectory() {
    // arrange
    File defaultGeneratedDir = new File("target", "generated-combine");
    FileUtils.deleteDirectory(defaultGeneratedDir);
    mojo.setBuildDirectory(new File("target"));
    mojo.setCombineItemsFile(POOL_TEST);
    mojo.setDefaultMatchStrategy(WILDCARD);
    mojo.setPropertyExpressions(List.of());
    mojo.setTagExpressions(List.of());
    mojo.setExcludedGroups(List.of("excluded"));
    mojo.setPoolGroupString("A");
    // act
    mojo.execute();
    // assert
    Assertions.assertAll(
        () -> assertThat(mojo.getGeneratedCombineItemsDir()).isEqualTo(defaultGeneratedDir),
        () -> assertThat(new File(defaultGeneratedDir, new File(POOL_TEST).getName())).isFile(),
        () -> assertThat(new File(defaultGeneratedDir, "usedGroups.json")).isFile());
  }
}
