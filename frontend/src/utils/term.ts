/**
 * Học kỳ được lưu dạng chuỗi gọn (cột course_section.term, tối đa 20 ký tự):
 *   {năm học}-K1-D1 | {năm học}-K1-D2   Kỳ 1, đợt 1/2
 *   {năm học}-K2-D1 | {năm học}-K2-D2   Kỳ 2, đợt 1/2
 *   {năm học}-HE                        Kỳ hè (không có đợt)
 * Ví dụ: 2025-2026-K1-D1. Dữ liệu cũ dạng "2026-1" vẫn hiển thị nguyên văn.
 */
export type SemesterCode = 'K1' | 'HE' | 'K2';

export interface TermParts {
  year: string; // "2025-2026"
  semester: SemesterCode;
  phase: 1 | 2 | null; // kỳ hè = null
}

export const SEMESTER_OPTIONS: Array<{ value: SemesterCode; label: string }> = [
  { value: 'K1', label: 'Kỳ 1' },
  { value: 'HE', label: 'Kỳ hè' },
  { value: 'K2', label: 'Kỳ 2' },
];

export const PHASE_OPTIONS: Array<{ value: 1 | 2; label: string }> = [
  { value: 1, label: 'Đợt 1' },
  { value: 2, label: 'Đợt 2' },
];

/** Danh sách năm học để chọn: từ (năm hiện tại - 2) đến (năm hiện tại + 2). */
export function yearOptions(): string[] {
  const now = new Date().getFullYear();
  const list: string[] = [];
  for (let y = now - 2; y <= now + 2; y++) {
    list.push(`${y}-${y + 1}`);
  }
  return list;
}

/** Năm học mặc định theo ngày hiện tại (từ tháng 8 trở đi tính là năm học mới). */
export function defaultYear(): string {
  const d = new Date();
  const y = d.getMonth() >= 7 ? d.getFullYear() : d.getFullYear() - 1;
  return `${y}-${y + 1}`;
}

export function buildTerm(p: TermParts): string {
  if (p.semester === 'HE') return `${p.year}-HE`;
  return `${p.year}-${p.semester}-D${p.phase ?? 1}`;
}

export function parseTerm(term?: string | null): TermParts | null {
  if (!term) return null;
  const m = /^(\d{4}-\d{4})-(?:(K1|K2)-D([12])|(HE))$/.exec(term.trim());
  if (!m) return null;
  if (m[4]) return { year: m[1], semester: 'HE', phase: null };
  return { year: m[1], semester: m[2] as SemesterCode, phase: Number(m[3]) as 1 | 2 };
}

/** "2025-2026-K1-D1" -> "2025-2026 · Kỳ 1 · Đợt 1"; chuỗi không đúng định dạng giữ nguyên. */
export function formatTerm(term?: string | null): string {
  if (!term) return '—';
  const p = parseTerm(term);
  if (!p) return term;
  if (p.semester === 'HE') return `${p.year} · Kỳ hè`;
  return `${p.year} · ${p.semester === 'K1' ? 'Kỳ 1' : 'Kỳ 2'} · Đợt ${p.phase}`;
}
