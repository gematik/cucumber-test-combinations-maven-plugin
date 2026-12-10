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

import static de.gematik.combine.model.ItemRole.CANDIDATE;
import static de.gematik.combine.model.ItemRole.PARTNER;
import static java.util.Collections.emptyList;
import static java.util.Collections.shuffle;
import static java.util.Collections.unmodifiableList;
import static java.util.Comparator.comparing;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toCollection;
import static java.util.stream.Collectors.toSet;

import de.gematik.combine.FilterConfiguration;
import de.gematik.combine.filter.table.DoubleLineupFilter;
import de.gematik.combine.filter.table.TableFilter;
import de.gematik.combine.model.CombineItem;
import de.gematik.combine.model.ItemRole;
import de.gematik.combine.model.TableCell;
import de.gematik.combine.tags.ConfiguredFilters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

public class CandidatePartnerRowSelector {

  private final List<List<TableCell>> validRows;
  private final Map<Set<String>, List<List<TableCell>>> rowsByGroupCombinations;
  private final TableFilter groupCombinationFilter;
  private final boolean allowDoubleLineup;
  private final List<String> candidateGroupCombinations;
  private final List<String> partnerGroupCombinations;
  private final List<List<TableCell>> table = new ArrayList<>();
  private final Set<String> usedGroupCombinations = new HashSet<>();
  private final Set<List<String>> coveredPairs = new HashSet<>();
  private final List<String> unmatchedCandidates = new ArrayList<>();

  private CandidatePartnerRowSelector(
      List<List<TableCell>> validRows,
      Map<Set<String>, List<List<TableCell>>> rowsByGroupCombinations,
      TableFilter groupCombinationFilter,
      boolean allowDoubleLineup,
      List<String> candidateGroupCombinations,
      List<String> partnerGroupCombinations) {
    this.validRows = validRows;
    this.rowsByGroupCombinations = rowsByGroupCombinations;
    this.groupCombinationFilter = groupCombinationFilter;
    this.allowDoubleLineup = allowDoubleLineup;
    this.candidateGroupCombinations = candidateGroupCombinations;
    this.partnerGroupCombinations = partnerGroupCombinations;
  }

  public static CandidatePartnerRowSelector forScenario(
      List<List<TableCell>> validRows, List<CombineItem> items, ConfiguredFilters filters) {
    FilterConfiguration configuration = filters.getActualConfig();
    return new CandidatePartnerRowSelector(
        validRows,
        groupRowsByGroupCombinations(validRows),
        createGroupCombinationFilter(filters),
        configuration.isAllowDoubleLineup(),
        orderedGroupCombinationsWithRole(items, CANDIDATE, configuration.isShuffleCombinations()),
        orderedGroupCombinationsWithRole(items, PARTNER, configuration.isShuffleCombinations()));
  }

  private static Map<Set<String>, List<List<TableCell>>> groupRowsByGroupCombinations(
      List<List<TableCell>> validRows) {
    return validRows.stream()
        .collect(
            groupingBy(
                CandidatePartnerRowSelector::groupCombinationsOf,
                LinkedHashMap::new,
                toCollection(ArrayList::new)));
  }

  private static TableFilter createGroupCombinationFilter(ConfiguredFilters filters) {
    return filters.getTableFilters().stream()
        .filter(filter -> !(filter instanceof DoubleLineupFilter))
        .sorted()
        .reduce(unfilteredTable -> unfilteredTable, TableFilter::merge);
  }

  private static List<String> orderedGroupCombinationsWithRole(
      List<CombineItem> items, ItemRole role, boolean shuffleCombinations) {
    List<String> groupCombinations = groupCombinationsWithRole(items, role);
    if (shuffleCombinations) {
      shuffle(groupCombinations);
    }
    return groupCombinations;
  }

  public List<List<TableCell>> selectRows() {
    addCandidateRows();
    addUnusedPartnerRows();
    return table;
  }

  public boolean hasUnmatchedCandidates() {
    return !unmatchedCandidates.isEmpty();
  }

  public List<String> getUnmatchedCandidates() {
    return unmodifiableList(unmatchedCandidates);
  }

  private void addCandidateRows() {
    for (String candidate : candidateGroupCombinations) {
      List<String> candidatesToCombine = excluding(candidateGroupCombinations, candidate);
      List<List<TableCell>> rows = new ArrayList<>();
      boolean fits =
          addPairRows(candidate, partnerGroupCombinations, rows)
              || addMultiGroupCombinationRow(candidate, partnerGroupCombinations, rows)
              || addSingleGroupCombinationRow(candidate, rows)
              || addPairRows(candidate, candidatesToCombine, rows)
              || addMultiGroupCombinationRow(
                  candidate,
                  Stream.concat(partnerGroupCombinations.stream(), candidatesToCombine.stream())
                      .toList(),
                  rows);
      if (!fits) {
        unmatchedCandidates.add(candidate);
      }
      filterAndStoreRows(rows);
    }
  }

  private void addUnusedPartnerRows() {
    boolean anyCandidateFits = unmatchedCandidates.size() < candidateGroupCombinations.size();
    for (String partner : partnerGroupCombinations) {
      if (usedGroupCombinations.contains(partner)) {
        continue;
      }
      List<String> partnersToCombine = excluding(partnerGroupCombinations, partner);
      List<List<TableCell>> rows = new ArrayList<>();
      boolean fits = addSingleGroupCombinationRow(partner, rows);
      if (!fits && !anyCandidateFits && !addPairRows(partner, partnersToCombine, rows)) {
        addMultiGroupCombinationRow(partner, partnersToCombine, rows);
      }
      filterAndStoreRows(rows);
    }
  }

  private void filterAndStoreRows(List<List<TableCell>> rows) {
    for (List<TableCell> row : groupCombinationFilter.apply(rows)) {
      List<String> groupCombinationsInColumnOrder =
          row.stream().map(cell -> groupCombinationOf(cell.getCombineItem())).distinct().toList();
      usedGroupCombinations.addAll(groupCombinationsInColumnOrder);
      if (groupCombinationsInColumnOrder.size() == 2) {
        coveredPairs.add(groupCombinationsInColumnOrder);
      }
      table.add(row);
    }
  }

  private static String groupCombinationOf(CombineItem item) {
    return new TreeSet<>(item.getGroups()).toString();
  }

  private boolean addPairRows(
      String referenceGroupCombination,
      List<String> groupCombinationsToJoin,
      List<List<TableCell>> rows) {
    boolean anyPairFits = false;
    for (String groupCombinationToJoin : groupCombinationsToJoin) {
      if (allowDoubleLineup) {
        anyPairFits |= addOrderedPairRow(referenceGroupCombination, groupCombinationToJoin, rows);
        anyPairFits |= addOrderedPairRow(groupCombinationToJoin, referenceGroupCombination, rows);
      } else {
        anyPairFits |=
            addPairRowInAnyOrder(referenceGroupCombination, groupCombinationToJoin, rows);
      }
    }
    return anyPairFits;
  }

  private boolean addOrderedPairRow(String first, String second, List<List<TableCell>> rows) {
    if (coveredPairs.contains(List.of(first, second))) {
      return true;
    }
    Optional<List<TableCell>> pairRow = findPairRow(first, second);
    pairRow.ifPresent(rows::add);
    return pairRow.isPresent();
  }

  private boolean addPairRowInAnyOrder(String first, String second, List<List<TableCell>> rows) {
    if (coveredPairs.contains(List.of(first, second))
        || coveredPairs.contains(List.of(second, first))) {
      return true;
    }
    Optional<List<TableCell>> pairRow =
        findPairRow(first, second).or(() -> findPairRow(second, first));
    pairRow.ifPresent(rows::add);
    return pairRow.isPresent();
  }

  private boolean addMultiGroupCombinationRow(
      String referenceGroupCombination,
      List<String> groupCombinationsToJoin,
      List<List<TableCell>> rows) {
    Set<String> allowedGroupCombinations = new HashSet<>(groupCombinationsToJoin);
    allowedGroupCombinations.add(referenceGroupCombination);
    Optional<List<TableCell>> mixedRow =
        validRows.stream()
            .filter(
                row -> {
                  Set<String> groupCombinations = groupCombinationsOf(row);
                  return groupCombinations.size() >= 2
                      && groupCombinations.contains(referenceGroupCombination)
                      && allowedGroupCombinations.containsAll(groupCombinations);
                })
            .max(
                comparing(this::containsPartner)
                    .thenComparing(
                        row -> startsWithGroupCombination(row, referenceGroupCombination)));
    mixedRow.ifPresent(rows::add);
    return mixedRow.isPresent();
  }

  private boolean addSingleGroupCombinationRow(
      String groupCombination, List<List<TableCell>> rows) {
    Optional<List<TableCell>> singleRow =
        rowsWithGroupCombinations(Set.of(groupCombination)).stream().findFirst();
    singleRow.ifPresent(rows::add);
    return singleRow.isPresent();
  }

  private Optional<List<TableCell>> findPairRow(String firstGroup, String secondGroup) {
    return rowsWithGroupCombinations(Set.of(firstGroup, secondGroup)).stream()
        .filter(row -> startsWithGroupCombination(row, firstGroup))
        .findFirst();
  }

  private List<List<TableCell>> rowsWithGroupCombinations(Set<String> groupCombinations) {
    return rowsByGroupCombinations.getOrDefault(groupCombinations, emptyList());
  }

  private boolean containsPartner(List<TableCell> row) {
    return groupCombinationsOf(row).stream().anyMatch(partnerGroupCombinations::contains);
  }

  private static boolean startsWithGroupCombination(List<TableCell> row, String groupCombination) {
    return groupCombination.equals(groupCombinationOf(row.getFirst().getCombineItem()));
  }

  private static Set<String> groupCombinationsOf(List<TableCell> row) {
    return row.stream().map(cell -> groupCombinationOf(cell.getCombineItem())).collect(toSet());
  }

  private static List<String> groupCombinationsWithRole(List<CombineItem> items, ItemRole role) {
    return items.stream()
        .filter(item -> item.getRole() == role)
        .map(CandidatePartnerRowSelector::groupCombinationOf)
        .distinct()
        .collect(toCollection(ArrayList::new));
  }

  private static List<String> excluding(List<String> groupCombinations, String groupCombination) {
    return groupCombinations.stream().filter(s -> !s.equals(groupCombination)).toList();
  }
}
