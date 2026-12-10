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

package de.gematik.combine.execution;

import static de.gematik.combine.DependencyInstances.FILE_PROCESSOR;
import static de.gematik.combine.filter.ConfigFilterMapper.toFilters;
import static de.gematik.combine.model.ItemRole.CANDIDATE;
import static de.gematik.combine.model.ItemRole.PARTNER;
import static org.assertj.core.api.Assertions.assertThat;

import de.gematik.combine.CombineMojo;
import de.gematik.combine.FilterConfiguration;
import de.gematik.combine.model.CombineItem;
import de.gematik.combine.model.ItemRole;
import de.gematik.combine.model.TableCell;
import de.gematik.combine.tags.ConfiguredFilters;
import de.gematik.combine.util.CurrentScenario;
import java.util.List;
import org.junit.jupiter.api.Test;

class CandidatePartnerTableGeneratorTest {

  private static final String SCENARIO_NAME = "scenario";
  private static final List<String> COLUMNS_A_B = List.of("A", "B");

  private static final CombineItem CANDIDATE_1 = createItem("Candidate1", "Candidate1", CANDIDATE);
  private static final CombineItem CANDIDATE_2 = createItem("Candidate2", "Candidate2", CANDIDATE);
  private static final CombineItem PARTNER_1 = createItem("Partner1", "Partner1", PARTNER);
  private static final CombineItem ITEM_WITHOUT_ROLE =
      CombineItem.builder().value("ItemWithoutRole").build();

  @Test
  void shouldReturnSelectedRows() {
    // arrange
    prepareCombineMojoForScenario();
    List<CombineItem> items = List.of(CANDIDATE_1, PARTNER_1);
    List<TableCell> candidateWithPartnerRow = tableRowWith(CANDIDATE_1, PARTNER_1);
    List<List<TableCell>> validRows = List.of(candidateWithPartnerRow);
    CandidatePartnerTableGenerator tableGenerator = new CandidatePartnerTableGenerator();
    // act
    List<List<TableCell>> table =
        tableGenerator.selectRows(validRows, items, defaultConfiguredFilters());
    // assert
    assertThat(table).containsExactly(candidateWithPartnerRow);
  }

  @Test
  void shouldWarnIfCandidateFitsIntoNoRow() {
    // arrange
    prepareCombineMojoForScenario();
    List<CombineItem> items = List.of(CANDIDATE_1, CANDIDATE_2, PARTNER_1);
    List<List<TableCell>> validRows = List.of(tableRowWith(CANDIDATE_2, PARTNER_1));
    CandidatePartnerTableGenerator tableGenerator = new CandidatePartnerTableGenerator();
    // act
    tableGenerator.selectRows(validRows, items, defaultConfiguredFilters());
    // assert
    assertThat(CombineMojo.getWarningsLog())
        .containsExactly(
            "WARNING: For scenario \"" + SCENARIO_NAME + "\" no row could be generated for "
                + "candidate group(s): [[Candidate1]]");
  }

  @Test
  void shouldNotWarnIfEveryCandidateFitsIntoRow() {
    // arrange
    prepareCombineMojoForScenario();
    List<CombineItem> items = List.of(CANDIDATE_1, PARTNER_1);
    List<List<TableCell>> validRows = List.of(tableRowWith(CANDIDATE_1, PARTNER_1));
    CandidatePartnerTableGenerator tableGenerator = new CandidatePartnerTableGenerator();
    // act
    tableGenerator.selectRows(validRows, items, defaultConfiguredFilters());
    // assert
    assertThat(CombineMojo.getWarningsLog()).isEmpty();
  }

  @Test
  void shouldActivateCandidatePartnerModeIfAnyItemHasRole() {
    // arrange
    List<CombineItem> items = List.of(ITEM_WITHOUT_ROLE, PARTNER_1);
    // act
    boolean candidatePartnerModeActive =
        CandidatePartnerTableGenerator.isCandidatePartnerMode(items);
    // assert
    assertThat(candidatePartnerModeActive).isTrue();
  }

  @Test
  void shouldNotActivateCandidatePartnerModeIfNoItemHasRole() {
    // arrange
    List<CombineItem> items = List.of(ITEM_WITHOUT_ROLE);
    // act
    boolean candidatePartnerModeActive =
        CandidatePartnerTableGenerator.isCandidatePartnerMode(items);
    // assert
    assertThat(candidatePartnerModeActive).isFalse();
  }

  private static void prepareCombineMojoForScenario() {
    CombineMojo.setInstance(new CombineMojo(FILE_PROCESSOR));
    CombineMojo.resetError();
    CurrentScenario.setCurrentScenarioName(SCENARIO_NAME);
  }

  private static ConfiguredFilters defaultConfiguredFilters() {
    FilterConfiguration filterConfiguration = FilterConfiguration.builder().build();
    return new ConfiguredFilters(filterConfiguration, COLUMNS_A_B, toFilters(filterConfiguration));
  }

  private static List<TableCell> tableRowWith(
      CombineItem itemInColumnA, CombineItem itemInColumnB) {
    return List.of(
        new TableCell(COLUMNS_A_B.get(0), itemInColumnA),
        new TableCell(COLUMNS_A_B.get(1), itemInColumnB));
  }

  private static CombineItem createItem(String value, String group, ItemRole role) {
    return CombineItem.builder().value(value).group(group).role(role).build();
  }
}