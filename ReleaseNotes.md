<img align="right" width="200" height="37" src="doc/images/Gematik_Logo_Flag.png" alt="gematik logo"/> <br/>

# Release notes

## 3.0.0

### Features

- Candidate/partner mode: new parameters `candidateGroupString` and `partnerGroupString` test a list of
  instances against fixed reference partners

## 2.13.2

### Changes

- Bumps io.cucumber:cucumber-bom from 7.34.4 → 7.34.7
- Bumps com.google.guava:guava from 33.6.0-jre → 33.7.1-jre
- Bumps com.squareup.okio:okio-jvm from 3.17.0 → 3.18.1
- Bumps com.squareup.okhttp3:okhttp-jvm from 5.4.0 → 5.5.0
- Bumps org.eclipse.sisu:sisu-maven-plugin from 1.0.1 → 1.1.0
- Bumps org.apache.maven.plugins:maven-surefire-plugin from 3.5.6 → 3.6.0
- Bumps org.apache.maven.plugins:maven-compiler-plugin from 3.15.0 → 3.16.0
- Bumps org.junit.jupiter:junit-jupiter-api from 6.1.2 → 6.1.3
- Bumps org.junit.jupiter:junit-jupiter from 6.1.2 → 6.1.3
- Bumps org.json:json from 20260719 → 20260814

### Bugfix

- Generated files (`combine_items.json`, `usedGroups.json`, `countExecution.*`, `errorLog.txt`) are now written to and
  read from `${project.build.directory}/generated-combine` instead of a hardcoded `./target/generated-combine`.
- `BaseMojo.GENERATED_COMBINE_ITEMS_DIR` got removed, use `getGeneratedCombineItemsDir()` instead.
- `PrepareItemsMojo.USED_GROUPS_PATH` got removed, use `getUsedGroupsFile()` instead.

## 2.13.1

### Changes

- Parameters envVarFormat, skipPrep, defaultMatchStrategy, skipCheck, skipComb, breakOnFailedRequest,
  softFilterToHardFilter, countExecutions and countExecutionsFormat can now be set via command line

### Bugfix

- Fixes ProvisionException in goals prepare-items and check

## 2.13.0

### Feature

- adds a new property noProxyHosts to configure hosts that should not be accessed via proxy

### Changes

- Bumps com.squareup.okio:okio-jvm from 3.17.0 → 3.18.1
- Bumps org.apache.commons:commons-jexl3 from 3.6.2 to 3.7.0.
- Bumps io.cucumber:cucumber-bom from 7.34.3 to 7.34.6
- Bumps org.mockito:mockito-junit-jupiter from 5.2.0 to 5.23.0.
- Bumps org.eclipse.sisu:sisu-maven-plugin from 1.0.0 to 1.1.0
- Bumps org.apache.maven.plugins:maven-surefire-plugin from 3.5.4 to 3.5.6.
- Bumps org.json:json from 20260522 → 20260719

## 2.12.0

### Changes

- upgraded from Java 17 to Java 21
- fixes code smells and refactoring
- updates dependencies

## 2.11.8

### Feature

- updates dependencies

## 2.11.7

### Feature

- updates dependencies

## 2.11.6

### Feature

- updates dependencies

## 2.11.5

### Feature

- updates gematik copyright statement
- switches from nexus staging to central publishing for release

## 2.11.4

### Bugfix

- Improves error message on invalid Gherkin file
- fixes issue where comments in a Gherkin file led to errors during parsing

## 2.11.3

- Upgrade to use Java 17
- Respect system property cucumber.filter.tags for generation of examples

## 2.11.2

### Features

- Ignore feature files that are fully skipped by the generator

## 2.11.1

- Rollback to java version 11

## 2.11.0

### Breaking Changes

- The templateDir option has been renamed to templateSources

### Feature

- The templateSources option accepts a comma separated list of directories to search for templates. The directories are
  processed in the order they are given. If a template file with the same name is found in multiple directories, an
  error is raised.

## 2.10.0

### Feature

- A new flag for prepare allows undefined tags and properties (see [`docu`](./doc/userguide/GettingStarted.adoc))

## 2.9.20

### Bugfix

- Subfolders in the templateDir will no longer rise an AccessDeniedException

## 2.9.19

### Feature

- The environment variables () written in the environment variables can now be formatted in html style for better use

## 2.9.18

### Feature

- Reworked report about used groups. Only groups where all items are collected are mentioned now. Additionally, the used
  poolGroups are added and all used items (which can differ)
- To execute scenarios will be counted and info added to count summary. Empty scenarios does not count

### Bugfix

- Used groups are now filled with the real data

## 2.9.16

### Feature

- If not only one item for requested group is found, even if the requested amount is set to 0, the plugin will stop and
  return an error.

### Bugfix

- Check goal also refers to accepted response codes now

## 2.9.15

### Features

- For all requests that are made to endpoints can be specified what response codes are valid and the response should be
  parsed. Read more [`docu`](./doc/userguide/GettingStarted.adoc)

## 2.9.14

### Bugfixes

- The plugin will no longer generate examples in a file that is anotated with @WIP or any other skipping tag

## 2.9.13

### Features

- Summary how many executions are generated are now located at
  ./target/generated-combine [`docu`](./doc/userguide/GettingStarted.adoc)

## 2.9.12

### Features

- SoftFilter Feature implemented

## 2.9.11

### Features

- Allows setting a proxy for all api calls

## 2.9.9

### Features

- Allows TLS version 1.2 & 1.3

## 2.9.8

### Features

- Improved error handling for api calls and item context errors
- New parameters to continue all plugin goal executions on context and request errors

## 2.9.0

### Features

- New goal check api implemented. It is possible to request an endpoint and check for some
  conditions
- Improved error message if connection to api failed
- New parameters to disable explicit executions or all executions at once implemented

### Bugs

- Check-execution removes double `/` from url

## 2.8.0

### Features

- Pooling - The different items can be grouped and be selected via poolGroups
- Used groups available in file and at runtime in environment

## 2.6.0

### Features

- Filtern nach Versionen mit @Version
- eigene Tag-Kategorie für Versions-Filter
- globale preset-Filter unter *_\<projectFilter\>_* setzbar
