import { afterEach, describe, expect, it } from 'vitest';
import { csrfHeader } from './csrf';

afterEach(() => {
  document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT';
  document.cookie = 'other=; expires=Thu, 01 Jan 1970 00:00:00 GMT';
});

describe('csrfHeader', () => {
  it('sends the token of the XSRF-TOKEN cookie back', () => {
    document.cookie = 'other=1';
    document.cookie = 'XSRF-TOKEN=abc';
    expect(csrfHeader()).toEqual({ 'X-XSRF-TOKEN': 'abc' });
  });

  it('decodes a URL-encoded token', () => {
    document.cookie = 'XSRF-TOKEN=a%2Fb%3D';
    expect(csrfHeader()).toEqual({ 'X-XSRF-TOKEN': 'a/b=' });
  });

  it('sends no header without the cookie', () => {
    expect(csrfHeader()).toEqual({});
  });
});
