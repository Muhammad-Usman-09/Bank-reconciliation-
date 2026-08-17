"""
Parser for PTV Employees Contributory Pension Fund BANK BOOK pages.
Format (per row, OCR'd from a scanned table):
  [Receipt Amount]  Date  Vr.No  [Cheque No]  [Per No]  [Name]  Particulars  [Payment Amount]

Two entry shapes:
  1. Single-line "CPF Loan Paid" rows -> always Payments, always have Cheque No.
  2. Multi-line "BEING AMOUNT RECEIVED..." / "BEING FUND TRANSFER..." blocks ->
     Receipts or Payments, never have a Cheque No, description spans several
     OCR lines until the next dated row begins.
  3. "CANCELLED CHEQUE" rows -> no amount, informational only.
"""
import re
from dataclasses import dataclass, field
from datetime import datetime
from typing import Optional, List
from core.money_utils import clean_money as _clean_money, MONEY_RE, extract_amount

DATE_RE = re.compile(r'(\d{2})[/\.](\d{2})[/\.](\d{4})')
VR_RE = re.compile(r'\b(HBL[12]-\d{4})\b')
CHQ_RE = re.compile(r'\b(0000\d{4}|\d{8})\b')
CPF_RE = re.compile(r'CPF\s*(N/?R)?\s*Loan\s*Pa\w*', re.IGNORECASE)
CANCEL_RE = re.compile(r'CANCEL', re.IGNORECASE)
PERIOD_RE = re.compile(r'Period:\s*(\d{2}/\d{2}/\d{4})\s*To\s*(\d{2}/\d{2}/\d{4})', re.IGNORECASE)
# Real CPF loan payments in this ledger are always well into the thousands;
# anything below this is almost certainly a split/garbled OCR read (a
# thousands-comma rendered as a bare space, digits dropped, etc.) rather
# than a genuine tiny transaction, so we flag it instead of trusting it.
MIN_PLAUSIBLE_AMOUNT = 500


def _parse_date(day, month, year):
    try:
        return datetime(int(year), int(month), int(day)).date()
    except ValueError:
        return None


@dataclass
class BankBookEntry:
    date: object
    date_raw: str
    vr_no: str
    cheque_no: Optional[str]
    name: Optional[str]
    particulars: str
    direction: str      # 'receipt' or 'payment'
    amount: float
    source_line: str
    flagged: bool = False
    flag_reason: str = ""


def parse_bank_book(page_texts: List[str]):
    """
    Returns (entries: list[BankBookEntry], period: (start,end) or None, summary: dict)
    """
    full_text = "\n".join(page_texts)
    full_text = re.sub(r',\s+(?=\d)', ',', full_text)  # "1,000, 381.53" -> "1,000,381.53"
    # strip page-break/footer noise
    lines = [l.rstrip() for l in full_text.split('\n')]

    period = None
    header_zone = page_texts[0][:600] if page_texts else ""
    m = PERIOD_RE.search(header_zone) or PERIOD_RE.search(full_text)
    if m:
        period = (m.group(1), m.group(2))
    period_start = period_end = None
    if period:
        d1, m1, y1 = period[0].split('/')
        d2, m2, y2 = period[1].split('/')
        period_start = _parse_date(d1, m1, y1)
        period_end = _parse_date(d2, m2, y2)

    entries: List[BankBookEntry] = []
    summary = {}

    i = 0
    n = len(lines)
    while i < n:
        line = lines[i]

        # Summary box at the bottom of the last page
        if 'Opeing Balance' in line or 'Opening Balance' in line:
            mo = MONEY_RE.search(line)
            if mo:
                summary['opening_balance'] = _clean_money(mo.group(0))
        if 'Receipts During' in line:
            mo = MONEY_RE.search(line)
            if mo:
                summary['receipts_during_month'] = _clean_money(mo.group(0))
        if 'Payments During' in line:
            mo = MONEY_RE.search(line)
            if mo:
                summary['payments_during_month'] = _clean_money(mo.group(0))
        if 'Closing Balance' in line:
            mo = MONEY_RE.search(line)
            if mo:
                summary['closing_balance'] = _clean_money(mo.group(0))

        vr_match = VR_RE.search(line)
        if not vr_match:
            i += 1
            continue

        vr_no = vr_match.group(1)
        date_match = DATE_RE.search(line[:vr_match.start()] if vr_match.start() > 0 else line)
        if not date_match:
            date_match = DATE_RE.search(line)
        date_raw = date_match.group(0) if date_match else None
        parsed_date = _parse_date(*date_match.groups()) if date_match else None

        # Direction: is there a money amount BEFORE the date (receipt column)?
        pre_date_segment = line[:date_match.start()] if date_match else ""
        receipt_amt_match = MONEY_RE.search(pre_date_segment)

        # Cancelled cheque row (no amount)
        if CANCEL_RE.search(line):
            i += 1
            continue

        # Single-line CPF Loan Paid row
        cpf_match = CPF_RE.search(line)
        if cpf_match:
            chq_match = CHQ_RE.search(line[date_match.end():cpf_match.start()] if date_match else line)
            after_particulars = line[cpf_match.end():]
            amount = extract_amount(after_particulars)
            flagged = amount is None or date_match is None
            reason = "missing amount or date" if flagged else ""
            if amount is not None and amount < MIN_PLAUSIBLE_AMOUNT:
                flagged = True
                reason = (reason + "; amount looks too small - likely OCR misread, verify manually").strip("; ")
            entries.append(BankBookEntry(
                date=parsed_date, date_raw=date_raw, vr_no=vr_no,
                cheque_no=chq_match.group(1) if chq_match else None,
                name=None, particulars="CPF Loan Paid", direction="payment",
                amount=amount or 0.0, source_line=line,
                flagged=flagged,
                flag_reason=reason
            ))
            i += 1
            continue

        # Multi-line block: BEING AMOUNT RECEIVED / BEING FUND TRANSFER / PAYMENT MADE
        block_lines = [line]
        j = i + 1
        while j < n:
            nxt = lines[j]
            if VR_RE.search(nxt) or 'Page:' in nxt or 'SUMMARY' in nxt or 'TOTAL:' in nxt:
                break
            if nxt.strip() == "":
                j += 1
                continue
            block_lines.append(nxt)
            j += 1
        block_text = " ".join(block_lines)

        direction = "receipt" if receipt_amt_match else "payment"
        if direction == "receipt":
            amount = _clean_money(receipt_amt_match.group(0))
        else:
            # payment amount appears at the END of the block (right-aligned Payments column)
            amt_candidates = MONEY_RE.findall(block_text)
            amount = _clean_money(amt_candidates[-1]) if amt_candidates else None

        particulars_clean = re.sub(r'\s+', ' ', block_text).strip()
        flagged = amount is None or parsed_date is None
        entries.append(BankBookEntry(
            date=parsed_date, date_raw=date_raw, vr_no=vr_no,
            cheque_no=None, name=None, particulars=particulars_clean[:200],
            direction=direction, amount=amount or 0.0, source_line=block_text,
            flagged=flagged,
            flag_reason="missing amount or date" if flagged else ""
        ))
        i = j

    # Flag entries whose date falls outside the stated period (likely OCR digit misread)
    if period_start and period_end:
        for e in entries:
            if e.date is None or not (period_start <= e.date <= period_end):
                e.flagged = True
                e.flag_reason = (e.flag_reason + "; date outside period").strip("; ")

    return entries, (period_start, period_end), summary
