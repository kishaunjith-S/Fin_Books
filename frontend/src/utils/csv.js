/**
 * Builds CSV text (RFC 4180) from rows of cells. Numbers are written as they are; text cells
 * are quoted when they hold a comma, quote or line break, with quotes doubled:
 *   Sharma "& Sons", Pune  ->  "Sharma ""& Sons"", Pune"
 *
 * Text starting with = + - or @ gets a leading ' so a spreadsheet shows it rather than
 * running it as a formula (a customer named "=HYPERLINK(...)" would otherwise be live).
 */
export function toCsv(rows) {
  return rows.map((row) => row.map(cell).join(',')).join('\r\n')
}

function cell(value) {
  if (value === null || value === undefined) return ''
  if (typeof value === 'number') return String(value)
  let text = String(value)
  if (/^[=+\-@\t\r]/.test(text)) text = `'${text}`
  return /[",\r\n]/.test(text) ? `"${text.replaceAll('"', '""')}"` : text
}

/** A CSV Blob; the byte-order mark makes Excel read it as UTF-8 (names in any script). */
export function csvBlob(rows) {
  return new Blob(['\uFEFF', toCsv(rows)], { type: 'text/csv;charset=utf-8' })
}
