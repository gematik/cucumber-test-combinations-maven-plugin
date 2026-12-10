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

package de.gematik.combine.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.gematik.combine.CombineMojo;
import de.gematik.combine.FilterConfiguration;
import org.apache.maven.plugin.MojoExecutionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CandidatePartnerTest extends AbstractCombineMojoTest {

  private static final String FEATURE_FILE = "candidatePartner";

  @Override
  protected String combineItemsFile() {
    return "./src/test/resources/input/candidatePartner.json";
  }

  @Test
  void shouldCombineEveryCandidateWithEveryPartner() {
    // act
    combineMojo.execute();
    // assert
    assertThat(readFile(FEATURE_FILE))
        .contains(
            """
                |A|B|
                |Candidate1A|Partner1A|
                |Partner1A|Candidate1A|
                |Candidate1A|Partner2A|
                |Partner2A|Candidate1A|
                |Candidate2A|Partner1A|
                |Partner1A|Candidate2A|
                |Candidate2A|Partner2A|
                |Partner2A|Candidate2A|
                |Candidate3A|Partner1A|
                |Partner1A|Candidate3A|
                |Candidate3A|Partner2A|
                |Partner2A|Candidate3A|
                """,
            """
                |A|B|
                |Candidate1A|Candidate1B|
                |Partner1A|Partner1B|
                """);
  }

  @Test
  void shouldNotWarnForGlobalMaxTableRows() {
    // arrange
    combineMojo.setFilterConfiguration(FilterConfiguration.builder().maxTableRows(9999).build());
    // act
    combineMojo.execute();
    // assert
    assertThat(CombineMojo.getWarningsLog())
        .noneMatch(warning -> warning.contains("applies per candidate"));
  }

  @Test
  void shouldTreatSoftFilterAsRegularFilter() {
    // arrange
    combineMojo.setSoftFilterToHardFilter(false);
    combineMojo.setMinTableSize(100);
    // act
    combineMojo.execute();
    // assert
    assertThat(readFile(FEATURE_FILE))
        .contains(
            """
                |A|B|
                |Candidate1A|Partner1A|
                |Candidate1A|Partner2A|
                |Candidate2A|Partner1A|
                |Candidate2A|Partner2A|
                """);
    assertThat(CombineMojo.getWarningsLog())
        .noneMatch(warning -> warning.contains("retry without SoftFilter"))
        .anyMatch(
            warning ->
                warning.contains("\"soft filter\"") && warning.contains("[Candidate, Candidate3]"));
  }

  @Test
  void shouldThrowIfItemHasNoGroup() {
    // arrange
    combineMojo.setCombineItemsFile("./src/test/resources/input/candidatePartnerWithoutGroup.json");
    // assert
    assertThatThrownBy(() -> combineMojo.execute())
        .isInstanceOf(MojoExecutionException.class)
        .hasMessageContaining("group")
        .hasMessageContaining("Partner1A");
  }
}
