"""
Builds the classic Bank Reconciliation Statement (BRS): starting from the
Bank Book closing balance, walks through unpresented cheques and deposits
in transit to arrive at the Bank Statement closing balance - and surfaces
exactly which items (and how much) explain any remaining gap.
"""
from dataclasses import dataclass, field
from typing import List, Optional


@dataclass
class ReconLineItem:
    date: object
    reference: Optional[str]
    name: Optional[str]
    amount: float
    note: str = ""


@dataclass
class ReconciliationStatement:
    bank_book_closing: Optional[float]
    bank_statement_closing: Optional[float]

    unpresented_cheques: List[ReconLineItem] = field(default_factory=list)
    deposits_in_transit: List[ReconLineItem] = field(default_factory=list)
    bank_only_debits: List[ReconLineItem] = field(default_factory=list)   # e.g. prior-period cheques clearing now, bank charges
    bank_only_credits: List[ReconLineItem] = field(default_factory=list)

    @property
    def total_unpresented_cheques(self) -> float:
        return round(sum(i.amount for i in self.unpresented_cheques), 2)

    @property
    def total_deposits_in_transit(self) -> float:
        return round(sum(i.amount for i in self.deposits_in_transit), 2)

    @property
    def total_bank_only_debits(self) -> float:
        return round(sum(i.amount for i in self.bank_only_debits), 2)

    @property
    def total_bank_only_credits(self) -> float:
        return round(sum(i.amount for i in self.bank_only_credits), 2)

    @property
    def adjusted_balance(self) -> Optional[float]:
        """Bank Book balance walked forward to what the bank should show."""
        if self.bank_book_closing is None:
            return None
        return round(
            self.bank_book_closing
            - self.total_unpresented_cheques      # book already deducted these; bank hasn't yet
            + self.total_deposits_in_transit       # book already added these; bank hasn't yet
            + self.total_bank_only_debits          # bank deducted; book hasn't recorded yet
            - self.total_bank_only_credits         # bank added; book hasn't recorded yet
            , 2)

    @property
    def unexplained_difference(self) -> Optional[float]:
        """What's left over after every identified item is accounted for.
        Should be ~0; anything else points to an OCR misread or a genuinely
        unrecorded transaction that needs manual investigation."""
        if self.adjusted_balance is None or self.bank_statement_closing is None:
            return None
        return round(self.bank_statement_closing - self.adjusted_balance, 2)


def build_reconciliation_statement(bankbook_entries, statement_entries, results,
                                    bb_summary, st_summary) -> ReconciliationStatement:
    rs = ReconciliationStatement(
        bank_book_closing=bb_summary.get("closing_balance"),
        bank_statement_closing=st_summary.get("closing_balance"),
    )

    for r in results:
        if r.match_type == "unmatched_bankbook":
            be = bankbook_entries[r.bankbook_idx]
            item = ReconLineItem(
                date=be.date, reference=be.cheque_no or be.vr_no, name=None,
                amount=be.amount,
                note="unreadable in scan - verify manually" if be.flagged else "",
            )
            if be.direction == "payment":
                rs.unpresented_cheques.append(item)
            else:
                rs.deposits_in_transit.append(item)
        elif r.match_type == "unmatched_statement":
            se = statement_entries[r.statement_idx]
            item = ReconLineItem(
                date=se.date, reference=se.ref_no, name=se.name,
                amount=se.amount,
                note="unreadable in scan - verify manually" if se.flagged else "",
            )
            if se.direction == "debit":
                rs.bank_only_debits.append(item)
            elif se.direction == "credit":
                rs.bank_only_credits.append(item)

    for lst in (rs.unpresented_cheques, rs.deposits_in_transit,
                rs.bank_only_debits, rs.bank_only_credits):
        lst.sort(key=lambda i: (i.date is None, i.date))

    return rs
