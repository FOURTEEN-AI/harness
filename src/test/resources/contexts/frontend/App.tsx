// The frontend of the fixtures of the gate: only what the gate looks for. It is no code that runs.
import type { paths } from './api';

type SubmitClaim = paths['/api/claims/{number}/submission']['post'];
type OpenClaims = paths['/api/claims/open']['get'];
type ReservePayment = paths['/api/payments/{number}']['post'];

export function App(_: { a: SubmitClaim; b: OpenClaims; c: ReservePayment }) {
  return (
    <main>
      <form data-ui="Antragsformular" />
      <ul data-ui="Antragsliste" />
      <ul data-ui="Zahlungsliste" />
    </main>
  );
}
