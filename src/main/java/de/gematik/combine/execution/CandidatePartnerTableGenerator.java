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

import static de.gematik.combine.CombineMojo.ErrorType.WARNING;
import static de.gematik.combine.CombineMojo.appendError;
import static de.gematik.combine.CombineMojo.getPluginLog;
import static de.gematik.combine.util.CurrentScenario.getCurrenScenarioName;
import static java.lang.String.format;
import static java.util.Objects.nonNull;

import de.gematik.combine.model.CombineItem;
import de.gematik.combine.model.TableCell;
import de.gematik.combine.tags.ConfiguredFilters;
import java.util.List;

public class CandidatePartnerTableGenerator {

  public static boolean isCandidatePartnerMode(List<CombineItem> items) {
    return items.stream().anyMatch(item -> nonNull(item.getRole()));
  }

  public List<List<TableCell>> selectRows(
      List<List<TableCell>> validRows, List<CombineItem> combineItems, ConfiguredFilters filters) {
    CandidatePartnerRowSelector rowSelector =
        CandidatePartnerRowSelector.forScenario(validRows, combineItems, filters);
    List<List<TableCell>> table = rowSelector.selectRows();
    if (rowSelector.hasUnmatchedCandidates()) {
      appendError(
          format(
              "For scenario \"%s\" no row could be generated for candidate group(s): %s",
              getCurrenScenarioName(), rowSelector.getUnmatchedCandidates()),
          WARNING);
    }
    getPluginLog()
        .debug(format("created candidate/partner table with %d rows", table.size()));
    return table;
  }
}
