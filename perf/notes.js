// k6 load test of the notes API. Run through .github/perf.sh (production image, Postgres with
// 512 MB like on Fly); PROFILE selects the scenario:
//   smoke   1 user, 30 s: every operation works and is fast on an empty database
//   load    ramps to 20 users, 2 min: write and read mix; the 3 connections of the pool are the limit
//   seed    creates VOLUME notes (default 5000, in batches of 100): perf.sh runs it before volume and waits for the outbox
//   volume  reads the list of the seeded notes: the cost of GET /api/notes grows with the data
// The thresholds fail the run (exit code 99). They are the budget of the API; a change needs a
// reason (Harness-Change), like every gate.
import http from "k6/http";
import { check } from "k6";
import encoding from "k6/encoding";

const base = __ENV.BASE_URL || "http://app:8080";
const profile = __ENV.PROFILE || "smoke";
const volume = Number(__ENV.VOLUME || 5000);
const batch = 100;
const batches = Math.ceil(volume / batch);
const auth = `Basic ${encoding.b64encode("dev:dev")}`;
// A write needs the CSRF cookie and the same value in the header (SecurityConfiguration).
const csrf = "perf";
const headers = { Authorization: auth, Cookie: `XSRF-TOKEN=${csrf}`, "X-XSRF-TOKEN": csrf };
const json = { headers: { ...headers, "Content-Type": "application/json" } };

const profiles = {
  smoke: {
    scenarios: { smoke: { executor: "constant-vus", vus: 1, duration: "30s", exec: "mix" } },
    thresholds: {
      http_req_failed: ["rate<0.01"],
      http_req_duration: ["p(95)<100"],
    },
  },
  load: {
    scenarios: {
      load: {
        executor: "ramping-vus",
        startVUs: 0,
        stages: [
          { duration: "30s", target: 20 },
          { duration: "1m", target: 20 },
          { duration: "30s", target: 0 },
        ],
        exec: "mix",
      },
    },
    // Measured with 20 users on the GitHub runner (5 valid runs, 2026-12-20 to 2026-12-22), worst p95:
    // 738 ms (create), 762 ms (list), 724 ms (count); the budget is 1.5 times that, rounded to 50 ms.
    // Locally p95 reached 1.28 s, so a local run can miss these.
    thresholds: {
      http_req_failed: ["rate<0.01"],
      "http_req_duration{op:create}": ["p(95)<1100"],
      "http_req_duration{op:list}": ["p(95)<1150"],
      "http_req_duration{op:count}": ["p(95)<1100"],
    },
  },
  seed: {
    // Seeding through the API runs at about 8 notes/s on the CI runner (5000 notes: about 10 minutes,
    // the run of 2026-12-22 timed out with 10m at about 4800); the limit leaves room to double that.
    scenarios: {
      seed: { executor: "shared-iterations", vus: 1, iterations: batches, maxDuration: "20m", exec: "seed" },
    },
    // k6 ends at maxDuration without an error, so the number of batches shows that the seed is complete.
    thresholds: {
      http_req_failed: ["rate<0.01"],
      iterations: [`count>=${batches}`],
    },
  },
  volume: {
    scenarios: {
      read: { executor: "constant-vus", vus: 5, duration: "1m", exec: "read" },
    },
    thresholds: {
      http_req_failed: ["rate<0.01"],
      "http_req_duration{op:list}": ["p(95)<250"],
    },
  },
};

export const options = profiles[profile];
if (!options) throw new Error(`unknown PROFILE ${profile}: ${Object.keys(profiles).join(", ")}`);

export function seed() {
  // The seed goes through the API, so the outbox is exercised as well.
  const requests = Array.from({ length: batch }, (_, i) => [
    "POST",
    `${base}/api/notes`,
    JSON.stringify({ text: `seed ${__ITER * batch + i}` }),
    json,
  ]);
  for (const r of http.batch(requests)) check(r, { "seeded": (x) => x.status === 201 });
}

export function mix() {
  const created = http.post(`${base}/api/notes`, JSON.stringify({ text: `note ${__VU}-${__ITER}` }), {
    ...json,
    tags: { op: "create" },
  });
  check(created, { "created": (r) => r.status === 201 });

  check(http.get(`${base}/api/notes`, { headers, tags: { op: "list" } }), { "listed": (r) => r.status === 200 });
  check(http.get(`${base}/api/notes/count`, { headers, tags: { op: "count" } }), { "counted": (r) => r.status === 200 });

  // Keep the table small, so the list does not grow with the duration of the run.
  if (created.status === 201) {
    const id = created.json("id");
    check(http.del(`${base}/api/notes/${id}`, null, { headers, tags: { op: "delete" } }), {
      "deleted": (r) => r.status === 204,
    });
  }
}

export function read() {
  check(http.get(`${base}/api/notes`, { headers, tags: { op: "list" } }), { "listed": (r) => r.status === 200 });
}
