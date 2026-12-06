/**
 * Minimal CSV builder + downloader.
 * UTF-8 (with BOM for Excel), RFC-4180 style quoting, correct escaping of
 * quotes / commas / newlines.
 */

export type CsvValue = string | number | boolean | null | undefined;

/** Escapes a single CSV field per RFC 4180. */
export function escapeCsvField(value: CsvValue): string {
  if (value === null || value === undefined) return '';
  const text = typeof value === 'string' ? value : String(value);
  if (/[",\r\n]/.test(text)) {
    return `"${text.replace(/"/g, '""')}"`;
  }
  return text;
}

/** Serializes a full CSV document (header row + data rows), rows joined by `\n`. */
export function toCsv(headers: string[], rows: CsvValue[][]): string {
  const lines = [headers.map(escapeCsvField).join(',')];
  for (const row of rows) {
    lines.push(row.map(escapeCsvField).join(','));
  }
  return lines.join('\n');
}

/** `2026-10-15` for use in export filenames. */
export function csvDateSuffix(date: Date = new Date()): string {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

/** Downloads `content` as a UTF-8 CSV file (with BOM so Excel detects the encoding). */
export function downloadCsv(filename: string, headers: string[], rows: CsvValue[][]): void {
  const csv = toCsv(headers, rows);
  const blob = new Blob([`\uFEFF${csv}`], { type: 'text/csv;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = filename;
  document.body.appendChild(anchor);
  anchor.click();
  document.body.removeChild(anchor);
  URL.revokeObjectURL(url);
}

/** Convenience: `seo-audits-2026-10-15.csv`. */
export function csvFilename(prefix: string, date: Date = new Date()): string {
  return `${prefix}-${csvDateSuffix(date)}.csv`;
}
