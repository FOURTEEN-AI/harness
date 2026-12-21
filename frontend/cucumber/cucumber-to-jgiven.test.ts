import { describe, expect, it } from 'vitest';
import { convert } from './cucumber-to-jgiven';

interface TestStep {
  keyword: string;
  name?: string;
  hidden?: boolean;
  result: { status: string; duration?: number; error_message?: string };
}

const step = (keyword: string, name: string, status = 'passed'): TestStep => ({
  keyword,
  name,
  result: { status, duration: 1_000 },
});

const feature = (browser: string, steps: TestStep[] = [step('Wenn ', 'ich 12 Zeichen tippe')]) => ({
  id: `cucumber-${browser}-›-notizen-im-browser`,
  uri: 'features/notizen.feature',
  name: 'Notizen im Browser',
  elements: [
    {
      name: 'Der Zeichenzähler zählt mit',
      type: 'scenario',
      tags: [] as { name: string }[],
      steps,
    },
  ],
});

describe('convert', () => {
  it('makes a JGiven report per feature file, named like the feature', () => {
    const [report] = convert([feature('chromium')]);
    expect(report?.className).toBe('frontend.notizen');
    expect(report?.name).toBe('Notizen im Browser');
    expect(report?.scenarios.map((s) => s.description)).toEqual(['Der Zeichenzähler zählt mit']);
  });

  it('writes the keyword as the intro word and marks the arguments of a step', () => {
    const [report] = convert([feature('chromium', [step('Dann ', 'steht im Textfeld "12/280"')])]);
    const words = report?.scenarios[0]?.scenarioCases[0]?.steps[0]?.words;
    expect(words?.map((w) => w.value)).toEqual(['dann', 'steht im Textfeld', '12/280']);
    expect(words?.[0]?.isIntroWord).toBe(true);
    expect(words?.[2]?.argumentInfo?.formattedValue).toBe('12/280');
  });

  it('shows a scenario that ran in several browsers as one table with a case per browser', () => {
    const [report] = convert([feature('chromium'), feature('firefox'), feature('webkit')]);
    const scenario = report?.scenarios[0];
    expect(report?.scenarios).toHaveLength(1);
    expect(scenario?.casesAsTable).toBe(true);
    expect(scenario?.derivedParameters).toEqual(['Browser']);
    expect(scenario?.scenarioCases.map((c) => c.derivedArguments)).toEqual([
      ['chromium'],
      ['firefox'],
      ['webkit'],
    ]);
    expect(scenario?.scenarioCases.map((c) => c.caseNr)).toEqual([1, 2, 3]);
  });

  it('turns the tags of a scenario into tags of JGiven', () => {
    const tagged = feature('chromium');
    const first = tagged.elements[0];
    if (first) first.tags = [{ name: '@Darstellung' }];
    const [report] = convert([tagged]);
    expect(report?.scenarios[0]?.tagIds).toEqual(['cucumber.Darstellung']);
    expect(report?.tagMap['cucumber.Darstellung']?.type).toBe('Darstellung');
  });

  it('marks a failed step and the case, and the steps after it as skipped', () => {
    const failing = [
      {
        ...step('Wenn ', 'ich speichere', 'failed'),
        result: { status: 'failed', error_message: 'boom' },
      },
      step('Dann ', 'ist leer', 'skipped'),
    ];
    const [report] = convert([feature('chromium', failing)]);
    const result = report?.scenarios[0]?.scenarioCases[0];
    expect(result?.status).toBe('FAILED');
    expect(result?.errorMessage).toBe('boom');
    expect(result?.steps.map((s) => s.status)).toEqual(['FAILED', 'SKIPPED']);
    expect(result?.steps[1]?.parentFailed).toBe(true);
  });

  it('leaves the hooks out: they are no step of the scenario', () => {
    const withHook = [
      step('Wenn ', 'ich tippe'),
      { keyword: 'After', hidden: true, result: { status: 'passed' } },
    ];
    const [report] = convert([feature('chromium', withHook)]);
    expect(report?.scenarios[0]?.scenarioCases[0]?.steps).toHaveLength(1);
  });
});
