// Turns the Cucumber JSON of the browser scenarios (features/, run by Playwright) into the JSON of
// JGiven, so that the report of the acceptance tests shows them next to the scenarios of the
// backend. Usage: node cucumber/cucumber-to-jgiven.ts [<cucumber json> [<output folder>]]
// The defaults are cucumber-report/report.json and ../build/cucumber/jgiven; `./gradlew
// jgivenTestReport` reads that folder as well (build.gradle).
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { basename, join } from 'node:path';
import type {
  CucumberFeature,
  CucumberScenario,
  JGivenCase,
  JGivenReport,
  JGivenStep,
  JGivenTag,
  StepStatus,
  Word,
} from './formats';

// The id of a feature starts with the Playwright project (`cucumber-chromium-›-...`).
const browserOf = (feature: CucumberFeature) =>
  /^cucumber-([a-z]+)/.exec(feature.id)?.[1] ?? 'browser';

const STATUS: Record<string, StepStatus> = {
  passed: 'PASSED',
  failed: 'FAILED',
  skipped: 'SKIPPED',
  pending: 'PENDING',
  undefined: 'PENDING',
  ambiguous: 'FAILED',
};

// "text" and whole numbers are the arguments of a step; JGiven shows them highlighted.
function words(keyword: string, text: string): Word[] {
  const result: Word[] = [{ value: keyword.trim().toLowerCase(), isIntroWord: true }];
  let argument = 0;
  for (const part of text.split(/("[^"]*"|\b\d+\b)/).filter((p) => p !== '')) {
    const quoted = /^"(.*)"$/.exec(part);
    const value = quoted?.[1] ?? part;
    if (quoted || /^\d+$/.test(part)) {
      argument += 1;
      result.push({
        value,
        argumentInfo: { argumentName: `arg${argument}`, formattedValue: value },
      });
    } else {
      result.push({ value: part.trim() });
    }
  }
  return result.filter((w) => w.value !== '');
}

function toCase(scenario: CucumberScenario, browser: string): JGivenCase {
  // The hooks (After) have no name: they are no step of the scenario.
  const steps: JGivenStep[] = scenario.steps
    .filter((step) => step.name !== undefined && !step.hidden)
    .map((step, index, all) => ({
      name: step.name ?? '',
      words: words(step.keyword, step.name ?? ''),
      status: STATUS[step.result.status] ?? 'FAILED',
      durationInNanos: step.result.duration ?? 0,
      depth: 0,
      parentFailed: all.slice(0, index).some((before) => before.result.status === 'failed'),
    }));
  const failed = scenario.steps.find((step) => step.result.status === 'failed');
  const status = failed
    ? 'FAILED'
    : steps.some((s) => s.status === 'PENDING')
      ? 'SCENARIO_PENDING'
      : 'SUCCESS';
  return {
    caseNr: 0,
    description: '',
    steps,
    explicitArguments: [],
    derivedArguments: [browser],
    status,
    ...(failed?.result.error_message ? { errorMessage: failed.result.error_message } : {}),
    durationInNanos: scenario.steps.reduce((sum, step) => sum + (step.result.duration ?? 0), 0),
  };
}

const slug = (text: string) =>
  text
    .normalize('NFKD')
    .replace(/[^\p{L}\p{N}]+/gu, '_')
    .replace(/^_+|_+$/g, '');

// A tag of Gherkin (@Darstellung) is a tag of JGiven: the report lists the scenarios that carry it.
const tagId = (name: string) => `cucumber.${name}`;
function toTag(name: string): JGivenTag {
  return { fullType: tagId(name), type: name, name, value: '', description: '', href: '' };
}

/** One JGiven report per feature file; a scenario that ran in several browsers is one table. */
export function convert(features: CucumberFeature[]): JGivenReport[] {
  const reports = new Map<string, JGivenReport>();
  for (const feature of features) {
    const className = `frontend.${slug(basename(feature.uri, '.feature'))}`;
    const report = reports.get(className) ?? {
      className,
      name: feature.name,
      scenarios: [],
      tagMap: {},
    };
    reports.set(className, report);
    for (const element of feature.elements.filter((e) => e.type === 'scenario')) {
      let scenario = report.scenarios.find((s) => s.description === element.name);
      if (!scenario) {
        const tags = (element.tags ?? []).map((tag) => tag.name.replace(/^@/, ''));
        for (const tag of tags) report.tagMap[tagId(tag)] = toTag(tag);
        scenario = {
          className,
          testMethodName: slug(element.name),
          description: element.name,
          tagIds: tags.map(tagId),
          explicitParameters: [],
          derivedParameters: ['Browser'],
          scenarioCases: [],
          casesAsTable: true,
          durationInNanos: 0,
        };
        report.scenarios.push(scenario);
      }
      const jgivenCase = toCase(element, browserOf(feature));
      jgivenCase.caseNr = scenario.scenarioCases.length + 1;
      scenario.scenarioCases.push(jgivenCase);
      scenario.durationInNanos += jgivenCase.durationInNanos;
    }
  }
  return [...reports.values()];
}

if (import.meta.main) {
  const [input = 'cucumber-report/report.json', output = '../build/cucumber/jgiven'] =
    process.argv.slice(2);
  const reports = convert(JSON.parse(readFileSync(input, 'utf8')) as CucumberFeature[]);
  mkdirSync(output, { recursive: true });
  for (const report of reports) {
    writeFileSync(join(output, `${report.className}.json`), JSON.stringify(report, null, 2));
  }
  console.log(`${reports.length} JGiven report(s) in ${output}`);
}
