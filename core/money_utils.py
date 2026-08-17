"""
Shared, OCR-noise-tolerant money parsing used by both the bank book and
bank statement parsers. Kept in one place so both stay consistent.
"""
import re

MONEY_RE = re.compile(r'\d[\d,\.]{2,}\d')


def clean_money(tok: str):
    """Tolerant amount parser for noisy OCR output.

    Handles, in order of preference:
      - proper 'D,DDD.DD' style tokens -> trusted exactly
      - a decimal tail with only 1 digit ('99800.2')  -> padded to '.20'
      - a decimal tail with 3+ digits ('9980.020')     -> truncated to '.02'
        (this is the fix for the "9980.02 becomes 99800.2" bug: previously
        we discarded the decimal point entirely and re-inserted it 2 digits
        from the end of ALL the digits, which silently shifted the value by
        10x whenever OCR added or dropped a single digit after the point.
        Trusting the position of the decimal point itself, and only
        correcting the digit *count* around it, keeps the magnitude right.)
      - no decimal point at all ('100,00000', '45,000 00') -> assume the
        last 2 digits are the cents
    """
    if not tok:
        return None
    tok = re.sub(r'[^\d,.\s]', '', tok.strip())
    if not tok:
        return None

    if '.' in tok:
        head, _, tail = tok.rpartition('.')
        tail = tail.strip()
        head_digits = re.sub(r'[,\.\s]', '', head)
        if not head_digits.isdigit() or not head_digits:
            return None
        if len(tail) == 2 and tail.isdigit():
            cents = tail
        elif len(tail) == 1 and tail.isdigit():
            cents = tail + '0'
        elif len(tail) >= 3 and tail[:2].isdigit():
            cents = tail[:2]
        elif len(tail) == 0:
            cents = '00'
        else:
            cents = None
        if cents is not None:
            try:
                return float(f"{head_digits}.{cents}")
            except ValueError:
                pass

    digits = re.sub(r'[,\.\s]', '', tok)
    if not digits.isdigit() or len(digits) < 3:
        return None
    try:
        return float(f"{digits[:-2]}.{digits[-2:]}")
    except ValueError:
        return None


def extract_amount(text: str):
    """Find the best-guess amount in a text segment, repairing the common
    OCR failure where a thousands-separator comma was rendered as a plain
    space with no visible punctuation at all - e.g. '399 741.00' really
    means 399,741.00, but a naive money-regex would only see '741.00'.
    We only merge when the leading fragment is a short bare digit run
    (1-3 digits, no punctuation) immediately followed by a properly
    decimalled number, so this can't accidentally swallow an unrelated
    cheque/reference number sitting earlier on the line."""
    m = re.search(r'(?<!\d)(\d{1,3})\s+(\d{1,3}(?:[,\.]\d{3})*\.\d{2})(?!\d)', text)
    if m:
        merged = m.group(1) + m.group(2)
        val = clean_money(merged)
        if val is not None:
            return val
    m2 = MONEY_RE.search(text)
    if m2:
        return clean_money(m2.group(0))
    return None
