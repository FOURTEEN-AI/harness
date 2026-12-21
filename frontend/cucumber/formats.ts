// The two formats that cucumber-to-jgiven.ts converts: the Cucumber JSON that Playwright writes
// (only the parts that are read) and the JSON of JGiven (the parts that the report shows).

interface CucumberStep {
  keyword: string;
  name?: string;
  hidden?: boolean;
  result: { status: string; duration?: number; error_message?: string };
}
export interface CucumberScenario {
  name: string;
  type: string;
  tags?: { name: string }[];
  steps: CucumberStep[];
}
export interface CucumberFeature {
  id: string;
  uri: string;
  name: string;
  elements: CucumberScenario[];
}

export type StepStatus = 'PASSED' | 'FAILED' | 'SKIPPED' | 'PENDING';
export interface Word {
  value: string;
  isIntroWord?: boolean;
  argumentInfo?: { argumentName: string; formattedValue: string };
}
export interface JGivenStep {
  name: string;
  words: Word[];
  status: StepStatus;
  durationInNanos: number;
  depth: number;
  parentFailed: boolean;
}
export interface JGivenCase {
  caseNr: number;
  description: string;
  steps: JGivenStep[];
  explicitArguments: string[];
  derivedArguments: string[];
  status: 'SUCCESS' | 'FAILED' | 'SCENARIO_PENDING';
  errorMessage?: string;
  durationInNanos: number;
}
interface JGivenScenario {
  className: string;
  testMethodName: string;
  description: string;
  tagIds: string[];
  explicitParameters: string[];
  derivedParameters: string[];
  scenarioCases: JGivenCase[];
  casesAsTable: boolean;
  durationInNanos: number;
}
export interface JGivenTag {
  fullType: string;
  type: string;
  name: string;
  value: string;
  description: string;
  href: string;
}
export interface JGivenReport {
  className: string;
  name: string;
  scenarios: JGivenScenario[];
  tagMap: Record<string, JGivenTag>;
}
