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
import static java.util.stream.Collectors.joining;
import static org.assertj.core.api.Assertions.assertThat;

import de.gematik.combine.CombineMojo;
import de.gematik.combine.FilterConfiguration;
import de.gematik.combine.model.CombineItem;
import de.gematik.combine.model.ItemRole;
import de.gematik.combine.model.TableCell;
import de.gematik.combine.tags.ConfiguredFilters;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CandidatePartnerRowSelectorTest {

  private static final List<String> COLUMNS = List.of("A", "B", "C");

  private static final CombineItem CANDIDATE_1 = createItem("Candidate1", "Candidate1", CANDIDATE);
  private static final CombineItem CANDIDATE_1_SECOND_INSTANCE =
      createItem("Candidate1b", "Candidate1", CANDIDATE);
  private static final CombineItem CANDIDATE_2 = createItem("Candidate2", "Candidate2", CANDIDATE);
  private static final CombineItem CANDIDATE_3 = createItem("Candidate3", "Candidate3", CANDIDATE);
  private static final CombineItem PARTNER_1 = createItem("Partner1", "Partner1", PARTNER);
  private static final CombineItem PARTNER_2 = createItem("Partner2", "Partner2", PARTNER);
  private static final CombineItem PARTNER_2_SECOND_INSTANCE =
      createItem("Partner2b", "Partner2", PARTNER);

  @Test
  void shouldCombineEveryCandidateWithEveryPartnerInOneDirection() {
    // arrange
    List<CombineItem> items = List.of(CANDIDATE_1, CANDIDATE_2, CANDIDATE_3, PARTNER_1, PARTNER_2);
    List<List<TableCell>> validRows =
        List.of(
            row(CANDIDATE_1, PARTNER_1),
            row(PARTNER_1, CANDIDATE_1),
            row(CANDIDATE_1, PARTNER_2),
            row(PARTNER_2, CANDIDATE_1),
            row(CANDIDATE_2, PARTNER_1),
            row(PARTNER_1, CANDIDATE_2),
            row(CANDIDATE_2, PARTNER_2),
            row(PARTNER_2, CANDIDATE_2),
            row(CANDIDATE_3, PARTNER_1),
            row(PARTNER_1, CANDIDATE_3),
            row(CANDIDATE_3, PARTNER_2),
            row(PARTNER_2, CANDIDATE_3));
    CandidatePartnerRowSelector rowSelector =
        CandidatePartnerRowSelector.forScenario(
            validRows, items, configuredFilters(defaultConfiguration()));
    // act
    List<List<TableCell>> table = rowSelector.selectRows();
    // assert
    assertThat(valuesOf(table))
        .containsExactly(
            "Candidate1,Partner1",
            "Candidate1,Partner2",
            "Candidate2,Partner1",
            "Candidate2,Partner2",
            "Candidate3,Partner1",
            "Candidate3,Partner2");
  }

  @Test
  void shouldCombineCandidateWithPartnerInBothDirectionsIfDoubleLineupIsAllowed() {
    // arrange
    List<CombineItem> items = List.of(CANDIDATE_1, PARTNER_1);
    List<List<TableCell>> validRows =
        List.of(row(CANDIDATE_1, PARTNER_1), row(PARTNER_1, CANDIDATE_1));
    FilterConfiguration doubleLineupConfiguration =
        FilterConfiguration.builder().allowDoubleLineup(true).build();
    CandidatePartnerRowSelector rowSelector =
        CandidatePartnerRowSelector.forScenario(
            validRows, items, configuredFilters(doubleLineupConfiguration));
    // act
    List<List<TableCell>> table = rowSelector.selectRows();
    // assert
    assertThat(valuesOf(table)).containsExactly("Candidate1,Partner1", "Partner1,Candidate1");
  }

  @Test
  void shouldCombineCandidateWithSeveralPartnersIfNoPairRowExists() {
    // arrange
    List<CombineItem> items = List.of(CANDIDATE_1, PARTNER_1, PARTNER_2);
    List<List<TableCell>> validRows = List.of(row(CANDIDATE_1, PARTNER_1, PARTNER_2));
    CandidatePartnerRowSelector rowSelector =
        CandidatePartnerRowSelector.forScenario(
            validRows, items, configuredFilters(defaultConfiguration()));
    // act
    List<List<TableCell>> table = rowSelector.selectRows();
    // assert
    assertThat(valuesOf(table)).containsExactly("Candidate1,Partner1,Partner2");
  }

  @Test
  void shouldUseCandidateAloneIfNoRowWithPartnerExists() {
    // arrange
    List<CombineItem> items = List.of(CANDIDATE_1, CANDIDATE_1_SECOND_INSTANCE, CANDIDATE_2);
    List<List<TableCell>> validRows =
        List.of(row(CANDIDATE_1, CANDIDATE_2), row(CANDIDATE_1, CANDIDATE_1_SECOND_INSTANCE));
    CandidatePartnerRowSelector rowSelector =
        CandidatePartnerRowSelector.forScenario(
            validRows, items, configuredFilters(defaultConfiguration()));
    // act
    List<List<TableCell>> table = rowSelector.selectRows();
    // assert
    assertThat(valuesOf(table))
        .containsExactly("Candidate1,Candidate1b", "Candidate1,Candidate2");
  }

  @Test
  void shouldCombineCandidatesWithEachOtherOnlyOncePerPair() {
    // arrange
    List<CombineItem> items = List.of(CANDIDATE_1, CANDIDATE_2);
    List<List<TableCell>> validRows =
        List.of(row(CANDIDATE_1, CANDIDATE_2), row(CANDIDATE_2, CANDIDATE_1));
    CandidatePartnerRowSelector rowSelector =
        CandidatePartnerRowSelector.forScenario(
            validRows, items, configuredFilters(defaultConfiguration()));
    // act
    List<List<TableCell>> table = rowSelector.selectRows();
    // assert
    assertThat(valuesOf(table)).containsExactly("Candidate1,Candidate2");
  }
  
  @Test
  void shouldAddRowWithOnlyPartnerIfPartnerIsNotCombinedWithCandidate() {
    // arrange
    List<CombineItem> items =
        List.of(CANDIDATE_1, PARTNER_1, PARTNER_2, PARTNER_2_SECOND_INSTANCE);
    List<List<TableCell>> validRows =
        List.of(
            row(CANDIDATE_1, PARTNER_1),
            row(PARTNER_1, PARTNER_2),
            row(PARTNER_2, PARTNER_2_SECOND_INSTANCE));
    CandidatePartnerRowSelector rowSelector =
        CandidatePartnerRowSelector.forScenario(
            validRows, items, configuredFilters(defaultConfiguration()));
    // act
    List<List<TableCell>> table = rowSelector.selectRows();
    // assert
    assertThat(valuesOf(table)).containsExactly("Candidate1,Partner1", "Partner2,Partner2b");
  }

  @Test
  void shouldReportCandidatesWithoutRow() {
    // arrange
    List<CombineItem> items = List.of(CANDIDATE_1, CANDIDATE_2, PARTNER_1);
    List<List<TableCell>> validRows = List.of(row(CANDIDATE_2, PARTNER_1));
    CandidatePartnerRowSelector rowSelector =
        CandidatePartnerRowSelector.forScenario(
            validRows, items, configuredFilters(defaultConfiguration()));
    // act
    rowSelector.selectRows();
    // assert
    assertThat(rowSelector.hasUnmatchedCandidates()).isTrue();
    assertThat(rowSelector.getUnmatchedCandidates()).containsExactly("[Candidate1]");
  }

  private static ConfiguredFilters configuredFilters(FilterConfiguration filterConfiguration) {
    CombineMojo.setInstance(new CombineMojo(FILE_PROCESSOR));
    return new ConfiguredFilters(filterConfiguration, COLUMNS, toFilters(filterConfiguration));
  }

  private static FilterConfiguration defaultConfiguration() {
    return FilterConfiguration.builder().build();
  }

  private static List<TableCell> row(CombineItem... itemsInColumnOrder) {
    List<TableCell> cells = new ArrayList<>();
    for (int columnIndex = 0; columnIndex < itemsInColumnOrder.length; columnIndex++) {
      cells.add(new TableCell(COLUMNS.get(columnIndex), itemsInColumnOrder[columnIndex]));
    }
    return cells;
  }

  private static List<String> valuesOf(List<List<TableCell>> table) {
    return table.stream()
        .map(row -> row.stream().map(TableCell::getValue).collect(joining(",")))
        .toList();
  }

  private static CombineItem createItem(String value, String group, ItemRole role) {
    return CombineItem.builder().value(value).group(group).role(role).build();
  }
}
