import { describe, expect, it } from 'vitest';
import { escapeCsvField, toCsv } from '../utils/csv';

describe('escapeCsvField', () => {
  it('leaves plain values untouched', () => {
    expect(escapeCsvField('hello')).toBe('hello');
    expect(escapeCsvField(42)).toBe('42');
    expect(escapeCsvField(null)).toBe('');
    expect(escapeCsvField(undefined)).toBe('');
  });

  it('quotes and doubles embedded double quotes', () => {
    expect(escapeCsvField('He said "hi"')).toBe('"He said ""hi"""');
  });

  it('quotes values containing commas', () => {
    expect(escapeCsvField('a,b')).toBe('"a,b"');
  });

  it('quotes values containing newlines (CR and LF)', () => {
    expect(escapeCsvField('line1\nline2')).toBe('"line1\nline2"');
    expect(escapeCsvField('line1\r\nline2')).toBe('"line1\r\nline2"');
  });
});

describe('toCsv', () => {
  it('serializes headers and rows with escaping applied', () => {
    const csv = toCsv(
      ['url', 'score'],
      [
        ['https://example.com', 78],
        ['https://example.com/a,b', 90],
      ],
    );

    expect(csv).toBe(
      ['url,score', 'https://example.com,78', '"https://example.com/a,b",90'].join('\n'),
    );
  });

  it('handles empty datasets by returning just the header row', () => {
    expect(toCsv(['a', 'b'], [])).toBe('a,b');
  });
});
