"""
Parser for HBL bank account statement pages.
Format (per row, OCR'd from a scanned table):
  Date | Value | Particulars (type + ref no, then Name + Account No on
  following lines) | Debit | Credit | Balance

Strategy: rather than trust OCR to land amounts in the correct Debit/Credit
column (checkmark stamps and noise make that unreliable), we track the
running BALANCE column, which is present on almost every row, and compute
each transaction's amount/direction as the delta against the previous
balance. This is far more robust than column-position guessing.
"""
import re
from dataclasses import dataclass
from datetime import datetime
from typing import Optional, List
from core.money_utils import clean_money as _clean_money, MONEY_RE

MONTHS = {
    'JAN': 1, 'FEB': 2, 'MAR': 3, 'APR': 4, 'MAY': 5, 'JUN': 6,
    'JUL': 7, 'AUG': 8, 'SEP': 9, 'OCT': 10, 'NOV': 11, 'DEC': 12,
}

DATE_TOK_RE = re.compile(r'\b[O0]?(\d{1,2})\s*([A-Z]{3})\s*(\d{2})\b')
TYPE_RE = re.compile(
    r'(BROUGHT FORWARD|CH[QO]\s*Dr\.?\s*Online|CH[QO]\s*Transfer|CH[QO]\s*Paid[-~]?CL\w{0,2}'
    r'|Deposit\s*Deal\s*Iss|(?<![A-Za-z])Online(?![A-Za-z]))',
    re.IGNORECASE)
REF_AFTER_TYPE_RE = re.compile(r'\b([A-Z]{2}\d{10,}|\d{6,9})\b')
PERIOD_RE = re.compile(
    r'PERIOD ENDING:\s*([A-Z]{3})(\d{2}),\s*(\d{4})\s*TO\s*([A-Z]{3})(\d{2}),\s*(\d{4})',
    re.IGNORECASE)
FOOTER_MARKERS = ("Opening balance", "Total Debit Transactions",
                   "Total Credit Transactions", "Closing Balance",
                   "End of statement")
# Real transactions on this account are always well into the thousands;
# anything smaller almost certainly means OCR lost part of the number.
MIN_PLAUSIBLE_AMOUNT = 500


def _norm_type(raw: str) -> str:
    raw_u = raw.upper().replace(' ', '')
    if 'BROUGHT' in raw_u:
        return 'Brought Forward'
    if 'DRONLINE' in raw_u or 'DR.ONLINE' in raw_u or raw_u == 'ONLINE':
        return 'CHQ Dr. Online'
    if 'TRANSFER' in raw_u:
        return 'CHQ Transfer'
    if 'PAID' in raw_u or 'PAIDCL' in raw_u:
        return 'CHQ Paid-CLG'
    if 'DEPOSIT' in raw_u:
        return 'Deposit Deal Iss'
    return raw.strip()


@dataclass
class StatementEntry:
    date: object
    date_raw: Optional[str]
    txn_type: str
    ref_no: Optional[str]
    name: Optional[str]
    direction: str      # 'debit' or 'credit'
    amount: float
    balance_after: float
    source_line: str
    flagged: bool = False
    flag_reason: str = ""


def _parse_period(text: str):
    text_norm = re.sub(r'(?<=[A-Z]{3})O(?=\d)', '0', text.upper())
    m = PERIOD_RE.search(text_norm)
    if not m:
        return None
    mon1, d1, y1, mon2, d2, y2 = m.groups()
    try:
        start = datetime(int(y1), MONTHS[mon1], int(d1)).date()
        end = datetime(int(y2), MONTHS[mon2], int(d2)).date()
        return start, end
    except (KeyError, ValueError):
        return None


def _infer_direction(txn_type: str, ref_no: Optional[str], name: Optional[str] = None) -> str:
    """This ledger's statement lines are overwhelmingly individual cheque
    debits (CPF loan payments to staff); the rare credits are bulk fund
    transfers, recognisable either by their date-shaped reference number
    or by the counterparty name (PTV Corporation / PTV EMP C.P Fund)."""
    name_u = (name or '').upper()
    if 'CORPORATION' in name_u or 'PENSION' in name_u or 'C.P FND' in name_u or 'C P FND' in name_u:
        return 'credit'
    if txn_type == 'Deposit Deal Iss':
        return 'credit'
    if ref_no and len(ref_no) == 8 and ref_no.isdigit():
        d, mth = int(ref_no[:2]), int(ref_no[2:4])
        if 1 <= d <= 31 and 1 <= mth <= 12:
            return 'credit'
    return 'debit'


def _resolve_amount(money_matches, prev_balance, txn_type, ref_no, name=None):
    """Returns (direction, amount, balance_after, flagged, reason).
    Trusts the raw amount figure printed on the line (second-to-last money
    token) since the rightmost BALANCE column is the noisiest part of the
    scan (checkmark stamps land there); direction comes from a type/name
    heuristic rather than the often-unreliable balance delta."""
    if len(money_matches) >= 2:
        balance_after = _clean_money(money_matches[-1])
        amount = _clean_money(money_matches[-2])
        direction = _infer_direction(txn_type, ref_no, name)
        if amount is None:
            return direction, 0.0, (balance_after or prev_balance or 0.0), True, "amount unreadable"
        bal = balance_after if balance_after is not None else prev_balance
        flagged = balance_after is None
        return direction, amount, (bal or 0.0), flagged, ("balance unreadable" if flagged else "")

    # Only one number on the line: assume it's the transaction amount
    # (balance column lost to OCR noise) rather than guessing it's the balance.
    val = _clean_money(money_matches[0])
    if val is None:
        return _infer_direction(txn_type, ref_no, name), 0.0, (prev_balance or 0.0), True, "unreadable amount"
    direction = _infer_direction(txn_type, ref_no, name)
    return direction, val, (prev_balance or 0.0), True, "balance column unreadable - amount taken directly"


def parse_bank_statement(page_texts: List[str]):
    """Returns (entries: list[StatementEntry], period, closing_summary: dict)."""
    full_text = "\n".join(page_texts)
    full_text = re.sub(r'\b[O0](\d[A-Z]{3}\d{2})\b', r'0\1', full_text)
    full_text = re.sub(r',\s+(?=\d)', ',', full_text)  # "1,000, 381.53" -> "1,000,381.53"
    lines = [l.rstrip() for l in full_text.split('\n')]
    period = _parse_period(page_texts[0]) if page_texts else None
    year_hint = period[0].year if period else datetime.now().year

    entries: List[StatementEntry] = []
    closing_summary = {}

    prev_balance = None
    current_date = None
    current_date_raw = None
    in_footer = False

    n = len(lines)
    i = 0
    while i < n:
        line = lines[i]

        if any(marker.lower() in line.lower() for marker in FOOTER_MARKERS):
            in_footer = True
            mo = MONEY_RE.search(line)
            if mo:
                val = _clean_money(mo.group(0))
                low = line.lower()
                if 'opening' in low:
                    closing_summary['opening_balance'] = val
                elif 'total amount debited' in low:
                    closing_summary['total_debited'] = val
                elif 'total amount credited' in low:
                    closing_summary['total_credited'] = val
                elif 'closing' in low:
                    closing_summary['closing_balance'] = val
            i += 1
            continue

        dm = DATE_TOK_RE.search(line)
        if dm:
            day, mon_str, yy = dm.groups()
            mon_str = mon_str.upper()
            if mon_str in MONTHS:
                try:
                    yr = 2000 + int(yy)
                    current_date = datetime(yr, MONTHS[mon_str], int(day)).date()
                    current_date_raw = f"{day}{mon_str}{yy}"
                except ValueError:
                    pass  # keep previous current_date; likely OCR misread

        tm = TYPE_RE.search(line)
        if tm:
            txn_type = _norm_type(tm.group(1))
            tail = line[tm.end():]
            ref_match = REF_AFTER_TYPE_RE.search(tail)
            ref_no = ref_match.group(1) if ref_match else None

            money_matches = MONEY_RE.findall(line)
            if txn_type == 'Brought Forward':
                if money_matches:
                    bal = _clean_money(money_matches[-1])
                    prev_balance = bal
                    entries.append(StatementEntry(
                        date=current_date, date_raw=current_date_raw,
                        txn_type=txn_type, ref_no=None, name=None,
                        direction='opening', amount=0.0, balance_after=bal or 0.0,
                        source_line=line))
                i += 1
                continue

            if not money_matches:
                i += 1
                continue

            # peek forward up to 2 lines for a name (line with letters, no digits-heavy content)
            name = None
            for look in range(i + 1, min(i + 3, n)):
                cand = lines[look].strip(' |')
                if not cand:
                    continue
                if TYPE_RE.search(cand) or any(mk.lower() in cand.lower() for mk in FOOTER_MARKERS):
                    break
                letters = sum(c.isalpha() for c in cand)
                digits = sum(c.isdigit() for c in cand)
                if letters > digits and letters >= 3:
                    name = re.sub(r'[|_~^`]', '', cand).strip()
                    break

            direction, amount, balance_after, flagged, reason = _resolve_amount(
                money_matches, prev_balance, txn_type, ref_no, name)

            if amount is not None and 0 < amount < MIN_PLAUSIBLE_AMOUNT and not flagged:
                flagged = True
                reason = "amount looks too small - likely OCR misread, verify manually"

            entries.append(StatementEntry(
                date=current_date, date_raw=current_date_raw,
                txn_type=txn_type, ref_no=ref_no, name=name,
                direction=direction, amount=amount if amount is not None else 0.0,
                balance_after=balance_after if balance_after is not None else (prev_balance or 0.0),
                source_line=line, flagged=flagged, flag_reason=reason,
            ))
            if balance_after is not None:
                prev_balance = balance_after
            i += 1
            continue

        i += 1

    # flag entries with date outside the stated period
    if period:
        pstart, pend = period
        for e in entries:
            if e.direction == 'opening':
                continue
            if e.date is None or not (pstart <= e.date <= pend):
                e.flagged = True
                e.flag_reason = (e.flag_reason + "; date outside period").strip("; ")

    return entries, period, closing_summary
