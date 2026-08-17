"""
Reconciliation engine: matches Bank Book entries against Bank Statement
entries.

Primary key  : cheque / reference number (exact match)
Fallback key : amount + date (+/- a few days) + direction, used for the
               lump-sum "BEING AMOUNT RECEIVED..." / "BEING FUND TRANSFER..."
               rows that never carry a cheque number.
"""
from dataclasses import dataclass, field
from datetime import timedelta
from typing import List, Optional


@dataclass
class MatchResult:
    bankbook_idx: Optional[int]
    statement_idx: Optional[int]
    match_type: str          # 'cheque_no', 'amount_date', 'unmatched_bankbook', 'unmatched_statement'
    confidence: str          # 'high', 'medium', 'low'
    amount_bankbook: Optional[float] = None
    amount_statement: Optional[float] = None
    date_bankbook: Optional[object] = None
    date_statement: Optional[object] = None
    reason: str = ""


DATE_WINDOW_DAYS = 3
AMOUNT_TOLERANCE = 1.0  # rupees, absorbs paisa-level OCR rounding


def _amount_close(a, b, tol=AMOUNT_TOLERANCE):
    if a is None or b is None:
        return False
    return abs(a - b) <= tol


def reconcile(bankbook_entries, statement_entries):
    """
    bankbook_entries: list of BankBookEntry (direction 'receipt'/'payment')
    statement_entries: list of StatementEntry (direction 'debit'/'credit'/'opening')

    Returns list[MatchResult].
    """
    results: List[MatchResult] = []

    bb_used = [False] * len(bankbook_entries)
    st_used = [False] * len(statement_entries)

    # index statement entries by cheque/ref number for O(1) lookup
    st_by_ref = {}
    for si, se in enumerate(statement_entries):
        if se.direction == 'opening':
            continue
        if se.ref_no:
            st_by_ref.setdefault(se.ref_no, []).append(si)

    # --- Pass 1: exact cheque-number match --------------------------------
    for bi, be in enumerate(bankbook_entries):
        if be.cheque_no is None:
            continue
        candidates = st_by_ref.get(be.cheque_no, [])
        best_si = None
        for si in candidates:
            if st_used[si]:
                continue
            se = statement_entries[si]
            expected_dir = 'debit' if be.direction == 'payment' else 'credit'
            if se.direction != expected_dir:
                continue
            best_si = si
            break
        if best_si is None:
            for si in candidates:  # relax direction if nothing matched
                if not st_used[si]:
                    best_si = si
                    break
        if best_si is not None:
            se = statement_entries[best_si]
            amt_ok = _amount_close(be.amount, se.amount, tol=max(2.0, 0.01 * be.amount))
            results.append(MatchResult(
                bankbook_idx=bi, statement_idx=best_si, match_type='cheque_no',
                confidence='high' if amt_ok else 'medium',
                amount_bankbook=be.amount, amount_statement=se.amount,
                date_bankbook=be.date, date_statement=se.date,
                reason="" if amt_ok else "cheque no. matched but amounts differ - verify",
            ))
            bb_used[bi] = True
            st_used[best_si] = True

    # --- Pass 2: amount + date fallback for entries with no cheque number --
    unmatched_bb_idx = [i for i, u in enumerate(bb_used) if not u]
    unmatched_st_idx = [i for i, u in enumerate(st_used) if not u
                         and statement_entries[i].direction != 'opening']

    for bi in unmatched_bb_idx:
        be = bankbook_entries[bi]
        if be.date is None:
            continue
        expected_dir = 'debit' if be.direction == 'payment' else 'credit'
        best_si = None
        best_delta_days = None
        for si in unmatched_st_idx:
            if st_used[si]:
                continue
            se = statement_entries[si]
            if se.direction != expected_dir:
                continue
            if se.date is None:
                continue
            if not _amount_close(be.amount, se.amount, tol=max(2.0, 0.005 * be.amount)):
                continue
            delta_days = abs((se.date - be.date).days)
            if delta_days > DATE_WINDOW_DAYS:
                continue
            if best_delta_days is None or delta_days < best_delta_days:
                best_delta_days = delta_days
                best_si = si
        if best_si is not None:
            se = statement_entries[best_si]
            results.append(MatchResult(
                bankbook_idx=bi, statement_idx=best_si, match_type='amount_date',
                confidence='high' if best_delta_days == 0 else 'medium',
                amount_bankbook=be.amount, amount_statement=se.amount,
                date_bankbook=be.date, date_statement=se.date,
                reason="" if best_delta_days == 0 else f"date differs by {best_delta_days} day(s)",
            ))
            bb_used[bi] = True
            st_used[best_si] = True

    # --- Pass 3: fuzzy cheque number (single OCR-misread digit) + tight ----
    # amount match. Sequential cheque numbers mean many candidates differ by
    # one digit from any given cheque, so this is only trusted when the
    # amount ALSO matches tightly (0.25%) - a coincidence on both at once is
    # very unlikely, so this is a safe, high-value recovery for the single
    # most common OCR failure mode (one misread digit in the cheque no.).
    unmatched_bb_idx = [i for i, u in enumerate(bb_used) if not u]
    unmatched_st_idx = [i for i, u in enumerate(st_used) if not u
                         and statement_entries[i].direction != 'opening']
    st_candidates = [(si, statement_entries[si]) for si in unmatched_st_idx
                      if statement_entries[si].ref_no]

    for bi in unmatched_bb_idx:
        be = bankbook_entries[bi]
        if be.cheque_no is None or be.amount is None:
            continue
        expected_dir = 'debit' if be.direction == 'payment' else 'credit'
        best_si, best_score = None, None
        for si, se in st_candidates:
            if st_used[si] or se.direction != expected_dir:
                continue
            if not se.ref_no or len(se.ref_no) != len(be.cheque_no):
                continue
            diff = sum(a != b for a, b in zip(se.ref_no, be.cheque_no))
            if diff != 1:
                continue
            if not _amount_close(be.amount, se.amount, tol=max(1.0, 0.0025 * be.amount)):
                continue
            score = abs(be.amount - se.amount)
            if best_score is None or score < best_score:
                best_score, best_si = score, si
        if best_si is not None:
            se = statement_entries[best_si]
            results.append(MatchResult(
                bankbook_idx=bi, statement_idx=best_si, match_type='cheque_no_fuzzy',
                confidence='medium',
                amount_bankbook=be.amount, amount_statement=se.amount,
                date_bankbook=be.date, date_statement=se.date,
                reason=f"cheque no. likely misread by OCR ({be.cheque_no} vs {se.ref_no}) "
                       f"- amount matches, please verify",
            ))
            bb_used[bi] = True
            st_used[best_si] = True

    # NOTE: an earlier "Pass 4" here matched purely on amount when a cheque
    # number/date couldn't be read, with no cheque or date confirmation at
    # all. That's too weak a signal for a financial reconciliation tool -
    # it risks silently marking a genuinely unpresented cheque as "matched"
    # just because some other transaction happened to be the same size.
    # Better to leave it in the Unmatched list (safe default) than to
    # hide a real outstanding cheque on a coincidence.

    # --- Remaining unmatched entries ---------------------------------------
    for bi, be in enumerate(bankbook_entries):
        if not bb_used[bi]:
            results.append(MatchResult(
                bankbook_idx=bi, statement_idx=None, match_type='unmatched_bankbook',
                confidence='low', amount_bankbook=be.amount, date_bankbook=be.date,
                reason="no matching bank statement entry found",
            ))

    for si, se in enumerate(statement_entries):
        if se.direction == 'opening':
            continue
        if not st_used[si]:
            results.append(MatchResult(
                bankbook_idx=None, statement_idx=si, match_type='unmatched_statement',
                confidence='low', amount_statement=se.amount, date_statement=se.date,
                reason="no matching bank book entry found",
            ))

    return results
